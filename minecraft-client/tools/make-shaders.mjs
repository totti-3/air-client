// Writes the Air Client shader pipeline for Minecraft's post-effect system: one effect (in two GLSL
// dialects) with a procedural sky, screen-space reflections on wet ground, bloom, colour grading,
// colour mood, vignette, chromatic aberration, film grain and motion blur.
// Every parameter comes from a small texture the mod updates each frame (see Pipeline.java).
//   node tools/make-shaders.mjs
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const res = path.join(path.dirname(fileURLToPath(import.meta.url)), '..', 'src', 'shared', 'resources');
const A = path.join(res, 'assets', 'airclient');
const shaderDir = path.join(A, 'shaders', 'post');
const effectDir = path.join(A, 'post_effect');
fs.rmSync(shaderDir, { recursive: true, force: true });
fs.rmSync(effectDir, { recursive: true, force: true });
fs.mkdirSync(shaderDir, { recursive: true });
fs.mkdirSync(effectDir, { recursive: true });

// Config texture (16x1, RGBA8). Values are 0..1 per channel; "16" = two channels, high byte first.
//   0: bloom intensity, bloom threshold, bloom radius, motion blur
//   1: saturation/2, contrast/2, brightness/2, vignette
//   2: tint r, g, b, tint strength
//   3: chromatic aberration, film grain, grain seed, wetness
//   4: pitch16 ((deg+90)/180), yaw16 (deg/360)
//   5: tanHalfFov16 (/4), aspect16 (/4)
//   6: sky style (/8), sky intensity, time16 (seconds/600)
//   7: sky colour 1 rgb, ripple strength
//   8: sky colour 2 rgb, debug view (/8)
//   9: reverse depth flag, reflection sharpness, unused, unused
//  10: depth of field strength, focus mode (0 crosshair, 1 fixed), focus distance (/256), sharp range (/64)
//  11: sun rays strength (/1.5), ray length (/2), sun direction x, y (*0.5+0.5)
//  12: sun direction z (*0.5+0.5), moon flag, unused, unused
//  13: death seconds16 (/16), heartbeat16 (/2)
//  14: death colour 1 rgb, colour drained
//  15: death colour 2 rgb, (1 + mode + 4 if cracks) / 8, 0 = no death effect
const CONFIG = `uniform sampler2D ConfigSampler;
vec4 cfg(int i) { return texelFetch(ConfigSampler, ivec2(i, 0), 0); }
float u16(vec2 hl) { return (hl.x * 65280.0 + hl.y * 255.0) / 65535.0; }
`;

const shaders = {
  // keeps only the bright parts of the frame
  bright: `uniform sampler2D InSampler;
${CONFIG}
IN vec2 texCoord;
OUT vec4 fragColor;

void main() {
    vec3 c = texture(InSampler, texCoord).rgb;
    float threshold = cfg(0).g;
    float luma = dot(c, vec3(0.2126, 0.7152, 0.0722));
    float keep = smoothstep(threshold, threshold + 0.25, luma);
    fragColor = vec4(c * keep, 1.0);
}
`,
  // separable 9-tap gaussian
  blur: (dir) => `uniform sampler2D InSampler;
${CONFIG}
IN vec2 texCoord;
OUT vec4 fragColor;

void main() {
    vec2 texel = 1.0 / vec2(textureSize(InSampler, 0));
    float radius = 1.0 + cfg(0).b * 9.0;
    vec2 stepv = ${dir} * texel * radius;
    vec3 sum = texture(InSampler, texCoord).rgb * 0.227027;
    sum += (texture(InSampler, texCoord + stepv * 1.3846).rgb + texture(InSampler, texCoord - stepv * 1.3846).rgb) * 0.316216;
    sum += (texture(InSampler, texCoord + stepv * 3.2308).rgb + texture(InSampler, texCoord - stepv * 3.2308).rgb) * 0.070270;
    fragColor = vec4(sum, 1.0);
}
`,
  composite: `uniform sampler2D InSampler;
uniform sampler2D DepthSampler;
uniform sampler2D BloomSampler;
uniform sampler2D PrevSampler;
${CONFIG}
IN vec2 texCoord;
OUT vec4 fragColor;

const float NEAR = 0.05;
float gPitch, gYaw, gTan, gAspect, gTime, gReverse;

float hash(vec2 p) { return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453); }
float noise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1.0, 0.0)), f.x), mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), f.x), f.y);
}
float fbm(vec2 p) {
    float v = 0.0, a = 0.5;
    for (int i = 0; i < 4; i++) { v += a * noise(p); p = p * 2.03 + vec2(17.0, 9.0); a *= 0.5; }
    return v;
}
float fbm3(vec2 p) {
    return 0.5 * noise(p) + 0.3 * noise(p * 2.1 + 5.0) + 0.2 * noise(p * 4.3 + 11.0);
}

// depth buffer value -> distance along the view axis (far plane is far enough to ignore)
float linearDepth(float d) {
    return gReverse > 0.5 ? NEAR / max(d, 1e-6) : NEAR / max(1.0 - d, 1e-6);
}
vec3 viewRay(vec2 uv) {
    vec2 ndc = uv * 2.0 - 1.0;
    return vec3(ndc.x * gTan * gAspect, ndc.y * gTan, -1.0);
}
vec2 toScreen(vec3 p) {
    return vec2(p.x / (-p.z * gTan * gAspect), p.y / (-p.z * gTan)) * 0.5 + 0.5;
}
// view direction -> world direction (y up), so the sky stays fixed while the camera turns
vec3 toWorld(vec3 v) {
    float cp = cos(-gPitch), sp = sin(-gPitch);
    vec3 p = vec3(v.x, v.y * cp - v.z * sp, v.y * sp + v.z * cp);
    float cy = cos(gYaw), sy = sin(gYaw);
    return p.x * vec3(-cy, 0.0, -sy) + vec3(0.0, p.y, 0.0) - p.z * vec3(-sy, 0.0, cy);
}

// procedural sky layered over the vanilla sky
vec3 skyEffect(vec3 w) {
    vec4 sky = cfg(6);
    int style = int(sky.r * 8.0 + 0.5);
    if (style == 0 || style >= 4 || sky.g <= 0.0) return vec3(0.0);
    vec3 c1 = cfg(7).rgb, c2 = cfg(8).rgb;
    float horizon = smoothstep(-0.08, 0.25, w.y);
    vec2 dome = w.xz / (abs(w.y) + 0.45);
    vec3 col = vec3(0.0);
    if (style == 1) {
        // energy veins: thin bright ridges of warped noise with a soft halo, on a dark haze
        float warp = fbm3(dome * 1.5 + gTime * 0.02);
        vec2 q = dome * 1.05 + vec2(warp, warp * 0.7 + 0.3) * 1.1;
        float ridge = 1.0 - abs(fbm(q + gTime * 0.012) * 2.0 - 1.0);
        float vein = pow(ridge, 46.0) * 2.6 + pow(ridge, 12.0) * 0.22;
        float ridge2 = 1.0 - abs(noise(q * 0.9 - gTime * 0.01 + 7.3) * 2.0 - 1.0);
        vein += pow(ridge2, 60.0) * 1.2;
        col = c1 * vein + c2 * (0.05 + 0.16 * warp);
        col += vec3(1.0, 0.94, 0.85) * pow(ridge, 120.0) * 2.2;
    } else if (style == 2) {
        // aurora curtains
        float band = 0.0;
        for (int i = 0; i < 3; i++) {
            float fi = float(i);
            float wave = fbm(vec2(dome.x * 0.9 + fi * 3.1, gTime * 0.03 + fi)) * 1.6 - 0.8;
            float d = abs(dome.y - wave - fi * 0.35 + 0.3);
            band += smoothstep(0.55, 0.0, d) * (0.6 + 0.4 * noise(vec2(dome.x * 9.0 + fi, gTime * 0.4)));
        }
        col = mix(c1, c2, clamp(dome.y * 0.5 + 0.5, 0.0, 1.0)) * band * 0.9;
    } else {
        // nebula with stars
        float n = fbm(dome * 1.3 + gTime * 0.006);
        float n2 = fbm(dome * 2.6 - gTime * 0.004 + 4.0);
        col = c1 * pow(n, 2.2) * 1.5 + c2 * pow(n2, 3.0) * 1.3;
        vec2 cell = floor(dome * 70.0);
        float star = step(0.992, hash(cell)) * (0.6 + 0.4 * sin(gTime * 3.0 + hash(cell + 3.0) * 40.0));
        col += vec3(star);
    }
    return col * horizon * sky.g * 1.6;
}

// ───────── Versefall skies (MIT, (c) VerseFall-Development) ─────────
// Northern lights, starfall, storm and black hole from Versefall's world shader, ported into this
// single post pass: they take the world direction of a sky pixel instead of their own matrices,
// the black hole uses computed noise instead of a noise texture and runs without frame history.

const mat2 VF_ROT = mat2(0.80, 0.60, -0.60, 0.80);
const float VF_TAU = 6.28318530718;

vec3 vfHsv(vec3 c) {
    vec3 rgb = clamp(abs(mod(c.x * 6.0 + vec3(0.0, 4.0, 2.0), 6.0) - 3.0) - 1.0, 0.0, 1.0);
    return c.z * mix(vec3(1.0), rgb, c.y);
}
vec3 vfHash33(vec3 q) {
    uvec3 p = uvec3(ivec3(q));
    p = p * uvec3(374761393U, 1103515245U, 668265263U) + p.zxy + p.yzx;
    p = p.yzx * (p.zxy ^ (p >> 3U));
    return vec3(p ^ (p >> 16U)) * (1.0 / vec3(0xffffffffU));
}
float vfHash21(vec2 p) {
    uvec2 q = uvec2(ivec2(p)) * uvec2(1597334673U, 3812015801U);
    uint n = (q.x ^ q.y) * 1597334673U;
    return float(n) * (1.0 / 4294967295.0);
}
float vfHash21b(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}
float vfNoise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(vfHash21(i), vfHash21(i + vec2(1.0, 0.0)), f.x), mix(vfHash21(i + vec2(0.0, 1.0)), vfHash21(i + vec2(1.0, 1.0)), f.x), f.y);
}
float vfNoiseB(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(vfHash21b(i), vfHash21b(i + vec2(1.0, 0.0)), f.x), mix(vfHash21b(i + vec2(0.0, 1.0)), vfHash21b(i + vec2(1.0, 1.0)), f.x), f.y);
}
float vfFbm(vec2 p) {
    float amp = 0.5, sum = 0.0;
    for (int i = 0; i < 4; i++) { sum += amp * vfNoise(p); p = VF_ROT * p * 2.03; amp *= 0.5; }
    return sum;
}
float vfFbmB(vec2 p, int octaves) {
    float amp = 0.5, sum = 0.0;
    for (int i = 0; i < 6; i++) { if (i >= octaves) break; sum += amp * vfNoiseB(p); p = VF_ROT * p * 2.02 + 7.1; amp *= 0.5; }
    return sum;
}
vec3 vfTint(float axis, float t, float time, vec3 c1, vec3 c2) {
    float k = clamp(0.5 + 0.5 * sin(axis * 2.0 + time * 0.15) + (t - 0.5) * 0.7, 0.0, 1.0);
    return mix(c1, c2, k);
}
vec3 vfStars(vec3 dir, float time, float density, float twinkle, float coreSize) {
    vec3 c = vec3(0.0);
    vec3 p = dir * 42.0;
    float dens = density, amp = 1.0;
    for (int i = 0; i < 4; i++) {
        vec3 q = fract(p) - 0.5;
        vec3 rn = vfHash33(floor(p));
        float core = smoothstep(coreSize, 0.0, length(q));
        float tw = 1.0 - twinkle + twinkle * (0.55 + 0.45 * sin(time * (1.2 + rn.z * 2.6) + rn.y * 47.0));
        vec3 tint = mix(vec3(1.0, 0.72, 0.45), vec3(0.72, 0.86, 1.0), rn.y);
        c += step(rn.x, dens) * core * core * tint * (0.35 + 0.65 * rn.z) * tw * amp * 0.75;
        p = p * 1.63 + 17.0;
        dens *= 0.62;
        amp *= 0.78;
    }
    return c;
}

vec3 vfAurora(vec3 rd, float time, vec3 c1, vec3 c2) {
    float axis = atan(rd.z, rd.x);
    vec3 col = vec3(0.024, 0.036, 0.076) * (0.55 + 0.45 * smoothstep(-1.0, 1.0, rd.y));
    col += vfStars(rd, time, 0.030, 0.35, 0.36) * 0.9;
    vec3 aur = vec3(0.0);
    float rawLum = 0.0;
    for (int i = 0; i < 3; i++) {
        float fi = float(i), seed = fi * 4.7;
        float tp = (1.0 + fi * 0.75) / (max(rd.y, 0.0) + 0.13);
        vec2 p = rd.xz * tp * 0.55 + vec2(time * 0.045 + seed * 3.3, time * 0.017 - seed * 2.1);
        float d = vfFbm(p * vec2(0.85, 0.30) + vec2(seed, 0.0));
        float band = exp(-pow((d - (0.46 + fi * 0.075)) / 0.052, 2.0));
        float rays = 0.5 + 0.5 * sin(p.x * 6.0 + vfFbm(p * 0.6) * 11.0 + time * (0.25 + fi * 0.1));
        band *= (0.30 + 0.70 * rays * rays) * smoothstep(0.02 + fi * 0.02, 0.34 + fi * 0.12, rd.y);
        rawLum += band * (1.0 - fi * 0.3);
        aur += vfTint(axis + fi * 0.6, fi * 0.5, time, c1, c2) * band * (1.0 - fi * 0.18);
    }
    col += aur * 1.25;
    col += vfTint(axis, 0.0, time, c1, c2) * exp(-abs(rd.y) * 6.5) * (0.08 + 0.42 * clamp(rawLum, 0.0, 1.5)) * 0.55;
    return col;
}

vec3 vfMeteors(vec3 rd, float time, vec3 themeTint) {
    vec3 sum = vec3(0.0);
    for (int i = 0; i < 10; i++) {
        float fi = float(i);
        vec3 gh = vfHash33(vec3(fi * 13.0 + 7.0, 51.0, 3.0));
        float cycle = time / mix(2.2, 6.5, gh.x) + gh.y * 19.0;
        float fly = fract(cycle);
        if (fly > 0.16) continue;
        float t01 = fly / 0.16;
        float shower = floor(cycle);
        vec3 rnd = vfHash33(vec3(fi * 29.0 + 5.0, shower, 11.0));
        vec3 rnd2 = vfHash33(vec3(fi * 31.0 + 3.0, shower, 23.0));
        float az = rnd.x * VF_TAU, el = mix(0.12, 0.95, rnd.y);
        vec3 headStart = vec3(cos(el) * cos(az), sin(el), cos(el) * sin(az));
        vec3 east = normalize(cross(vec3(0.0, 1.0, 0.0), headStart));
        vec3 north = cross(headStart, east);
        vec3 dirT = normalize(-north + east * (rnd.z - 0.5) * 1.6);
        vec3 n = normalize(cross(headStart, dirT));
        vec3 eb = cross(n, headStart);
        float off = dot(rd, n);
        if (abs(off) > 0.02) continue;
        float along = atan(dot(rd, eb), dot(rd, headStart));
        float head = t01 * mix(0.35, 0.80, rnd2.x);
        float tailLen = mix(0.10, 0.22, rnd2.y) * (0.35 + 0.65 * t01);
        float s = along - head;
        if (s > 0.02 || s < -(tailLen + 0.05)) continue;
        float env = pow(sin(t01 * 3.14159265), 0.65);
        float w = mix(0.0016, 0.0026, rnd2.z);
        float line = exp(-off * off / (w * w));
        float tailT = clamp(-s / tailLen, 0.0, 1.0);
        float trail = line * (1.0 - tailT) * (1.0 - tailT) * step(s, 0.0);
        float dHead = length(vec2(s, off));
        float headLight = exp(-dHead * dHead / (0.0035 * 0.0035)) * 2.5 + exp(-dHead * dHead / (0.012 * 0.012)) * 0.5;
        float sparkle = 0.85 + 0.15 * sin(along * 240.0 + shower * 12.0);
        vec3 col = mix(vec3(1.0, 0.97, 0.90), mix(vec3(1.0, 0.55, 0.22), themeTint, 0.45), tailT);
        sum += (trail * 1.35 * sparkle + headLight) * col * env;
    }
    return sum;
}

vec3 vfStarfall(vec3 rd, float time, vec3 c1, vec3 c2) {
    vec3 tint = vfTint(atan(rd.z, rd.x), 0.5, time, c1, c2);
    vec3 col = vec3(0.014, 0.021, 0.050) * (0.55 + 0.45 * smoothstep(-1.0, 1.0, rd.y));
    col += vfStars(rd, time, 0.06, 0.25, 0.30) * 1.4;
    float band = exp(-pow((abs(rd.y) - 0.18) * 2.4, 2.0));
    col += tint * band * pow(clamp(vfFbm(rd.xz * 3.2 + rd.y * 1.7 + time * 0.004), 0.0, 1.0), 2.4) * 0.10;
    col += vfMeteors(rd, time, tint);
    return tanh(min(col, vec3(16.0)));
}

float vfClouds(vec2 p, float time) {
    vec2 drift = vec2(time * 0.018, time * 0.006);
    vec2 q = vec2(vfFbmB(p * 0.6 + drift, 4), vfFbmB(p * 0.6 - drift + 3.7, 4));
    return smoothstep(0.30, 0.78, vfFbmB(p + q * 1.6 + drift * 2.0, 6));
}

vec3 vfStorm(vec3 rd, float time, vec3 sunDir, vec3 c1) {
    float day = clamp(sunDir.y * 3.0 + 0.4, 0.0, 1.0);
    float sunAmount = max(dot(rd, sunDir), 0.0);
    vec3 zenith = mix(vec3(0.035, 0.04, 0.055), vec3(0.20, 0.22, 0.26), day);
    vec3 horizonC = mix(vec3(0.07, 0.075, 0.09), vec3(0.62, 0.65, 0.70), day);
    vec3 col = mix(horizonC, zenith, pow(clamp(rd.y, 0.0, 1.0), 0.55));
    if (rd.y > -0.05) {
        vec2 p = rd.xz * (1.0 / (max(rd.y, 0.0) + 0.08)) * 1.3;
        float dens = vfClouds(p, time);
        float thin = 1.0 - dens;
        float lit = clamp(0.55 + (dens - vfClouds(p + sunDir.xz * 0.35, time)) * 1.6, 0.0, 1.0);
        vec3 cloudCol = mix(mix(vec3(0.03, 0.035, 0.045), vec3(0.16, 0.17, 0.20), day), mix(vec3(0.10, 0.11, 0.13), vec3(0.78, 0.80, 0.84), day), lit * 0.8 + thin * 0.2);
        cloudCol += vec3(1.0, 0.97, 0.92) * (pow(sunAmount, 8.0) * thin * 1.6 + pow(sunAmount, 60.0) * thin * 2.5) * day;
        float fade = smoothstep(-0.05, 0.12, rd.y);
        col = mix(col, cloudCol, dens * 0.92 * fade + 0.25 * fade);
        // a rare lightning flash inside the clouds
        float slot = floor(time * 1.3);
        if (step(0.965, vfHash21b(vec2(slot, 7.0))) > 0.0) {
            float phase = fract(time * 1.3);
            float flash = exp(-phase * 9.0) + 0.6 * exp(-abs(phase - 0.25) * 30.0);
            vec2 at = vec2(vfHash21b(vec2(slot, 1.0)), vfHash21b(vec2(slot, 2.0))) * VF_TAU;
            vec3 dir = normalize(vec3(cos(at.x), 0.35 + 0.4 * vfHash21b(vec2(slot, 3.0)), sin(at.x)));
            col += vec3(0.75, 0.8, 1.0) * flash * (pow(max(dot(rd, dir), 0.0), 18.0) * 1.5 + 0.12) * dens * fade;
        }
    }
    col += vec3(1.0, 0.96, 0.88) * pow(sunAmount, 400.0) * 0.6 * day;
    if (day < 0.5) {
        float star = step(0.9985, vfHash21b(floor(rd.xz / (abs(rd.y) + 0.2) * 90.0))) * smoothstep(0.05, 0.3, rd.y);
        col += vec3(star) * (0.5 - day) * 0.6;
    }
    return mix(col, col * (0.75 + 0.5 * c1), 0.12);
}

// ── black hole: a raymarched accretion disc bending the light around it ──
float vfNoise3(vec3 x) {
    vec3 p = floor(x), f = fract(x);
    f = f * f * (3.0 - 2.0 * f);
    float n000 = vfHash33(p).x, n100 = vfHash33(p + vec3(1, 0, 0)).x, n010 = vfHash33(p + vec3(0, 1, 0)).x, n110 = vfHash33(p + vec3(1, 1, 0)).x;
    float n001 = vfHash33(p + vec3(0, 0, 1)).x, n101 = vfHash33(p + vec3(1, 0, 1)).x, n011 = vfHash33(p + vec3(0, 1, 1)).x, n111 = vfHash33(p + vec3(1, 1, 1)).x;
    float v = mix(mix(mix(n000, n100, f.x), mix(n010, n110, f.x), f.y), mix(mix(n001, n101, f.x), mix(n011, n111, f.x), f.y), f.z);
    return -1.0 + 2.0 * v;
}
vec3 vfDiscCoord(float ang, float rad, float freq) {
    float a = 1.425 * freq;
    return vec3(cos(ang) * a + 64.0, sin(ang) * a + 64.0, rad * freq);
}
float vfOctave(float ang, float rad, float freq) {
    return vfNoise3(vfDiscCoord(ang, rad, freq)) * 0.5 + 0.5;
}
float vfPcurve(float x, float a, float b) {
    float k = pow(a + b, a + b) / (pow(a, a) * pow(b, b));
    return k * pow(max(x, 0.0), a) * pow(max(1.0 - x, 0.0), b);
}
vec3 vfBlackHole(vec3 rd, float time, vec3 c1, vec3 c2) {
    const int ITER = 110;
    const float FAR = 16.0, ENTRY_R = 8.0, CAM_DIST = 14.0, INCL = 0.10, ZOOM = 2.4, SPIN = 0.16;
    vec3 bhDir = normalize(vec3(0.34, 0.62, 0.71));
    vec3 tang = normalize(vec3(0.0, 1.0, 0.0) - bhDir.y * bhDir);
    vec3 eY = normalize(tang * cos(INCL) - bhDir * sin(INCL));
    vec3 eX = normalize(cross(eY, bhDir));
    vec3 eZ = cross(eX, eY);
    vec3 mainColor = mix(vec3(1.0), vfTint(atan(rd.z, rd.x), 0.5, time, c1, c2), 0.5);
    vec3 camWorld = -bhDir * CAM_DIST;
    vec3 pos = vec3(dot(camWorld, eX), dot(camWorld, eY), dot(camWorld, eZ));
    vec3 eyevec = vec3(dot(rd, eX), dot(rd, eY), dot(rd, eZ));
    eyevec.xy /= ZOOM;
    eyevec = normalize(eyevec);
    vec3 color = vec3(0.0);
    float alpha = 0.0, captured = 0.0;
    float impact = length(cross(pos, eyevec)), along = dot(pos, eyevec);
    if (impact < ENTRY_R && along < 0.0) {
        float stepLen = FAR / float(ITER);
        vec3 raypos = pos + eyevec * (-along - sqrt(max(0.0, ENTRY_R * ENTRY_R - impact * impact)) + 0.5 * stepLen);
        for (int i = 0; i < ITER; i++) {
            // gravity bends the ray towards the centre
            float sd = length(raypos);
            eyevec = normalize(eyevec - raypos / max(sd, 1e-4) * (5.0 / (sd * sd + 1e-6)) / float(ITER));
            raypos += eyevec * stepLen;
            float dist = length(raypos);
            if (dist < 7.0) {
                // gas disc
                float discInner = 3.2 - 5.3 * 0.5;
                float distFromDisc = raypos.y;
                float radial = 1.0 - clamp((dist - discInner) / 5.3 * 0.5, 0.0, 1.0);
                float thick = 0.1 * radial;
                float coverage = vfPcurve(radial, 4.0, 0.9) * clamp(1.0 - abs(distFromDisc) / max(thick, 1e-5), 0.0, 1.0);
                vec3 tangent = normalize(vec3(-raypos.z, 0.0, raypos.x));
                float dop = pow(clamp(1.0 - 0.55 * dot(tangent, eyevec), 0.45, 1.9), -2.5);
                vec3 lit = mainColor * dop * mix(vec3(1.30, 0.72, 0.45), vec3(0.80, 0.92, 1.45), clamp((dop - 0.7) * 0.9, 0.0, 1.0));
                vec3 dust = lit * (1.0 / (pow(1.0 - radial, 2.0) * 290.0 + 0.002)) * 8.2;
                coverage = clamp(coverage * 0.7, 0.0, 1.0);
                float fadeR = pow(abs(dist - discInner) + 0.4, 4.0) * 0.04;
                float bloomF = 1.0 / (distFromDisc * distFromDisc * 40.0 + fadeR + 0.00002);
                vec3 b = lit * pow(bloomF, 1.5) * mix(vec3(1.7, 1.1, 1.0), vec3(0.5, 0.6, 1.0), vec3(radial * radial)) * mix(vec3(1.7, 0.5, 0.1), vec3(1.0), vec3(sqrt(radial)));
                dust = mix(dust, b * 150.0, clamp(1.0 - coverage, 0.0, 1.0));
                coverage = clamp(coverage + bloomF * bloomF * 0.1, 0.0, 1.0);
                if (coverage >= 0.01) {
                    float ang = atan(-raypos.x, -raypos.z);
                    float rad = (dist * 1.5 + 0.55 + distFromDisc * 1.5) * 0.95 + time * 0.012;
                    float omega = SPIN * pow(3.2 / max(dist, 0.75), 1.5);
                    float angA = ang + mod(time * omega, VF_TAU), angB = ang + mod(time * omega * 0.45, VF_TAU);
                    float n1 = vfOctave(angA, rad, 3.0) * vfOctave(angB, rad, 6.0) * vfOctave(angA, rad, 12.0);
                    float n2 = 2.0 * vfOctave(angB, rad + 30.0, 3.0) * vfOctave(angA, rad + 30.0, 6.0) * vfOctave(angB, rad + 30.0, 12.0) * vfOctave(angA, rad + 30.0, 24.0);
                    dust *= n1 * 0.998 + 0.002;
                    coverage *= n2;
                    float bandAng = ang + mod(time * omega * 0.5, VF_TAU);
                    float band = vfNoise3(vfDiscCoord(bandAng, rad, 1.35)) * 0.5 + 0.5;
                    float grain = vfNoise3(vfDiscCoord(bandAng, rad + 70.0, 3.46)) * 0.5 + 0.5;
                    vec3 texCol = mix(vec3(0.95, 0.55, 0.26), vec3(0.42, 0.60, 1.0), band) * (0.45 + 0.80 * grain);
                    dust *= pow(texCol, vec3(2.0)) * 4.0;
                    float arm = 0.5 + 0.5 * cos(2.0 * ang + 2.6 * log(max(dist, 0.3)) + time * SPIN * 4.5);
                    dust *= 0.40 + 1.05 * arm * arm;
                    coverage = clamp(coverage * (0.78 + 0.22 * arm) * 1200.0 / float(ITER), 0.0, 1.0) * vfPcurve(radial, 4.0, 0.9);
                    color = (1.0 - alpha) * max(dust, vec3(0.0)) * coverage + color;
                    alpha = (1.0 - alpha) * coverage + alpha;
                }
            }
            if (dist < 6.0 && dist > 0.5) {
                // haze around the disc
                float torus = length(vec2(length(raypos.xz) - 1.0, raypos.y - 0.05)) - 0.01;
                color += mainColor * (1.0 / (torus * torus + 0.001)) * (2.9 / float(ITER)) * (1.0 - alpha);
            }
            captured = max(captured, 1.0 - smoothstep(0.32, 0.85, dist));
            if (alpha > 0.995) break;
            if (dist * dist > 49.0 && dot(raypos, eyevec) > 0.0) break;
        }
    }
    color *= 0.024;
    float ring = pow(clamp(captured * (1.0 - captured) * 4.0, 0.0, 1.0), 6.0);
    color += mix(vec3(1.0), mainColor, 0.35) * ring * 0.6 * (1.0 - alpha);
    vec3 stars = vfStars(rd, time, 0.05, 0.2, 0.44) * 0.26 * (1.0 - alpha);
    color = max(color, vec3(0.0));
    return color / (1.0 + color) + stars + vec3(0.006, 0.008, 0.016);
}

/** Styles 4..7: a whole new sky. */
vec3 vfSky(int style, vec3 rd) {
    vec3 c1 = cfg(7).rgb, c2 = cfg(8).rgb;
    vec3 sunDir = normalize(vec3(cfg(11).b * 2.0 - 1.0, cfg(11).a * 2.0 - 1.0, cfg(12).r * 2.0 - 1.0));
    if (style == 4) return vfAurora(rd, gTime, c1, c2);
    if (style == 5) return vfStarfall(rd, gTime, c1, c2);
    if (style == 6) return vfStorm(rd, gTime, sunDir, c1);
    return vfBlackHole(rd, gTime, c1, c2);
}

// ───────── Versefall death effect (MIT, (c) VerseFall-Development) ─────────
// 0 Shattered Glass, 1 Flatline, 2 Ascension, 3 Signal Lost; read from config texels 13..15.
vec4 gDeath;      // seconds since death, cracks on, colour drained, heartbeat
vec3 gTint1, gTint2;

float vdHash12(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}
vec2 vdHash22(vec2 p) {
    vec3 a = fract(vec3(p.xyx) * vec3(0.1031, 0.1030, 0.0973));
    a += dot(a, a.yzx + 33.33);
    return fract((a.xx + a.yz) * a.zy);
}
float vdLuma(vec3 c) { return dot(c, vec3(0.299, 0.587, 0.114)); }
vec3 vdTint(float k) { return mix(gTint1, gTint2, clamp(k, 0.0, 1.0)); }
vec3 vdScene(vec2 uv) { return texture(InSampler, clamp(uv, 0.0, 1.0)).rgb; }

void vdVoronoi(vec2 x, out float f1, out float f2, out vec2 cell) {
    vec2 n = floor(x), f = fract(x);
    f1 = 8.0;
    f2 = 8.0;
    cell = n;
    for (int j = -1; j <= 1; j++) {
        for (int i = -1; i <= 1; i++) {
            vec2 g = vec2(float(i), float(j));
            vec2 r = g + vdHash22(n + g) - f;
            float d = dot(r, r);
            if (d < f1) { f2 = f1; f1 = d; cell = n + g; }
            else if (d < f2) { f2 = d; }
        }
    }
    f1 = sqrt(f1);
    f2 = sqrt(f2);
}

vec3 vdShattered(vec2 uv, vec2 c, float r, float t) {
    float zoom = 1.0 - 0.07 * smoothstep(0.0, 3.5, t);
    vec2 zuv = 0.5 + (uv - 0.5) * zoom;
    float f1, f2;
    vec2 cell;
    vdVoronoi(c * (4.0 + 9.0 * exp(-r * 3.0)), f1, f2, cell);
    float edge = f2 - f1;
    float reach = 1.6 * smoothstep(0.0, 0.32, t);
    float cracked = gDeath.y * (1.0 - smoothstep(reach - 0.12, reach, r));
    vec2 shift = (vdHash22(cell + 7.3) - 0.5) * 0.02 * cracked * smoothstep(0.0, 0.15, r);
    vec3 col = vdScene(zuv + shift);
    col *= mix(1.0, 0.86 + 0.28 * vdHash22(cell).x, cracked);
    float width = 0.028 + 0.03 * exp(-r * 4.0);
    float line = (1.0 - smoothstep(0.0, width, edge)) * cracked;
    float rim = (1.0 - smoothstep(width, width * 2.6, edge)) * cracked;
    col = mix(col, col * 0.2, line * 0.85);
    col += vdTint(vdHash22(cell).y) * (rim - line * 0.5) * (0.35 + 0.45 * gDeath.w);
    col = mix(col, vec3(vdLuma(col)) * vec3(1.03, 0.97, 0.97), gDeath.z);
    float vig = smoothstep(0.3, 1.05, r);
    col = mix(col, col * 0.2 + vec3(0.32, 0.02, 0.04) * (0.4 + gDeath.w), vig * (0.5 + 0.4 * gDeath.w));
    col += vec3(1.0) * exp(-r * 7.0) * max(0.0, 1.0 - t * 5.0) * 0.9;
    return col;
}

vec3 vdFlatline(vec2 uv, float r, float t) {
    vec3 col = vdScene(uv);
    float cold = smoothstep(0.0, 1.2, t);
    col = mix(col, vec3(vdLuma(col)) * vec3(0.82, 0.95, 1.08), cold);
    col *= mix(1.0, 0.3, cold);
    col *= 0.88 + 0.12 * sin(gl_FragCoord.y * 1.5708);
    col += (vdHash12(gl_FragCoord.xy + fract(t) * 431.0) - 0.5) * 0.06 * cold;
    col += vdTint(uv.x) * gDeath.w * 0.14 * (1.0 - smoothstep(0.2, 0.9, r));
    col *= 1.0 - smoothstep(0.4, 1.1, r) * 0.85;
    return col;
}

vec3 vdAscension(vec2 uv, vec2 c, float t, vec2 outSize) {
    float lift = smoothstep(0.0, 4.0, t);
    vec2 duv = uv + vec2(0.0, 0.05 * lift);
    vec3 col = vdScene(duv);
    vec2 light = vec2(0.5, 1.2);
    vec3 rays = vec3(0.0);
    float amount = smoothstep(0.0, 1.0, t);
    for (int i = 0; i < 12; i++) {
        float k = float(i) / 12.0;
        rays += max(vdScene(duv + (light - duv) * k * 0.22 * amount) - 0.45, 0.0) * (1.0 - k);
    }
    col += rays * 0.55 * amount;
    col += max(col - 0.55, 0.0) * 1.6 * amount;
    vec3 heaven = mix(vec3(1.0, 0.96, 0.88), vdTint(uv.y) * 0.5 + 0.6, 0.35);
    col = mix(col, heaven, smoothstep(0.6, 4.5, t) * 0.8 * (0.6 + 0.4 * uv.y));
    col = mix(col, vec3(vdLuma(col)), 0.25 * amount);
    vec2 p = uv * vec2(outSize.x / max(outSize.y, 1.0), 1.0) * 22.0 + vec2(0.0, -t * 1.1);
    vec2 cell = floor(p);
    float h = vdHash12(cell);
    if (h > 0.9) {
        float d = length(p - (cell + 0.3 + 0.4 * vdHash22(cell + 3.0)));
        col += vdTint(h) * 0.5 * (1.0 - smoothstep(0.0, 0.12, d)) * amount + vec3(1.0) * (1.0 - smoothstep(0.0, 0.05, d)) * amount;
    }
    col += vec3(1.0, 0.95, 0.85) * exp(-length(c - vec2(0.0, 0.62)) * 2.4) * 0.35 * amount;
    return col;
}

vec3 vdSignalLost(vec2 uv, float t) {
    float g = smoothstep(0.0, 1.6, t);
    float frame = floor(t * 14.0);
    float row = floor(uv.y * 54.0);
    if (vdHash12(vec2(row, frame)) > 1.0 - 0.35 * g) uv.x += (vdHash12(vec2(row, frame + 3.0)) - 0.5) * 0.18 * g;
    vec2 blk = floor(uv * vec2(22.0, 13.0));
    float bh = vdHash12(blk + floor(t * 9.0) * 7.1);
    if (bh > 1.0 - 0.09 * g) uv += (vdHash22(blk + frame) - 0.5) * 0.12;
    float split = (0.003 + 0.014 * g) * (0.6 + 0.4 * sin(t * 23.0));
    vec3 col = vec3(vdScene(uv + vec2(split, 0.0)).r, vdScene(uv).g, vdScene(uv - vec2(split, 0.0)).b);
    if (bh > 1.0 - 0.09 * g) col = mix(col, vdTint(bh), 0.5);
    float bar = 1.0 - smoothstep(0.0, 0.06, abs(fract(uv.y - t * 0.4) - 0.5) - 0.02);
    col *= 1.0 - 0.45 * bar * g;
    col *= 0.86 + 0.14 * sin(gl_FragCoord.y * 1.5708);
    float n = vdHash12(gl_FragCoord.xy * 0.5 + vec2(frame * 13.1, frame * 7.7));
    vec3 snow = vec3(n) * mix(vec3(1.0), vdTint(n) + 0.3, 0.25);
    col = mix(col, snow, smoothstep(0.9, 3.2, t) * 0.88);
    col = mix(col, vec3(vdLuma(col)), 0.35 * g);
    return col;
}

/** Returns true and the new colour while a death effect plays. */
bool deathEffect(out vec3 col) {
    vec4 d0 = cfg(13), d1 = cfg(14), d2 = cfg(15);
    int code = int(d2.a * 8.0 + 0.5);
    if (code == 0) return false;
    int mode = (code - 1) & 3;
    gDeath = vec4(u16(d0.rg) * 16.0, ((code - 1) & 4) != 0 ? 1.0 : 0.0, d1.a, u16(d0.ba) * 2.0);
    gTint1 = d1.rgb;
    gTint2 = d2.rgb;
    vec2 outSize = vec2(textureSize(InSampler, 0));
    vec2 c = (texCoord - 0.5) * vec2(outSize.x / max(outSize.y, 1.0), 1.0);
    float r = length(c), t = gDeath.x;
    if (mode == 1) col = vdFlatline(texCoord, r, t);
    else if (mode == 2) col = vdAscension(texCoord, c, t, outSize);
    else if (mode == 3) col = vdSignalLost(texCoord, t);
    else col = vdShattered(texCoord, c, r, t);
    return true;
}

// how much of the vanilla sky stays visible under the shader sky
float skyKeep() {
    int style = int(cfg(6).r * 8.0 + 0.5);
    if (style >= 4) return 1.0 - min(cfg(6).g, 1.0);
    return cfg(6).r > 0.0 ? 1.0 - 0.72 * min(cfg(6).g, 1.0) : 1.0;
}

// the sky the shader shows in a world direction: added effects (1..3) or a whole new sky (4..7)
vec3 skyFor(vec3 w) {
    int style = int(cfg(6).r * 8.0 + 0.5);
    if (style >= 4 && cfg(6).g > 0.0) return vfSky(style, w) * min(cfg(6).g, 1.0) * max(1.0, cfg(6).g);
    return skyEffect(w);
}

void main() {
    vec4 angles = cfg(4);
    gPitch = radians(u16(angles.rg) * 180.0 - 90.0);
    gYaw = radians(u16(angles.ba) * 360.0);
    vec4 proj = cfg(5);
    gTan = u16(proj.rg) * 4.0;
    gAspect = u16(proj.ba) * 4.0;
    gTime = u16(cfg(6).ba) * 600.0;
    gReverse = cfg(9).r;

    vec4 bloomCfg = cfg(0);
    vec4 grade = cfg(1);
    vec4 tint = cfg(2);
    vec4 extra = cfg(3);
    int debugView = int(cfg(8).a * 8.0 + 0.5);

    // chromatic aberration grows towards the screen edge
    vec2 fromCentre = texCoord - 0.5;
    vec2 shift = fromCentre * extra.r * 0.02;
    vec3 c = texture(InSampler, texCoord).rgb;
    if (extra.r > 0.0) c = vec3(texture(InSampler, texCoord + shift).r, c.g, texture(InSampler, texCoord - shift).b);

    float depth = texture(DepthSampler, texCoord).r;
    float lin = linearDepth(depth);

    // depth of field: a disc blur whose size grows with the distance from the focus plane
    vec4 dof = cfg(10);
    if (dof.r > 0.0) {
        float focus = dof.g > 0.5 ? dof.b * 256.0 : linearDepth(texture(DepthSampler, vec2(0.5)).r);
        focus = min(focus, 300.0);
        float range = dof.a * 64.0;
        float coc = clamp((abs(min(lin, 2000.0) - focus) - range) / max(focus * 0.9, 3.0), 0.0, 1.0) * dof.r;
        if (coc > 0.02) {
            vec2 px = 1.0 / vec2(textureSize(InSampler, 0));
            float radius = coc * 10.0;
            vec3 acc = c;
            for (int i = 0; i < 20; i++) {
                float a = float(i) * 2.39996;
                float rr = sqrt((float(i) + 0.5) / 20.0) * radius;
                acc += texture(InSampler, texCoord + vec2(cos(a), sin(a)) * rr * px).rgb;
            }
            c = acc / 21.0;
        }
    }
    if (lin > 1500.0) {
        float skyLuma = dot(c, vec3(0.2126, 0.7152, 0.0722));
        int skyStyle = int(cfg(6).r * 8.0 + 0.5);
        vec3 w = toWorld(normalize(viewRay(texCoord)));
        if (skyStyle >= 4) c = c * skyKeep() + skyFor(w);
        else c = c * skyKeep() + skyEffect(w) * (1.0 - 0.55 * smoothstep(0.25, 0.9, skyLuma));
    }
    float wet = extra.a;
    vec3 normal = vec3(0.0);
    float upness = 0.0;
    if (lin < 1500.0) {
        vec3 P = viewRay(texCoord) * lin;
        normal = normalize(cross(dFdx(P), dFdy(P)));
        if (dot(normal, P) > 0.0) normal = -normal;
        vec3 up = vec3(0.0, cos(gPitch), sin(gPitch));
        upness = dot(normal, up);
        if (wet > 0.0 && upness > 0.9 && lin < 140.0) {
            // rain ripples bend the mirror slightly
            vec3 worldPos = toWorld(P);
            float ripple = cfg(7).a;
            vec2 rp = worldPos.xz * 2.2;
            vec2 bend = (vec2(noise(rp + gTime * 1.3), noise(rp.yx - gTime * 1.1)) - 0.5) * 0.09 * ripple;
            vec3 n = normalize(up + vec3(bend.x, 0.0, bend.y));
            vec3 V = normalize(P);
            vec3 R = reflect(V, n);
            vec3 hit = vec3(0.0);
            float found = 0.0;
            float t = 0.25;
            for (int i = 0; i < 20; i++) {
                vec3 Q = P + R * t;
                if (Q.z > -NEAR) break;
                vec2 uv = toScreen(Q);
                if (uv.x < 0.0 || uv.x > 1.0 || uv.y < 0.0 || uv.y > 1.0) break;
                float sceneDepth = linearDepth(texture(DepthSampler, uv).r);
                float diff = -Q.z - sceneDepth;
                if (diff > 0.0 && diff < 0.6 + t * 0.35) {
                    // fade out towards the screen border, where information ends
                    vec2 e = smoothstep(vec2(0.0), vec2(0.12), uv) * smoothstep(vec2(0.0), vec2(0.12), 1.0 - uv);
                    hit = texture(InSampler, uv).rgb;
                    found = e.x * e.y;
                    break;
                }
                t *= 1.3;
            }
            // nothing hit: the mirror shows the sky in the reflected direction
            vec3 refl = hit;
            if (found < 0.999) {
                vec2 farUv = clamp(toScreen(P + R * 4000.0), vec2(0.001), vec2(0.999));
                vec3 skyRefl = texture(InSampler, farUv).rgb * skyKeep() + skyFor(toWorld(R));
                refl = mix(skyRefl, hit, found);
            }
            float fresnel = pow(1.0 - clamp(dot(-V, n), 0.0, 1.0), 2.5);
            float amount = wet * (0.5 + 0.5 * fresnel) * smoothstep(140.0, 60.0, lin);
            c = mix(c * (1.0 - 0.35 * wet), refl, clamp(amount, 0.0, 0.95));
            // a little sparkle where ripples catch the light
            c += pow(noise(rp * 6.0 + gTime * 2.0), 18.0) * wet * ripple * 0.5;
        }
    }

    c += texture(BloomSampler, texCoord).rgb * bloomCfg.r * 1.6;

    // sun rays: march towards the sun on screen and gather the open sky that lies on the way
    vec4 rays = cfg(11);
    if (rays.r > 0.0) {
        vec3 sunW = normalize(vec3(rays.b * 2.0 - 1.0, rays.a * 2.0 - 1.0, cfg(12).r * 2.0 - 1.0));
        float cy = cos(gYaw), sy = sin(gYaw);
        vec3 p = vec3(dot(sunW, vec3(-cy, 0.0, -sy)), sunW.y, -dot(sunW, vec3(-sy, 0.0, cy)));
        float cp = cos(-gPitch), sp = sin(-gPitch);
        vec3 v = vec3(p.x, p.y * cp + p.z * sp, -p.y * sp + p.z * cp);
        if (v.z < -0.05) {
            vec2 sunUv = toScreen(v);
            vec2 step = (sunUv - texCoord) * (0.45 * rays.g * 2.0) / 28.0;
            vec2 uv = texCoord;
            float decay = 1.0, light = 0.0;
            for (int i = 0; i < 28; i++) {
                uv += step;
                if (uv.x < 0.0 || uv.x > 1.0 || uv.y < 0.0 || uv.y > 1.0) break;
                // only open sky close to the sun lights up; geometry in between leaves dark gaps
                float open = linearDepth(texture(DepthSampler, uv).r) > 1500.0 ? 1.0 : 0.0;
                open *= smoothstep(0.38, 0.0, length((uv - sunUv) * vec2(gAspect, 1.0)));
                light += open * decay;
                decay *= 0.94;
            }
            light /= 14.0;
            // strongest when looking towards the sun
            float facing = smoothstep(0.1, 0.95, -v.z / length(v));
            vec3 tone = cfg(12).g > 0.5 ? vec3(0.65, 0.75, 1.0) : vec3(1.0, 0.86, 0.62);
            c += tone * light * facing * rays.r * 1.5 * 0.3;
        }
    }

    float luma = dot(c, vec3(0.2126, 0.7152, 0.0722));
    c = mix(vec3(luma), c, grade.r * 2.0);            // saturation
    c = (c - 0.5) * (grade.g * 2.0) + 0.5;            // contrast
    c *= grade.b * 2.0;                               // brightness
    c = mix(c, c * tint.rgb * 1.7, tint.a);           // colour mood

    float edge = smoothstep(0.35, 0.95, length(fromCentre) * 1.25);
    c *= 1.0 - edge * grade.a;                        // vignette
    c += (hash(texCoord * vec2(textureSize(InSampler, 0)) + extra.b * 91.7) - 0.5) * extra.g * 0.12;  // grain

    vec3 before = texture(PrevSampler, texCoord).rgb;
    c = mix(c, before, bloomCfg.a * 0.85);            // motion blur

    // development views
    if (debugView == 1) c = vec3(fract(lin * 0.1), lin / 60.0, lin > 1500.0 ? 1.0 : 0.0);
    if (debugView == 2) c = normal * 0.5 + 0.5;
    if (debugView == 3) c = vec3(upness);
    vec3 dead;
    if (deathEffect(dead)) c = dead;
    fragColor = vec4(clamp(c, 0.0, 1.0), 1.0);
}
`,
};

// 1.21.11 shaders use plain in/out; 26.x shaders declare explicit locations
const dialects = {
  '': (src) => `#version 330\n\n${src.replace('IN ', 'in ').replace('OUT ', 'out ')}`,
  _l: (src) => `#version 330\n#extension GL_ARB_separate_shader_objects : require\n\n${src.replace('IN ', 'layout(location = 0) in ').replace('OUT ', 'layout(location = 0) out ')}`,
};

const config = { sampler_name: 'Config', location: 'airclient:pipeline_config', width: 16, height: 1, bilinear: false };
const blit = (from, to) => ({
  vertex_shader: 'minecraft:core/screenquad',
  fragment_shader: 'minecraft:post/blit',
  inputs: [{ sampler_name: 'In', target: from }],
  uniforms: { BlitConfig: [{ name: 'ColorModulate', type: 'vec4', value: [1, 1, 1, 1] }] },
  output: to,
});

for (const [suffix, wrap] of Object.entries(dialects)) {
  fs.writeFileSync(path.join(shaderDir, `air_bright${suffix}.fsh`), wrap(shaders.bright));
  fs.writeFileSync(path.join(shaderDir, `air_blur_h${suffix}.fsh`), wrap(shaders.blur('vec2(1.0, 0.0)')));
  fs.writeFileSync(path.join(shaderDir, `air_blur_v${suffix}.fsh`), wrap(shaders.blur('vec2(0.0, 1.0)')));
  fs.writeFileSync(path.join(shaderDir, `air_composite${suffix}.fsh`), wrap(shaders.composite));
  const pass = (shader, inputs, output) => ({ vertex_shader: 'minecraft:core/screenquad', fragment_shader: `airclient:post/${shader}${suffix}`, inputs: [...inputs, config], output });
  const effect = {
    targets: { bloom_a: {}, bloom_b: {}, swap: {}, previous: { persistent: true } },
    passes: [
      pass('air_bright', [{ sampler_name: 'In', target: 'minecraft:main' }], 'bloom_a'),
      pass('air_blur_h', [{ sampler_name: 'In', target: 'bloom_a', bilinear: true }], 'bloom_b'),
      pass('air_blur_v', [{ sampler_name: 'In', target: 'bloom_b', bilinear: true }], 'bloom_a'),
      pass(
        'air_composite',
        [
          { sampler_name: 'In', target: 'minecraft:main' },
          { sampler_name: 'Depth', target: 'minecraft:main', use_depth_buffer: true },
          { sampler_name: 'Bloom', target: 'bloom_a', bilinear: true },
          { sampler_name: 'Prev', target: 'previous' },
        ],
        'swap',
      ),
      blit('swap', 'previous'),
      blit('swap', 'minecraft:main'),
    ],
  };
  fs.writeFileSync(path.join(effectDir, `pipeline${suffix}.json`), JSON.stringify(effect, null, 2));
}

console.log('shader pipeline written');
