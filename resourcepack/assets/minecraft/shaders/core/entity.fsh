#version 330
#extension GL_ARB_separate_shader_objects : require

// 바닐라 26.3 core/entity.fsh에 피격 깜빡임만 더한 것. "DungeonTrain" 표시가 있는 부분이 추가분이다.

#ifdef GLINT
#include <minecraft:globals.glsl>
#endif
#include <minecraft:fog.glsl>
#include <minecraft:dynamictransforms.glsl>
#include <minecraft:oit.glsl>

uniform sampler2D Sampler0;

#ifdef DISSOLVE
uniform sampler2D DissolveMaskSampler;
#endif

#ifdef GLINT
uniform sampler2D GlintSampler;
#endif

layout(location = 0) in float sphericalVertexDistance;
layout(location = 1) in float cylindricalVertexDistance;
#ifdef PER_FACE_LIGHTING
layout(location = 2) in vec4 vertexPerFaceColorBack;
layout(location = 3) in vec4 vertexPerFaceColorFront;
#else
layout(location = 2) in vec4 vertexColor;
#endif

#ifndef EMISSIVE
layout(location = 4) in vec4 lightMapColor;
#endif

#ifndef NO_OVERLAY
layout(location = 5) in vec4 overlayColor;
#endif

layout(location = 6) in vec2 texCoord0;
#ifdef GLINT
layout(location = 7) in vec2 texCoordGlint;
#endif

#ifndef OIT_ALPHA_ONLY
layout(location = 0) out vec4 fragColor;
#endif

vec4 calculateFinalColor(vec4 color) {
    #ifndef NO_OVERLAY
    // DungeonTrain: 맞았을 때 바닐라의 빨간 덧칠은 하지 않는다. 깜빡임이 대신한다
    if (overlayColor.r < 0.9 || overlayColor.g > 0.1) color.rgb = mix(overlayColor.rgb, color.rgb, overlayColor.a);
    #endif

    #ifndef EMISSIVE
    color *= lightMapColor;
    #endif

    #ifdef GLINT
    vec4 glintColor = GlintAlpha * texture(GlintSampler, texCoordGlint);
    // Matches BlendFuntion.GLINT
    color.rgb += glintColor.rgb * glintColor.rgb;
    #endif

    #ifdef OIT_ACCUMULATE
    color = sampleColorForAccumulation(color);
    vec4 fogColor = vec4(FogColor.rgb * color.a, FogColor.a);
    #else
    vec4 fogColor = FogColor;
    #endif

    return apply_fog(color, sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, fogColor);
}

void main() {
    vec4 color = texture(Sampler0, texCoord0);

    #ifdef OIT_ADDITIVE
    color.a = min(0.99, color.a);
    #endif

    #ifdef ALPHA_CUTOUT
    if (color.a < ALPHA_CUTOUT) {
        discard;
    }
    #endif

    #ifdef PER_FACE_LIGHTING
    vec4 faceVertexColor = gl_FrontFacing ? vertexPerFaceColorFront : vertexPerFaceColorBack;
    #else
    vec4 faceVertexColor = vertexColor;
    #endif

    #ifdef DISSOLVE
    if (faceVertexColor.a < texture(DissolveMaskSampler, texCoord0).a) {
        discard;
    }
    // The dissolve effect entirely replaces translucency
    faceVertexColor.a = 1.0;
    #endif

    // DungeonTrain: 피격 깜빡임. 서버가 짧게 켜는 두 가지 표시를 단색으로 칠한다
    #ifndef GLINT
    // 같은 팀에게 반투명하게 보이는 투명 상태의 몸(알파 38/255) -> 불투명한 흰색
    #ifndef NO_OVERLAY
    bool flashBody = abs(faceVertexColor.a * 255.0 - 38.0) < 0.6 && color.a > 0.1;
    #else
    bool flashBody = false;
    #endif
    // 깜빡임 옷(equipment/flash, 텍스처 알파 251/255) -> 염색한 색 그대로
    bool flashSuit = abs(color.a * 255.0 - 251.0) < 0.4;
    if (flashBody || flashSuit) {
        #ifdef OIT_ALPHA_ONLY
        executeAlphaOnlyPhase(gl_FragCoord.z, 0.99);
        #else
        float shade = clamp(max(faceVertexColor.r, max(faceVertexColor.g, faceVertexColor.b)), 0.001, 1.0);
        vec3 tint = flashBody ? vec3(1.0) : faceVertexColor.rgb / shade;
        color = vec4(tint * mix(0.85, 1.0, shade), 1.0);
        #ifdef OIT_ACCUMULATE
        color = sampleColorForAccumulation(vec4(color.rgb, 0.99));
        #endif
        fragColor = color;
        #endif
        return;
    }
    #endif

    color *= faceVertexColor * ColorModulator;

    #ifdef GLINT
    color.a = max(color.a, GlintAlpha);
    #endif

    #ifdef OIT_ALPHA_ONLY
    executeAlphaOnlyPhase(gl_FragCoord.z, color.a);
    #else
    fragColor = calculateFinalColor(color);
    #endif
}
