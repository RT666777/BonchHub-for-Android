package org.bonchhub.community.feature.cardmetal.ui

internal object CardFinishShader {
    const val SOURCE = """
uniform float2 uSize;
uniform float uScale;
uniform float uTexScale;
uniform float uDark;
uniform float uHeader;
uniform float uFooter;
uniform float uCorner;
uniform float4 uPhoto;
uniform float uPhotoR;
uniform float uHasMask;
uniform float3 uEye;
uniform float3 uUp;
uniform float2 uDir;
uniform float uVivid;
uniform float2 uSeedShift;
uniform float2 uGrating[3];
uniform float uSeedHue;
uniform float3 uLampDir[7];
uniform float2 uLamp[7];
uniform shader uInk;
uniform shader uRelief;
uniform shader uDetail;
uniform shader uDetail2;
uniform shader uField;
uniform shader uWeights;
uniform shader uSpectrum;
uniform float4 uStickerBox;
uniform float2 uStickerFlags;
uniform float4 uSettle;
uniform float2 uHoloGrating[3];
uniform shader uStickerInk;
uniform shader uStickerRelief;
uniform shader uStickerEdge;
uniform shader uStickerMaterial;
uniform shader uStickerHolo;

const float HIGHLIGHT_GAIN = 1.0;
const float FILM_GAIN = 0.8;
const float FOIL_GAIN = 1.0;
const float RELIEF_GAIN = 1.0;
const float BRUSH_GAIN = 1.0;
const float GRAIN_GAIN = 1.0;
const float WEAR_GAIN = 1.0;
const float RIM_GAIN = 0.5;
const float SHADE_GAIN = 0.5;
const float SLOPE_RANGE = 2.0;
const float FAR = 12.0;
const float DRAPE_RANGE = 0.4;
const float EDGE_RANGE = 0.5;

float hash21(float2 p) {
    p = fract(p * float2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float valueNoise(float2 p) {
    float2 i = floor(p);
    float2 f = fract(p);
    float2 u = f * f * (3.0 - 2.0 * f);
    float a = hash21(i);
    float b = hash21(i + float2(1.0, 0.0));
    float c = hash21(i + float2(0.0, 1.0));
    float d = hash21(i + float2(1.0, 1.0));
    return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}

float max3(float3 c) { return max(max(c.r, c.g), c.b); }
float min3(float3 c) { return min(min(c.r, c.g), c.b); }
float luma(float3 c) { return dot(c, float3(0.2126, 0.7152, 0.0722)); }

float tanhOf(float x) {
    float e = exp(2.0 * clamp(x, -10.0, 10.0));
    return (e - 1.0) / (e + 1.0);
}

float roundedRectDistance(float2 p, float2 halfSize, float radius) {
    float2 q = abs(p) - halfSize + radius;
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - radius;
}

float2 environmentAt(float3 r, float stretch) {
    float keep = 1.0;
    float slope = 0.0;
    float squeeze = 1.0 / (stretch * stretch);
    for (int i = 0; i < 7; i++) {
        float3 e = r - uLampDir[i];
        float s = uLamp[i].x;
        float x = (e.x * e.x + e.z * e.z + e.y * e.y * squeeze) / (2.0 * s * s);
        if (x > FAR) { continue; }
        float power = uLamp[i].y;
        float g = exp(-x);
        keep *= 1.0 - g * power;
        slope = max(slope, x * g * 2.7182818 * power);
    }
    return float2(1.0 - keep, slope);
}

float environmentSharp(float3 r, float sharp) {
    float keep = 1.0;
    for (int i = 0; i < 7; i++) {
        float3 e = r - uLampDir[i];
        float s = uLamp[i].x / sharp;
        float x = dot(e, e) / (2.0 * s * s);
        if (x > FAR) { continue; }
        keep *= 1.0 - exp(-x) * uLamp[i].y;
    }
    return 1.0 - keep;
}

float3 filmTint(float phase) {
    float3 c = cos(6.2831853 * (phase + float3(0.08, 0.41, 0.74)));
    return c / max(1e-3, max3(abs(c)));
}

float3 foilSpectrum(float t) {
    return float4(uSpectrum.eval(float2(fract(t) * 6.0, 0.5))).rgb;
}

float3 tintKeepingLuma(float3 spectrum, float target) {
    float3 c = min(spectrum * (target / max(luma(spectrum), 1e-3)), 1.0);
    float deficit = target - luma(c);
    if (deficit > 0.0) {
        c = mix(c, float3(1.0), clamp(deficit / max(1.0 - luma(c), 1e-3), 0.0, 1.0));
    }
    return c;
}

float4 grating(float3 r, float2 cs, float hue) {
    float3 g = float3(cs.x, -cs.y, 0.0);
    float3 gp = float3(cs.y, cs.x, 0.0);
    float3 color = float3(0.0);
    float energy = 0.0;
    for (int i = 0; i < 7; i++) {
        float3 e = r - uLampDir[i];
        float t = (abs(dot(e, g)) - 0.09) / 0.16;
        if (t < -0.15 || t > 1.15) { continue; }
        float acrossG = dot(e, gp);
        float width = uLamp[i].x * 0.8 + 0.02;
        float q = acrossG * acrossG / (2.0 * width * width);
        if (q > FAR) { continue; }
        float fan = smoothstep(-0.15, 0.1, t) * (1.0 - smoothstep(0.9, 1.15, t));
        float c = fan * exp(-q) * uLamp[i].y;
        color += foilSpectrum(clamp(t, 0.0, 1.0) * 0.83 + hue * 0.1) * c;
        energy += c;
    }
    return float4(color, energy);
}

float4 foilDiffraction(float3 r, float3 w, float2 c0, float2 c1, float2 c2, float hue, float2 uv) {
    float3 spectrumSum = float3(0.0);
    float energy = 0.0;
    float baseHue = 0.0;
    float weightSum = w.x + w.y + w.z + 1e-4;
    for (int k = 0; k < 3; k++) {
        float wk = k == 0 ? w.x : (k == 1 ? w.y : w.z);
        float2 cs = k == 0 ? c0 : (k == 1 ? c1 : c2);
        baseHue += (dot(r.xy, float2(cs.x, -cs.y)) * 2.5 + float(k) * 0.37) * wk;
        if (wk < 0.03) { continue; }
        float4 lit4 = grating(r, cs, hue);
        spectrumSum += lit4.rgb * wk;
        energy += lit4.a * wk;
    }
    baseHue = baseHue / weightSum + dot(uv, float2(0.9, 0.35)) * 0.5 + hue;
    float3 fanColor = spectrumSum / max(energy, 1e-4);
    float3 spectrum = mix(foilSpectrum(baseHue), fanColor, clamp(energy / weightSum * 4.0, 0.0, 1.0));
    return float4(spectrum, clamp(energy / weightSum, 0.0, 1.0));
}

float3 printedInk(float3 c) {
    float L = luma(c);
    c = mix(float3(L), c, 0.93);
    return c * 0.955 + 0.022;
}

float4 overBase(float3 base, float3 target) {
    float3 darkening = (base - target) / max(base, float3(0.02));
    float alpha = clamp(max3(darkening), 0.0, 1.0);
    return float4(max(target - base * (1.0 - alpha), 0.0), alpha);
}

float3 withRim(float3 target, float rimLight, float rimShade, bool dark) {
    float rimWhite = dark ? 0.32 : 0.55;
    target = mix(target, float3(1.0), clamp(rimLight * rimWhite, 0.0, 1.0));
    target *= 1.0 - rimShade * 0.12;
    return clamp(target, 0.0, 1.0);
}

float4 sheetAt(float2 p, float2 px, float2 tx, float4 paperInk, float paper, float4 edgeTex,
               float3 view, float fall, float tex, bool brushed, float blotch,
               float rimLight, float rimShade, bool dark, float2 uv) {
    float3 printed = paperInk.rgb / max(paperInk.a, 1e-3);

    float3 laminate = float3(0.0);
    if (uStickerFlags.x > 0.5) {
        laminate = clamp(float4(uStickerMaterial.eval(tx)).rgb / max(paper, 1e-3), 0.0, 1.0);
    }

    float drapeAmount = 1.0;
    if (laminate.b > 0.0) {
        float wave = 1.0 - smoothstep(uSettle.z - 10.0, uSettle.z, length(p - uSettle.xy));
        drapeAmount = mix(1.0, wave, laminate.b);
    }

    float4 reliefTex = float4(uStickerRelief.eval(tx));
    float2 paperSlope = (reliefTex.rg * 2.0 - 1.0) * DRAPE_RANGE * drapeAmount
                      + (edgeTex.rg * 2.0 - 1.0) * EDGE_RANGE;
    float3 paperNormal = normalize(float3(paperSlope.x, -paperSlope.y, 1.0));
    float crease = reliefTex.b * drapeAmount;

    float diffuse = max(dot(paperNormal, uLampDir[0]), 0.0);
    float lightness = 1.0 + (diffuse - 0.932) * 1.25 + (fall - 0.5) * 0.035;
    lightness *= 1.0 - 0.08 * crease;
    lightness *= dark ? 0.90 : 1.0;

    float tooth = valueNoise((p + uSeedShift) * 2.3) - 0.5;
    float fleck = hash21(floor(px) + float2(91.0, 37.0)) - 0.5;
    lightness *= 1.0 + (tooth * 0.022 + (blotch - 0.5) * 0.018 + fleck * 0.010) * GRAIN_GAIN;

    if (brushed) {
        lightness *= 1.0 + tex * 0.010 * BRUSH_GAIN;
    }

    float3 sheet = printedInk(printed) * clamp(lightness, 0.80, 1.06);

    float gloss = laminate.r;
    float holo = laminate.g;
    if (gloss + holo > 0.004) {
        float2 q = (p + uSeedShift) / 19.0;
        float2 wobble = float2(valueNoise(q + 3.1), valueNoise(q + 8.7)) - 0.5;
        float3 laminateNormal = normalize(paperNormal + float3(wobble * 0.06, 0.0));
        float3 rSheet = reflect(view, laminateNormal);

        float Ls = luma(sheet);
        sheet = max(mix(float3(Ls), sheet, 1.0 + 0.14 * gloss) * (1.0 - 0.045 * gloss), 0.0);

        if (holo > 0.002 && uStickerFlags.y > 0.5) {
            float3 shares = float4(uStickerHolo.eval(tx)).rgb;
            float4 holoLight = foilDiffraction(rSheet, shares, uHoloGrating[0], uHoloGrating[1], uHoloGrating[2],
                                               uSeedHue + 0.37, uv * 1.7);
            float L = luma(sheet);
            float onLight = mix(0.22, 1.0, smoothstep(0.45, 0.95, L));
            float amount = clamp((0.14 + 1.2 * holoLight.a) * onLight, 0.0, 0.6) * holo;
            float3 rainbow = tintKeepingLuma(holoLight.rgb, min(1.0, L * (1.0 + 0.10 * holoLight.a)));
            sheet = mix(sheet, rainbow, amount);
        }

        float gleam = environmentSharp(rSheet, 2.4);
        float cosV = clamp(dot(-view, laminateNormal), 0.0, 1.0);
        float grazing = 1.0 - cosV;
        float fresnel = 0.04 + 0.96 * grazing * grazing * grazing * grazing * grazing;
        float sheen = clamp(gleam * (1.0 + 4.0 * fresnel), 0.0, 1.0);
        sheet = mix(sheet, float3(1.0), sheen * 0.35 * gloss);
        float sky = 0.5 + 0.5 * tanhOf(dot(rSheet, uUp) / 0.2);
        sheet *= 1.0 + (sky - 0.5) * 0.04 * gloss;
    }

    sheet = withRim(clamp(sheet, 0.0, 1.0), rimLight, rimShade, dark);
    float4 sheetOut = overBase(printed, sheet);
    if (laminate.b > 0.0) {
        sheetOut *= mix(1.0, uSettle.w, laminate.b);
    }
    return sheetOut;
}

half4 main(float2 px) {
    float2 size = uSize;
    float scale = uScale;
    float2 p = px / scale;
    bool dark = uDark > 0.5;
    bool hasMask = uHasMask > 0.5;

    float corner = uCorner;
    float edge = roundedRectDistance(p - size * 0.5, size * 0.5, corner);
    float coverage = clamp(0.5 - edge * scale, 0.0, 1.0);
    if (coverage <= 0.0) { return half4(0.0); }

    float photoEdge = roundedRectDistance(p - uPhoto.xy - uPhoto.zw * 0.5, uPhoto.zw * 0.5, uPhotoR);
    bool isPhoto = photoEdge < 0.0;
    bool isBand = p.y < uHeader || p.y > size.y - uFooter;
    float2 uv = p / size;
    float2 dir = uDir;
    float2 tx = px * uTexScale;

    float paper = 0.0;
    float paperShadow = 0.0;
    float4 paperInk = float4(0.0);
    float4 edgeTex = float4(0.0);
    if (px.x > uStickerBox.x && px.x < uStickerBox.z && px.y > uStickerBox.y && px.y < uStickerBox.w) {
        paperInk = float4(uStickerInk.eval(tx));
        paper = paperInk.a;
        edgeTex = float4(uStickerEdge.eval(tx));
        if (paper < 0.998) {
            float above = float4(uStickerEdge.eval(tx + dir * 0.7 * scale * uTexScale)).b;
            paperShadow = clamp(above - edgeTex.b * 0.7, 0.0, 1.0) * 0.20 * (dark ? 1.3 : 1.0);
        }
    }

    float3 P = float3(p.x - size.x * 0.5, size.y * 0.5 - p.y, 0.0);
    float3 view = normalize(P - uEye);

    if (paper > 0.002 && (isPhoto || (paper > 0.998 && edge < -1.4))) {
        float3 rFlat = reflect(view, float3(0.0, 0.0, 1.0));
        float fallFlat = 0.5 + 0.5 * tanhOf(dot(rFlat, uUp) / 0.2);
        bool brushedHere = !isBand && !isPhoto;
        float texHere = 0.0;
        if (brushedHere) { texHere = float4(uDetail.eval(tx)).r * 2.0 - 1.0; }
        float blotchHere = float4(uDetail2.eval(tx)).b;
        float4 sheetOnly = sheetAt(p, px, tx, paperInk, paper, edgeTex, view, fallFlat, texHere, brushedHere,
                                   blotchHere, 0.0, 0.0, dark, uv);
        if (paper > 0.998) { return half4(sheetOnly * coverage); }
        float addEdge = 0.12 * 0.25 * clamp(environmentAt(rFlat, 1.0).x, 0.0, 1.0) * HIGHLIGHT_GAIN;
        return half4(mix(float4(float3(addEdge), paperShadow), sheetOnly, paper) * coverage);
    }

    float elCoverage = 0.0;
    float3 elColor = float3(0.0);
    float elFoil = 0.0;
    float2 slope = float2(0.0);
    float castShadow = 0.0;
    if (isPhoto) {
        float3 rp = reflect(view, float3(0.0, 0.0, 1.0));
        float add = 0.12 * 0.25 * clamp(environmentAt(rp, 1.0).x, 0.0, 1.0) * HIGHLIGHT_GAIN;
        return half4(float4(float3(add), paperShadow) * coverage);
    }

    float4 detail2 = float4(uDetail2.eval(tx));
    if (hasMask && detail2.g > 0.0) {
        float4 ink = float4(uInk.eval(tx));
        float4 relief = float4(uRelief.eval(tx));
        elCoverage = ink.a;
        elColor = ink.rgb / max(ink.a, 1e-3);
        elFoil = relief.r;
        slope = (relief.gb * 2.0 - 1.0) * SLOPE_RANGE * RELIEF_GAIN;
        float above = float4(uDetail2.eval(tx + dir * 1.1 * scale * uTexScale)).g;
        castShadow = clamp(above - detail2.g * 0.6, 0.0, 1.0) * RELIEF_GAIN;
    }
    float3 normal = normalize(float3(slope, 1.0));

    float3 mirror = normalize(float3(slope.x * 0.6, -slope.y * 0.6, 1.0));
    float3 r = reflect(view, mirror);
    bool brushed = !isBand && !isPhoto;
    float2 ref = environmentAt(r, brushed ? 1.7 : (isBand ? 1.2 : 1.0));
    float refSpec = ref.x;
    float light = 1.0;
    float fall = 0.5 + 0.5 * tanhOf(dot(r, uUp) / 0.2);

    float4 detail = float4(uDetail.eval(tx));
    float4 field = float4(uField.eval(tx));
    float tex = detail.r * 2.0 - 1.0;
    float grain = hash21(floor(tx) + floor(uSeedShift)) * 2.0 - 1.0;
    float textureDepth = (brushed ? 0.32 : 0.20) * BRUSH_GAIN;
    float wearGainU = WEAR_GAIN;
    float mottle = field.r * 2.0 - 1.0;
    float scuff = field.g * wearGainU;
    float edgeWear = 0.0;
    if (edge > -3.2) {
        float2 ps = p + uSeedShift;
        float nearCorner = smoothstep(44.0, 10.0, length(abs(p - size * 0.5) - size * 0.5));
        float edgeBand = smoothstep(-3.2, -0.6, edge);
        float speckNoise = valueNoise(ps * 0.9 + 11.0) * 0.6 + valueNoise(ps * 2.4 + 3.3) * 0.4;
        edgeWear = smoothstep(0.55, 0.78, speckNoise) * edgeBand * (0.35 + 0.65 * nearCorner) * wearGainU;
    }
    float scratchCover = detail.g * wearGainU;
    float angle = detail.b * 3.14159265;
    float2 across = float2(cos(angle), sin(angle));
    float facing = abs(dot(across, normalize(dir + 1e-4)));
    float scratchGlintRaw = scratchCover * facing * facing * facing * facing;

    float polish = 1.0 - 0.7 * scuff;
    float spec = clamp(light * refSpec * (1.0 + 0.10 * mottle * wearGainU + 0.10 * scuff), 0.0, 1.0)
               * (1.0 + textureDepth * tex * polish);
    float slopeLight = clamp(light * ref.y, 0.0, 1.0);
    float scratchGlint = scratchGlintRaw * light * (0.3 + 0.7 * clamp(light * refSpec * 1.6, 0.0, 1.0));

    float3 tint = float3(0.0);
    if (slopeLight > 0.01) {
        float cosView = dot(-view, mirror);
        float phase = 0.15 + 8.0 * (1.0 - cosView) + 0.10 * (uv.x * 0.6 + uv.y * 0.4);
        tint = filmTint(phase);
    }

    float rimLight = 0.0;
    float rimShade = 0.0;
    float rim = smoothstep(-1.4, -0.2, edge) * clamp(-edge * scale + 0.5, 0.0, 1.0);
    if (rim > 0.0) {
        float2 eps = float2(0.5, 0.0);
        float2 grad = float2(
            roundedRectDistance(p + eps.xy - size * 0.5, size * 0.5, corner) - roundedRectDistance(p - eps.xy - size * 0.5, size * 0.5, corner),
            roundedRectDistance(p + eps.yx - size * 0.5, size * 0.5, corner) - roundedRectDistance(p - eps.yx - size * 0.5, size * 0.5, corner));
        float2 outward = normalize(grad + 1e-5);
        float rimFacing = dot(outward, dir);
        float3 bevelNormal = normalize(float3(outward.x, -outward.y, 0.0) * 0.75 + float3(0.0, 0.0, 0.66));
        float rimSpec = environmentAt(reflect(view, bevelNormal), 1.0).x;
        rimLight = rim * (max(rimFacing, 0.0) * 0.35 + rimSpec * 0.9 + spec * 0.25) * RIM_GAIN;
        rimShade = rim * max(-rimFacing, 0.0) * RIM_GAIN;
    }

    float3 base;
    float3 target;
    if (isBand) {
        base = float3(239.0, 135.0, 51.0) / 255.0;
        float shade = 0.10 * SHADE_GAIN * (1.0 - fall * 0.55) * (1.0 - min(spec, 1.0));
        target = base * (1.0 - shade);
        target += float3(1.0, 0.74, 0.48) * (dark ? 0.10 : 0.16) * spec * HIGHLIGHT_GAIN;
        target += base * grain * 0.006 * GRAIN_GAIN;
        target += tint * 0.03 * slopeLight * FILM_GAIN;
        float3 silver = float3(0.93, 0.91, 0.88);
        target = mix(target, silver, clamp(scratchCover * 0.10 + scratchGlint * 0.35 + edgeWear * 0.30, 0.0, 0.5));
    } else if (dark) {
        base = float3(0.15, 0.15, 0.16);
        target = base + float3(0.034, 0.036, 0.042) * fall * SHADE_GAIN * 2.0;
        target += float3(0.22, 0.226, 0.24) * spec * HIGHLIGHT_GAIN;
        target += grain * 0.006 * GRAIN_GAIN;
        target += (tint - min3(tint)) * 0.5 * 0.03 * slopeLight * FILM_GAIN;
        target += float3(0.022) * scratchCover + float3(0.15, 0.155, 0.165) * scratchGlint;
        target += float3(0.006) * mottle * wearGainU + float3(0.05) * edgeWear;
    } else {
        base = float3(1.0);
        float lit = min(spec, 1.0);
        float shade = 0.10 * SHADE_GAIN * 2.0 * (1.0 - 0.45 * fall) * (1.0 - lit);
        float fibers = (1.0 - lit) * max(-tex, 0.0) * 0.025 * BRUSH_GAIN * smoothstep(0.02, 0.4, light * refSpec);
        float3 film = tint * 0.03 * slopeLight * FILM_GAIN;
        float3 filmShade = max3(film) - film;
        float scratchShade = scratchCover * 0.05 * (1.0 - clamp(scratchGlint * 3.0, 0.0, 1.0))
                           + max(-mottle, 0.0) * 0.008 * wearGainU + edgeWear * 0.025;
        target = base * (1.0 - min(float3(0.15), shade + fibers + filmShade + scratchShade + (grain * 0.5 + 0.5) * 0.006 * GRAIN_GAIN));
    }

    if (hasMask && detail2.g > 0.0) {
        target *= 1.0 - castShadow * 0.15 * (1.0 - elCoverage) * (dark ? 1.2 : 0.8);

        if (elCoverage > 0.002) { base = mix(base, elColor, elCoverage); }
        if (elCoverage * (1.0 - paper) > 0.002) {
            float3 inkColor = elColor;
            float L = luma(inkColor);
            bool isText = elFoil < 0.4;

            float3 key = normalize(float3(dir * 0.62, 0.78));
            float bevelLight = (dot(normal, key) - key.z) * RELIEF_GAIN;

            float lit = clamp(light * refSpec, 0.0, 1.0);
            float dim = isText ? 0.0 : (1.0 - lit) * 0.16 * FOIL_GAIN;
            float3 metal = inkColor * (1.0 - dim) * (1.0 + bevelLight * (L < 0.35 ? 1.4 : 0.55));
            metal += float3(L < 0.35 ? 0.40 : 0.22) * spec * HIGHLIGHT_GAIN;
            float glint = clamp(bevelLight * 2.2, 0.0, 1.0);
            float edgeGlint = glint * glint * (0.25 + 0.75 * clamp(light * refSpec * 2.0, 0.0, 1.0));
            metal += float3(edgeGlint) * (isText ? 0.10 : 0.35);

            float3 w = float4(uWeights.eval(tx)).rgb;
            float4 foilLight = foilDiffraction(r, w, uGrating[0], uGrating[1], uGrating[2], uSeedHue, uv);
            float diffraction = foilLight.a;
            float3 spectrum = foilLight.rgb;
            float grainFoil = detail2.r;
            float lobe = clamp((0.22 + 1.5 * diffraction) * grainFoil, 0.0, 1.0);
            float amount = clamp(mix(0.35, 1.0, uVivid) * elFoil * FOIL_GAIN * lobe * 0.85, 0.0, 0.65);
            float foilLuma = L < 0.35 ? L + 0.08 + (isText ? 0.10 : 0.34) * lobe * uVivid : max(0.6, L * 0.82);
            float3 foil = tintKeepingLuma(spectrum, foilLuma);
            metal = mix(metal, foil, amount);

            if (isText) {
                float Lm = luma(metal);
                float Lc = clamp(Lm, L - 0.12, L + 0.12);
                metal *= Lc / max(Lm, 1e-3);
            }
            metal = clamp(metal, 0.0, 1.0);

            target = mix(target, metal, elCoverage);
        }
    }

    target *= 1.0 - paperShadow;

    float4 result = overBase(base, withRim(target, rimLight, rimShade, dark));

    if (paper > 0.002) {
        float4 sheetOut = sheetAt(p, px, tx, paperInk, paper, edgeTex, view, fall, tex, brushed, detail2.b,
                                  rimLight, rimShade, dark, uv);
        result = mix(result, sheetOut, paper);
    }
    return half4(result * coverage);
}
"""
}
