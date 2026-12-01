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
