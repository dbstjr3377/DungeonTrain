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
// 여기서는 몸통과 팔다리의 위치와 방향을 알아내 모델이 들어갈 만큼 넓은 판을 만들고, 모델은 entity.fsh가 그 안에 광선을 쏘아 그린다.
#if defined(ALPHA_CUTOUT) && defined(NO_OVERLAY) && defined(PER_FACE_LIGHTING) && !defined(GLINT)
#define WORN
uniform sampler2D Sampler0;
layout(location = 8) flat out vec4 wornOrigin;   // xyz 부위 원점, w 도트 하나의 크기
layout(location = 9) flat out vec3 wornRight;
layout(location = 10) flat out vec4 wornFront;   // xyz 앞, w 종류: 0 아님, 1 몸통, 2 팔, 3 오른다리, 4 왼다리
layout(location = 11) out vec3 wornPos;
layout(location = 12) flat out int wornCode;

/** 부위를 덮는, 눈을 마주 보는 판의 꼭짓점. */
vec3 wornBoard(vec3 mid, float r, float sx, float sy) {
    mat4 inv = inverse(ModelViewMat);
    vec3 x = inv[0].xyz, y = inv[1].xyz;
    if (ProjMat[3][3] < 0.5) { // 원근. 눈에서 본 구를 다 덮게 키운다
        vec3 d = (inv * vec4(0.0, 0.0, 0.0, 1.0)).xyz - mid;
        float l = length(d);
        vec3 z = d / l;
        x = normalize(cross(y, z));
        y = cross(z, x);
        r *= l / sqrt(max(l * l - r * r, 0.05 * l * l));
    }
    return mid + (x * sx + y * sy) * r;
}

vec3 wornPlace() {
    wornOrigin = vec4(0.0);
    wornRight = vec3(1.0, 0.0, 0.0);
    wornFront = vec4(0.0);
    wornCode = 0;
    if (textureSize(Sampler0, 0).x != 512 || distance(texelFetch(Sampler0, ivec2(0, 0), 0).rgb * 255.0, vec3(215.0, 90.0, 17.0)) > 1.0) return Position;
    const vec3 gone = vec3(1e9);
    ivec3 c = ivec3(round(Color.rgb * 255.0));
    int code = (c.r << 16) | (c.g << 8) | c.b;
    wornCode = code;
    bool legs = (code >> 23) != 0;
    // 몸 크기. 5비트에 0.05씩, 31이면 신발 칸이고 크기는 그 아래에 있다
    int size = (code >> 18) & 31;
    bool boots = size == 31;
    if (boots) size = (code >> 5) & 31;
    float px = 0.9375 / 16.0 * (0.4 + 0.05 * float(size));
    vec2 uv = round(UV0 * vec2(64.0, 32.0));
    bool maxU = (gl_VertexIndex & 3) == 0 || (gl_VertexIndex & 3) == 3;
    bool minV = (gl_VertexIndex & 3) < 2;
    float part = uv.x + (maxU ? -0.5 : 0.5);
    if (part > 16.0 && part < 40.0) { // 몸통. 앞면 하나만 쓴다
        if ((code & (legs ? 0x1FFF : 0x3FF)) == 0 || boots) return gone;
        if (uv.y != (minV ? 20.0 : 32.0) || uv.x != (maxU ? 28.0 : 20.0)) return gone;
        float grow = legs ? 0.5 : 1.0;
        vec3 front = normalize(Normal);
        vec3 right = normalize(cross(front, vec3(0.0, 1.0, 0.0)));
        vec3 up = cross(right, front);
        vec3 neck = Position - px * (front * (2.0 + grow) + right * ((4.0 + grow) * (maxU ? -1.0 : 1.0)) + up * (uv.y < 26.0 ? grow : -12.0 - grow));
        wornOrigin = vec4(neck, px);
        wornRight = right;
        wornFront = vec4(front, 1.0);
        return wornBoard(neck - up * px * 6.0, 18.0 * px, maxU ? 1.0 : -1.0, uv.y < 26.0 ? 1.0 : -1.0);
    }
    if (part < 16.0) { // 다리. 뒷면 하나만 쓴다(앞면은 윗면과 무늬 좌표가 겹쳐 구분이 안 된다)
        if (!boots || (code & 0x7C1F) == 0) return gone;
        bool top = uv.y == 20.0, left = top != minV; // 왼쪽 다리는 거울처럼 뒤집혀 꼭짓점 순서가 반대다
        if (!top && uv.y != 32.0 || uv.x != (maxU ? 16.0 : 12.0)) return gone;
        vec3 front = -normalize(Normal);
        vec3 right = normalize(cross(front, vec3(0.0, 1.0, 0.0)));
        vec3 up = cross(right, front), outward = left ? -right : right;
        vec3 mid = Position + px * (front * 2.9 - outward * (maxU ? 2.9 : -2.9) - up * (top ? 6.9 : -6.9));
        wornOrigin = vec4(mid, px);
        wornRight = outward;
        wornFront = vec4(front, left ? 4.0 : 3.0);
        return wornBoard(mid - up * px * 2.0, 12.0 * px, maxU ? 1.0 : -1.0, top ? 1.0 : -1.0);
    }
    if (legs || (code & 0x7C00) == 0) return gone;
    wornOrigin.w = px;
    wornFront = vec4(normalize(Normal), 2.0);
    return Position + normalize(Normal) * px * 2.0; // 팔은 아무 방향으로나 돌아서 면마다 따로 구한다(entity.fsh). 면을 밀어내 모델이 튀어나올 자리를 만든다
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
