#version 330
#extension GL_ARB_separate_shader_objects : require

// Air Client glass player: a see-through body that mirrors a sky built from the fog colour,
// with a gently uneven surface, bright rims (fresnel), colour fringes and sharp highlights
// from the two entity lights.
#include <minecraft:fog.glsl>
#include <minecraft:dynamictransforms.glsl>

uniform sampler2D Sampler0;

layout(location = 0) in float sphericalVertexDistance;
layout(location = 1) in float cylindricalVertexDistance;
layout(location = 2) in vec4 vertexColor;
layout(location = 4) in vec4 lightMapColor;
layout(location = 5) in vec4 overlayColor;
layout(location = 6) in vec2 texCoord0;
layout(location = 7) in vec3 glassNormal;
layout(location = 8) in vec3 glassPos;
layout(location = 9) in vec3 glassUp;
layout(location = 10) in vec3 glassLight0;
layout(location = 11) in vec3 glassLight1;
layout(location = 12) in vec3 glassLocal;

layout(location = 0) out vec4 fragColor;

// What the glass mirrors in direction r: sky above, ground below, a crisp horizon, light strips and the sun.
vec3 surroundings(vec3 r, vec3 up, vec3 sun) {
    float h = dot(r, up);
    vec3 fogTone = FogColor.rgb;
    vec3 horizon = mix(fogTone, vec3(1.0), 0.5);
    vec3 zenith = mix(vec3(0.16, 0.42, 1.0), fogTone, 0.3);
    vec3 ground = fogTone * 0.18 + vec3(0.02, 0.03, 0.05);
    vec3 c = h > 0.0 ? mix(horizon, zenith, pow(h, 0.45)) : mix(horizon * 0.45, ground, pow(-h, 0.3));
    c += vec3(smoothstep(0.035, 0.0, abs(h)) * 0.5);
    float strips = sin(dot(r, vec3(5.1, 2.3, 3.7)) * 3.0);
    c += vec3(smoothstep(0.72, 0.96, strips) * 0.6);
    c += vec3(1.0, 0.95, 0.85) * pow(max(dot(r, sun), 0.0), 24.0) * 1.4;
    return c;
}

void main() {
    vec4 skin = texture(Sampler0, texCoord0);
    if (skin.a < 0.1) {
        discard;
    }

    // the vertex colour carries the tint and the opacity; plain white (first-person hand) gets the default glass
    vec3 tint = vertexColor.rgb;
    float opacity = vertexColor.a;
    if (vertexColor.r > 0.995 && vertexColor.g > 0.995 && vertexColor.b > 0.995 && vertexColor.a > 0.995) {
        tint = vec3(0.75, 0.91, 1.0);
        opacity = 0.55;
    }

    vec3 v = normalize(glassPos); // from the eye to the surface
    vec3 flat_n = normalize(glassNormal);
    if (dot(flat_n, v) > 0.0) {
        flat_n = -flat_n;
    }
    // the model is made of flat boxes; a soft wave over the surface makes the mirror image bend like real glass
    vec3 p = glassLocal * 9.0;
    vec3 wave = vec3(sin(p.y * 1.3 + p.x * 0.7), sin(p.x * 1.1 + p.z * 0.9 + p.y * 1.7), sin(p.z * 1.2 + p.y * 0.8))
        + 0.5 * vec3(sin(p.x * 3.1 + p.y * 2.3), sin(p.y * 3.7 + p.z * 2.9), sin(p.z * 3.3 + p.x * 2.1));
    vec3 n = normalize(flat_n + wave * 0.3);

    vec3 up = normalize(glassUp);
    vec3 sun = normalize(glassLight0);
    // slightly different mirror directions per colour channel: thin colour fringes
    vec3 env = vec3(
        surroundings(reflect(v, normalize(n + wave * 0.035)), up, sun).r,
        surroundings(reflect(v, n), up, sun).g,
        surroundings(reflect(v, normalize(n - wave * 0.035)), up, sun).b);

    float facing = max(dot(-v, n), 0.0);
    float fresnel = pow(1.0 - facing, 2.5);
    vec3 r = reflect(v, n);
    float spec = pow(max(dot(r, sun), 0.0), 64.0) * 1.3 + 0.7 * pow(max(dot(r, normalize(glassLight1)), 0.0), 40.0);

    // inside of the glass: the tint with a faint trace of the skin so the player stays recognisable
    vec3 inner = mix(tint * 0.3, skin.rgb * tint, 0.14);
    vec3 light = mix(vec3(1.0), lightMapColor.rgb, 0.6);
    float mirror = 0.55 + 0.45 * fresnel;
    vec3 col = (inner * (1.0 - mirror) + env * mix(vec3(1.0), tint, 0.4) * mirror) * light + vec3(spec);
    float glint = max(max(env.r, env.g), env.b);
    float alpha = clamp(opacity * (0.5 + 0.5 * fresnel) + fresnel * 0.4 + smoothstep(1.0, 1.5, glint) * 0.35 + spec, 0.0, 1.0);

    // hurt flash, as on the normal player
    col = mix(overlayColor.rgb, col, overlayColor.a);

    vec4 color = vec4(col, alpha) * ColorModulator;
    fragColor = apply_fog(color, sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, FogColor);
}
