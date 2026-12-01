#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D InSampler;
uniform sampler2D ConfigSampler;
vec4 cfg(int i) { return texelFetch(ConfigSampler, ivec2(i, 0), 0); }
float u16(vec2 hl) { return (hl.x * 65280.0 + hl.y * 255.0) / 65535.0; }

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    vec2 texel = 1.0 / vec2(textureSize(InSampler, 0));
    float radius = 1.0 + cfg(0).b * 9.0;
    vec2 stepv = vec2(1.0, 0.0) * texel * radius;
    vec3 sum = texture(InSampler, texCoord).rgb * 0.227027;
    sum += (texture(InSampler, texCoord + stepv * 1.3846).rgb + texture(InSampler, texCoord - stepv * 1.3846).rgb) * 0.316216;
    sum += (texture(InSampler, texCoord + stepv * 3.2308).rgb + texture(InSampler, texCoord - stepv * 3.2308).rgb) * 0.070270;
    fragColor = vec4(sum, 1.0);
}
