package net.starclient.cosmetics;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.starclient.util.PoseCompat;
import org.joml.Quaternionf;

import java.awt.Color;

/**
 * True 3D Minecraft-style articulated voxel models for all Star Client Wings (12),
 * Headwear (12), Companion Pets (8), and Custom 3D Auras (12), complete with emissive accents,
 * translucent layers, reactive movement/glide flapping, and crit/kill aura pulses.
 */
public final class Cosmetic3DModels {

    private static final int FULL_BRIGHT = VoxelBoxRenderer.FULL_BRIGHT;

    private Cosmetic3DModels() {
    }

    // =========================================================================
    // 1. 3D ARTICULATED WINGS (12 DESIGNS)
    // =========================================================================

    public static void renderWings(
            PoseStack poseStack,
            SubmitNodeCollector collector,
            int packedLight,
            AvatarRenderState state,
            String wingsId
    ) {
        if (wingsId == null || wingsId.isEmpty() || "none".equals(wingsId)) return;

        Identifier whiteTex = PresetCosmetics.getWhiteVoxelTexture();
        RenderType solidType = RenderTypes.entitySolid(whiteTex);
        RenderType translucentType = RenderTypes.entityTranslucent(whiteTex);

        float timeSec = (System.currentTimeMillis() % 1_000_000L) * 0.001f;
        boolean gliding = state.isFallFlying;
        boolean moving = state.walkAnimationSpeed > 0.12f;

        float flapSpeed = gliding ? 7.8f : (moving ? 5.2f : 2.3f);
        float flapAmp = gliding ? 0.42f : (moving ? 0.30f : 0.16f);
        float spreadBoost = gliding ? 0.36f : (moving ? 0.16f : 0.0f);

        float baseSpread = (float) Math.toRadians(22.0f) + spreadBoost;
        float flapAngle = (float) Math.sin(timeSec * flapSpeed) * flapAmp;

        poseStack.pushPose();
        // Upper back between shoulder blades (shoulder space: +Y is down, +Z is back)
        poseStack.translate(0.0f, 0.14f, 0.135f);

        // Central spine / mounting harness voxel
        if (!"celestial_starlight".equals(wingsId)) {
            int spineCol = switch (wingsId) {
                case "cyber_mecha" -> 0xFF0F172A;
                case "steampunk_clockwork" -> 0xFF78350F;
                case "bone_wither" -> 0xFFD6D3D1;
                case "dragon_void" -> 0xFF1E0A3C;
                case "demon_flame" -> 0xFF18181B;
                case "phoenix_solar" -> 0xFF991B1B;
                case "frost_crystal" -> 0xFF38BDF8;
                default -> 0xFFE2E8F0;
            };
            collector.submitCustomGeometry(poseStack, solidType, (pose, consumer) ->
                    VoxelBoxRenderer.drawBoxCentered(pose, consumer, 0.0f, 0.02f, 0.015f, 0.12f, 0.16f, 0.05f, spineCol, packedLight));
        }

        for (int side = 0; side < 2; side++) {
            boolean rightSide = (side == 1);
            float sign = rightSide ? 1.0f : -1.0f;

            poseStack.pushPose();
            poseStack.translate(sign * 0.06f, 0.0f, 0.02f);
            float wingYaw = sign * (baseSpread + flapAngle);
            PoseCompat.rotate(poseStack, new Quaternionf().rotateY(-wingYaw));

            submitSingleWing3D(poseStack, collector, solidType, translucentType, packedLight, wingsId, sign, timeSec, flapAngle);
            poseStack.popPose();
        }

        poseStack.popPose();
    }

    private static void submitSingleWing3D(
            PoseStack poseStack,
            SubmitNodeCollector collector,
            RenderType solidType,
            RenderType translucentType,
            int light,
            String id,
            float sign,
            float timeSec,
            float flapAngle
    ) {
        switch (id) {
            case "dragon_void" -> {
                collector.submitCustomGeometry(poseStack, solidType, (pose, c) -> {
                    // Obsidian bone struts
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.00f, -0.05f, 0.0f, sign * 0.36f, 0.01f, 0.05f, 0xFF181029, light);
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.32f, -0.22f, 0.02f, sign * 0.78f, -0.15f, 0.07f, 0xFF1E1338, light);
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.32f, -0.19f, 0.02f, sign * 0.38f, 0.34f, 0.07f, 0xFF181029, light);
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.72f, -0.18f, 0.03f, sign * 0.88f, 0.16f, 0.06f, 0xFF2E1065, light);
                    // Glowing violet energy core & veins
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.30f, -0.24f, 0.01f, sign * 0.39f, -0.16f, 0.08f, 0xFFA855F7, FULL_BRIGHT);
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.44f, 0.02f, 0.03f, sign * 0.68f, 0.07f, 0.06f, 0xFFC084FC, FULL_BRIGHT);
                    // Thick layered membrane slabs
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.04f, -0.02f, 0.02f, sign * 0.33f, 0.28f, 0.045f, 0xFF2E1065, light);
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.36f, -0.14f, 0.035f, sign * 0.75f, 0.24f, 0.055f, 0xFF3B0764, light);
                });
            }
            case "demon_flame" -> {
                collector.submitCustomGeometry(poseStack, solidType, (pose, c) -> {
                    // Charcoal bat spine + horn tip
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.00f, -0.04f, 0.0f, sign * 0.38f, 0.02f, 0.05f, 0xFF18181B, light);
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.35f, -0.24f, 0.02f, sign * 0.82f, -0.17f, 0.065f, 0xFF09090B, light);
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.76f, -0.32f, 0.025f, sign * 0.84f, -0.18f, 0.06f, 0xFF7F1D1D, light);
                    // Cracked bat membrane panels
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.05f, 0.00f, 0.02f, sign * 0.36f, 0.26f, 0.042f, 0xFF450A0A, light);
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.36f, -0.16f, 0.03f, sign * 0.72f, 0.22f, 0.05f, 0xFF7F1D1D, light);
                    // Emissive molten lava veins
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.14f, 0.06f, 0.018f, sign * 0.28f, 0.11f, 0.052f, 0xFFF97316, FULL_BRIGHT);
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.44f, -0.04f, 0.028f, sign * 0.64f, 0.02f, 0.055f, 0xFFFACC15, FULL_BRIGHT);
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.56f, 0.10f, 0.028f, sign * 0.68f, 0.19f, 0.052f, 0xFFEA580C, FULL_BRIGHT);
                });
            }
            case "fairy_prismatic" -> {
                float pulseHue = (timeSec * 0.22f) % 1.0f;
                int upperCol = 0xAA000000 | (Color.HSBtoRGB(pulseHue, 0.55f, 1.0f) & 0x00FFFFFF);
                int lowerCol = 0xAA000000 | (Color.HSBtoRGB((pulseHue + 0.33f) % 1.0f, 0.55f, 1.0f) & 0x00FFFFFF);
                collector.submitCustomGeometry(poseStack, solidType, (pose, c) -> {
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.02f, -0.06f, 0.0f, sign * 0.16f, 0.08f, 0.035f, 0xFFFDE68A, FULL_BRIGHT);
                });
                collector.submitCustomGeometry(poseStack, translucentType, (pose, c) -> {
                    // Upper gossamer lobe
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.12f, -0.26f, 0.015f, sign * 0.68f, 0.04f, 0.032f, upperCol, FULL_BRIGHT);
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.32f, -0.34f, 0.02f, sign * 0.76f, -0.14f, 0.034f, upperCol, FULL_BRIGHT);
                    // Lower gossamer lobe
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.10f, 0.06f, 0.02f, sign * 0.50f, 0.36f, 0.034f, lowerCol, FULL_BRIGHT);
                });
            }
            case "cyber_mecha" -> {
                collector.submitCustomGeometry(poseStack, solidType, (pose, c) -> {
                    // Armored slate thruster shoulder + 3 staggered metallic wing blades
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.02f, -0.08f, -0.01f, sign * 0.24f, 0.10f, 0.07f, 0xFF1E293B, light);
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.22f, -0.24f, 0.01f, sign * 0.76f, -0.10f, 0.06f, 0xFF0F172A, light);
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.20f, -0.06f, 0.02f, sign * 0.66f, 0.08f, 0.06f, 0xFF1E293B, light);
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.18f, 0.12f, 0.025f, sign * 0.52f, 0.25f, 0.055f, 0xFF334155, light);
                    // Glowing cyan plasma edges & thruster vents
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.24f, -0.25f, 0.005f, sign * 0.78f, -0.21f, 0.065f, 0xFF22D3EE, FULL_BRIGHT);
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.22f, -0.07f, 0.015f, sign * 0.68f, -0.03f, 0.065f, 0xFF38BDF8, FULL_BRIGHT);
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.18f, 0.11f, 0.02f, sign * 0.54f, 0.15f, 0.06f, 0xFF22D3EE, FULL_BRIGHT);
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.08f, -0.03f, -0.015f, sign * 0.16f, 0.05f, 0.075f, 0xFF38BDF8, FULL_BRIGHT);
                });
            }
            case "phoenix_solar" -> {
                collector.submitCustomGeometry(poseStack, solidType, (pose, c) -> {
                    // Crimson shoulder crest + tiered golden flame feather plumes
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.02f, -0.10f, 0.0f, sign * 0.34f, 0.06f, 0.06f, 0xFF991B1B, light);
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.28f, -0.28f, 0.015f, sign * 0.84f, -0.12f, 0.055f, 0xFFDC2626, light);
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.22f, -0.08f, 0.02f, sign * 0.74f, 0.08f, 0.05f, 0xFFF97316, light);
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.14f, 0.10f, 0.025f, sign * 0.58f, 0.26f, 0.045f, 0xFFFACC15, FULL_BRIGHT);
                    // Blazing solar feather tips
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.72f, -0.32f, 0.01f, sign * 0.90f, -0.20f, 0.055f, 0xFFFDE047, FULL_BRIGHT);
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.64f, -0.05f, 0.018f, sign * 0.80f, 0.06f, 0.052f, 0xFFFEF08A, FULL_BRIGHT);
                });
            }
            case "frost_crystal" -> {
                collector.submitCustomGeometry(poseStack, solidType, (pose, c) -> {
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.02f, -0.06f, 0.01f, sign * 0.22f, 0.06f, 0.06f, 0xFF0EA5E9, FULL_BRIGHT);
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.14f, -0.20f, 0.02f, sign * 0.32f, 0.18f, 0.05f, 0xFFE0F2FE, light);
                });
                collector.submitCustomGeometry(poseStack, translucentType, (pose, c) -> {
                    // Sculpted translucent ice shards
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.22f, -0.34f, 0.015f, sign * 0.42f, -0.02f, 0.055f, 0xBB38BDF8, FULL_BRIGHT);
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.40f, -0.28f, 0.02f, sign * 0.68f, -0.08f, 0.055f, 0xBB7DD3FC, FULL_BRIGHT);
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.32f, 0.00f, 0.025f, sign * 0.62f, 0.22f, 0.05f, 0xBB38BDF8, light);
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.18f, 0.14f, 0.03f, sign * 0.42f, 0.40f, 0.048f, 0xBBE0F2FE, FULL_BRIGHT);
                });
            }
            case "celestial_starlight" -> {
                float hover1 = (float) Math.sin(timeSec * 3.4f) * 0.035f;
                float hover2 = (float) Math.sin(timeSec * 3.4f + 1.2f) * 0.045f;
                float hover3 = (float) Math.sin(timeSec * 3.4f + 2.4f) * 0.040f;
                collector.submitCustomGeometry(poseStack, solidType, (pose, c) -> {
                    // Floating detached celestial shards & golden stars
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.10f, -0.08f + hover1, 0.02f, sign * 0.24f, 0.10f + hover1, 0.06f, 0xFFFDE047, FULL_BRIGHT);
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.30f, -0.24f + hover2, 0.03f, sign * 0.56f, -0.08f + hover2, 0.065f, 0xFF38BDF8, FULL_BRIGHT);
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.62f, -0.34f + hover3, 0.04f, sign * 0.84f, -0.18f + hover3, 0.065f, 0xFFA855F7, FULL_BRIGHT);
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.28f, 0.06f + hover2, 0.03f, sign * 0.48f, 0.24f + hover2, 0.06f, 0xFF818CF8, FULL_BRIGHT);
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.52f, 0.14f + hover3, 0.04f, sign * 0.70f, 0.32f + hover3, 0.06f, 0xFFFACC15, FULL_BRIGHT);
                });
                collector.submitCustomGeometry(poseStack, translucentType, (pose, c) -> {
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.16f, -0.20f + hover1, 0.025f, sign * 0.76f, 0.22f + hover3, 0.045f, 0x667C3AED, FULL_BRIGHT);
                });
            }
            case "monarch_butterfly" -> {
                collector.submitCustomGeometry(poseStack, solidType, (pose, c) -> {
                    // Black outer frame + vibrant orange/gold butterfly cells
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.04f, -0.28f, 0.02f, sign * 0.72f, 0.04f, 0.05f, 0xFF18181B, light);
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.08f, -0.24f, 0.015f, sign * 0.65f, 0.00f, 0.055f, 0xFFF97316, light);
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.36f, -0.20f, 0.01f, sign * 0.58f, -0.06f, 0.06f, 0xFFFACC15, light);
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.60f, -0.24f, 0.01f, sign * 0.68f, -0.16f, 0.06f, 0xFFFEF3C7, FULL_BRIGHT);
                    // Lower lobe
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.05f, 0.06f, 0.025f, sign * 0.50f, 0.38f, 0.05f, 0xFF18181B, light);
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.09f, 0.09f, 0.02f, sign * 0.44f, 0.33f, 0.055f, 0xFFFB923C, light);
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.20f, 0.16f, 0.015f, sign * 0.35f, 0.27f, 0.06f, 0xFFFDE047, light);
                });
            }
            case "bone_wither" -> {
                collector.submitCustomGeometry(poseStack, solidType, (pose, c) -> {
                    // Dark wither backbone + 4 pale skeletal bone ribs + claws
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.00f, -0.05f, 0.01f, sign * 0.38f, 0.02f, 0.06f, 0xFFD6D3D1, light);
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.34f, -0.25f, 0.02f, sign * 0.80f, -0.17f, 0.07f, 0xFFE7E5E4, light);
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.74f, -0.32f, 0.02f, sign * 0.82f, -0.18f, 0.06f, 0xFF18181B, light);
                    // Skeletal rib fingers
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.34f, -0.18f, 0.025f, sign * 0.40f, 0.34f, 0.06f, 0xFFD6D3D1, light);
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.50f, -0.18f, 0.03f, sign * 0.56f, 0.28f, 0.06f, 0xFFA8A29E, light);
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.66f, -0.18f, 0.03f, sign * 0.72f, 0.20f, 0.06f, 0xFF78716C, light);
                    // Subtle obsidian joint knuckles
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.31f, -0.25f, 0.015f, sign * 0.41f, -0.15f, 0.075f, 0xFF27272A, light);
                });
            }
            case "sakura_petals" -> {
                collector.submitCustomGeometry(poseStack, solidType, (pose, c) -> {
                    // Branch stem
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.02f, -0.06f, 0.01f, sign * 0.36f, 0.00f, 0.05f, 0xFF5C4033, light);
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.30f, -0.20f, 0.02f, sign * 0.66f, -0.14f, 0.05f, 0xFF5C4033, light);
                    // Layered blossom petal clusters
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.12f, -0.22f, 0.015f, sign * 0.44f, 0.08f, 0.05f, 0xFFF472B6, light);
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.38f, -0.32f, 0.02f, sign * 0.78f, -0.02f, 0.055f, 0xFFFBCFE8, light);
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.22f, 0.04f, 0.025f, sign * 0.56f, 0.28f, 0.05f, 0xFFF472B6, light);
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.60f, -0.26f, 0.01f, sign * 0.72f, -0.14f, 0.06f, 0xFFFCE7F3, FULL_BRIGHT);
                });
            }
            case "steampunk_clockwork" -> {
                collector.submitCustomGeometry(poseStack, solidType, (pose, c) -> {
                    // Brass & copper mechanical frame + rivets
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.02f, -0.06f, 0.0f, sign * 0.38f, 0.02f, 0.065f, 0xFFD97706, light);
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.32f, -0.24f, 0.015f, sign * 0.80f, -0.15f, 0.06f, 0xFFB45309, light);
                    // Wing plates
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.24f, -0.12f, 0.025f, sign * 0.72f, 0.02f, 0.05f, 0xFFFBBF24, light);
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.20f, 0.05f, 0.028f, sign * 0.60f, 0.18f, 0.05f, 0xFFD97706, light);
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.14f, 0.20f, 0.03f, sign * 0.44f, 0.32f, 0.048f, 0xFF92400E, light);
                });
                // Spinning animated brass cogwheel on the wing elbow!
                poseStack.pushPose();
                poseStack.translate(sign * 0.24f, 0.0f, 0.075f);
                PoseCompat.rotate(poseStack, new Quaternionf().rotateZ(sign * timeSec * 2.8f));
                collector.submitCustomGeometry(poseStack, solidType, (pose, c) -> {
                    VoxelBoxRenderer.drawBoxCentered(pose, c, 0.0f, 0.0f, 0.0f, 0.16f, 0.16f, 0.03f, 0xFFF59E0B, light);
                    VoxelBoxRenderer.drawBoxCentered(pose, c, 0.0f, 0.0f, 0.0f, 0.24f, 0.05f, 0.025f, 0xFFFCD34D, light);
                    VoxelBoxRenderer.drawBoxCentered(pose, c, 0.0f, 0.0f, 0.0f, 0.05f, 0.24f, 0.025f, 0xFFFCD34D, light);
                    VoxelBoxRenderer.drawBoxCentered(pose, c, 0.0f, 0.0f, 0.005f, 0.06f, 0.06f, 0.035f, 0xFF38BDF8, FULL_BRIGHT);
                });
                poseStack.popPose();
            }
            default -> { // angel_light (3D multi-layered feathery wings)
                collector.submitCustomGeometry(poseStack, solidType, (pose, c) -> {
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.02f, -0.06f, 0.0f, sign * 0.34f, 0.02f, 0.06f, 0xFFF8FAFC, light);
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.28f, -0.26f, 0.015f, sign * 0.80f, -0.12f, 0.055f, 0xFFFFFFFF, light);
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.20f, -0.10f, 0.02f, sign * 0.70f, 0.06f, 0.05f, 0xFFE0F2FE, light);
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.14f, 0.08f, 0.025f, sign * 0.56f, 0.24f, 0.048f, 0xFFBAE6FD, light);
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.10f, 0.25f, 0.03f, sign * 0.38f, 0.38f, 0.044f, 0xFF7DD3FC, FULL_BRIGHT);
                    // Golden halo trim along upper ridge
                    VoxelBoxRenderer.drawBox(pose, c, sign * 0.06f, -0.09f, -0.005f, sign * 0.36f, -0.04f, 0.065f, 0xFFFDE047, FULL_BRIGHT);
                });
            }
        }
    }

    // =========================================================================
    // 2. 3D ARTICULATED HEADWEAR (12 DESIGNS)
    // Player head space: x/z in [-0.25, +0.25], y in [-0.50 (top), 0.0 (neck)], -z = front face
    // =========================================================================

    public static void renderHeadwear(
            PoseStack poseStack,
            SubmitNodeCollector collector,
            int packedLight,
            String headwearId
    ) {
        if (headwearId == null || headwearId.isEmpty() || "none".equals(headwearId)) return;

        Identifier whiteTex = PresetCosmetics.getWhiteVoxelTexture();
        RenderType solidType = RenderTypes.entitySolid(whiteTex);
        RenderType translucentType = RenderTypes.entityTranslucent(whiteTex);
        float timeSec = (System.currentTimeMillis() % 1_000_000L) * 0.001f;

        switch (headwearId) {
            case "angel_halo" -> {
                float bob = (float) Math.sin(timeSec * 3.0f) * 0.022f;
                poseStack.pushPose();
                poseStack.translate(0.0f, -0.64f + bob, 0.0f);
                PoseCompat.rotate(poseStack, new Quaternionf().rotateY(timeSec * 0.9f));
                collector.submitCustomGeometry(poseStack, solidType, (pose, c) -> {
                    float outer = 0.24f;
                    float inner = 0.18f;
                    float t = 0.035f;
                    VoxelBoxRenderer.drawBox(pose, c, -outer, -t, -outer, outer, t, -inner, 0xFFFACC15, FULL_BRIGHT);
                    VoxelBoxRenderer.drawBox(pose, c, -outer, -t, inner, outer, t, outer, 0xFFFACC15, FULL_BRIGHT);
                    VoxelBoxRenderer.drawBox(pose, c, -outer, -t, -inner, -inner, t, inner, 0xFFFEF08A, FULL_BRIGHT);
                    VoxelBoxRenderer.drawBox(pose, c, inner, -t, -inner, outer, t, inner, 0xFFFEF08A, FULL_BRIGHT);
                });
                poseStack.popPose();
            }
            case "demon_horns" -> {
                collector.submitCustomGeometry(poseStack, solidType, (pose, c) -> {
                    for (int s = -1; s <= 1; s += 2) {
                        // Thick curved 3-segment obsidian & crimson horn
                        VoxelBoxRenderer.drawBox(pose, c, s * 0.14f - 0.045f, -0.58f, -0.14f, s * 0.14f + 0.045f, -0.49f, -0.05f, 0xFF18181B, packedLight);
                        VoxelBoxRenderer.drawBox(pose, c, s * 0.21f - 0.038f, -0.66f, -0.17f, s * 0.21f + 0.038f, -0.56f, -0.09f, 0xFF991B1B, packedLight);
                        VoxelBoxRenderer.drawBox(pose, c, s * 0.25f - 0.025f, -0.75f, -0.22f, s * 0.25f + 0.025f, -0.64f, -0.15f, 0xFFEF4444, FULL_BRIGHT);
                    }
                });
            }
            case "ninja_bandana" -> {
                float sway = (float) Math.sin(timeSec * 5.2f) * 0.045f;
                collector.submitCustomGeometry(poseStack, solidType, (pose, c) -> {
                    float s = 0.268f;
                    // Wraparound headband
                    VoxelBoxRenderer.drawBox(pose, c, -s, -0.43f, -s, s, -0.34f, -s + 0.03f, 0xFF0F172A, packedLight);
                    VoxelBoxRenderer.drawBox(pose, c, -s, -0.43f, s - 0.03f, s, -0.34f, s, 0xFF0F172A, packedLight);
                    VoxelBoxRenderer.drawBox(pose, c, -s, -0.43f, -s, -s + 0.03f, -0.34f, s, 0xFF0F172A, packedLight);
                    VoxelBoxRenderer.drawBox(pose, c, s - 0.03f, -0.43f, -s, s, -0.34f, s, 0xFF0F172A, packedLight);
                    // Glowing cyan metallic forehead plate
                    VoxelBoxRenderer.drawBox(pose, c, -0.11f, -0.435f, -s - 0.015f, 0.11f, -0.335f, -s + 0.01f, 0xFF94A3B8, packedLight);
                    VoxelBoxRenderer.drawBox(pose, c, -0.07f, -0.405f, -s - 0.02f, 0.07f, -0.365f, -s - 0.005f, 0xFF38BDF8, FULL_BRIGHT);
                    // Knot & fluttering 3D cloth sash tails
                    VoxelBoxRenderer.drawBox(pose, c, -0.05f, -0.42f, s - 0.01f, 0.05f, -0.35f, s + 0.05f, 0xFF0EA5E9, packedLight);
                    VoxelBoxRenderer.drawBox(pose, c, -0.09f + sway, -0.36f, s + 0.03f, -0.02f + sway, -0.14f, s + 0.07f, 0xFF0F172A, packedLight);
                    VoxelBoxRenderer.drawBox(pose, c, 0.02f - sway * 0.8f, -0.36f, s + 0.04f, 0.09f - sway * 0.8f, -0.18f, s + 0.08f, 0xFF1E293B, packedLight);
                });
            }
            case "cat_ears" -> {
                float twitch = (float) Math.sin(timeSec * 3.8f) * 0.05f;
                for (int s = -1; s <= 1; s += 2) {
                    poseStack.pushPose();
                    poseStack.translate(s * 0.16f, -0.50f, -0.02f);
                    PoseCompat.rotate(poseStack, new Quaternionf().rotateZ(s * (0.18f + (s > 0 ? twitch : 0.0f))));
                    collector.submitCustomGeometry(poseStack, solidType, (pose, c) -> {
                        VoxelBoxRenderer.drawBox(pose, c, -0.065f, -0.11f, -0.04f, 0.065f, 0.01f, 0.04f, 0xFF1E293B, packedLight);
                        VoxelBoxRenderer.drawBox(pose, c, -0.042f, -0.17f, -0.03f, 0.042f, -0.11f, 0.03f, 0xFF1E293B, packedLight);
                        // Pink inner ear
                        VoxelBoxRenderer.drawBox(pose, c, -0.035f, -0.13f, -0.045f, 0.035f, -0.02f, -0.025f, 0xFFF472B6, packedLight);
                    });
                    poseStack.popPose();
                }
            }
            case "royal_crown" -> {
                collector.submitCustomGeometry(poseStack, solidType, (pose, c) -> {
                    float s = 0.268f;
                    // Gold base band + velvet cap
                    VoxelBoxRenderer.drawBox(pose, c, -s, -0.59f, -s, s, -0.49f, -s + 0.04f, 0xFFFACC15, packedLight);
                    VoxelBoxRenderer.drawBox(pose, c, -s, -0.59f, s - 0.04f, s, -0.49f, s, 0xFFFACC15, packedLight);
                    VoxelBoxRenderer.drawBox(pose, c, -s, -0.59f, -s, -s + 0.04f, -0.49f, s, 0xFFEAB308, packedLight);
                    VoxelBoxRenderer.drawBox(pose, c, s - 0.04f, -0.59f, -s, s, -0.49f, s, 0xFFEAB308, packedLight);
                    VoxelBoxRenderer.drawBox(pose, c, -0.22f, -0.56f, -0.22f, 0.22f, -0.49f, 0.22f, 0xFF991B1B, packedLight);
                    // 8 Crown crenellated peaks
                    for (int sgn = -1; sgn <= 1; sgn++) {
                        float x = sgn * 0.19f;
                        VoxelBoxRenderer.drawBoxCentered(pose, c, x, -0.64f, -s + 0.02f, 0.075f, 0.11f, 0.045f, 0xFFFEF08A, FULL_BRIGHT);
                        VoxelBoxRenderer.drawBoxCentered(pose, c, x, -0.64f, s - 0.02f, 0.075f, 0.11f, 0.045f, 0xFFFACC15, packedLight);
                    }
                    // Jeweled front ruby & side sapphires
                    VoxelBoxRenderer.drawBoxCentered(pose, c, 0.0f, -0.54f, -s - 0.01f, 0.07f, 0.07f, 0.03f, 0xFFEF4444, FULL_BRIGHT);
                    VoxelBoxRenderer.drawBoxCentered(pose, c, -0.16f, -0.54f, -s - 0.01f, 0.045f, 0.045f, 0.025f, 0xFF38BDF8, FULL_BRIGHT);
                    VoxelBoxRenderer.drawBoxCentered(pose, c, 0.16f, -0.54f, -s - 0.01f, 0.045f, 0.045f, 0.025f, 0xFF38BDF8, FULL_BRIGHT);
                });
            }
            case "gaming_headset" -> {
                float hue = (timeSec * 0.4f) % 1.0f;
                int rgbL = 0xFF000000 | (Color.HSBtoRGB(hue, 0.85f, 1.0f) & 0x00FFFFFF);
                int rgbR = 0xFF000000 | (Color.HSBtoRGB((hue + 0.5f) % 1.0f, 0.85f, 1.0f) & 0x00FFFFFF);
                collector.submitCustomGeometry(poseStack, solidType, (pose, c) -> {
                    // Cushioned headband over top
                    VoxelBoxRenderer.drawBox(pose, c, -0.275f, -0.545f, -0.055f, 0.275f, -0.495f, 0.055f, 0xFF1E293B, packedLight);
                    VoxelBoxRenderer.drawBox(pose, c, -0.14f, -0.555f, -0.06f, 0.14f, -0.53f, 0.06f, 0xFF334155, packedLight);
                    // Side arms + Earcups
                    for (int s = -1; s <= 1; s += 2) {
                        VoxelBoxRenderer.drawBox(pose, c, s * 0.265f - 0.02f, -0.52f, -0.035f, s * 0.265f + 0.02f, -0.26f, 0.035f, 0xFF334155, packedLight);
                        VoxelBoxRenderer.drawBoxCentered(pose, c, s * 0.285f, -0.23f, 0.0f, 0.07f, 0.20f, 0.20f, 0xFF0F172A, packedLight);
                        VoxelBoxRenderer.drawBoxCentered(pose, c, s * 0.322f, -0.23f, 0.0f, 0.02f, 0.12f, 0.12f, s < 0 ? rgbL : rgbR, FULL_BRIGHT);
                    }
                    // Boom microphone on right cheek extending forward
                    VoxelBoxRenderer.drawBox(pose, c, -0.30f, -0.18f, -0.24f, -0.25f, -0.14f, -0.04f, 0xFF475569, packedLight);
                    VoxelBoxRenderer.drawBox(pose, c, -0.27f, -0.17f, -0.29f, -0.14f, -0.12f, -0.23f, 0xFF1E293B, packedLight);
                    VoxelBoxRenderer.drawBox(pose, c, -0.16f, -0.165f, -0.295f, -0.11f, -0.125f, -0.245f, 0xFF22D3EE, FULL_BRIGHT);
                });
            }
            case "wizard_hat" -> {
                collector.submitCustomGeometry(poseStack, solidType, (pose, c) -> {
                    // Wide brim
                    VoxelBoxRenderer.drawBox(pose, c, -0.44f, -0.49f, -0.44f, 0.44f, -0.445f, 0.44f, 0xFF4C1D95, packedLight);
                    // Golden belt & buckle
                    VoxelBoxRenderer.drawBox(pose, c, -0.27f, -0.55f, -0.27f, 0.27f, -0.49f, 0.27f, 0xFF6D28D9, packedLight);
                    VoxelBoxRenderer.drawBox(pose, c, -0.275f, -0.54f, -0.275f, 0.275f, -0.495f, -0.24f, 0xFFFACC15, FULL_BRIGHT);
                    // Tapered crooked spire
                    VoxelBoxRenderer.drawBox(pose, c, -0.21f, -0.68f, -0.20f, 0.21f, -0.55f, 0.20f, 0xFF5B21B6, packedLight);
                    VoxelBoxRenderer.drawBox(pose, c, -0.14f, -0.82f, -0.10f, 0.14f, -0.68f, 0.16f, 0xFF6D28D9, packedLight);
                    VoxelBoxRenderer.drawBox(pose, c, -0.07f, -0.94f, -0.01f, 0.08f, -0.82f, 0.16f, 0xFF7C3AED, packedLight);
                    // Glowing star accents
                    VoxelBoxRenderer.drawBoxCentered(pose, c, -0.11f, -0.63f, -0.205f, 0.045f, 0.045f, 0.02f, 0xFFFDE047, FULL_BRIGHT);
                    VoxelBoxRenderer.drawBoxCentered(pose, c, 0.08f, -0.75f, -0.105f, 0.04f, 0.04f, 0.02f, 0xFF38BDF8, FULL_BRIGHT);
                });
            }
            case "samurai_kabuto" -> {
                collector.submitCustomGeometry(poseStack, solidType, (pose, c) -> {
                    // Crimson & obsidian domed helmet + neck guards (shikoro)
                    VoxelBoxRenderer.drawBox(pose, c, -0.28f, -0.54f, -0.27f, 0.28f, -0.37f, 0.29f, 0xFF18181B, packedLight);
                    VoxelBoxRenderer.drawBox(pose, c, -0.26f, -0.57f, -0.25f, 0.26f, -0.52f, 0.27f, 0xFF991B1B, packedLight);
                    VoxelBoxRenderer.drawBox(pose, c, -0.31f, -0.38f, -0.04f, -0.24f, -0.16f, 0.30f, 0xFF7F1D1D, packedLight);
                    VoxelBoxRenderer.drawBox(pose, c, 0.24f, -0.38f, -0.04f, 0.31f, -0.16f, 0.30f, 0xFF7F1D1D, packedLight);
                    VoxelBoxRenderer.drawBox(pose, c, -0.28f, -0.38f, 0.24f, 0.28f, -0.15f, 0.31f, 0xFF991B1B, packedLight);
                    // Iconic golden kuwagata crescent crest on forehead
                    VoxelBoxRenderer.drawBoxCentered(pose, c, 0.0f, -0.45f, -0.29f, 0.10f, 0.08f, 0.03f, 0xFFFACC15, FULL_BRIGHT);
                    VoxelBoxRenderer.drawBox(pose, c, -0.24f, -0.68f, -0.30f, -0.14f, -0.46f, -0.26f, 0xFFFACC15, FULL_BRIGHT);
                    VoxelBoxRenderer.drawBox(pose, c, 0.14f, -0.68f, -0.30f, 0.24f, -0.46f, -0.26f, 0xFFFACC15, FULL_BRIGHT);
                    VoxelBoxRenderer.drawBox(pose, c, -0.18f, -0.51f, -0.295f, 0.18f, -0.44f, -0.265f, 0xFFFEF08A, FULL_BRIGHT);
                });
            }
            case "cyber_visor" -> {
                collector.submitCustomGeometry(poseStack, solidType, (pose, c) -> {
                    // Matte dark tech side temples
                    VoxelBoxRenderer.drawBox(pose, c, -0.275f, -0.30f, -0.275f, -0.245f, -0.21f, 0.16f, 0xFF0F172A, packedLight);
                    VoxelBoxRenderer.drawBox(pose, c, 0.245f, -0.30f, -0.275f, 0.275f, -0.21f, 0.16f, 0xFF0F172A, packedLight);
                    VoxelBoxRenderer.drawBoxCentered(pose, c, -0.27f, -0.255f, 0.05f, 0.03f, 0.07f, 0.09f, 0xFF22D3EE, FULL_BRIGHT);
                    VoxelBoxRenderer.drawBoxCentered(pose, c, 0.27f, -0.255f, 0.05f, 0.03f, 0.07f, 0.09f, 0xFFA855F7, FULL_BRIGHT);
                });
                collector.submitCustomGeometry(poseStack, translucentType, (pose, c) -> {
                    // Wraparound glowing neon combat glass across eyes
                    VoxelBoxRenderer.drawBox(pose, c, -0.265f, -0.315f, -0.288f, 0.265f, -0.195f, -0.252f, 0xCC06B6D4, FULL_BRIGHT);
                    VoxelBoxRenderer.drawBox(pose, c, -0.20f, -0.27f, -0.294f, -0.05f, -0.24f, -0.285f, 0xFFE0F2FE, FULL_BRIGHT);
                });
            }
            case "straw_hat" -> {
                collector.submitCustomGeometry(poseStack, solidType, (pose, c) -> {
                    // Wide woven golden straw brim
                    VoxelBoxRenderer.drawBox(pose, c, -0.45f, -0.475f, -0.45f, 0.45f, -0.435f, 0.45f, 0xFFFACC15, packedLight);
                    // Crimson ribbon band & crown
                    VoxelBoxRenderer.drawBox(pose, c, -0.285f, -0.525f, -0.285f, 0.285f, -0.475f, 0.285f, 0xFFDC2626, packedLight);
                    VoxelBoxRenderer.drawBox(pose, c, -0.27f, -0.63f, -0.27f, 0.27f, -0.525f, 0.27f, 0xFFFDE047, packedLight);
                    VoxelBoxRenderer.drawBox(pose, c, -0.22f, -0.66f, -0.22f, 0.22f, -0.63f, 0.22f, 0xFFEAB308, packedLight);
                });
            }
            case "bunny_ears" -> {
                float bounce = (float) Math.sin(timeSec * 4.5f) * 0.08f;
                for (int s = -1; s <= 1; s += 2) {
                    poseStack.pushPose();
                    poseStack.translate(s * 0.14f, -0.50f, -0.02f);
                    PoseCompat.rotate(poseStack, new Quaternionf().rotateX(-0.12f + (s > 0 ? bounce : -bounce * 0.6f)).rotateZ(s * 0.14f));
                    collector.submitCustomGeometry(poseStack, solidType, (pose, c) -> {
                        VoxelBoxRenderer.drawBox(pose, c, -0.055f, -0.34f, -0.035f, 0.055f, 0.02f, 0.035f, 0xFFF8FAFC, packedLight);
                        VoxelBoxRenderer.drawBox(pose, c, -0.03f, -0.30f, -0.04f, 0.03f, -0.04f, -0.025f, 0xFFF472B6, packedLight);
                        // Floppy tip bending forward slightly
                        VoxelBoxRenderer.drawBox(pose, c, -0.05f, -0.40f, -0.08f, 0.05f, -0.32f, -0.01f, 0xFFFFFFFF, packedLight);
                    });
                    poseStack.popPose();
                }
            }
            case "astral_orbit" -> {
                poseStack.pushPose();
                poseStack.translate(0.0f, -0.63f, 0.0f);
                PoseCompat.rotate(poseStack, new Quaternionf().rotateY(timeSec * 1.6f));
                collector.submitCustomGeometry(poseStack, solidType, (pose, c) -> {
                    for (int i = 0; i < 4; i++) {
                        double ang = i * Math.PI * 0.5;
                        float px = (float) Math.cos(ang) * 0.32f;
                        float pz = (float) Math.sin(ang) * 0.32f;
                        float py = (float) Math.sin(timeSec * 3.0f + i) * 0.03f;
                        int col = (i % 2 == 0) ? 0xFFFDE047 : 0xFF38BDF8;
                        VoxelBoxRenderer.drawBoxCentered(pose, c, px, py, pz, 0.07f, 0.07f, 0.07f, col, FULL_BRIGHT);
                        VoxelBoxRenderer.drawBoxCentered(pose, c, px, py, pz, 0.11f, 0.03f, 0.03f, col, FULL_BRIGHT);
                        VoxelBoxRenderer.drawBoxCentered(pose, c, px, py, pz, 0.03f, 0.11f, 0.03f, col, FULL_BRIGHT);
                    }
                    // Top miniature crescent star
                    VoxelBoxRenderer.drawBoxCentered(pose, c, 0.0f, -0.10f, 0.0f, 0.09f, 0.09f, 0.09f, 0xFFA855F7, FULL_BRIGHT);
                });
                poseStack.popPose();
            }
        }
    }

    // =========================================================================
    // 3. 3D ARTICULATED COMPANION PETS (8 DESIGNS: 4 AERIAL + 4 GROUND)
    // Pure Y-up local space (+Y = up, +Z = forward, 0 = ground for ground pets)
    // =========================================================================

    public static void renderPet(
            PoseStack poseStack,
            SubmitNodeCollector collector,
            int packedLight,
            String petId,
            float walkPhase,
            float moveSpeed,
            boolean isAfk,
            float celebrateFactor
    ) {
        if (petId == null || petId.isEmpty() || "none".equals(petId)) return;

        Identifier whiteTex = PresetCosmetics.getWhiteVoxelTexture();
        RenderType solidType = RenderTypes.entitySolid(whiteTex);
        RenderType translucentType = RenderTypes.entityTranslucent(whiteTex);
        float timeSec = (System.currentTimeMillis() % 1_000_000L) * 0.001f;

        poseStack.pushPose();
        if (celebrateFactor > 0.01f) {
            float hop = Math.abs((float) Math.sin(celebrateFactor * Math.PI * 3.0)) * 0.24f;
            poseStack.translate(0.0f, hop, 0.0f);
            PoseCompat.rotate(poseStack, new Quaternionf().rotateY(celebrateFactor * (float) Math.PI * 4.0f));
        }

        switch (petId) {
            case "pet_star_wisp" -> {
                float bob = (float) Math.sin(timeSec * 3.2f) * 0.04f;
                poseStack.translate(0.0f, 0.22f + bob, 0.0f);
                // Core spirit
                poseStack.pushPose();
                PoseCompat.rotate(poseStack, new Quaternionf().rotateY(timeSec * 1.4f));
                collector.submitCustomGeometry(poseStack, solidType, (pose, c) -> {
                    VoxelBoxRenderer.drawBoxCentered(pose, c, 0.0f, 0.0f, 0.0f, 0.20f, 0.20f, 0.20f, isAfk ? 0xFF7DD3FC : 0xFFFDE047, FULL_BRIGHT);
                    VoxelBoxRenderer.drawBoxCentered(pose, c, 0.0f, 0.0f, 0.0f, 0.28f, 0.09f, 0.09f, 0xFF38BDF8, FULL_BRIGHT);
                    VoxelBoxRenderer.drawBoxCentered(pose, c, 0.0f, 0.0f, 0.0f, 0.09f, 0.28f, 0.09f, 0xFF38BDF8, FULL_BRIGHT);
                    VoxelBoxRenderer.drawBoxCentered(pose, c, -0.05f, 0.02f, 0.105f, 0.03f, 0.04f, 0.02f, 0xFF0F172A, FULL_BRIGHT);
                    VoxelBoxRenderer.drawBoxCentered(pose, c, 0.05f, 0.02f, 0.105f, 0.03f, 0.04f, 0.02f, 0xFF0F172A, FULL_BRIGHT);
                });
                poseStack.popPose();
                // Orbiting starlight halo ring
                poseStack.pushPose();
                PoseCompat.rotate(poseStack, new Quaternionf().rotateX(0.45f).rotateY(timeSec * 3.0f));
                collector.submitCustomGeometry(poseStack, solidType, (pose, c) -> {
                    VoxelBoxRenderer.drawBoxCentered(pose, c, 0.24f, 0.0f, 0.0f, 0.055f, 0.055f, 0.055f, 0xFFA855F7, FULL_BRIGHT);
                    VoxelBoxRenderer.drawBoxCentered(pose, c, -0.24f, 0.0f, 0.0f, 0.055f, 0.055f, 0.055f, 0xFF22D3EE, FULL_BRIGHT);
                });
                poseStack.popPose();
            }
            case "pet_mini_dragon" -> {
                float flap = (float) Math.sin(timeSec * (isAfk ? 3.0f : 9.0f)) * 0.55f;
                poseStack.translate(0.0f, isAfk ? 0.14f : 0.20f, 0.0f);
                collector.submitCustomGeometry(poseStack, solidType, (pose, c) -> {
                    // Obsidian body + spine scales
                    VoxelBoxRenderer.drawBoxCentered(pose, c, 0.0f, 0.0f, 0.0f, 0.18f, 0.14f, 0.28f, 0xFF18181B, packedLight);
                    VoxelBoxRenderer.drawBoxCentered(pose, c, 0.0f, 0.09f, 0.0f, 0.04f, 0.04f, 0.22f, 0xFF64748B, packedLight);
                    // Head, snout, horns, glowing violet eyes
                    VoxelBoxRenderer.drawBoxCentered(pose, c, 0.0f, 0.08f, 0.18f, 0.16f, 0.14f, 0.16f, 0xFF1E1B2E, packedLight);
                    VoxelBoxRenderer.drawBoxCentered(pose, c, 0.0f, 0.04f, 0.28f, 0.10f, 0.07f, 0.09f, 0xFF27272A, packedLight);
                    VoxelBoxRenderer.drawBoxCentered(pose, c, -0.05f, 0.18f, 0.16f, 0.035f, 0.07f, 0.035f, 0xFF94A3B8, packedLight);
                    VoxelBoxRenderer.drawBoxCentered(pose, c, 0.05f, 0.18f, 0.16f, 0.035f, 0.07f, 0.035f, 0xFF94A3B8, packedLight);
                    VoxelBoxRenderer.drawBoxCentered(pose, c, -0.055f, 0.09f, 0.262f, 0.04f, 0.025f, 0.015f, 0xFFC084FC, FULL_BRIGHT);
                    VoxelBoxRenderer.drawBoxCentered(pose, c, 0.055f, 0.09f, 0.262f, 0.04f, 0.025f, 0.015f, 0xFFC084FC, FULL_BRIGHT);
                    // Tail
                    VoxelBoxRenderer.drawBoxCentered(pose, c, 0.0f, 0.01f, -0.22f, 0.06f, 0.06f, 0.18f, 0xFF18181B, packedLight);
                    VoxelBoxRenderer.drawBoxCentered(pose, c, 0.0f, 0.03f, -0.33f, 0.04f, 0.04f, 0.06f, 0xFFA855F7, FULL_BRIGHT);
                });
                for (int s = -1; s <= 1; s += 2) {
                    final int side = s;
                    poseStack.pushPose();
                    poseStack.translate(side * 0.09f, 0.06f, 0.02f);
                    PoseCompat.rotate(poseStack, new Quaternionf().rotateZ(side * flap));
                    collector.submitCustomGeometry(poseStack, solidType, (pose, c) -> {
                        VoxelBoxRenderer.drawBox(pose, c, 0.0f, 0.0f, -0.04f, side * 0.26f, 0.03f, 0.05f, 0xFF475569, packedLight);
                        VoxelBoxRenderer.drawBox(pose, c, side * 0.02f, -0.02f, -0.14f, side * 0.25f, 0.01f, -0.02f, 0xFF3B0764, packedLight);
                    });
                    poseStack.popPose();
                }
            }
            case "pet_cyber_drone" -> {
                float bob = (float) Math.sin(timeSec * 3.8f) * 0.035f;
                poseStack.translate(0.0f, 0.20f + bob, 0.0f);
                collector.submitCustomGeometry(poseStack, solidType, (pose, c) -> {
                    // Sleek chassis + scanning cyan visor eye
                    VoxelBoxRenderer.drawBoxCentered(pose, c, 0.0f, 0.0f, 0.0f, 0.24f, 0.14f, 0.24f, 0xFF1E293B, packedLight);
                    VoxelBoxRenderer.drawBoxCentered(pose, c, 0.0f, 0.08f, 0.0f, 0.16f, 0.04f, 0.16f, 0xFF334155, packedLight);
                    VoxelBoxRenderer.drawBoxCentered(pose, c, 0.0f, 0.0f, 0.125f, 0.16f, 0.06f, 0.02f, 0xFF22D3EE, FULL_BRIGHT);
                    // 4 Corner diagonal arms
                    for (int sx = -1; sx <= 1; sx += 2) {
                        for (int sz = -1; sz <= 1; sz += 2) {
                            VoxelBoxRenderer.drawBoxCentered(pose, c, sx * 0.15f, 0.03f, sz * 0.15f, 0.12f, 0.03f, 0.03f, 0xFF475569, packedLight);
                        }
                    }
                });
                // Spinning cyan rotors at 4 corners
                for (int sx = -1; sx <= 1; sx += 2) {
                    for (int sz = -1; sz <= 1; sz += 2) {
                        poseStack.pushPose();
                        poseStack.translate(sx * 0.20f, 0.06f, sz * 0.20f);
                        PoseCompat.rotate(poseStack, new Quaternionf().rotateY(timeSec * 16.0f));
                        collector.submitCustomGeometry(poseStack, solidType, (pose, c) ->
                                VoxelBoxRenderer.drawBoxCentered(pose, c, 0.0f, 0.0f, 0.0f, 0.15f, 0.015f, 0.025f, 0xFF38BDF8, FULL_BRIGHT));
                        poseStack.popPose();
                    }
                }
            }
            case "pet_phoenix_chick" -> {
                float flap = (float) Math.sin(timeSec * 8.5f) * 0.50f;
                poseStack.translate(0.0f, isAfk ? 0.15f : 0.21f, 0.0f);
                collector.submitCustomGeometry(poseStack, solidType, (pose, c) -> {
                    VoxelBoxRenderer.drawBoxCentered(pose, c, 0.0f, 0.0f, 0.0f, 0.20f, 0.18f, 0.22f, 0xFFEA580C, packedLight);
                    VoxelBoxRenderer.drawBoxCentered(pose, c, 0.0f, 0.06f, 0.04f, 0.16f, 0.14f, 0.18f, 0xFFFACC15, FULL_BRIGHT);
                    // Crest & beak
                    VoxelBoxRenderer.drawBoxCentered(pose, c, 0.0f, 0.14f, 0.04f, 0.05f, 0.10f, 0.10f, 0xFFEF4444, FULL_BRIGHT);
                    VoxelBoxRenderer.drawBoxCentered(pose, c, 0.0f, 0.03f, 0.14f, 0.07f, 0.05f, 0.07f, 0xFFFDE047, FULL_BRIGHT);
                    VoxelBoxRenderer.drawBoxCentered(pose, c, -0.055f, 0.07f, 0.132f, 0.03f, 0.03f, 0.015f, 0xFF18181B, packedLight);
                    VoxelBoxRenderer.drawBoxCentered(pose, c, 0.055f, 0.07f, 0.132f, 0.03f, 0.03f, 0.015f, 0xFF18181B, packedLight);
                    // Tail plume
                    VoxelBoxRenderer.drawBoxCentered(pose, c, 0.0f, 0.05f, -0.16f, 0.09f, 0.07f, 0.12f, 0xFFF97316, FULL_BRIGHT);
                });
                for (int s = -1; s <= 1; s += 2) {
                    final int side = s;
                    poseStack.pushPose();
                    poseStack.translate(side * 0.10f, 0.04f, 0.0f);
                    PoseCompat.rotate(poseStack, new Quaternionf().rotateZ(side * flap));
                    collector.submitCustomGeometry(poseStack, solidType, (pose, c) ->
                            VoxelBoxRenderer.drawBox(pose, c, 0.0f, -0.02f, -0.05f, side * 0.18f, 0.02f, 0.05f, 0xFFFDE047, FULL_BRIGHT));
                    poseStack.popPose();
                }
            }
            case "pet_mini_wolf" -> renderQuadrupedPet(
                    poseStack, collector, solidType, packedLight, walkPhase, moveSpeed, isAfk, timeSec,
                    0xFFE2E8F0, 0xFFCBD5E1, 0xFFDC2626, 0xFF0F172A, true, false, false
            );
            case "pet_arctic_fox" -> renderQuadrupedPet(
                    poseStack, collector, solidType, packedLight, walkPhase, moveSpeed, isAfk, timeSec,
                    0xFFF8FAFC, 0xFFE0F2FE, 0xFF38BDF8, 0xFF0284C7, false, true, false
            );
            case "pet_calico_cat" -> renderQuadrupedPet(
                    poseStack, collector, solidType, packedLight, walkPhase, moveSpeed, isAfk, timeSec,
                    0xFFFEF3C7, 0xFFF97316, 0xFFF472B6, 0xFF18181B, false, false, true
            );
            case "pet_mini_golem" -> {
                float legSwing = isAfk ? 0.0f : (float) Math.sin(walkPhase) * Math.min(0.6f, moveSpeed * 0.6f);
                float bodyDrop = isAfk ? -0.08f : 0.0f;
                poseStack.translate(0.0f, bodyDrop, 0.0f);
                collector.submitCustomGeometry(poseStack, solidType, (pose, c) -> {
                    // Chunky iron torso + green vine patch + head + nose + glowing red eyes
                    VoxelBoxRenderer.drawBox(pose, c, -0.15f, 0.16f, -0.10f, 0.15f, 0.44f, 0.10f, 0xFFCBD5E1, packedLight);
                    VoxelBoxRenderer.drawBox(pose, c, -0.14f, 0.24f, 0.085f, -0.03f, 0.38f, 0.108f, 0xFF22C55E, packedLight);
                    VoxelBoxRenderer.drawBox(pose, c, -0.10f, 0.44f, -0.09f, 0.10f, 0.62f, 0.11f, 0xFFE2E8F0, packedLight);
                    VoxelBoxRenderer.drawBoxCentered(pose, c, 0.0f, 0.48f, 0.125f, 0.05f, 0.09f, 0.04f, 0xFF94A3B8, packedLight);
                    VoxelBoxRenderer.drawBoxCentered(pose, c, -0.045f, 0.55f, 0.115f, 0.035f, 0.03f, 0.015f, 0xFFEF4444, FULL_BRIGHT);
                    VoxelBoxRenderer.drawBoxCentered(pose, c, 0.045f, 0.55f, 0.115f, 0.035f, 0.03f, 0.015f, 0xFFEF4444, FULL_BRIGHT);
                });
                // Left/right arms + poppy flower in right hand
                for (int s = -1; s <= 1; s += 2) {
                    poseStack.pushPose();
                    poseStack.translate(s * 0.19f, 0.40f, 0.0f);
                    float armRot = (s < 0 && !isAfk) ? -0.35f + legSwing * 0.4f : (s * legSwing * 0.6f);
                    PoseCompat.rotate(poseStack, new Quaternionf().rotateX(armRot));
                    final int side = s;
                    collector.submitCustomGeometry(poseStack, solidType, (pose, c) -> {
                        VoxelBoxRenderer.drawBox(pose, c, -0.04f, -0.26f, -0.045f, 0.04f, 0.02f, 0.045f, 0xFFCBD5E1, packedLight);
                        if (side < 0) {
                            // Bright poppy held in hand!
                            VoxelBoxRenderer.drawBox(pose, c, -0.015f, -0.24f, 0.03f, 0.015f, -0.12f, 0.09f, 0xFF16A34A, packedLight);
                            VoxelBoxRenderer.drawBoxCentered(pose, c, 0.0f, -0.10f, 0.06f, 0.075f, 0.065f, 0.075f, 0xFFEF4444, FULL_BRIGHT);
                        }
                    });
                    poseStack.popPose();
                }
                // Stumpy legs
                for (int s = -1; s <= 1; s += 2) {
                    poseStack.pushPose();
                    poseStack.translate(s * 0.075f, 0.16f, 0.0f);
                    PoseCompat.rotate(poseStack, new Quaternionf().rotateX(isAfk ? -1.1f : s * legSwing));
                    collector.submitCustomGeometry(poseStack, solidType, (pose, c) ->
                            VoxelBoxRenderer.drawBox(pose, c, -0.045f, -0.16f, -0.045f, 0.045f, 0.0f, 0.045f, 0xFF94A3B8, packedLight));
                    poseStack.popPose();
                }
            }
        }

        // Keep translucentType referenced cleanly if unused by a branch
        if (translucentType == null) {
            throw new IllegalStateException();
        }
        poseStack.popPose();
    }

    private static void renderQuadrupedPet(
            PoseStack poseStack,
            SubmitNodeCollector collector,
            RenderType solidType,
            int light,
            float walkPhase,
            float moveSpeed,
            boolean isAfk,
            float timeSec,
            int bodyCol,
            int accentCol,
            int collarOrPatchCol,
            int eyeCol,
            boolean hasCollar,
            boolean fluffyTail,
            boolean calicoPatches
    ) {
        float legBaseY = isAfk ? 0.05f : 0.14f;
        float swing = isAfk ? 0.0f : (float) Math.sin(walkPhase) * Math.min(0.65f, moveSpeed * 0.65f);
        float wag = isAfk ? (float) Math.sin(timeSec * 1.6f) * 0.08f : (float) Math.sin(timeSec * 6.5f) * 0.35f;

        // Body & Head
        poseStack.pushPose();
        if (isAfk) {
            poseStack.translate(0.0f, -0.08f, 0.0f);
        }
        collector.submitCustomGeometry(poseStack, solidType, (pose, c) -> {
            // Torso
            VoxelBoxRenderer.drawBox(pose, c, -0.11f, legBaseY, -0.17f, 0.11f, legBaseY + 0.17f, 0.15f, bodyCol, light);
            if (hasCollar) {
                VoxelBoxRenderer.drawBox(pose, c, -0.115f, legBaseY + 0.01f, 0.11f, 0.115f, legBaseY + 0.18f, 0.16f, collarOrPatchCol, light);
            } else if (calicoPatches) {
                VoxelBoxRenderer.drawBox(pose, c, -0.115f, legBaseY + 0.06f, -0.12f, 0.02f, legBaseY + 0.175f, 0.04f, collarOrPatchCol, light);
                VoxelBoxRenderer.drawBox(pose, c, 0.01f, legBaseY + 0.04f, -0.16f, 0.115f, legBaseY + 0.16f, -0.04f, 0xFF292524, light);
            } else {
                // Arctic fox chest fluff
                VoxelBoxRenderer.drawBox(pose, c, -0.118f, legBaseY + 0.02f, 0.07f, 0.118f, legBaseY + 0.18f, 0.16f, accentCol, light);
            }
            // Head + Snout + Ears + Eyes
            float headY = legBaseY + (isAfk ? 0.08f : 0.12f);
            VoxelBoxRenderer.drawBox(pose, c, -0.105f, headY, 0.14f, 0.105f, headY + 0.17f, 0.32f, bodyCol, light);
            VoxelBoxRenderer.drawBox(pose, c, -0.055f, headY + 0.01f, 0.32f, 0.055f, headY + 0.075f, 0.39f, accentCol, light);
            VoxelBoxRenderer.drawBoxCentered(pose, c, 0.0f, headY + 0.055f, 0.392f, 0.038f, 0.028f, 0.015f, hasCollar ? 0xFF18181B : 0xFFF472B6, light);
            // Ears
            VoxelBoxRenderer.drawBox(pose, c, -0.10f, headY + 0.17f, 0.17f, -0.045f, headY + 0.24f, 0.23f, accentCol, light);
            VoxelBoxRenderer.drawBox(pose, c, 0.045f, headY + 0.17f, 0.17f, 0.10f, headY + 0.24f, 0.23f, accentCol, light);
            // Eyes
            VoxelBoxRenderer.drawBoxCentered(pose, c, -0.055f, headY + 0.105f, 0.322f, 0.032f, 0.032f, 0.015f, eyeCol, light);
            VoxelBoxRenderer.drawBoxCentered(pose, c, 0.055f, headY + 0.105f, 0.322f, 0.032f, 0.032f, 0.015f, eyeCol, light);
        });

        // Wagging tail (tucked sideways when sleeping AFK!)
        poseStack.pushPose();
        poseStack.translate(0.0f, legBaseY + 0.12f, -0.17f);
        PoseCompat.rotate(poseStack, new Quaternionf()
                .rotateX(isAfk ? -0.15f : 0.45f)
                .rotateY(isAfk ? 0.9f : wag));
        collector.submitCustomGeometry(poseStack, solidType, (pose, c) -> {
            if (fluffyTail) {
                VoxelBoxRenderer.drawBox(pose, c, -0.06f, -0.05f, -0.22f, 0.06f, 0.06f, 0.0f, 0xFFF8FAFC, light);
                VoxelBoxRenderer.drawBox(pose, c, -0.045f, -0.035f, -0.27f, 0.045f, 0.045f, -0.20f, 0xFFBAE6FD, light);
            } else {
                VoxelBoxRenderer.drawBox(pose, c, -0.035f, -0.035f, -0.21f, 0.035f, 0.035f, 0.0f, accentCol, light);
            }
        });
        poseStack.popPose();
        poseStack.popPose();

        // 4 Animated Legs
        float[][] legs = {
                {-0.065f, 0.10f, 1.0f},
                {0.065f, 0.10f, -1.0f},
                {-0.065f, -0.12f, -1.0f},
                {0.065f, -0.12f, 1.0f}
        };
        for (float[] leg : legs) {
            poseStack.pushPose();
            poseStack.translate(leg[0], isAfk ? 0.04f : 0.14f, leg[1]);
            PoseCompat.rotate(poseStack, new Quaternionf().rotateX(isAfk ? -1.45f : leg[2] * swing));
            collector.submitCustomGeometry(poseStack, solidType, (pose, c) ->
                    VoxelBoxRenderer.drawBox(pose, c, -0.035f, -0.14f, -0.035f, 0.035f, 0.0f, 0.035f, accentCol, light));
            poseStack.popPose();
        }
    }

    // =========================================================================
    // 4. CUSTOM 3D AURAS (12 DESIGNS)
    // =========================================================================

    public static void renderAura(
            PoseStack poseStack,
            SubmitNodeCollector collector,
            int packedLight,
            AvatarRenderState state,
            String auraId,
            String intensity,
            boolean isGuiPreview
    ) {
        if (auraId == null || auraId.isEmpty() || "none".equals(auraId)) return;

        Identifier whiteTex = PresetCosmetics.getWhiteVoxelTexture();
        RenderType solidType = RenderTypes.entitySolid(whiteTex);
        RenderType translucentType = RenderTypes.entityTranslucent(whiteTex);

        float timeSec = (System.currentTimeMillis() % 1_000_000L) * 0.001f;
        boolean gliding = state != null && state.isFallFlying;
        boolean moving = state != null && state.walkAnimationSpeed > 0.12f;
        float pulse = isGuiPreview ? 0.0f : CosmeticAuraManager.getPulseFactor();

        float intScale = CosmeticAuraManager.getIntensityMultiplier(intensity);
        int extraCount = "High".equals(intensity) ? 2 : ("Low".equals(intensity) ? -2 : 0);

        float speedMult = (gliding ? 1.85f : (moving ? 1.45f : 1.0f)) + pulse * 0.8f;
        float radiusMult = (gliding ? 1.25f : (moving ? 1.12f : 1.0f)) + pulse * 0.28f;
        float t = timeSec * speedMult;

        switch (auraId) {
            case "stardust" -> {
                int count = Math.max(4, 7 + extraCount);
                for (int i = 0; i < count; i++) {
                    float a = t * 1.4f + i * ((float) (Math.PI * 2.0) / count);
                    float r = (0.70f + (i % 2) * 0.14f) * radiusMult;
                    float y = 0.45f + (i / (float) count) * 1.15f + (float) Math.sin(t * 2.4f + i) * 0.12f;
                    int col = (i % 2 == 0) ? 0xFFFDE047 : 0xFFFFFFFF;
                    drawOrbitStarCrystal(poseStack, collector, solidType, (float) Math.cos(a) * r, y, (float) Math.sin(a) * r, 0.055f, t * 2.2f + i, col);
                }
            }
            case "hearts" -> {
                int count = Math.max(4, 6 + extraCount);
                for (int i = 0; i < count; i++) {
                    float a = t * 1.15f + i * ((float) (Math.PI * 2.0) / count);
                    float r = 0.68f * radiusMult;
                    float y = 0.95f + (float) Math.sin(t * 2.0f + i * 1.2f) * 0.26f;
                    float beat = 1.0f + Math.abs((float) Math.sin(t * 3.8f + i)) * 0.25f;
                    int col = (i % 2 == 0) ? 0xFFFB7185 : 0xFFF43F5E;
                    drawHeartVoxel(poseStack, collector, solidType, (float) Math.cos(a) * r, y, (float) Math.sin(a) * r, 0.05f * beat, -a + (float) (Math.PI * 0.5), col);
                }
            }
            case "flame" -> {
                int steps = Math.max(6, 10 + extraCount);
                for (int strand = 0; strand < 2; strand++) {
                    float offset = strand * (float) Math.PI;
                    for (int i = 0; i < steps; i++) {
                        float phase = ((t * 0.55f + i / (float) steps) % 1.0f);
                        float a = t * 3.0f + phase * 6.283f + offset;
                        float r = (0.74f - phase * 0.18f) * radiusMult;
                        float y = 0.12f + phase * 1.68f;
                        float s = 0.052f * (1.15f - phase * 0.45f);
                        int col = (phase < 0.35f) ? 0xFFFACC15 : ((phase < 0.7f) ? 0xFFF97316 : 0xFFDC2626);
                        drawTiltedCube(poseStack, collector, solidType, (float) Math.cos(a) * r, y, (float) Math.sin(a) * r, s, s * 1.4f, s, t + i, col);
                    }
                }
            }
            case "snow" -> {
                int count = Math.max(6, 9 + extraCount);
                for (int i = 0; i < count; i++) {
                    float a = -t * 1.1f + i * ((float) (Math.PI * 2.0) / count);
                    float fall = 1.0f - ((t * 0.28f + i * 0.17f) % 1.0f);
                    float r = (0.64f + (i % 3) * 0.12f) * radiusMult;
                    float y = 0.15f + fall * 1.65f;
                    int col = (i % 2 == 0) ? 0xFFE0F2FE : 0xFF7DD3FC;
                    drawSnowflakeShard(poseStack, collector, translucentType, (float) Math.cos(a) * r, y, (float) Math.sin(a) * r, 0.048f, t * 2.5f + i, col);
                }
            }
            case "portal" -> {
                drawSegmentedRing(poseStack, collector, solidType, 0.85f, 0.82f * radiusMult, 12, 0.14f, 0.06f, 0.36f, 0.18f, t * 1.8f, 0xFF3B0764);
                int wisps = Math.max(4, 6 + extraCount);
                for (int i = 0; i < wisps; i++) {
                    float a = -t * 2.2f + i * ((float) (Math.PI * 2.0) / wisps);
                    float r = 0.76f * radiusMult;
                    float y = 0.65f + (float) Math.sin(t * 2.8f + i) * 0.35f;
                    int col = (i % 2 == 0) ? 0xFFA855F7 : 0xFFC084FC;
                    drawTiltedCube(poseStack, collector, solidType, (float) Math.cos(a) * r, y, (float) Math.sin(a) * r, 0.075f, 0.075f, 0.075f, t * 3.0f + i, col);
                }
            }
            case "chroma" -> {
                int count = Math.max(5, 8 + extraCount);
                for (int i = 0; i < count; i++) {
                    float a = t * 1.55f + i * ((float) (Math.PI * 2.0) / count);
                    float r = 0.76f * radiusMult;
                    float y = 0.45f + (float) Math.sin(t * 2.1f + i * 0.85f) * 0.42f + 0.55f;
                    int col = Color.HSBtoRGB(((t * 0.32f) + i / (float) count) % 1.0f, 0.85f, 1.0f) | 0xFF000000;
                    drawRunePillar(poseStack, collector, solidType, (float) Math.cos(a) * r, y, (float) Math.sin(a) * r, -a, col);
                }
            }
            case "sakura_swirl" -> {
                int count = Math.max(6, 10 + extraCount);
                for (int i = 0; i < count; i++) {
                    float a = t * 1.35f + i * ((float) (Math.PI * 2.0) / count);
                    float phase = (t * 0.32f + i * 0.13f) % 1.0f;
                    float r = (0.62f + (float) Math.sin(phase * Math.PI) * 0.28f) * radiusMult;
                    float y = 0.18f + (1.0f - phase) * 1.62f;
                    int col = (i % 3 == 0) ? 0xFFFCE7F3 : 0xFFF9A8D4;
                    drawTiltedCube(poseStack, collector, solidType, (float) Math.cos(a) * r, y, (float) Math.sin(a) * r, 0.085f, 0.02f, 0.055f, t * 2.6f + i, col);
                }
            }
            case "emerald_wisps" -> {
                int wisps = Math.max(3, 3 + ("High".equals(intensity) ? 1 : 0));
                for (int i = 0; i < wisps; i++) {
                    float a = t * 1.3f + i * ((float) (Math.PI * 2.0) / wisps);
                    float r = 0.78f * radiusMult;
                    float y = 0.85f + (float) Math.sin(t * 2.2f + i * 2.1f) * 0.38f;
                    float wx = (float) Math.cos(a) * r;
                    float wz = (float) Math.sin(a) * r;
                    drawTiltedCube(poseStack, collector, solidType, wx, y, wz, 0.11f, 0.14f, 0.11f, t + i, 0xFF10B981);
                    drawTiltedCube(poseStack, collector, translucentType, wx, y, wz, 0.15f, 0.18f, 0.15f, -t + i, 0x7734D399);
                }
                int sparks = Math.max(3, Math.round(4 * intScale));
                for (int i = 0; i < sparks; i++) {
                    float a = -t * 1.9f + i * ((float) (Math.PI * 2.0) / sparks);
                    float r = 0.65f * radiusMult;
                    drawTiltedCube(poseStack, collector, solidType, (float) Math.cos(a) * r, 0.25f + (i % 3) * 0.35f, (float) Math.sin(a) * r, 0.045f, 0.045f, 0.045f, t * 2.0f, 0xFFA7F3D0);
                }
            }
            case "cyber_matrix" -> {
                drawSegmentedRing(poseStack, collector, solidType, 0.08f, 0.82f * radiusMult, 10, 0.14f, 0.025f, 0.0f, 0.0f, t * 1.4f, 0xFF0EA5E9);
                int cubes = Math.max(4, 6 + extraCount);
                for (int i = 0; i < cubes; i++) {
                    float a = -t * 1.7f + i * ((float) (Math.PI * 2.0) / cubes);
                    float r = 0.78f * radiusMult;
                    float y = 0.38f + ((i % 3) * 0.45f) + (float) Math.sin(t * 2.5f + i) * 0.10f;
                    int col = (i % 2 == 0) ? 0xFF22D3EE : 0xFF10B981;
                    drawTiltedCube(poseStack, collector, solidType, (float) Math.cos(a) * r, y, (float) Math.sin(a) * r, 0.08f, 0.08f, 0.08f, t * 2.0f + i, col);
                }
            }
            case "lightning_storm" -> {
                int clouds = 4;
                for (int i = 0; i < clouds; i++) {
                    float a = t * 1.1f + i * ((float) (Math.PI * 2.0) / clouds);
                    float r = 0.72f * radiusMult;
                    float cx = (float) Math.cos(a) * r;
                    float cz = (float) Math.sin(a) * r;
                    float cy = 1.48f + (float) Math.sin(t * 2.0f + i) * 0.08f;
                    drawTiltedCube(poseStack, collector, solidType, cx, cy, cz, 0.22f, 0.09f, 0.14f, -a, 0xFF334155);
                    if (((int) (t * 8.0f) + i) % 3 == 0) {
                        poseStack.pushPose();
                        poseStack.translate(cx, cy - 0.18f, cz);
                        PoseCompat.rotate(poseStack, new Quaternionf().rotateY(-a).rotateZ(0.22f));
                        collector.submitCustomGeometry(poseStack, solidType, (pose, c) -> {
                            VoxelBoxRenderer.drawBoxCentered(pose, c, 0.0f, 0.06f, 0.0f, 0.032f, 0.14f, 0.032f, 0xFF38BDF8, FULL_BRIGHT);
                            VoxelBoxRenderer.drawBoxCentered(pose, c, 0.03f, -0.06f, 0.0f, 0.028f, 0.14f, 0.028f, 0xFFE0F2FE, FULL_BRIGHT);
                        });
                        poseStack.popPose();
                    }
                }
            }
            case "solar_eclipse" -> {
                drawSegmentedRing(poseStack, collector, solidType, 0.92f, 0.88f * radiusMult, 14, 0.14f, 0.045f, 0.48f, 0.22f, t * 1.6f, 0xFFFBBF24);
                drawSegmentedRing(poseStack, collector, solidType, 0.92f, 0.80f * radiusMult, 12, 0.13f, 0.045f, -0.52f, 0.30f, -t * 2.0f, 0xFF18181B);
                drawSegmentedRing(poseStack, collector, solidType, 0.10f, 0.72f * radiusMult, 8, 0.12f, 0.025f, 0.0f, 0.0f, t * 1.2f, 0xFFF97316);
            }
            case "celestial_nova" -> {
                drawSegmentedRing(poseStack, collector, solidType, 0.95f, 0.94f * radiusMult, 14, 0.13f, 0.035f, 0.42f, -0.25f, t * 1.3f, 0xFF818CF8);
                drawSegmentedRing(poseStack, collector, translucentType, 0.95f, 0.74f * radiusMult, 10, 0.12f, 0.03f, -0.45f, 0.28f, -t * 1.9f, 0xBB38BDF8);
                int planets = Math.max(3, Math.round(4 * intScale));
                for (int i = 0; i < planets; i++) {
                    float a = t * 1.5f + i * ((float) (Math.PI * 2.0) / planets);
                    float r = (0.76f + (i % 2) * 0.20f) * radiusMult;
                    float y = 0.95f + (float) Math.sin(a) * 0.35f;
                    int pCol = switch (i % 3) {
                        case 0 -> 0xFFFDE047;
                        case 1 -> 0xFFA855F7;
                        default -> 0xFF38BDF8;
                    };
                    drawOrbitStarCrystal(poseStack, collector, solidType, (float) Math.cos(a) * r, y, (float) Math.sin(a) * r, 0.075f, t * 2.4f + i, pCol);
                }
            }
            default -> {
                int count = 6;
                for (int i = 0; i < count; i++) {
                    float a = t * 1.4f + i * ((float) (Math.PI * 2.0) / count);
                    float r = 0.72f * radiusMult;
                    drawOrbitStarCrystal(poseStack, collector, solidType, (float) Math.cos(a) * r, 0.9f, (float) Math.sin(a) * r, 0.05f, t, 0xFF38BDF8);
                }
            }
        }

        if (pulse > 0.08f) {
            float pulseRadius = (0.75f + (1.0f - pulse) * 0.75f) * radiusMult;
            int pulseAlpha = Math.clamp(Math.round(pulse * 220.0f), 20, 220);
            int pulseCol = (pulseAlpha << 24) | 0xFFFFFF;
            drawSegmentedRing(poseStack, collector, translucentType, 0.16f, pulseRadius, 12, 0.14f, 0.035f, 0.0f, 0.0f, t * 4.0f, pulseCol);
        }
    }

    private static void drawOrbitStarCrystal(
            PoseStack poseStack,
            SubmitNodeCollector collector,
            RenderType renderType,
            float x, float y, float z,
            float size, float rot, int col
    ) {
        poseStack.pushPose();
        poseStack.translate(x, y, z);
        PoseCompat.rotate(poseStack, new Quaternionf().rotateY(rot).rotateX(rot * 0.5f));
        collector.submitCustomGeometry(poseStack, renderType, (pose, c) -> {
            VoxelBoxRenderer.drawBoxCentered(pose, c, 0.0f, 0.0f, 0.0f, size * 2.1f, size * 0.6f, size * 0.6f, col, FULL_BRIGHT);
            VoxelBoxRenderer.drawBoxCentered(pose, c, 0.0f, 0.0f, 0.0f, size * 0.6f, size * 2.1f, size * 0.6f, col, FULL_BRIGHT);
            VoxelBoxRenderer.drawBoxCentered(pose, c, 0.0f, 0.0f, 0.0f, size * 0.6f, size * 0.6f, size * 2.1f, col, FULL_BRIGHT);
        });
        poseStack.popPose();
    }

    private static void drawHeartVoxel(
            PoseStack poseStack,
            SubmitNodeCollector collector,
            RenderType renderType,
            float x, float y, float z,
            float s, float rotY, int col
    ) {
        poseStack.pushPose();
        poseStack.translate(x, y, z);
        PoseCompat.rotate(poseStack, new Quaternionf().rotateY(rotY));
        collector.submitCustomGeometry(poseStack, renderType, (pose, c) -> {
            VoxelBoxRenderer.drawBoxCentered(pose, c, -s * 0.55f, s * 0.45f, 0.0f, s, s * 0.9f, s * 0.6f, col, FULL_BRIGHT);
            VoxelBoxRenderer.drawBoxCentered(pose, c, s * 0.55f, s * 0.45f, 0.0f, s, s * 0.9f, s * 0.6f, col, FULL_BRIGHT);
            VoxelBoxRenderer.drawBoxCentered(pose, c, 0.0f, -s * 0.1f, 0.0f, s * 1.55f, s * 0.85f, s * 0.6f, col, FULL_BRIGHT);
            VoxelBoxRenderer.drawBoxCentered(pose, c, 0.0f, -s * 0.72f, 0.0f, s * 0.8f, s * 0.6f, s * 0.6f, col, FULL_BRIGHT);
        });
        poseStack.popPose();
    }

    private static void drawSnowflakeShard(
            PoseStack poseStack,
            SubmitNodeCollector collector,
            RenderType renderType,
            float x, float y, float z,
            float s, float rot, int col
    ) {
        poseStack.pushPose();
        poseStack.translate(x, y, z);
        PoseCompat.rotate(poseStack, new Quaternionf().rotateZ(rot).rotateY(rot * 0.6f));
        collector.submitCustomGeometry(poseStack, renderType, (pose, c) -> {
            VoxelBoxRenderer.drawBoxCentered(pose, c, 0.0f, 0.0f, 0.0f, s * 2.4f, s * 0.45f, s * 0.45f, col, FULL_BRIGHT);
            VoxelBoxRenderer.drawBoxCentered(pose, c, 0.0f, 0.0f, 0.0f, s * 0.45f, s * 2.4f, s * 0.45f, col, FULL_BRIGHT);
        });
        poseStack.popPose();
    }

    private static void drawRunePillar(
            PoseStack poseStack,
            SubmitNodeCollector collector,
            RenderType renderType,
            float x, float y, float z,
            float rotY, int col
    ) {
        poseStack.pushPose();
        poseStack.translate(x, y, z);
        PoseCompat.rotate(poseStack, new Quaternionf().rotateY(rotY));
        collector.submitCustomGeometry(poseStack, renderType, (pose, c) -> {
            VoxelBoxRenderer.drawBoxCentered(pose, c, 0.0f, 0.0f, 0.0f, 0.075f, 0.14f, 0.03f, 0xFF1E1B4B, FULL_BRIGHT);
            VoxelBoxRenderer.drawBoxCentered(pose, c, 0.0f, 0.035f, 0.008f, 0.045f, 0.025f, 0.032f, col, FULL_BRIGHT);
            VoxelBoxRenderer.drawBoxCentered(pose, c, -0.014f, -0.025f, 0.008f, 0.025f, 0.045f, 0.032f, col, FULL_BRIGHT);
        });
        poseStack.popPose();
    }

    private static void drawTiltedCube(
            PoseStack poseStack,
            SubmitNodeCollector collector,
            RenderType renderType,
            float x, float y, float z,
            float w, float h, float d,
            float rot, int col
    ) {
        poseStack.pushPose();
        poseStack.translate(x, y, z);
        PoseCompat.rotate(poseStack, new Quaternionf().rotateY(rot).rotateX(rot * 0.55f));
        collector.submitCustomGeometry(poseStack, renderType, (pose, c) ->
                VoxelBoxRenderer.drawBoxCentered(pose, c, 0.0f, 0.0f, 0.0f, w, h, d, col, FULL_BRIGHT));
        poseStack.popPose();
    }

    private static void drawSegmentedRing(
            PoseStack poseStack,
            SubmitNodeCollector collector,
            RenderType renderType,
            float centerY,
            float radius,
            int segments,
            float segLen,
            float segThickness,
            float tiltX,
            float tiltZ,
            float spinY,
            int col
    ) {
        poseStack.pushPose();
        poseStack.translate(0.0f, centerY, 0.0f);
        PoseCompat.rotate(poseStack, new Quaternionf().rotateX(tiltX).rotateZ(tiltZ).rotateY(spinY));
        for (int i = 0; i < segments; i++) {
            float a = i * ((float) (Math.PI * 2.0) / segments);
            poseStack.pushPose();
            poseStack.translate((float) Math.cos(a) * radius, 0.0f, (float) Math.sin(a) * radius);
            PoseCompat.rotate(poseStack, new Quaternionf().rotateY(-a));
            collector.submitCustomGeometry(poseStack, renderType, (pose, c) ->
                    VoxelBoxRenderer.drawBoxCentered(pose, c, 0.0f, 0.0f, 0.0f, segThickness, segThickness, segLen, col, FULL_BRIGHT));
            poseStack.popPose();
        }
        poseStack.popPose();
    }
}
