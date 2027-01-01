#version 330
#extension GL_ARB_separate_shader_objects : require

// 바닐라 26.3 core/entity.vsh에 낀 장신구만 더한 것. "DungeonTrain" 표시가 있는 부분이 추가분이다.

#if defined(PER_FACE_LIGHTING) || !defined(NO_CARDINAL_LIGHTING)
#include <minecraft:light.glsl>
#endif
#include <minecraft:fog.glsl>
#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>
#include <minecraft:sample_lightmap.glsl>

layout(location = 0) in vec3 Position;
layout(location = 1) in vec4 Color;
layout(location = 2) in vec2 UV0;
layout(location = 3) in ivec2 UV1;
layout(location = 4) in ivec2 UV2;
layout(location = 5) in vec3 Normal;

#if !defined(NO_OVERLAY) && !defined(OIT_ALPHA_ONLY)
uniform sampler2D Sampler1;
#endif

#if !defined(EMISSIVE) && !defined(OIT_ALPHA_ONLY)
uniform sampler2D Sampler2;
#endif

layout(location = 0) out float sphericalVertexDistance;
layout(location = 1) out float cylindricalVertexDistance;

#ifdef PER_FACE_LIGHTING
layout(location = 2) out vec4 vertexPerFaceColorBack;
layout(location = 3) out vec4 vertexPerFaceColorFront;
#else
layout(location = 2) out vec4 vertexColor;
#endif

#ifndef EMISSIVE
layout(location = 4) out vec4 lightMapColor;
#endif

#ifndef NO_OVERLAY
layout(location = 5) out vec4 overlayColor;
#endif

layout(location = 6) out vec2 texCoord0;
#ifdef GLINT
layout(location = 7) out vec2 texCoordGlint;
#endif

// DungeonTrain: 낀 장신구. 텍스처가 worn_models(가로 512, 첫 점이 표시)인 갑옷은 그림이 아니라 3D 모델 목록이다(gen_worn.py, engine/Worn).
// 몸통, 팔, 다리마다 바깥 옆면 하나를 모델이 들어갈 만큼 넓은 판으로 키우고, 모델은 entity.fsh가 그 안에 광선을 쏘아 그린다.
// 꼭짓점 번호는 시작이 그때그때 달라서 쓰지 않는다. 옆면의 무늬 좌표만 가진 꼭짓점은 ok가 1이고, 다른 면은 일부만 1이라 entity.fsh가 버린다.
#if defined(ALPHA_CUTOUT) && defined(NO_OVERLAY) && defined(PER_FACE_LIGHTING) && !defined(GLINT)
#define WORN
uniform sampler2D Sampler0;
layout(location = 8) flat out vec4 wornSide;  // xyz 옆면이 보는 쪽(바깥), w 도트 하나의 크기
layout(location = 9) flat out ivec2 wornCode; // 번호, 부위(0 장신구가 아님, 1 몸통, 2 팔, 3 다리)
layout(location = 10) out vec3 wornPos;       // 판 위의 자리
layout(location = 11) out vec3 wornReal;      // 원래 옆면 위의 자리
layout(location = 12) out vec3 wornUv;        // 옆면 안의 좌표(0~1), ok

vec3 wornPlace() {
    wornSide = vec4(normalize(Normal), 0.0);
    wornCode = ivec2(0);
    wornReal = Position;
    wornUv = vec3(0.0);
    if (textureSize(Sampler0, 0).x != 512 || distance(texelFetch(Sampler0, ivec2(0, 0), 0).rgb * 255.0, vec3(215.0, 90.0, 17.0)) > 1.0) return Position;
    ivec3 c = ivec3(round(Color.rgb * 255.0));
    int code = (c.r << 16) | (c.g << 8) | c.b;
    bool legs = (code >> 23) != 0;
    // 몸 크기. 5비트에 0.05씩, 31이면 신발 칸이고 크기는 그 아래에 있다
    int size = (code >> 18) & 31;
    bool boots = size == 31;
    if (boots) size = (code >> 5) & 31;
    float px = 0.9375 / 16.0 * (0.4 + 0.05 * float(size));
    wornSide.w = px;
    ivec2 uv = ivec2(round(UV0 * vec2(64.0, 32.0)));
    int part = uv.x == 16 || uv.x == 20 ? 1 : uv.x == 40 || uv.x == 44 ? 2 : 3;
    wornCode = ivec2(code, part);
    bool mine = part == 1 ? !boots && (code & (legs ? 0x1FFF : 0x3FF)) != 0 : part == 2 ? !legs && (code & 0x7C00) != 0 : boots && (code & 0x7C1F) != 0;
    if (!mine || part == 3 && uv.x != 0 && uv.x != 4 || uv.y != 20 && uv.y != 32) return Position;
    vec2 at = vec2(uv.x == 20 || uv.x == 44 || uv.x == 4 ? 1.0 : 0.0, uv.y == 32 ? 1.0 : 0.0);
    wornUv = vec3(at, 1.0);

    vec3 mid = Position - wornSide.xyz * px * (part == 1 ? 5.0 : 3.0);
    float r = (part == 1 ? 21.0 : 15.0) * px;
    mat4 inv = inverse(ModelViewMat);
    vec3 x = inv[0].xyz, y = inv[1].xyz;
    if (ProjMat[3][3] < 0.5) { // 원근. 가까울수록 넓게 보이므로 그만큼 더 키운다
        vec3 d = (inv * vec4(0.0, 0.0, 0.0, 1.0)).xyz - mid;
        float l = length(d);
        x = normalize(cross(y, d / l));
        y = cross(d / l, x);
        r *= l / sqrt(max(l * l - r * r, 0.05 * l * l));
    }
    return mid + (x * (at.x * 2.0 - 1.0) + y * (1.0 - at.y * 2.0)) * r;
}
#endif

void main() {
#ifdef WORN
    vec3 at = wornPlace();
    wornPos = at;
    gl_Position = ProjMat * ModelViewMat * vec4(at, 1.0);
#else
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
#endif

    sphericalVertexDistance = fog_spherical_distance(Position);
    cylindricalVertexDistance = fog_cylindrical_distance(Position);

#ifdef PER_FACE_LIGHTING
    vec2 light = minecraft_compute_light(Light0_Direction, Light1_Direction, Normal);
    vertexPerFaceColorBack = minecraft_mix_light_separate(-light, Color);
    vertexPerFaceColorFront = minecraft_mix_light_separate(light, Color);
#elif defined(NO_CARDINAL_LIGHTING)
    vertexColor = Color;
#else
    vertexColor = minecraft_mix_light(Light0_Direction, Light1_Direction, Normal, Color);
#endif

#if !defined(EMISSIVE) && !defined(OIT_ALPHA_ONLY)
    lightMapColor = sample_lightmap(Sampler2, UV2);
#endif

#if !defined(NO_OVERLAY) && !defined(OIT_ALPHA_ONLY)
    overlayColor = texelFetch(Sampler1, UV1, 0);
#endif

    texCoord0 = UV0;

#ifdef APPLY_TEXTURE_MATRIX
    texCoord0 = (TextureMat * vec4(UV0, 0.0, 1.0)).xy;
#endif

#ifdef GLINT
    texCoordGlint = (TextureMat * vec4(UV0, 0.0, 1.0)).xy;
#endif
}
