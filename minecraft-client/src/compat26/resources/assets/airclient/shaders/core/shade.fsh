#version 330
#extension GL_ARB_separate_shader_objects : require

// Air Client shade looks (fills ported from Versefall's fx_shape, MIT, (c) VerseFall-Development):
// players, mobs and the hand drawn with a fill (gradient, glass, dark or aura) and a bright edge.
// Mode 5 is the afterimage ghost: a flat glowing copy coloured by the vertex colour.
// AIR_MODE, AIR_OPACITY, AIR_EDGE and the two colours come in as shader defines.
#include <minecraft:fog.glsl>
#include <minecraft:dynamictransforms.glsl>
#include <minecraft:globals.glsl>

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

const vec3 C1 = vec3(AIR_C1R, AIR_C1G, AIR_C1B);
const vec3 C2 = vec3(AIR_C2R, AIR_C2G, AIR_C2B);

float hash21(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

float vnoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash21(i), hash21(i + vec2(1.0, 0.0)), f.x), mix(hash21(i + vec2(0.0, 1.0)), hash21(i + vec2(1.0, 1.0)), f.x), f.y);
}

float fbm(vec2 p) {
    float s = 0.0, a = 0.5;
    for (int i = 0; i < 5; i++) {
        s += a * vnoise(p);
        p = p * 2.02 + vec2(17.3, 9.1);
        a *= 0.5;
    }
    return s;
}

// the two colours as a smooth loop
vec3 paletteLoop(float t) {
    return mix(C1, C2, 0.5 - 0.5 * cos(6.2831853 * fract(t)));
}

vec3 vivid(vec3 c) {
    float m = max(max(c.r, c.g), c.b);
    if (m < 0.001) return c;
    vec3 n = c / m;
    float lo = min(min(n.r, n.g), n.b);
    return mix(n, (n - lo) / max(1.0 - lo, 0.001), 0.5);
}

vec3 aura(vec2 uv, float time) {
    vec2 p = uv * vec2(ScreenSize.x / max(ScreenSize.y, 1.0), 1.0) * 2.4;
    float t = time * 0.32;
    vec2 q = vec2(fbm(p + vec2(0.0, t)), fbm(p + vec2(5.2, 1.3) - vec2(t * 0.8, 0.0)));
    vec2 r = vec2(fbm(p + 1.7 * q + vec2(1.7, 9.2) + t * 0.45), fbm(p + 1.7 * q + vec2(8.3, 2.8) - t * 0.35));
    float n = fbm(p + 1.8 * r);
    vec3 hue = vivid(paletteLoop(n * 0.65 + q.x * 0.35));
    vec3 deep = hue * 0.06 + vec3(0.008, 0.0, 0.02);
    vec3 mid = hue * 0.5;
    vec3 lit = hue * 0.92 + vec3(0.05);
    float k = smoothstep(0.22, 0.82, n);
    vec3 col = k < 0.5 ? mix(deep, mid, k * 2.0) : mix(mid, lit, k * 2.0 - 1.0);
    float band = pow(sin((p.x * 0.9 + p.y * 1.25) * 1.6 - t * 3.2 + r.x * 3.0) * 0.5 + 0.5, 4.0);
    col += mix(hue, vec3(1.0), 0.2) * band * 0.28;
    col *= 0.78 + 0.34 * smoothstep(0.2, 0.8, q.y);
    return clamp(col, 0.0, 1.0);
}

void main() {
    vec4 skin = texture(Sampler0, texCoord0);
    if (skin.a < 0.1) {
        discard;
    }
    float time = GameTime * 1200.0;
    vec2 uv = gl_FragCoord.xy / max(ScreenSize, vec2(1.0));
    vec3 v = normalize(glassPos);
    vec3 n = normalize(glassNormal);
    if (dot(n, v) > 0.0) n = -n;
    float facing = max(dot(-v, n), 0.0);
    float fresnel = pow(1.0 - facing, 2.2);
    // light and shade of the model, so its shape stays readable
    float shade = clamp(0.45 + 0.55 * max(dot(n, normalize(glassLight0)), 0.0) + 0.25 * max(dot(n, normalize(glassLight1)), 0.0), 0.0, 1.2);
    vec3 light = mix(vec3(1.0), lightMapColor.rgb, 0.7);
    vec3 grad = paletteLoop(uv.x * 0.55 + uv.y * 0.35 + time * 0.05);
    vec3 skinLit = skin.rgb * light * shade;
    int mode = AIR_MODE;

    vec3 col;
    float alpha = 1.0;
    if (mode == 5) {
        // afterimage ghost: tint and opacity come from the vertex colour
        vec3 tint = vertexColor.rgb;
        col = tint * (0.55 + 0.45 * shade) + mix(tint, vec3(1.0), 0.5) * fresnel * 1.2;
        alpha = vertexColor.a * clamp(0.3 + 0.6 * fresnel, 0.0, 1.0);
    } else {
        vec3 look = skinLit;
        if (mode == 1) {
            float lum = dot(skinLit, vec3(0.299, 0.587, 0.114));
            look = grad * (0.42 + 0.9 * lum) + vec3(0.06) * lum;
        } else if (mode == 2) {
            vec3 r = reflect(v, n);
            float h = dot(r, normalize(glassUp));
            vec3 env = mix(FogColor.rgb * 0.5 + 0.3, vec3(1.0), smoothstep(-0.2, 0.9, h));
            look = mix(grad * 0.35, env * mix(vec3(1.0), grad, 0.45), 0.4 + 0.6 * fresnel) * light;
            alpha = clamp(0.45 + 0.55 * fresnel, 0.0, 1.0);
        } else if (mode == 3) {
            look = skinLit * 0.16 + grad * 0.12;
        } else if (mode == 4) {
            look = aura(uv, time) * (0.9 + 0.2 * shade);
        }
        col = mix(skinLit, look, AIR_OPACITY);
        // the bright edge (the outline of the original, as a rim on the model)
        col += mix(grad, vec3(1.0), 0.35) * fresnel * AIR_EDGE;
    }

    // hurt flash, as on the normal model
    col = mix(overlayColor.rgb, col, overlayColor.a);
    vec4 color = vec4(col, alpha) * ColorModulator;
    fragColor = apply_fog(color, sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, FogColor);
}
