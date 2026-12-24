#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D InSampler;

layout(location = 0) in vec2 texCoord;

layout(location = 0) out vec4 fragColor;

// Lifts the dark parts of the picture most, such as obsidian, and leaves the bright ones nearly as they are
void main() {
    vec3 color = texture(InSampler, texCoord).rgb;
    float brightness = max(max(color.r, color.g), max(color.b, 0.004));
    fragColor = vec4(color * pow(brightness, -0.35), 1.0);
}
