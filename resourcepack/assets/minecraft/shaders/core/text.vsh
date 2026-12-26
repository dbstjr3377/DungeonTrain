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
// DungeonTrain: x = 종류 + 1(0이면 보통 글자), y = 값(0~255)
layout(location = 4) flat out ivec2 hud;
layout(location = 5) flat out float hudFade;

#include <minecraft:globals.glsl>

const float SWAP_TICKS = 6.0;
const float HEAD_DOWN = 13.0;

// DungeonTrain: 주무기를 바꿔 드는 움직임. motion은 플러그인 HudOverlay의 CARD_OUT..SLIDE_RIGHT, start는 시작 시각(월드 시간 16틱 안에서).
// 돌려주는 값은 앞자리에서 떨어진 거리(xy)와 투명도(z). 두 장이 서로 비켜 가도록 조금 휘어서 움직인다.
vec3 swapMotion(int motion, float start, int kind, int value) {
    float age = mod(GameTime * 24000.0 - start, 16.0);
    if (age > 12.0) age = 0.0; // 아직 시작 전
    float p = smoothstep(0.0, 1.0, age / SWAP_TICKS);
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
#endif

void main() {
    vec3 pos = Position;
#ifdef IS_GUI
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
    // 초록 80은 결투 상대의 머리. 8x8 그림을 16x16으로 키워 테두리 안으로 내린다.
    // 꼭짓점이 어느 귀퉁이인지는 스킨 좌표(얼굴 8~16, 모자 40~48)로 안다.
    if (c.r == 254 && c.g == 80) {
        hud = ivec2(9, 0);
        vec2 at = floor(UV0 * 8.0 + 0.5);
        pos.x += mod(at.x, 4.0) > 1.5 ? 8.0 : 0.0;
        pos.y += HEAD_DOWN + (at.y > 1.5 ? 8.0 : 0.0);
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
#endif
    gl_Position = ProjMat * ModelViewMat * vec4(pos, 1.0);

#if !defined(IS_GUI) && !defined(IS_SEE_THROUGH)
    sphericalVertexDistance = fog_spherical_distance(Position);
    cylindricalVertexDistance = fog_cylindrical_distance(Position);
    vertexColor = Color * sample_lightmap(Sampler2, UV2);
#else
    vertexColor = Color;
#endif
    texCoord0 = UV0;
}
