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
#endif

void main() {
    vec3 pos = Position;
#ifdef IS_GUI
    // DungeonTrain: 빨강 250~254, 초록 64~79인 글자는 HUD 조각이다.
    // 빨강은 위로 올리는 정도(254 = 그대로, 253과 252 = 버프 윗줄, 251 = 보조무기 카드, 250 = 보조무기 스킬), 초록의 8은 화면 오른쪽 끝 기준이라는 뜻.
    ivec3 c = ivec3(Color.rgb * 255.0 + 0.5);
    hud = ivec2(0);
    if (c.r >= 250 && c.r <= 254 && c.g >= 64 && c.g < 80) {
        hud = ivec2((c.g & 7) + 1, c.b);
        pos.y -= c.r == 251 ? 20.0 : c.r == 250 ? 14.0 : float(254 - c.r) * 19.0;
        if ((c.g & 8) != 0) {
            float width = 2.0 / ProjMat[0][0];
            pos.x += width - floor(width * 0.5);
        }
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
