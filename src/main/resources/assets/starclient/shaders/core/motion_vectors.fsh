#version 330

uniform sampler2D DepthSampler;

layout(std140) uniform MotionParams {
    mat4 InvCurViewProj;
    mat4 PrevViewProj;
    vec4 JitterAndFlags; // xy = curJitterUvOffset, z = isZeroToOneDepth (1 or 0), w = resetFlag
};

in vec2 texCoord;
out vec4 fragColor;

void main() {
    if (JitterAndFlags.w > 0.5) {
        fragColor = vec4(0.0, 0.0, 0.0, 0.0);
        return;
    }

    float depth = texture(DepthSampler, texCoord).r;
    // Skip skybox (far depth in either reversed-Z or standard depth) and near first-person hand region
    if (depth <= 0.00005 || depth >= 0.9995) {
        fragColor = vec4(0.0, 0.0, 0.0, 0.0);
        return;
    }

    vec2 unjitteredUv = texCoord - JitterAndFlags.xy;
    float clipZ = JitterAndFlags.z > 0.5 ? depth : (depth * 2.0 - 1.0);
    vec4 clipPos = vec4(unjitteredUv * 2.0 - 1.0, clipZ, 1.0);

    vec4 worldDelta = InvCurViewProj * clipPos;
    vec3 relPos = worldDelta.xyz / max(abs(worldDelta.w), 1e-6);

    vec4 prevClip = PrevViewProj * vec4(relPos, 1.0);
    vec2 prevUv = (prevClip.xy / max(abs(prevClip.w), 1e-6)) * 0.5 + 0.5;

    // Velocity in UV delta (prevUv - unjitteredUv)
    vec2 velocity = prevUv - unjitteredUv;
    fragColor = vec4(velocity, 0.0, 0.0);
}
