package com.andromotion.engine

object DefaultShaders {
    const val VERTEX = """#version 300 es
layout(location = 0) in vec2 aPos;
layout(location = 1) in vec2 aUv;
out vec2 vUv;
void main() {
    vUv = aUv;
    gl_Position = vec4(aPos, 0.0, 1.0);
}
"""

    const val FRAGMENT = """#version 300 es
precision mediump float;
in vec2 vUv;
out vec4 fragColor;

uniform sampler2D uTexA;
uniform sampler2D uTexB;
uniform sampler2D uTextTex;
uniform float uTime;
uniform float uTransition;      // 0..1
uniform int uTransitionType;    // 0=dissolve, 1=pullback, 2=whipUp, 3=flameBlast, 4=redCut
uniform float uZoom;
uniform vec2 uPan;
uniform float uRgbSplit;        // 0..0.02
uniform float uRadialBlur;      // 0..0.2
uniform float uGodRays;         // 0..0.4
uniform float uGrain;           // 0..0.05
uniform float uBass;            // 0..1
uniform float uBandRatio;       // e.g. 0.317 for 16:9 letterbox in 9:16
uniform int uHasText;

float hash(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453123);
}

vec2 zoomUv(vec2 uv, float z, vec2 pan) {
    vec2 c = uv - 0.5;
    return c / max(0.01, z) + 0.5 + pan;
}

vec3 sampleSplit(sampler2D t, vec2 uv, float split) {
    if (split <= 0.0001) return texture(t, clamp(uv, 0.0, 1.0)).rgb;
    float r = texture(t, clamp(uv + vec2(split, 0.0), 0.0, 1.0)).r;
    float g = texture(t, clamp(uv, 0.0, 1.0)).g;
    float b = texture(t, clamp(uv - vec2(split, 0.0), 0.0, 1.0)).b;
    return vec3(r, g, b);
}

vec3 sampleRadial(sampler2D t, vec2 uv, float blur, float split) {
    if (blur <= 0.005) return sampleSplit(t, uv, split);
    vec3 acc = vec3(0.0);
    for (int i = 0; i < 6; i++) {
        float s = 1.0 + blur * float(i) / 6.0;
        vec2 u = (uv - 0.5) / s + 0.5;
        acc += sampleSplit(t, u, split);
    }
    return acc / 6.0;
}

void main() {
    float bandHalf = uBandRatio * 0.5;
    if (abs(vUv.y - 0.5) > bandHalf) {
        fragColor = vec4(0.0, 0.0, 0.0, 1.0);
        return;
    }
    vec2 buv = vec2(vUv.x, (vUv.y - (0.5 - bandHalf)) / max(0.01, uBandRatio));
    vec2 zuv = zoomUv(buv, uZoom + uBass * 0.035, uPan);

    vec3 colA = sampleRadial(uTexA, zuv, uRadialBlur, uRgbSplit);
    vec3 colB = sampleRadial(uTexB, zoomUv(buv, 1.05, vec2(0.0)), uRadialBlur * 0.5, uRgbSplit * 0.5);
    vec3 color = colA;

    float u = clamp(uTransition, 0.0, 1.0);
    if (u > 0.0) {
        if (uTransitionType == 0) {
            color = mix(colA, colB, smoothstep(0.0, 1.0, u));
        } else if (uTransitionType == 1) {
            float sc = mix(1.0, 0.42, u);
            vec2 auv = (buv - vec2(0.5 + u * 0.25, 0.5)) / sc + 0.5;
            float d = length((auv - 0.5) * 2.0);
            float m = (1.0 - smoothstep(0.55, 1.0, d)) * (1.0 - u);
            color = mix(colB, texture(uTexA, clamp(auv, 0.0, 1.0)).rgb, m);
            color += vec3(0.25, 0.18, 0.06) * sin(u * 3.14159);
        } else if (uTransitionType == 2) {
            vec2 uvA = vec2(buv.x, buv.y + u * 0.9);
            vec2 uvB = vec2(buv.x, buv.y - (1.0 - u) * 0.9);
            vec3 a = (uvA.y >= 0.0 && uvA.y <= 1.0) ? texture(uTexA, uvA).rgb * (1.0 - u) : vec3(0.0);
            vec3 b = (uvB.y >= 0.0 && uvB.y <= 1.0) ? texture(uTexB, uvB).rgb * smoothstep(0.1, 1.0, u) : vec3(0.0);
            color = max(a, b);
        } else if (uTransitionType == 3) {
            float wave = 0.08 * sin(buv.y * 12.0 + u * 11.0) + 0.04 * cos(buv.y * 25.0 - u * 15.0);
            float edge = (u * 1.48 - 0.22) + wave;
            float m = smoothstep(edge - 0.10, edge + 0.06, buv.x);
            float d = buv.x - edge;
            vec3 flame = exp(-pow(d / 0.12, 2.0)) * vec3(0.95, 0.28, 0.04)
                       + exp(-pow(d / 0.05, 2.0)) * vec3(1.0, 0.72, 0.16)
                       + exp(-pow(d / 0.02, 2.0)) * vec3(1.0, 0.96, 0.75);
            color = mix(colB, colA, m) + flame * 0.85;
        } else {
            float lum = dot(colB, vec3(0.299, 0.587, 0.114));
            vec3 duo = mix(vec3(0.02, 0.0, 0.0), vec3(1.0, 0.18, 0.04), pow(lum, 1.15));
            color = mix(colA, duo, smoothstep(0.0, 1.0, u));
        }
    }

    // God rays
    if (uGodRays > 0.001) {
        vec2 rc = buv - vec2(0.15, 0.12);
        float a = atan(rc.y, rc.x);
        float ray = pow(0.5 + 0.5 * sin(a * 7.0 + uTime * 0.6), 3.0) * (1.0 - smoothstep(0.0, 1.1, length(rc)));
        color += vec3(1.0, 0.82, 0.45) * ray * uGodRays * (0.75 + 0.35 * uBass);
    }

    // Subtle film grain & vignette
    float g = (hash(buv * 640.0 + fract(uTime) * 31.0) - 0.5) * uGrain;
    float vig = 1.0 - smoothstep(0.52, 1.18, length((buv - 0.5) * vec2(1.15, 1.35)));
    color = (color + g) * mix(0.68, 1.0, vig);

    // Composite cached Indic lyric texture on top
    if (uHasText == 1) {
        vec4 tcol = texture(uTextTex, buv);
        color = mix(color, tcol.rgb, tcol.a);
    }

    fragColor = vec4(clamp(color, 0.0, 1.0), 1.0);
}
"""
}
