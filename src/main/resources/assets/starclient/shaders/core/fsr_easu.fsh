#version 330

uniform sampler2D InSampler;

layout(std140) uniform UpscaleParams {
    vec4 SrcSizeInvSize;
    vec4 DstSizeInvSize;
    vec4 Params;
};

in vec2 texCoord;
out vec4 fragColor;

// Edge-directed spatial upsampler inspired by AMD FidelityFX FSR 1.0 EASU
// using pure floating-point 12-tap directional Lanczos2 + local anti-ringing.
float luma(vec3 c) {
    return dot(c, vec3(0.299, 0.587, 0.114));
}

float lanczos2Approx(float d2, float w) {
    float base = clamp(1.0 - d2 * 0.25, 0.0, 1.0);
    float lobe = base * base;
    return (25.0 / 16.0 * lobe - (25.0 / 16.0 - 1.0)) * clamp(1.0 - d2 * w, 0.0, 1.0);
}

void easuTap(vec3 col, float dx, float dy, vec2 off, vec2 normDir, float aniso, float wScale, inout vec3 acc, inout float wSum) {
    vec2 d = vec2(dx, dy) - off;
    float par = dot(d, normDir);
    vec2 perp = d - normDir * par;
    float d2 = (par * par) * aniso + dot(perp, perp) / aniso;
    float wt = lanczos2Approx(d2, wScale);
    acc += col * wt;
    wSum += wt;
}

void main() {
    vec2 srcSize = max(SrcSizeInvSize.xy, vec2(1.0));
    vec2 invSrc = SrcSizeInvSize.zw;
    vec2 pos = texCoord * srcSize - vec2(0.5);
    vec2 fp = floor(pos);
    vec2 off = pos - fp;
    vec2 baseUv = (fp + vec2(0.5)) * invSrc;

    // 3x3 core + outer cross (12 taps total)
    vec3 b = texture(InSampler, baseUv + vec2( 0.0, -1.0) * invSrc).rgb;
    vec3 c = texture(InSampler, baseUv + vec2( 1.0, -1.0) * invSrc).rgb;
    vec3 e = texture(InSampler, baseUv + vec2(-1.0,  0.0) * invSrc).rgb;
    vec3 f = texture(InSampler, baseUv + vec2( 0.0,  0.0) * invSrc).rgb;
    vec3 g = texture(InSampler, baseUv + vec2( 1.0,  0.0) * invSrc).rgb;
    vec3 h = texture(InSampler, baseUv + vec2( 2.0,  0.0) * invSrc).rgb;
    vec3 i = texture(InSampler, baseUv + vec2(-1.0,  1.0) * invSrc).rgb;
    vec3 j = texture(InSampler, baseUv + vec2( 0.0,  1.0) * invSrc).rgb;
    vec3 k = texture(InSampler, baseUv + vec2( 1.0,  1.0) * invSrc).rgb;
    vec3 l = texture(InSampler, baseUv + vec2( 2.0,  1.0) * invSrc).rgb;
    vec3 n = texture(InSampler, baseUv + vec2( 0.0,  2.0) * invSrc).rgb;
    vec3 o = texture(InSampler, baseUv + vec2( 1.0,  2.0) * invSrc).rgb;

    float lB = luma(b), lC = luma(c);
    float lE = luma(e), lF = luma(f), lG = luma(g), lH = luma(h);
    float lI = luma(i), lJ = luma(j), lK = luma(k), lL = luma(l);
    float lN = luma(n), lO = luma(o);

    // Gradient orientation across bilinear quad
    vec2 dir0 = vec2(lG - lE, lJ - lB);
    vec2 dir1 = vec2(lH - lF, lK - lC);
    vec2 dir2 = vec2(lK - lI, lN - lF);
    vec2 dir3 = vec2(lL - lJ, lO - lG);

    vec2 dir = mix(
        mix(dir0, dir1, off.x),
        mix(dir2, dir3, off.x),
        off.y
    );

    float dirLenSq = dot(dir, dir);
    float feature = clamp(sqrt(dirLenSq) * 4.0, 0.0, 1.0);
    vec2 normDir = dirLenSq > 1e-6 ? (dir * inversesqrt(dirLenSq)) : vec2(1.0, 0.0);
    float aniso = mix(1.0, 2.2, feature);
    float wScale = 0.25;

    // Accumulate 12 directional elliptical Lanczos2 taps
    vec3 acc = vec3(0.0);
    float wSum = 0.0;

    easuTap(b,  0.0, -1.0, off, normDir, aniso, wScale, acc, wSum);
    easuTap(c,  1.0, -1.0, off, normDir, aniso, wScale, acc, wSum);
    easuTap(e, -1.0,  0.0, off, normDir, aniso, wScale, acc, wSum);
    easuTap(f,  0.0,  0.0, off, normDir, aniso, wScale, acc, wSum);
    easuTap(g,  1.0,  0.0, off, normDir, aniso, wScale, acc, wSum);
    easuTap(h,  2.0,  0.0, off, normDir, aniso, wScale, acc, wSum);
    easuTap(i, -1.0,  1.0, off, normDir, aniso, wScale, acc, wSum);
    easuTap(j,  0.0,  1.0, off, normDir, aniso, wScale, acc, wSum);
    easuTap(k,  1.0,  1.0, off, normDir, aniso, wScale, acc, wSum);
    easuTap(l,  2.0,  1.0, off, normDir, aniso, wScale, acc, wSum);
    easuTap(n,  0.0,  2.0, off, normDir, aniso, wScale, acc, wSum);
    easuTap(o,  1.0,  2.0, off, normDir, aniso, wScale, acc, wSum);

    vec3 upscaled = wSum > 1e-5 ? (acc / wSum) : f;

    // Anti-ringing clamp strictly bounded by nearest 2x2 neighborhood
    vec3 min4 = min(min(f, g), min(j, k));
    vec3 max4 = max(max(f, g), max(j, k));
    fragColor = vec4(clamp(upscaled, min4, max4), 1.0);
}
