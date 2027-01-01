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

float easeOutSine(float x) { return sin(clamp(x, 0.0, 1.0) * 1.57079633); }

// DungeonTrain: 주무기를 바꿔 드는 움직임. motion은 플러그인 HudOverlay의 CARD_OUT..SLIDE_RIGHT, start는 시작 시각(월드 시간 16틱 안에서).
// 돌려주는 값은 앞자리에서 떨어진 거리(xy)와 투명도(z). 두 장이 서로 비켜 가도록 조금 휘어서 움직인다.
vec3 swapMotion(int motion, float start, int kind, int value) {
    float age = mod(GameTime * 24000.0 - start, 16.0);
    if (age > 12.0) age = 0.0; // 아직 시작 전
    float p = easeOutSine(age / SWAP_TICKS);
    float bow = sin(p * 3.14159265);
    float fade = 1.0;
    if (motion == 4) fade = p;
    if (motion == 5) fade = 1.0 - p;
    if (motion < 4 && kind == 0 && value == 1) fade = clamp(p * 2.0 - 1.0, 0.0, 1.0); // 겹쳐 둔 앞뒤 그림이 동시에 보이지 않게 반씩 나눈다
    if (motion < 4 && kind == 0 && value == 2) fade = clamp(1.0 - p * 2.0, 0.0, 1.0);
    vec2 back = motion < 2 ? vec2(22.0, -20.0) : vec2(14.0, -14.0);
    vec2 at = vec2(0.0);
    if (motion == 0 || motion == 2) at = back * p + vec2(5.0, 5.0) * bow;
    if (motion == 1 || motion == 3) at = back * (1.0 - p) - vec2(12.0, 12.0) * bow;
    if (motion == 6) at.x = 34.0 * (1.0 - p);
    if (motion == 7) at.x = -34.0 * (1.0 - p);
    return vec3(at, fade);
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
    // 초록 80은 결투 상대의 머리. 8x8 그림을 16x16으로 키워 테두리 안으로 내린다.
    // 꼭짓점이 어느 귀퉁이인지는 스킨 좌표(얼굴 8~16, 모자 40~48)로 안다.
    if (c.r == 254 && c.g == 80) {
        hud = ivec2(9, 0);
        vec2 at = floor(UV0 * 8.0 + 0.5);
        pos.x += mod(at.x, 4.0) > 1.5 ? 8.0 : 0.0;
        pos.y += HEAD_DOWN + (at.y > 1.5 ? 8.0 : 0.0);
    }
    // 초록 81은 체력이 낮을 때의 화면 가장자리. 값은 진하기이고, 낮을수록 크게 숨 쉬듯 밝아진다.
    if (c.r == 254 && c.g == 81) {
        hud = ivec2(10, 0);
        float wave = 0.5 + 0.5 * sin(GameTime * 24000.0 * 6.2831853 / 24.0);
        hudValue *= 1.0 - 0.35 * hudValue * wave;
    }
    // 빨강 218~249는 바꿔 드는 중인 조각. 항상 화면 오른쪽 끝 기준이고, 초록의 8은 움직임 번호의 윗자리다.
    if (c.r >= 218 && c.r < 250 && c.g >= 64 && c.g < 80) {
        hud = ivec2((c.g & 7) + 1, c.b);
        int code = c.r - 218;
        vec3 m = swapMotion((code >> 3) + ((c.g & 8) >> 1), float((code & 7) * 2), c.g & 7, c.b);
        float width = 2.0 / ProjMat[0][0];
        pos.x += width - floor(width * 0.5) + m.x;
        pos.y += m.y;
        hudFade = m.z;
    }
    if (hud.x == 3) { // 반짝임은 시작 시각(월드 시간 240틱 안에서)을 받는다
        float age = mod(GameTime * 24000.0 - float(c.b), 240.0);
        hudValue = age > 200.0 ? 0.0 : min(age / FLASH_TICKS, 1.0);
    }
#endif
    gl_Position = ProjMat * (ModelViewMat * vec4(pos, 1.0) + shift);
#ifdef IS_GUI
    hudScreen = gl_Position.xy / gl_Position.w; // DungeonTrain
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
