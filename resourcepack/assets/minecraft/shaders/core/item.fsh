#version 330
#extension GL_ARB_separate_shader_objects : require

// 바닐라 26.3 core/item.fsh에 단색 칠하기를 더한 것. "DungeonTrain" 표시가 있는 부분이 추가분이다.

#include <minecraft:globals.glsl>
#include <minecraft:fog.glsl>
#include <minecraft:dynamictransforms.glsl>
#include <minecraft:oit.glsl>

uniform sampler2D Sampler0;

#ifdef GLINT
uniform sampler2D GlintSampler;
#endif

#ifndef OIT_ALPHA_ONLY
layout(location = 0) in float sphericalVertexDistance;
layout(location = 1) in float cylindricalVertexDistance;
#endif
layout(location = 2) in vec4 vertexColor;
#ifndef OIT_ALPHA_ONLY
layout(location = 3) in vec4 lightMapColor;
layout(location = 4) in vec4 overlayColor;
#endif
layout(location = 5) in vec2 texCoord0;
#ifdef GLINT
layout(location = 6) in vec2 texCoordGlint;
#endif

#ifndef OIT_ALPHA_ONLY
layout(location = 0) out vec4 fragColor;
#endif

#ifndef OIT_ALPHA_ONLY
vec4 calculateFinalColor(vec4 color) {
    color.rgb = mix(overlayColor.rgb, color.rgb, overlayColor.a);
    color *= lightMapColor;

    #ifdef GLINT
    vec4 glintColor = GlintAlpha * texture(GlintSampler, texCoordGlint);// Glint color modulator?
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
#endif

void main() {
    vec4 color = texture(Sampler0, texCoord0);
    #ifdef ALPHA_CUTOUT
    if (color.a < ALPHA_CUTOUT) {
        discard;
    }
    #endif

    // DungeonTrain: 텍스처 알파가 251/255인 곳은 면의 방향과 빛에 상관없이 그 색 그대로 칠한다
    #ifndef GLINT
    if (abs(color.a * 255.0 - 251.0) < 0.4) {
        #ifdef OIT_ALPHA_ONLY
        executeAlphaOnlyPhase(gl_FragCoord.z, 0.99);
        #else
        color.a = 1.0;
        #ifdef OIT_ACCUMULATE
        color = sampleColorForAccumulation(vec4(color.rgb, 0.99));
        #endif
        fragColor = color;
        #endif
        return;
    }
    #endif

    // DungeonTrain: 알파 240~249는 빨강으로 번쩍인 지 몇 틱째인지. 0.5초에 걸쳐 easeInOutCubic으로 원래 그림이 드러난다(tools/gen_tooth.py)
    float red = 0.0;
    #ifndef GLINT
    float stamp = color.a * 255.0;
    if (stamp > 239.6 && stamp < 249.4) {
        float p = (round(stamp) - 240.0 + fract(GameTime * 24000.0)) / 10.0;
        red = 1.0 - (p < 0.5 ? 4.0 * p * p * p : 1.0 - pow(2.0 - 2.0 * p, 3.0) * 0.5);
        color.a = 1.0;
    }
    #endif

    color *= vertexColor * ColorModulator;

    #ifdef GLINT
    color.a = max(color.a, GlintAlpha);
    #endif

    #ifdef OIT_ALPHA_ONLY
    executeAlphaOnlyPhase(gl_FragCoord.z, color.a);
    #else
    fragColor = calculateFinalColor(color);
    fragColor.rgb = mix(fragColor.rgb, vec3(0.92, 0.16, 0.11), red); // DungeonTrain
    #endif
}
