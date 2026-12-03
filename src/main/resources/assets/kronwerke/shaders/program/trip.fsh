#version 150

// The picture of somebody walking in past the edge of the world. Strength grows with the
// depth: the picture winds around its middle and breathes, bands of it slip sideways, the
// colours come apart towards the rim and wander through the whole circle. Flash is the moment
// the world takes the player back: everything falls into one point, goes white, and opens
// again. Calm leaves out the tearing and most of the flash.

uniform sampler2D DiffuseSampler;
uniform float Strength;
uniform float Time;
uniform float Flash;
uniform float Calm;

in vec2 texCoord;
out vec4 fragColor;

vec3 hue(vec3 c, float a) {
    const vec3 k = vec3(0.57735);
    float ca = cos(a), sa = sin(a);
    return c * ca + cross(k, c) * sa + k * dot(k, c) * (1.0 - ca);
}

vec3 take(vec2 uv) {
    if (uv.x < 0.0 || uv.x > 1.0 || uv.y < 0.0 || uv.y > 1.0) return vec3(0.0);
    return texture(DiffuseSampler, uv).rgb;
}

void main() {
    vec2 d = texCoord - 0.5;
    float r = length(d);
    float wind = Strength * 0.7 * sin(Time * 0.9 + r * 6.0) * r * (1.0 - 0.8 * Calm);
    d = mat2(cos(wind), -sin(wind), sin(wind), cos(wind)) * d;
    d *= 1.0 - 0.1 * Strength * sin(Time * 1.3);
    d *= 1.0 + Flash * Flash * 7.0;
    float band = floor(texCoord.y * 42.0);
    float tear = fract(sin(band * 91.7 + floor(Time * 7.0) * 13.1) * 43758.5453);
    if (tear > 1.0 - 0.1 * Strength * (1.0 - Calm)) d.x += (tear - 0.5) * 0.14 * Strength;
    vec2 uv = 0.5 + d;
    vec2 way = normalize(d + vec2(1e-5));
    float split = (0.003 + 0.03 * r) * Strength;
    vec3 c = vec3(take(uv + way * split).r, take(uv).g, take(uv - way * split).b);
    c = hue(c, Strength * (2.2 * sin(Time * 0.35) + r * 3.0));
    c = mix(c, c * c * 1.7, 0.4 * Strength);
    c = mix(c, vec3(0.92, 0.9, 1.0), Flash * (1.0 - 0.75 * Calm));
    fragColor = vec4(c, 1.0);
}
