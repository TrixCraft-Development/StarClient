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

// Single-pass FidelityFX-style Contrast-Adaptive Sharpening Upscale
void main() {
    vec2 inv = SrcSizeInvSize.zw;
    vec3 e = texture(InSampler, texCoord).rgb;
    vec3 b = texture(InSampler, texCoord + vec2( 0.0, -inv.y)).rgb;
    vec3 d = texture(InSampler, texCoord + vec2(-inv.x,  0.0)).rgb;
    vec3 f = texture(InSampler, texCoord + vec2( inv.x,  0.0)).rgb;
    vec3 h = texture(InSampler, texCoord + vec2( 0.0,  inv.y)).rgb;

    vec3 minC = min(min(min(b, d), min(f, h)), e);
    vec3 maxC = max(max(max(b, d), max(f, h)), e);

    float sharp = clamp(Params.x, 0.0, 1.0);
    float mnL = luma(minC);
    float mxL = luma(maxC);
    float amp = sqrt(clamp(min(mnL, 1.0 - mxL) / max(mxL, 1e-5), 0.0, 1.0));
    float w = amp * mix(-0.05, -0.19, sharp);

    vec3 sharpened = (b * w + d * w + f * w + h * w + e) / (4.0 * w + 1.0);
    fragColor = vec4(clamp(sharpened, minC, maxC), 1.0);
}
