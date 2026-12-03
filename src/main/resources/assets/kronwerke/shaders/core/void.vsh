#version 150

in vec3 Position;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform float Inside;

out vec3 rel;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    // seen from outside the world the void is everything that is not the world: on the far plane
    if (Inside < 0.5) gl_Position.z = gl_Position.w * 0.999999;
    rel = Position;
}
