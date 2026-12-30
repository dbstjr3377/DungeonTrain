#version 330
#extension GL_ARB_separate_shader_objects : require

// 바닐라 26.3 core/entity.fsh에 피격 깜빡임과 낀 장신구를 더한 것. "DungeonTrain" 표시가 있는 부분이 추가분이다.

#ifdef GLINT
#include <minecraft:globals.glsl>
#endif
#if defined(ALPHA_CUTOUT) && defined(NO_OVERLAY) && defined(PER_FACE_LIGHTING) && !defined(GLINT)
#include <minecraft:light.glsl>
#include <minecraft:projection.glsl>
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

// DungeonTrain: 낀 장신구의 3D 모델. entity.vsh의 설명을 볼 것
#if defined(ALPHA_CUTOUT) && defined(NO_OVERLAY) && defined(PER_FACE_LIGHTING) && !defined(GLINT)
#define WORN
layout(location = 8) flat in vec4 wornOrigin;
layout(location = 9) flat in vec3 wornRight;
layout(location = 10) flat in vec4 wornFront;
layout(location = 11) in vec3 wornPos;
layout(location = 12) flat in int wornCode;

// worn_models의 점을 한 줄로 이어 읽는다. 점 하나에 바이트 세 개
vec3 wornByte(int at) { return round(texelFetch(Sampler0, ivec2(at & 511, at >> 9), 0).rgb * 255.0); }

vec3 wornPair(int at, float unit) { return ((wornByte(at) * 256.0 + wornByte(at + 1)) / 65535.0 * 2.0 - 1.0) * unit; }

int wornInt(int at) {
    ivec3 b = ivec3(wornByte(at));
    return (b.r << 16) | (b.g << 8) | b.b;
}

vec3 wornTurn(vec4 q, vec3 v) { return v + 2.0 * cross(q.xyz, cross(q.xyz, v) + q.w * v); }

/**
 * 모델 하나와 광선이 만나는 가장 가까운 곳. 큐브들은 묶음(종류 2)으로 나뉘어 있고, 묶음을 빗나간 광선은 그 안의 큐브를 통째로 건너뛴다.
 * 그래서 큐브가 많아져도 거의 느려지지 않는다. 형식은 gen_worn.py의 encode에 있다.
 */
void wornModel(int model, vec3 ro, vec3 rd, inout float best, inout vec3 normal, inout vec3 color) {
    int at = wornInt(512 + model), end = wornInt(1024 + model);
    for (int guard = 0; at < end && guard < 4096; guard++) {
        ivec3 head = ivec3(wornByte(at));
        int len = (head.g << 8) | head.b;
        vec3 c = wornPair(at + 1, 32.0), h = wornPair(at + 3, 32.0);
        vec4 q = vec4(0.0, 0.0, 0.0, 1.0);
        if (head.r != 2) {
            vec3 w = wornByte(at + 7);
            q = vec4(wornPair(at + 5, 1.0), (w.r * 256.0 + w.g) / 65535.0 * 2.0 - 1.0);
        }
        vec4 back = vec4(-q.xyz, q.w);
        vec3 o = wornTurn(back, ro - c), d = wornTurn(back, rd);
        d = mix(d, vec3(1e-6), lessThan(abs(d), vec3(1e-6)));
        vec3 a = (-h - o) / d, b = (h - o) / d, near = min(a, b), far = max(a, b);
        float t = max(max(near.x, near.y), near.z);
        bool hit = t <= min(min(far.x, far.y), far.z) && t < best;
        if (head.r == 2) {
            at += hit ? 5 : len;
            continue;
        }
        int box = at;
        at += len;
        if (!hit || t < 0.0) continue;
        vec3 n = -sign(d) * step(vec3(t), near), rgb;
        if (head.r == 0) {
            rgb = wornByte(box + 8) / 255.0;
        } else { // 텍스처를 입은 큐브. 면마다 바닐라 모델과 같은 방향으로 무늬를 읽는다
            vec3 p = clamp((o + d * t) / h, -1.0, 1.0) * 0.5 + 0.5;
            int face = abs(n.x) > 0.5 ? (n.x > 0.0 ? 0 : 1) : abs(n.y) > 0.5 ? (n.y > 0.0 ? 2 : 3) : (n.z > 0.0 ? 4 : 5);
            vec2 f = face == 0 ? vec2(1.0 - p.z, 1.0 - p.y) : face == 1 ? vec2(p.z, 1.0 - p.y) : face == 2 ? p.xz
                    : face == 3 ? vec2(p.x, 1.0 - p.z) : face == 4 ? vec2(p.x, 1.0 - p.y) : vec2(1.0 - p.x, 1.0 - p.y);
            vec3 r0 = wornByte(box + 10 + face * 2), r1 = wornByte(box + 11 + face * 2); // u0 v0 회전, u1 v1
            f = r0.b == 1.0 ? vec2(f.y, 1.0 - f.x) : r0.b == 2.0 ? 1.0 - f : r0.b == 3.0 ? vec2(1.0 - f.y, f.x) : f;
            ivec2 size = ivec2(wornByte(box + 9).rg);
            ivec2 uv = clamp(ivec2(mix(r0.rg, r1.rg, f) / 255.0 * vec2(size)), ivec2(0), size - 1);
            int texel = wornInt(box + 8) + uv.y * size.x + uv.x;
            vec4 s = texelFetch(Sampler0, ivec2(texel & 511, texel >> 9), 0);
            if (s.a < 0.1) continue;
            rgb = s.rgb;
        }
        best = t;
        normal = wornTurn(q, n);
        color = rgb;
    }
}

void wornDraw() {
    float px = wornOrigin.w;
    vec3 origin = wornOrigin.xyz, right = wornRight, front = wornFront.xyz, up;
    bool legs = (wornCode >> 23) != 0, limb = wornFront.w > 1.5, other = wornFront.w > 3.5;
    if (wornFront.w < 1.5 || wornFront.w > 2.5) {
        up = cross(right, front) * (other ? -1.0 : 1.0);
    } else { // 팔은 어느 면이든 무늬 좌표의 기울기로 방향을 구한다
        vec2 uv = texCoord0 * vec2(64.0, 32.0), local = uv - vec2(40.0, 16.0);
        if (local.x < 0.0) discard;
        vec3 px1 = dFdx(wornPos), py1 = dFdy(wornPos), n = front;
        vec2 ux = dFdx(uv), uy = dFdy(uv);
        float det = ux.x * uy.y - uy.x * ux.y;
        vec3 u = normalize((px1 * uy.y - py1 * ux.y) * sign(det)), v = normalize((py1 * ux.x - px1 * uy.x) * sign(det));
        const float across = 3.0, tall = 7.0;
        // 면마다 무늬의 가로, 세로가 부위의 어느 방향인지
        vec2 f;
        if (local.y >= 4.0) {
            int side = int(local.x / 4.0);
            f = vec2(fract(local.x / 4.0) * 2.0 - 1.0, (local.y - 4.0) / 6.0 - 1.0);
            up = -v;
            right = side == 0 ? n : side == 1 ? -u : side == 2 ? -n : u;
            front = side == 0 ? u : side == 1 ? n : side == 2 ? -u : -n;
            origin = wornPos - n * (across + 2.0) * px - u * f.x * across * px - v * f.y * tall * px;
        } else {
            bool bottom = local.x >= 8.0;
            f = vec2(fract(local.x / 4.0) * 2.0 - 1.0, local.y / 2.0 - 1.0);
            up = bottom ? -n : n;
            right = -u;
            front = v;
            origin = wornPos - n * (tall + 2.0) * px - u * f.x * across * px - v * f.y * across * px;
        }
    }

    mat4 inv = inverse(ModelViewMat);
    vec3 eye = (inv * vec4(0.0, 0.0, 0.0, 1.0)).xyz, dir = normalize(wornPos - eye);
    if (ProjMat[3][3] > 0.5) { // 인벤토리 화면의 플레이어
        dir = -normalize(inv[2].xyz);
        eye = wornPos - dir * 4.0;
    }
    vec3 ro = (eye - origin) / px;
    ro = vec3(dot(ro, right), dot(ro, up), dot(ro, front));
    vec3 rd = vec3(dot(dir, right), dot(dir, up), dot(dir, front));

    float t = 1e9;
    vec3 normal = vec3(0.0), rgb = vec3(0.0);
    // 번호. 상의: 몸 5, 목 5, 손 5비트 / 하의: 벨트 4, 어깨 4, 등 5 / 신발: 신발 5, 크기 5, 허리춤 5
    int a = wornCode & 31, b = (wornCode >> 5) & 31, c = (wornCode >> 10) & 31;
    if (!legs && !limb) {
        if (a > 0) wornModel(a, ro, rd, t, normal, rgb);
        if (b > 0) wornModel(32 + b, ro, rd, t, normal, rgb);
    } else if (!legs) {
        if (c > 0) wornModel(64 + c, ro, rd, t, normal, rgb);
    } else if (!limb) {
        int waist = wornCode & 15, shoulder = (wornCode >> 4) & 15, back = (wornCode >> 8) & 31;
        if (back > 0) wornModel(96 + back, ro, rd, t, normal, rgb);
        if (waist > 0) wornModel(128 + waist, ro, rd, t, normal, rgb);
        if (shoulder > 0) wornModel(192 + shoulder, ro, rd, t, normal, rgb);
    } else {
        if (a > 0) wornModel(224 + a, ro, rd, t, normal, rgb);
        if (c > 0 && !other) wornModel(160 + c, ro, rd, t, normal, rgb); // 허리춤은 오른쪽만
    }
    if (t > 1e8) discard;

    vec3 hit = eye + dir * t * px;
    vec4 clip = ProjMat * ModelViewMat * vec4(hit, 1.0), here = ProjMat * ModelViewMat * vec4(wornPos, 1.0);
    float z = clip.z / clip.w, z0 = here.z / here.w;
    gl_FragDepth = abs(z0 - gl_FragCoord.z) <= abs(z0 * 0.5 + 0.5 - gl_FragCoord.z) ? z : z * 0.5 + 0.5; // 그래픽 백엔드마다 깊이 범위가 다르다
    normal = normalize(right * normal.x + up * normal.y + front * normal.z);
    int flash = (wornCode >> 15) & 7;
    if (flash != 0) { // 피격 깜빡임. 색 순서는 engine/Worn의 FLASH와 같다
        const vec3 colors[6] = vec3[6](vec3(255.0, 255.0, 255.0), vec3(255.0, 145.0, 54.0), vec3(99.0, 214.0, 75.0), vec3(196.0, 32.0, 47.0), vec3(140.0, 134.0, 255.0), vec3(124.0, 217.0, 255.0));
        float shade = minecraft_mix_light(Light0_Direction, Light1_Direction, normal, vec4(1.0)).r;
        fragColor = vec4(colors[min(flash - 1, 5)] / 255.0 * mix(0.85, 1.0, shade), 1.0);
        return;
    }
    vec4 lit = minecraft_mix_light(Light0_Direction, Light1_Direction, normal, vec4(rgb, 1.0)) * ColorModulator;
    #ifndef EMISSIVE
    lit *= lightMapColor;
    #endif
    fragColor = apply_fog(lit, sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, FogColor);
}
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
    #ifdef WORN
    if (wornFront.w > 0.5) {
        wornDraw();
        return;
    }
    gl_FragDepth = gl_FragCoord.z;
    #endif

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
        vec3 tint = flashBody ? vec3(1.0) : color.rgb * faceVertexColor.rgb / shade;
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
