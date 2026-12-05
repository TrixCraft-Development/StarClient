#version 330

uniform sampler2D InSampler;

layout(std140) uniform UpscaleParams {
    vec4 SrcSizeInvSize;
    vec4 DstSizeInvSize;
    vec4 Params; // Params.x = sharpness [0..1]
};

in vec2 texCoord;
out vec4 fragColor;

float luma(vec3 c) {
    return dot(c, vec3(0.299, 0.587, 0.114));
}

// Robust Contrast-Adaptive Sharpening (FSR 1.0 RCAS pass)
void main() {
    vec2 inv = DstSizeInvSize.zw;
    vec3 e = texture(InSampler, texCoord).rgb;
    float sharp = clamp(Params.x, 0.0, 1.0);
    if (sharp <= 0.001) {
        fragColor = vec4(e, 1.0);
        return;
    }

    vec3 b = texture(InSampler, texCoord + vec2( 0.0, -inv.y)).rgb;
    vec3 d = texture(InSampler, texCoord + vec2(-inv.x,  0.0)).rgb;
    vec3 f = texture(InSampler, texCoord + vec2( inv.x,  0.0)).rgb;
    vec3 h = texture(InSampler, texCoord + vec2( 0.0,  inv.y)).rgb;

    float lB = luma(b);
    float lD = luma(d);
    float lE = luma(e);
    float lF = luma(f);
    float lH = luma(h);

    float mnL = min(min(lB, lD), min(lF, lH));
    float mxL = max(max(lB, lD), max(lF, lH));
    float mn4 = min(mnL, lE);
    float mx4 = max(mxL, lE);

    // Local contrast limiter prevents haloing on high-contrast UI/block edges
    float hitMin = mn4 / max(4.0 * mxL, 1e-5);
    float hitMax = (1.0 - mx4) / max(4.0 * mnL - 4.0, -1e-5);
    float lobe = max(-hitMin, -hitMax);
    float maxLobe = mix(-0.04, -0.18, sharp);
    float w = clamp(max(lobe, maxLobe), -0.20, 0.0);

    vec3 outCol = (b * w + d * w + f * w + h * w + e) / (4.0 * w + 1.0);
    vec3 minNb = min(min(b, d), min(f, h));
    vec3 maxNb = max(max(b, d), max(f, h));
    fragColor = vec4(clamp(outCol, min(e, minNb), max(e, maxNb)), 1.0);
}
