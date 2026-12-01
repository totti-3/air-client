#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D InSampler;
uniform sampler2D ConfigSampler;
vec4 cfg(int i) { return texelFetch(ConfigSampler, ivec2(i, 0), 0); }
float u16(vec2 hl) { return (hl.x * 65280.0 + hl.y * 255.0) / 65535.0; }

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    vec3 c = texture(InSampler, texCoord).rgb;
    float threshold = cfg(0).g;
    float luma = dot(c, vec3(0.2126, 0.7152, 0.0722));
    float keep = smoothstep(threshold, threshold + 0.25, luma);
    fragColor = vec4(c * keep, 1.0);
}
