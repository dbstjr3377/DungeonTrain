#version 330
#extension GL_ARB_separate_shader_objects : require

// 바닐라 26.3 core/text.fsh에 HUD 처리만 더한 것. "DungeonTrain" 표시가 있는 부분이 추가분이다.

#if !defined(IS_GUI) && !defined(IS_SEE_THROUGH)
#include <minecraft:fog.glsl>
#endif

#include <minecraft:dynamictransforms.glsl>
#include <minecraft:oit.glsl>

uniform sampler2D Sampler0;

#if !defined(IS_GUI) && !defined(IS_SEE_THROUGH)
layout(location = 0) in float sphericalVertexDistance;
layout(location = 1) in float cylindricalVertexDistance;
#endif

layout(location = 2) in vec4 vertexColor;
layout(location = 3) in vec2 texCoord0;
#ifdef IS_GUI
layout(location = 4) flat in ivec2 hud;
layout(location = 5) flat in float hudFade;
layout(location = 6) flat in float hudValue;
layout(location = 7) in vec2 hudScreen;
#endif

#ifndef OIT_ALPHA_ONLY
layout(location = 0) out vec4 fragColor;
#endif

vec4 calculateFinalColor(vec4 color) {
    #ifdef OIT_ACCUMULATE
    color = sampleColorForAccumulation(color);
    #endif

    #if !defined(IS_SEE_THROUGH) && !defined(IS_GUI)

    #ifdef OIT_ACCUMULATE
    vec4 fogColor = vec4(FogColor.rgb * color.a, FogColor.a);
    #else
    vec4 fogColor = FogColor;
    #endif

    color = apply_fog(color, sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, fogColor);
    #endif

    return color;
}

#ifdef IS_GUI
// DungeonTrain: 캔버스 글자는 텍셀의 빨강, 초록에 자기 안의 좌표를, 파랑에 높이를 담고 있다.
const float BAR_WIDTH = 194.0;
const float DUEL_WIDTH = 220.0;

vec4 hudPiece(vec4 tex) {
    int kind = hud.x - 1;
    float v = hudValue;
    if (kind == 9) { // 체력이 낮을 때 붉은 가장자리
        vec2 d = hudScreen * hudScreen;
        float edge = 1.0 - (1.0 - d.x * d.x) * (1.0 - d.y * d.y);
        return vec4(0.78, 0.02, 0.02, clamp(edge, 0.0, 1.0) * v * 0.8);
    }
    if (kind == 0 || kind == 8) return tex; // 그림 그대로

    vec2 p = tex.rg * 255.0 + fract(texCoord0 * vec2(textureSize(Sampler0, 0)));
    float size = tex.b * 255.0;
    if (tex.a < 0.5) return vec4(0.0);

    if (kind == 1 || kind == 3) {
        // 원형 쿨타임. v = 남은 비율. 12시부터 시계 방향으로 1(스킬)은 밝아지고 3(버프)은 어두워진다
        vec2 d = p - size * 0.5;
        float turn = fract(atan(d.x, -d.y) / 6.2831853);
        float done = 1.0 - v;
        float angle = done * 6.2831853;
        vec2 hand = vec2(sin(angle), -cos(angle));
        float line = dot(d, hand) > 0.0 ? abs(d.x * hand.y - d.y * hand.x) : 9.0;
        if (d.y < 0.0) line = min(line, abs(d.x) + 0.15);
        float edge = 1.0 - smoothstep(0.35, 0.75, line);
        vec4 shade = (turn > done) == (kind == 1) ? vec4(0.02, 0.03, 0.08, 0.66) : vec4(1.0, 1.0, 1.0, 0.0);
        return mix(shade, vec4(1.0, 1.0, 1.0, 0.95), edge);
    }
    if (kind == 2) { // 반짝임. v = 진행도. 가운데 아이콘(24) 안에서만 번쩍이고 빛이 비스듬히 지나간다
        vec2 d = abs(p - size * 0.5);
        float box = max(d.x, d.y) - 12.0;
        float fade = 1.0 - v;
        if (box >= 0.0) return vec4(0.0);
        float band = (p.x + p.y) / size * 0.5;
        float a = 0.85 * fade * fade * fade + 0.8 * fade * (1.0 - smoothstep(0.0, 0.13, abs(band - (0.15 + v * 0.9))));
        return vec4(mix(vec3(1.0), vec3(0.72, 0.93, 1.0), v), clamp(a, 0.0, 1.0));
    }
    float x = p.x / (size < 10.0 ? DUEL_WIDTH : BAR_WIDTH); // 높이가 8인 것은 결투 상대 체력바
    float y = p.y / size;
    if (kind == 7) { // 체력 100마다 눈금. 값 x 25 = 최대 체력
        float maxHp = float(hud.y) * 25.0;
        float unit = 100.0 / maxHp * BAR_WIDTH;
        float at = mod(p.x, unit);
        bool big = mod(floor(p.x / unit + 0.5), 10.0) < 0.5;
        if (p.x < 1.0 || p.x < unit * 0.5) return vec4(0.0);
        float near = min(at, unit - at);
        return near < (big ? 0.75 : 0.5) && (big || y < 0.5) ? vec4(0.0, 0.0, 0.0, 0.6) : vec4(0.0);
    }
    if (x > v) return vec4(0.0);
    // 아래쪽 명암. 부드럽게 번지지 않고 픽셀 줄 단위로 두 단계 어두워지며, 어두울수록 자줏빛으로 돈다. 0 = 본색, 1 = 중간(12칸은 2줄, 8칸은 1줄), 2 = 맨 아랫줄
    float below = size - floor(p.y);
    int shade = below < 1.5 ? 2 : below < (size < 10.0 ? 2.5 : 3.5) ? 1 : 0;
    if (kind == 5) return vec4(shade == 0 ? vec3(0.93, 0.74, 0.22) : shade == 1 ? vec3(0.80, 0.53, 0.19) : vec3(0.60, 0.34, 0.20), 1.0); // 방금 잃은 체력
    if (kind == 6) return vec4(mix(vec3(0.95), vec3(0.68, 0.72, 0.76), y), 1.0);                     // 보호막
    return vec4(shade == 0 ? vec3(0.76, 0.16, 0.14) : shade == 1 ? vec3(0.60, 0.10, 0.16) : vec3(0.43, 0.07, 0.17), 1.0);                 // 체력
}
#endif

void main() {
    #ifdef IS_GRAYSCALE
    vec4 texColor = texture(Sampler0, texCoord0).rrrr;
    #else
    vec4 texColor = texture(Sampler0, texCoord0);
    #endif

    vec4 color = texColor * vertexColor * ColorModulator;
    #ifdef IS_GUI
    if (hud.x > 0) { // DungeonTrain
        color = hudPiece(texColor);
        color.a *= vertexColor.a * ColorModulator.a * hudFade;
        if (color.a < 0.01) discard;
        fragColor = color;
        return;
    }
    #endif

    if (color.a < 0.1) {
        discard;
    }

    #ifdef OIT_ALPHA_ONLY
    executeAlphaOnlyPhase(gl_FragCoord.z, color.a);
    #else
    fragColor = calculateFinalColor(color);
    #endif
}
