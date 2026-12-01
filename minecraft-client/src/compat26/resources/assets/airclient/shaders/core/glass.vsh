#version 330
#extension GL_ARB_separate_shader_objects : require

// Air Client glass player: the vanilla entity vertex stage plus view-space position and normal.
#include <minecraft:light.glsl>
#include <minecraft:fog.glsl>
#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>
#include <minecraft:sample_lightmap.glsl>

layout(location = 0) in vec3 Position;
layout(location = 1) in vec4 Color;
layout(location = 2) in vec2 UV0;
layout(location = 3) in ivec2 UV1;
layout(location = 4) in ivec2 UV2;
layout(location = 5) in vec3 Normal;

uniform sampler2D Sampler1;
uniform sampler2D Sampler2;

layout(location = 0) out float sphericalVertexDistance;
layout(location = 1) out float cylindricalVertexDistance;
layout(location = 2) out vec4 vertexColor;
layout(location = 4) out vec4 lightMapColor;
layout(location = 5) out vec4 overlayColor;
layout(location = 6) out vec2 texCoord0;
layout(location = 7) out vec3 glassNormal;
layout(location = 8) out vec3 glassPos;
layout(location = 9) out vec3 glassUp;
layout(location = 10) out vec3 glassLight0;
layout(location = 11) out vec3 glassLight1;
layout(location = 12) out vec3 glassLocal;

void main() {
    vec4 viewPos = ModelViewMat * vec4(Position, 1.0);
    gl_Position = ProjMat * viewPos;

    sphericalVertexDistance = fog_spherical_distance(Position);
    cylindricalVertexDistance = fog_cylindrical_distance(Position);

    vertexColor = Color;
    lightMapColor = sample_lightmap(Sampler2, UV2);
    overlayColor = texelFetch(Sampler1, UV1, 0);
    texCoord0 = UV0;

    mat3 rot = mat3(ModelViewMat);
    glassNormal = rot * Normal;
    glassPos = viewPos.xyz;
    glassUp = rot * vec3(0.0, 1.0, 0.0);
    glassLight0 = rot * Light0_Direction;
    glassLight1 = rot * Light1_Direction;
    glassLocal = Position;
}
