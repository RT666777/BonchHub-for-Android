package org.bonchhub.community.feature.cardmetal.ui

internal object CardEdgeShader {
    const val SOURCE = """
uniform float uScale;
uniform float2 uAnchor;
uniform float2 uCard;
uniform float uCorner;
uniform float uThickness;
uniform float3 uOrigin;
uniform float3 uRowX;
uniform float3 uRowY;
uniform float3 uRowZ;
uniform float uPerspective;
uniform float uDark;
uniform float uHeaderBottom;
uniform float uFooterTop;
uniform float3 uLight;
uniform float uAlpha;

float edgeRoundedRect(float2 p, float2 halfSize, float radius) {
    float2 q = abs(p) - halfSize + radius;
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - radius;
}

float2 edgeNormal(float2 p, float2 halfSize, float radius) {
    float2 q = abs(p) - halfSize + radius;
    float2 s = float2(p.x < 0.0 ? -1.0 : 1.0, p.y < 0.0 ? -1.0 : 1.0);
    if (q.x > 0.0 && q.y > 0.0) { return normalize(q) * s; }
    return q.x > q.y ? float2(s.x, 0.0) : float2(0.0, s.y);
}

float4 edgeSample(float2 p) {
    float2 halfSize = uCard * 0.5;
    float radius = uCorner;
    float depth = uThickness;
    float d = uPerspective;

    float3 v = float3(p - uAnchor, -d);
    float3 origin = uOrigin;
    float3 direction = float3(dot(uRowX, v), dot(uRowY, v), dot(uRowZ, v));
    if (abs(direction.z) < 1e-5) { return float4(0.0); }

    float t0 = -origin.z / direction.z;
    float t1 = (-depth - origin.z) / direction.z;
    float2 front = origin.xy + direction.xy * t0;
    float2 back = origin.xy + direction.xy * t1;
    float d0 = edgeRoundedRect(front, halfSize, radius);
    if (d0 <= 0.0) { return float4(0.0); }
    float span = length(back - front);
    if (d0 > span + 0.01) { return float4(0.0); }

    float hit = d0 / span;
    float dist = d0;
    for (int i = 0; i < 8; i++) {
        if (hit > 1.0) { break; }
        dist = edgeRoundedRect(mix(front, back, hit), halfSize, radius);
        if (dist < 0.02) { break; }
        hit += dist / span;
    }
    if (hit > 1.0 || dist > 0.06) { return float4(0.0); }

    float t = mix(t0, t1, hit);
    float3 point = origin + direction * t;
    float3 normal = float3(edgeNormal(point.xy, halfSize, radius), 0.0);

    float3 viewDir = normalize(origin - point);
    float diffuse = max(dot(normal, uLight), 0.0);
    float specular = pow(max(dot(normal, normalize(uLight + viewDir)), 0.0), 48.0);

    float y = point.y + halfSize.y;
    bool isBand = y < uHeaderBottom || y > uFooterTop;
    bool dark = uDark > 0.5;
    float3 base = isBand ? float3(0.80, 0.44, 0.16) : (dark ? float3(0.33, 0.33, 0.35) : float3(0.80, 0.81, 0.83));

    float along = clamp(-point.z / depth, 0.0, 1.0);
    float3 bare = dark ? float3(0.70, 0.70, 0.73) : float3(0.95, 0.95, 0.97);
    float chamfer = 1.0 - smoothstep(0.10, 0.40, along);
    float3 metal = mix(base, bare, mix(0.35, 0.75, chamfer));
    float3 color = metal * (0.50 + 0.50 * diffuse) + float3(specular * (0.40 + 0.35 * chamfer));
    color *= mix(1.0, 0.78, along);
    return float4(clamp(color, 0.0, 1.0), 1.0);
}

half4 main(float2 fragCoord) {
    float2 p = fragCoord / uScale;
    float o = 0.25 / uScale;
    float4 sum = edgeSample(p + float2(-o, -o))
               + edgeSample(p + float2(o, -o))
               + edgeSample(p + float2(-o, o))
               + edgeSample(p + float2(o, o));
    return half4(sum * 0.25 * uAlpha);
}
"""
}
