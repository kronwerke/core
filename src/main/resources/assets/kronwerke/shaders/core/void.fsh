#version 150

// What lies beyond the edge of the world. The world stops at a wall of the box; this is drawn
// on that wall (eye inside the world) or all around (eye outside, where the world then lies
// in it like an island), and everything in it is
// worked out per pixel: a space that folds into itself, and loose blocks of the game hanging
// in it in rows that run on for ever. rel is the pixel's place relative to the eye, in blocks.
// Eye and Box share a frame whose x and z are wrapped at 4096 blocks, so the numbers stay small.

uniform sampler2D Sampler0;
uniform float Time;
uniform vec3 Eye;
uniform vec4 Box;        // minX, minZ, maxX, maxZ
uniform float Reach;     // how far the wall is seen, in blocks
uniform float Inside;    // 1 while the eye is in the world
uniform mat4 SpritesA;   // four block textures of the atlas, each u0 v0 u1 v1
uniform mat4 SpritesB;   // four more

in vec3 rel;
out vec4 fragColor;

const int STEPS = 88;

float h1(vec3 p) {
    p = fract(p * vec3(0.1031, 0.1030, 0.0973));
    p += dot(p, p.yzx + 33.33);
    return fract((p.x + p.y) * p.z);
}

float noise(vec3 p) {
    vec3 i = floor(p);
    vec3 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float n000 = h1(i), n100 = h1(i + vec3(1, 0, 0)), n010 = h1(i + vec3(0, 1, 0)), n110 = h1(i + vec3(1, 1, 0));
    float n001 = h1(i + vec3(0, 0, 1)), n101 = h1(i + vec3(1, 0, 1)), n011 = h1(i + vec3(0, 1, 1)), n111 = h1(i + vec3(1, 1, 1));
    return mix(mix(mix(n000, n100, f.x), mix(n010, n110, f.x), f.y), mix(mix(n001, n101, f.x), mix(n011, n111, f.x), f.y), f.z);
}

float fbm(vec3 p) {
    float v = 0.0, a = 0.5;
    for (int i = 0; i < 4; i++) {
        v += a * noise(p);
        p = p * 2.03 + vec3(1.7, 9.2, 3.1);
        a *= 0.5;
    }
    return v;
}

// The block at v, as 1..8 for its texture (17..24: part of a block eight times the size), or 0 for none.
float solid(vec3 v) {
    // nothing in the world, and a gap behind the cut so the cut stays a cut
    float outside = max(max(Box.x - v.x - 1.0, v.x - Box.z), max(Box.y - v.z - 1.0, v.z - Box.w));
    if (outside < 3.0) return 0.0;
    vec3 w = mod(v, 4096.0);

    // loose blocks; one in four of them is there and gone and there again
    float r = h1(w);
    if (r < 0.0007) {
        if (r > 0.0005 && h1(w + floor(Time * 3.0 + r * 9770.0)) < 0.5) return 0.0;
        return 1.0 + floor(h1(w + 5.3) * 8.0);
    }
    // rows that never end, each stepping along at its own pace
    float rx = h1(vec3(17.0, w.y, w.z));
    if (rx < 0.0012) {
        float gap = 2.0 + floor(fract(rx * 3571.0) * 5.0);
        float walk = floor(Time * (0.4 + 7.0 * fract(rx * 7919.0)));
        if (mod(v.x + walk, gap) < 1.0) return 1.0 + floor(fract(rx * 33331.0) * 8.0);
    }
    float rz = h1(vec3(w.x, w.y, 29.0));
    if (rz < 0.0012) {
        float gap = 2.0 + floor(fract(rz * 3571.0) * 5.0);
        float walk = floor(Time * (0.4 + 7.0 * fract(rz * 7919.0)));
        if (mod(v.z + walk, gap) < 1.0) return 1.0 + floor(fract(rz * 33331.0) * 8.0);
    }
    float ry = h1(vec3(w.x, 43.0, w.z));
    if (ry < 0.0006) {
        float gap = 2.0 + floor(fract(ry * 3571.0) * 5.0);
        float walk = floor(Time * (0.4 + 7.0 * fract(ry * 7919.0)));
        if (mod(v.y + walk, gap) < 1.0) return 1.0 + floor(fract(ry * 33331.0) * 8.0);
    }
    // plates the size of a chunk, as if torn off the world
    vec3 c = floor(v / 16.0);
    float pc = h1(mod(c, 256.0) + 61.0);
    if (pc < 0.01 && v.y - c.y * 16.0 == floor(fract(pc * 1733.0) * 16.0)) return 1.0 + floor(fract(pc * 911.0) * 3.0);
    // and blocks eight times too big
    vec3 g = floor(v / 8.0);
    float pg = h1(mod(g, 512.0) + 101.0);
    if (pg < 0.0035) return 17.0 + floor(fract(pg * 7777.0) * 8.0);
    return 0.0;
}

vec3 space(vec3 d) {
    // the picture tears in bands
    float band = floor(d.y * 36.0);
    float tear = h1(vec3(band, floor(Time * 5.0), 3.0));
    if (tear > 0.94) {
        float a = (tear - 0.94) * 9.0;
        d.xz = mat2(cos(a), -sin(a), sin(a), cos(a)) * d.xz;
    }
    // folded into itself, so it mirrors where nothing should mirror
    vec3 q = abs(d);
    q.xz = abs(q.xz - 0.45 - 0.1 * sin(Time * 0.11));
    q.y = abs(q.y - 0.3);
    float n = fbm(q * 3.1 + vec3(0.0, Time * 0.045, Time * 0.03));
    float m = fbm(q * 6.7 - vec3(Time * 0.04) + n * 2.4);
    vec3 pal = 0.5 + 0.5 * cos(6.2831 * (n * 1.6 + m + Time * 0.025 + vec3(0.0, 0.33, 0.67)));
    vec3 col = pal * pow(m, 3.0) * 2.4 + vec3(0.012, 0.0, 0.03);

    // square stars on the faces of a cube, some of them blinking
    vec3 a = abs(d);
    float top = max(a.x, max(a.y, a.z));
    vec2 uv = a.x == top ? d.yz / top : (a.y == top ? d.xz / top : d.xy / top);
    float face = a.x == top ? 1.0 : (a.y == top ? 2.0 : 3.0);
    vec2 cell = floor(uv * 110.0);
    float s = h1(vec3(cell, face * 7.0 + step(0.0, dot(d, vec3(1.0)))));
    if (s > 0.9935) col += vec3(0.9, 0.95, 1.0) * (0.45 + 0.55 * sin(Time * 2.0 + s * 4000.0));
    return col;
}

void main() {
    float dist = length(rel);
    vec3 d = rel / dist;
    float alpha = 1.0;
    float start = 0.0;     // where the void begins along the ray
    float limit = 1.0e9;   // and where its blocks end again (the ray enters the world)

    if (Inside > 0.5) {
        start = dist;
        alpha = 1.0 - smoothstep(Reach * 0.72, Reach, dist);
        if (alpha <= 0.0) discard;
    } else {
        vec2 dd = vec2(abs(d.x) < 1e-5 ? 1e-5 : d.x, abs(d.z) < 1e-5 ? 1e-5 : d.z);
        vec2 lo = (Box.xy - Eye.xz) / dd, hi = (Box.zw - Eye.xz) / dd;
        vec2 tn = min(lo, hi), tf = max(lo, hi);
        float enter = max(tn.x, tn.y), leave = min(tf.x, tf.y);
        if (enter < leave && leave > 0.0) limit = max(enter, 0.0);
    }

    // through the grid of blocks, one block at a time
    vec3 ro = Eye + d * (start + 0.001);
    vec3 v = floor(ro);
    vec3 stp = sign(d);
    vec3 inv = 1.0 / max(abs(d), vec3(1e-6));
    vec3 tMax = (v + max(stp, vec3(0.0)) - ro) * stp * inv;
    tMax += (1.0 - abs(stp)) * 1.0e9;   // a ray that runs along an axis never crosses it
    vec3 mask = vec3(0.0);
    float t = 0.0, id = 0.0;
    for (int i = 0; i < STEPS; i++) {
        mask = step(tMax.xyz, tMax.yzx) * step(tMax.xyz, tMax.zxy);
        if (mask.x + mask.y + mask.z < 0.5) mask = vec3(0.0, 0.0, 1.0);
        t = dot(mask, tMax);
        if (start + t > limit) break;
        v += mask * stp;
        tMax += mask * inv;
        id = solid(v);
        if (id > 0.5) break;
    }

    vec3 col = space(d);
    if (id > 0.5) {
        float size = 1.0;
        if (id > 16.5) {
            id -= 16.0;
            size = 8.0;
        }
        vec3 hit = (ro + d * t) / size;
        vec2 uv = mask.x > 0.5 ? vec2(fract(hit.z), 1.0 - fract(hit.y)) : (mask.y > 0.5 ? fract(hit.xz) : vec2(fract(hit.x), 1.0 - fract(hit.y)));
        vec4 rect = id < 4.5 ? SpritesA[int(id) - 1] : SpritesB[int(id) - 5];
        vec3 tex = textureLod(Sampler0, mix(rect.xy, rect.zw, clamp(uv, 0.002, 0.998)), 0.0).rgb;
        float light = mask.y > 0.5 ? (d.y < 0.0 ? 1.0 : 0.5) : (mask.x > 0.5 ? 0.6 : 0.8);
        vec3 block = tex * light;
        // further in the colours stop being the block's own
        vec3 tint = 0.5 + 0.5 * cos(6.2831 * (t * 0.017 - Time * 0.07 + vec3(0.0, 0.33, 0.67)));
        block = mix(block, block * tint * 1.9, smoothstep(10.0, 70.0, t));
        col = mix(col, block, exp(-t * 0.02));
    }
    fragColor = vec4(col, alpha);
}
