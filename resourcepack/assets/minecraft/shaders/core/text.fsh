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
#include <minecraft:globals.glsl>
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

// 체력이 끝나는 자리가 포션처럼 찰랑거린다. 줄마다 크기가 다른 물결 둘을 더해 픽셀 단위로 민다. 꽉 찼거나 거의 비었으면 잔잔하다.
float slosh(float y, float end, float width) {
    float t = GameTime * 24000.0 * 0.2617994; // 24틱에 한 바퀴
    float wave = 1.9 * sin(y * 4.6 - t) + 0.7 * sin(y * 2.3 + t * 2.0);
    return floor(end + wave * clamp(min(end, width - end) / 4.0, 0.0, 1.0) + 0.5);
}

// 컷씬의 상반신. at은 몸 앞면의 칸(가로 0~16, 세로 0이 머리 꼭대기). 겉옷이 있으면 겉옷을 쓴다
vec4 skinTexel(ivec2 at) {
    bool slim = texelFetch(Sampler0, ivec2(55, 20), 0).a < 0.5;
    if (at.y < 0 || at.y >= 20) return vec4(0.0);
    ivec2 base, over;
    if (at.y < 8) {
        if (at.x < 4 || at.x >= 12) return vec4(0.0);
        base = ivec2(8 + at.x - 4, 8 + at.y);
        over = base + ivec2(32, 0);
    } else if (at.x >= 4 && at.x < 12) {
        base = ivec2(20 + at.x - 4, 20 + at.y - 8);
        over = base + ivec2(0, 16);
    } else if (at.x >= 0 && at.x < 4) {
        if (slim && at.x == 0) return vec4(0.0);
        base = ivec2(44 + at.x - (slim ? 1 : 0), 20 + at.y - 8);
        over = base + ivec2(0, 16);
    } else if (at.x >= 12 && at.x < (slim ? 15 : 16)) {
        base = ivec2(36 + at.x - 12, 52 + at.y - 8);
        over = base + ivec2(16, 0);
    } else return vec4(0.0);
    vec4 o = texelFetch(Sampler0, over, 0);
    return vec4(mix(texelFetch(Sampler0, base, 0).rgb, o.rgb, o.a), 1.0);
}

vec4 cutPortrait(bool right) {
    ivec2 at = ivec2(floor(hudScreen));
    vec4 c = skinTexel(at);
    if (c.a < 0.5) { // 밝은 외곽선 한 칸. 얼굴 가장자리가 어두운 스킨도 모양이 보인다
        bool near = skinTexel(at + ivec2(1, 0)).a > 0.5 || skinTexel(at - ivec2(1, 0)).a > 0.5 || skinTexel(at + ivec2(0, 1)).a > 0.5 || skinTexel(at - ivec2(0, 1)).a > 0.5;
        return near ? vec4(1.0, 0.95, 0.78, 1.0) : vec4(0.0);
    }
    // 빛은 가운데에서 온다. 바깥쪽과 아래쪽은 자줏빛으로 한 단계씩 어두워진다
    int outer = right ? at.x : 15 - at.x;
    int dark = (outer >= 12 ? 1 : 0) + (at.y >= 15 ? 1 : 0) + (at.y == 8 && at.x >= 4 && at.x < 12 ? 1 : 0);
    c.rgb *= dark == 0 ? vec3(1.06, 1.04, 1.0) : dark == 1 ? vec3(0.74, 0.66, 0.78) : vec3(0.52, 0.43, 0.60);
    return c;
}

// 컷씬 배경. 화면을 큰 픽셀로 나누고 비스듬한 톱니 경계로 왼쪽은 파랑, 오른쪽은 빨강을 칠한다
vec4 cutBack(float age) {
    vec2 screen = vec2(hud.y % 8192, hud.y / 8192);
    float px = max(2.0, floor(screen.y / 120.0));
    vec2 q = floor(hudScreen / px), size = screen / px;
    float zig = abs(mod(q.y, 12.0) - 6.0) * 0.7 - 2.1;
    float d = q.x + q.y * 0.35 + zig;
    float shut = clamp(age / 4.0, 0.0, 1.0), open = clamp((age - 35.0) / 5.0, 0.0, 1.0);
    float gap = size.x * 0.75 * ((1.0 - shut) * (1.0 - shut) + open * open);
    if (abs(d) < gap) return vec4(0.0);
    bool right = d > 0.0;
    float edge = abs(d) - gap;
    if (edge < 1.5) return vec4(1.0, 0.95, 0.78, 1.0);
    if (edge < 3.0) return vec4(right ? vec3(0.80, 0.24, 0.20) : vec3(0.28, 0.44, 0.86), 1.0);
    if (edge < 5.0) return vec4(0.05, 0.03, 0.08, 1.0);

    float plate = floor(floor(screen.y * 0.24) / px);
    if (q.y >= plate && q.y < plate + floor(size.y * 0.13)) { // 이름 띠
        if (q.y < plate + 1.0) return vec4(right ? vec3(0.80, 0.24, 0.20) : vec3(0.28, 0.44, 0.86), 1.0);
        return vec4(0.05, 0.03, 0.08, 1.0);
    }
    vec2 from = q - vec2((right ? 1.0 : -1.0) * size.x * 0.25, -size.y * 0.04);
    float r = length(from) / size.y;
    float beam = step(0.5, fract(atan(from.y, from.x) / 6.2831853 * 14.0 + age * 0.012)); // 뒤에서 도는 빛살
    float lit = r < 0.20 ? 3.0 : r < 0.34 ? 2.0 : r < 0.52 ? 1.0 : 0.0;
    lit += beam * 0.5;
    vec3 c = right ? mix(vec3(0.17, 0.04, 0.10), vec3(0.62, 0.15, 0.16), lit / 3.5) : mix(vec3(0.07, 0.06, 0.19), vec3(0.20, 0.32, 0.66), lit / 3.5);
    float flash = age < 6.0 ? 0.0 : clamp(1.0 - (age - 6.0) / 4.0, 0.0, 1.0);
    return vec4(mix(c, vec3(1.0, 0.97, 0.88), flash * 0.75), 1.0);
}

vec4 hudPiece(vec4 tex) {
    int kind = hud.x - 1;
    float v = hudValue;
    if (kind == 9) { // 체력이 낮을 때 붉은 가장자리
        vec2 d = hudScreen * hudScreen;
        float edge = 1.0 - (1.0 - d.x * d.x) * (1.0 - d.y * d.y);
        return vec4(0.78, 0.02, 0.02, clamp(edge, 0.0, 1.0) * v * 0.8);
    }
    if (kind == 10) return cutBack(v);
    if (kind == 11) return cutPortrait(hud.y != 0);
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
    float width = size < 10.0 ? DUEL_WIDTH : BAR_WIDTH, end = v * width;
    if (kind == 4) end = slosh((floor(p.y) + 0.5) / size, end, width);
    if (kind == 4 ? floor(p.x) >= end : x > v) return vec4(0.0);
    // 아래쪽 명암. 부드럽게 번지지 않고 픽셀 줄 단위로 두 단계 어두워지며, 어두울수록 자줏빛으로 돈다. 0 = 본색, 1 = 중간(12칸은 3줄, 8칸은 2줄), 2 = 맨 아래(12칸은 2줄, 8칸은 1줄)
    float below = size - floor(p.y);
    bool thin = size < 10.0;
    int shade = below < (thin ? 1.5 : 2.5) ? 2 : below < (thin ? 3.5 : 5.5) ? 1 : 0;
    if (kind == 5) return vec4(shade == 0 ? vec3(0.93, 0.74, 0.22) : shade == 1 ? vec3(0.80, 0.53, 0.19) : vec3(0.60, 0.34, 0.20), 1.0); // 방금 잃은 체력
    if (kind == 6) return vec4(mix(vec3(0.95), vec3(0.68, 0.72, 0.76), y), 1.0);                     // 보호막
    if (kind == 4 && v < 0.995 && floor(p.x) >= end - 1.0) return vec4(shade == 0 ? vec3(0.95, 0.42, 0.34) : shade == 1 ? vec3(0.80, 0.24, 0.24) : vec3(0.60, 0.14, 0.22), 1.0); // 물결 끝의 밝은 테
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
