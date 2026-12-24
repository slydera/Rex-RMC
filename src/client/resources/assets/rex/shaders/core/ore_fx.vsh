#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>
#include <minecraft:fog.glsl>

layout(location = 0) in vec3 Position;
layout(location = 1) in vec4 Color;
layout(location = 2) in vec2 UV0;
layout(location = 3) in ivec2 UV1; // look, with bits for halves of discs and open sides above it; seed in hundredths
layout(location = 4) in ivec2 UV2; // half the width in thousandths of a block, how deep in the picture it is in hundredths
layout(location = 5) in vec2 UV3;
layout(location = 6) in vec4 Normal; // the second colour
layout(location = 7) in float LineWidth; // for discs, how far this corner is behind the middle; for the others, the angle they are turned by

layout(location = 0) out vec2 uv;
layout(location = 1) out vec4 firstColor;
layout(location = 2) flat out vec4 secondColor;
layout(location = 3) flat out vec2 settings;
layout(location = 4) flat out ivec2 look;
layout(location = 5) out vec3 view;
layout(location = 6) flat out vec3 middle;
layout(location = 7) out vec2 fogDistance;
layout(location = 8) out float behind;
layout(location = 9) flat out float size;

void main() {
    vec4 seen = ModelViewMat * vec4(Position, 1.0);
    gl_Position = ProjMat * seen;
    if (UV2.y > 0) {
        // It looks the same, but counts as closer to the camera, so that the rock around the ore doesn't cut it off
        vec4 closer = ProjMat * vec4(0.0, 0.0, -0.01 * float(UV2.y), 1.0);
        gl_Position.z = closer.z / closer.w * gl_Position.w;
    }
    uv = UV0;
    firstColor = Color;
    secondColor = Normal;
    settings = UV3;
    look = UV1;
    view = Position;
    behind = LineWidth;
    size = float(UV2.x) * 0.001;
    mat3 turn = transpose(mat3(ModelViewMat));
    float c = cos(LineWidth);
    float s = sin(LineWidth);
    middle = Position - turn * vec3(mat2(c, s, -s, c) * UV0 * size, 0.0);
    fogDistance = vec2(fog_spherical_distance(Position), fog_cylindrical_distance(Position));
}
