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
