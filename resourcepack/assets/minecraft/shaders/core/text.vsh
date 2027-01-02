#version 330
#extension GL_ARB_separate_shader_objects : require

// 바닐라 26.3 core/text.vsh에 HUD 처리만 더한 것. "DungeonTrain" 표시가 있는 부분이 추가분이다.

#if !defined(IS_GUI) && !defined(IS_SEE_THROUGH)
#include <minecraft:fog.glsl>
#include <minecraft:sample_lightmap.glsl>
#endif

#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>

layout(location = 0) in vec3 Position;
layout(location = 1) in vec4 Color;
layout(location = 2) in vec2 UV0;
#if !defined(IS_GUI) && !defined(IS_SEE_THROUGH)
layout(location = 3) in ivec2 UV2;
#endif

#if !defined(IS_GUI) && !defined(IS_SEE_THROUGH)
uniform sampler2D Sampler2;
layout(location = 0) out float sphericalVertexDistance;
layout(location = 1) out float cylindricalVertexDistance;
#endif

layout(location = 2) out vec4 vertexColor;
layout(location = 3) out vec2 texCoord0;
#ifdef IS_GUI
// DungeonTrain: x = 종류 + 1(0이면 보통 글자), y = 색에 담긴 값(0~255). hudValue는 그릴 때 쓰는 값(0~1)
layout(location = 4) flat out ivec2 hud;
layout(location = 5) flat out float hudFade;
layout(location = 6) flat out float hudValue;
layout(location = 7) out vec2 hudScreen; // 화면 위치(-1~1)

#include <minecraft:globals.glsl>

const float SWAP_TICKS = 6.0;
const float HEAD_DOWN = 13.0;
const float FLASH_TICKS = 9.0;
const float TRAIL_WAIT = 2.0, TRAIL_TICKS = 4.0;

// DungeonTrain: 결투 전 컷씬(engine/Versus). 시각은 모두 시작한 뒤의 틱
const float CUT_HIT = 6.0, CUT_OUT = 34.0;

float easeOutSine(float x) { return sin(clamp(x, 0.0, 1.0) * 1.57079633); }

// DungeonTrain: 주무기를 바꿔 드는 움직임. motion은 플러그인 HudOverlay의 CARD_OUT..SKILL_IN, start는 시작 시각(월드 시간 16틱 안에서).
// 돌려주는 값은 앞자리에서 떨어진 거리(xy)와 투명도(z). 두 장이 서로 비켜 가도록 조금 휘어서 움직인다.
vec3 swapMotion(int motion, float start, int kind, int value) {
    float age = mod(GameTime * 24000.0 - start, 16.0);
    if (age > 12.0) age = 0.0; // 아직 시작 전
    float p = easeOutSine(age / SWAP_TICKS);
    float bow = sin(p * 3.14159265);
    float fade = 1.0;
    if (kind == 0 && value == 1) fade = clamp(p * 2.0 - 1.0, 0.0, 1.0); // 겹쳐 둔 앞뒤 그림이 동시에 보이지 않게 반씩 나눈다
    if (kind == 0 && value == 2) fade = clamp(1.0 - p * 2.0, 0.0, 1.0);
    vec2 back = motion < 2 ? vec2(22.0, -20.0) : vec2(14.0, -14.0);
    vec2 at = vec2(0.0);
    if (motion == 0 || motion == 2) at = back * p + vec2(5.0, 5.0) * bow;
    if (motion == 1 || motion == 3) at = back * (1.0 - p) - vec2(12.0, 12.0) * bow;
    return vec3(at, fade);
}

// DungeonTrain: 컷씬에서 한쪽(dir -1 왼쪽, 1 오른쪽)이 가운데에서 떨어진 거리. 빠르게 들어와 조금 지나쳤다가 멈추고, 천천히 다가가다가 나간다.
float cutSide(float age, float dir, float width) {
    float t = clamp(age / CUT_HIT, 0.0, 1.0) - 1.0;
    float enter = 1.0 + 2.2 * t * t * t + 1.2 * t * t;
    float leave = clamp((age - CUT_OUT) / 5.0, 0.0, 1.0);
    return dir * (width * 0.25 + (1.0 - enter) * width * 0.6 + leave * leave * width * 0.7 + 8.0 - age * 0.4);
}

// 부딪힌 순간의 흔들림
vec2 cutShake(float age) {
    float s = clamp(1.0 - (age - CUT_HIT) / 5.0, 0.0, 1.0) * step(CUT_HIT, age);
    return vec2(sin(age * 5.1), cos(age * 6.7)) * s * 7.0;
}
#else
// DungeonTrain: 튀어 오르는 피해 숫자. 서버는 색에 시작 시각과 방향만 담아 한 번 보내고 여기서 매 프레임 움직인다(engine/DamageTextStyle.moving).
#include <minecraft:globals.glsl>

const float DAMAGE_LIFE = 16.0, DAMAGE_TOP = 0.55, DAMAGE_FADE = 0.35; // 0.8초, 가장 높은 때와 투명해지기 시작하는 때(비율)
const vec2 DAMAGE_JUMP = vec2(0.8, 1.0); // 옆으로, 위로 가는 거리(블록)
const vec3 DAMAGE[11] = vec3[11](vec3(232.0, 106.0, 106.0), vec3(255.0, 219.0, 59.0), vec3(255.0, 176.0, 18.0), vec3(255.0), vec3(240.0, 199.0, 102.0),
        vec3(213.0, 222.0, 232.0), vec3(255.0, 145.0, 54.0), vec3(99.0, 214.0, 75.0), vec3(196.0, 32.0, 47.0), vec3(140.0, 134.0, 255.0), vec3(124.0, 217.0, 255.0));
#endif

void main() {
    vec3 pos = Position;
    vec4 tint = Color;
    vec4 shift = vec4(0.0);
#ifndef IS_GUI
    ivec3 mark = ivec3(Color.rgb * 255.0 + 0.5);
    if (mark.r == 215 && (mark.g >> 5) == 5 && (mark.g & 15) < 11) {
        float age = mod(GameTime * 24000.0 - float(mark.b), 250.0); // 24000의 약수여야 한다
        if (age > 200.0) age = 0.0; // 아직 시작 전
        float p = min(age / DAMAGE_LIFE, 1.0), arc = (p - DAMAGE_TOP) / DAMAGE_TOP;
        shift.xy = DAMAGE_JUMP * vec2((mark.g & 16) != 0 ? p : -p, 1.0 - arc * arc); // 화면 기준 오른쪽과 위
        tint = vec4(DAMAGE[mark.g & 15] / 255.0, Color.a * (1.0 - max(0.0, (p - DAMAGE_FADE) / (1.0 - DAMAGE_FADE))));
    }
#else
    // DungeonTrain: 빨강 250~254, 초록 64~79인 글자는 HUD 조각이다.
    // 빨강은 위로 올리는 정도(254 = 그대로, 253과 252 = 버프 윗줄, 251 = 보조무기 카드, 250 = 보조무기 스킬), 초록의 8은 화면 오른쪽 끝 기준이라는 뜻.
    ivec3 c = ivec3(Color.rgb * 255.0 + 0.5);
    hud = ivec2(0);
    hudFade = 1.0;
    if (c.r >= 250 && c.r <= 254 && c.g >= 64 && c.g < 80) {
        hud = ivec2((c.g & 7) + 1, c.b);
        pos.y -= c.r == 251 ? 20.0 : c.r == 250 ? 14.0 : float(254 - c.r) * 19.0;
        if ((c.g & 8) != 0) {
            float width = 2.0 / ProjMat[0][0];
            pos.x += width - floor(width * 0.5);
        }
    }
    hudValue = float(c.b) / 255.0;
    // 초록 96~111은 80~95와 같고, 디버프 칸에 있는 자체 쿨타임이라는 뜻이다(스킬처럼 밝아지지만 자리는 화면 가운데 기준).
    // 빨강 186~249, 초록 80~95는 18비트 값으로 매 프레임 움직이는 조각. 위치는 옮기지 않는다.
    if (c.r >= 186 && c.r < 250 && c.g >= 80 && c.g < 112) {
        bool block = c.g >= 96;
        int code = ((c.r - 186) << 12) | (((c.g - 80) & 15) << 8) | c.b;
        float now = GameTime * 24000.0;
        if ((code >> 17) == 0) { // 원형 쿨타임: 버프인지 1, 끝나는 시각 / 2 (960틱 안에서) 9, 전체 시간 7비트
            float total = 10.0 * pow(96.0, float(code & 127) / 127.0);
            float left = mod(float((code >> 7) & 511) * 2.0 - now, 960.0);
            if (left > total * 1.1 + 40.0) left = 0.0; // 이미 끝났다
            hudValue = clamp(left / total, 0.0, 1.0);
            bool buff = ((code >> 16) & 1) == 1;
            hud = ivec2(buff ? 4 : 2, 0);
            if (!buff && !block) { // 스킬은 화면 오른쪽 끝 기준
                float width = 2.0 / ProjMat[0][0];
                pos.x += width - floor(width * 0.5);
            }
        } else { // 노란 막대: 시작 비율 8, 끝 비율 5, 시작 시각(16틱 안에서) 4비트
            float age = mod(now - float(code & 15), 16.0);
            if (age > 12.0) age = 0.0;
            hudValue = mix(float((code >> 9) & 255) / 255.0, float((code >> 4) & 31) / 31.0, easeOutSine((age - TRAIL_WAIT) / TRAIL_TICKS));
            hud = ivec2(6, 0);
        }
    }
    // 초록 80은 결투 상대의 머리. 8x8 그림을 16x16으로 키워 테두리 안으로 내린다. 값은 더 내리는 정도(아랫줄 막대).
    // 꼭짓점이 어느 귀퉁이인지는 스킨 좌표(얼굴 8~16, 모자 40~48)로 안다.
    if (c.r == 254 && c.g == 80) {
        hud = ivec2(9, 0);
        vec2 at = floor(UV0 * 8.0 + 0.5);
        pos.x += mod(at.x, 4.0) > 1.5 ? 8.0 : 0.0;
        pos.y += HEAD_DOWN + float(c.b) + (at.y > 1.5 ? 8.0 : 0.0);
    }
    // 초록 81은 체력이 낮을 때의 화면 가장자리. 값은 진하기이고, 낮을수록 크게 숨 쉬듯 밝아진다.
    if (c.r == 254 && c.g == 81) {
        hud = ivec2(10, 0);
        float wave = 0.5 + 0.5 * sin(GameTime * 24000.0 * 6.2831853 / 24.0);
        hudValue *= 1.0 - 0.35 * hudValue * wave;
    }
    // 빨강 218~249는 바꿔 드는 중인 조각. 항상 화면 오른쪽 끝 기준이다.
    if (c.r >= 218 && c.r < 250 && c.g >= 64 && c.g < 80) {
        hud = ivec2((c.g & 7) + 1, c.b);
        int code = c.r - 218;
        vec3 m = swapMotion(code >> 3, float((code & 7) * 2), c.g & 7, c.b);
        float width = 2.0 / ProjMat[0][0];
        pos.x += width - floor(width * 0.5) + m.x;
        pos.y += m.y;
        hudFade = m.z;
    }
    // 초록 82와 96 이상은 결투 전 컷씬. 파랑은 시작 시각(월드 시간 240틱 안에서)이고 자리는 화면 크기에 맞춰 여기서 정한다.
    vec2 cutAt = vec2(0.0);
    bool cut = c.r == 254 && (c.g == 82 || c.g >= 96 && c.g <= 128);
    if (cut) {
        vec2 screen = vec2(2.0 / ProjMat[0][0], abs(2.0 / ProjMat[1][1]));
        vec2 mid = floor(screen * 0.5);
        float age = mod(GameTime * 24000.0 - float(c.b), 240.0);
        if (age > 200.0) age = 0.0;
        float dir = (c.g & 8) != 0 ? 1.0 : -1.0;
        float unit = max(3.0, floor(screen.y / 36.0)); // 스킨 한 칸의 크기
        float plate = floor(screen.y * 0.24);          // 이름 띠의 윗변(가운데에서 아래로)
        hudValue = age;
        hud = ivec2(1, 0);
        if (c.g == 82) { // 배경
            hud = ivec2(11, int(screen.y) * 8192 + int(screen.x));
            cutAt = pos.xy - mid;
        } else if (c.g < 112) { // 상반신. 얼굴 사각형을 18x21칸으로 키우고 모자 사각형은 버린다
            vec2 at = floor(UV0 * 8.0 + 0.5);
            vec2 corner = at - vec2(at.x >= 5.0 ? 5.0 : 1.0, 1.0);
            hud = ivec2(12, c.g & 8);
            cutAt = corner * vec2(18.0, 21.0) - 1.0;
            vec2 to = mid + vec2(cutSide(age, dir, screen.x) + float((c.g & 7) - 2) * 5.0 * unit, plate) + cutShake(age);
            pos.xy = at.x >= 5.0 ? vec2(-9999.0) : to + (corner - vec2(0.5, 1.0)) * vec2(18.0, 21.0) * unit;
        } else if (c.g < 128) { // 이름. 부제목 글자는 가운데에서 10칸 아래부터 두 배 크기로 놓인다
            pos.xy += vec2(cutSide(age, dir, screen.x), plate + floor(screen.y * 0.055) - 18.0);
        } else { // VS. 크게 나타났다가 제 크기로 박힌다
            int id = gl_VertexIndex & 3; // 오른쪽 아래, 오른쪽 위, 왼쪽 위, 왼쪽 아래
            vec2 corner = vec2(id >= 2 ? 0.0 : 1.0, id == 1 || id == 2 ? 0.0 : 1.0);
            float pop = clamp((age - CUT_HIT + 2.0) / 3.0, 0.0, 1.0);
            float scale = max(2.0, floor(screen.y / 72.0)) * mix(4.0, 1.0, pop * pop);
            hudFade = step(0.01, pop) * step(age, CUT_OUT + 1.0);
            pos.xy = mid + vec2(0.0, -screen.y * 0.04) + cutShake(age) + (corner - 0.5) * vec2(24.0, 20.0) * scale;
        }
    }
    if (hud.x == 3) { // 반짝임은 시작 시각(월드 시간 240틱 안에서)을 받는다
        float age = mod(GameTime * 24000.0 - float(c.b), 240.0);
        hudValue = age > 200.0 ? 0.0 : min(age / FLASH_TICKS, 1.0);
    }
#endif
    gl_Position = ProjMat * (ModelViewMat * vec4(pos, 1.0) + shift);
#ifdef IS_GUI
    hudScreen = cut ? cutAt : gl_Position.xy / gl_Position.w; // DungeonTrain
#endif

#if !defined(IS_GUI) && !defined(IS_SEE_THROUGH)
    sphericalVertexDistance = fog_spherical_distance(Position);
    cylindricalVertexDistance = fog_cylindrical_distance(Position);
    vertexColor = tint * sample_lightmap(Sampler2, UV2);
#else
    vertexColor = tint;
#endif
    texCoord0 = UV0;
}
