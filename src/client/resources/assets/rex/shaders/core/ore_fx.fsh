#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>
#include <minecraft:globals.glsl>
#include <minecraft:fog.glsl>
#include <minecraft:oit.glsl>
#include <rex:ore_fx.glsl>

layout(location = 0) in vec2 uv;
layout(location = 1) in vec4 firstColor;
layout(location = 2) flat in vec4 secondColor;
layout(location = 3) flat in vec2 settings;
layout(location = 4) flat in ivec2 look;
layout(location = 5) in vec3 view;
layout(location = 6) flat in vec3 middle;
layout(location = 7) in vec2 fogDistance;
layout(location = 8) in float behind;
layout(location = 9) flat in float size;

#ifndef OIT_ALPHA_ONLY
layout(location = 0) out vec4 fragColor;
#endif

void main() {
    #ifdef OIT_ALPHA_ONLY
    executeAlphaOnlyPhase(gl_FragCoord.z, 0.0);
    #else
    vec4 color = ore_fx(look.x & 63, uv, firstColor, secondColor.rgb, settings, float(look.y) * 0.01, GameTime * 1200.0, transpose(mat3(ModelViewMat)), view, middle, look.x >> 8);
    color *= 1.0 - total_fog_value(fogDistance.x, fogDistance.y, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd);
    // Discs are drawn in two halves, one before and one after the ore in their middle
    int part = look.x >> 6 & 3;
    if (part == 1) {
        float hidden = float(look.x >> 8) * 0.01;
        float beside = sqrt(max(dot(uv, uv) * size * size - behind * behind, 0.0));
        color *= step(0.0, behind) * smoothstep(hidden * 0.95, hidden + 0.001, beside);
    } else if (part == 2) {
        color *= 1.0 - step(0.0, behind);
    } else if (part == 3) {
        // Behind the ore, so not in front of its open sides
        vec3 at;
        color *= fx_near(look.x >> 8, normalize(view), middle, at) == 0.0 ? 0.15 : 1.0;
    }
    #ifdef OIT_ACCUMULATE
    color = sampleColorForAccumulation(vec4(color.rgb, 1.0));
    #endif
    fragColor = color;
    #endif
}
