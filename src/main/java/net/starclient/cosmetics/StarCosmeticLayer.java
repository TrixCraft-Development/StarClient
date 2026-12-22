package net.starclient.cosmetics;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerCapeModel;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.EquipmentAssetManager;
import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.equipment.Equippable;
import net.starclient.module.PerformanceState;
import net.starclient.util.PoseCompat;
import org.joml.Quaternionf;
import org.jspecify.annotations.NonNull;

public class StarCosmeticLayer extends RenderLayer<AvatarRenderState, PlayerModel> {

    private final PlayerCapeModel vanillaCapeModel;
    private final EquipmentAssetManager equipmentAssets;

    public StarCosmeticLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent, EquipmentAssetManager equipmentAssets) {
        super(parent);
        this.vanillaCapeModel = new PlayerCapeModel(PlayerCapeModel.createCapeLayer().bakeRoot());
        this.equipmentAssets = equipmentAssets;
    }

    private boolean isWearingElytra(ItemStack chest) {
        if (chest == null || chest.isEmpty()) return false;
        if (chest.is(Items.ELYTRA) || chest.has(DataComponents.GLIDER)) {
            return true;
        }
        Equippable equippable = chest.get(DataComponents.EQUIPPABLE);
        if (equippable == null || equippable.assetId().isEmpty() || this.equipmentAssets == null) {
            return false;
        }
        EquipmentClientInfo info = this.equipmentAssets.get(equippable.assetId().get());
        return !info.getLayers(EquipmentClientInfo.LayerType.WINGS).isEmpty();
    }

    @Override
    public void submit(@NonNull PoseStack poseStack, @NonNull SubmitNodeCollector submitNodeCollector, int packedLight, AvatarRenderState state, float yRot, float xRot) {
        if (state.isInvisible || PerformanceState.shouldApplyPlayerCosmeticLod(state)) return;

        Minecraft client = Minecraft.getInstance();
        CosmeticManager cosmetics = CosmeticManager.getInstance();
        if (cosmetics == null) return;

        boolean isGuiPreview = (state.id == 0);
        boolean isLocal = (client.player != null && state.id == client.player.getId());
        CosmeticManager.RemoteLoadout remoteLoadout = null;
        if (!isGuiPreview && !isLocal) {
            if (client.level != null) {
                net.minecraft.world.entity.Entity e = client.level.getEntity(state.id);
                if (e instanceof net.minecraft.client.player.AbstractClientPlayer remotePlayer) {
                    remoteLoadout = cosmetics.getRemoteLoadout(remotePlayer.getUUID(), remotePlayer.getName().getString());
                }
            }
            if (remoteLoadout == null) {
                return;
            }
        }

        // 1. Render Cape: Hidden when wearing an Elytra (matching vanilla Minecraft where the cape turns into the Elytra).
        CapeCosmetic cape = isGuiPreview
                ? cosmetics.getPreviewOrEquippedCapeCosmetic()
                : (remoteLoadout != null ? cosmetics.buildCapeCosmetic(remoteLoadout.capeId()) : cosmetics.getEquippedCapeCosmetic());
        if (cape != null && !isWearingElytra(state.chestEquipment)) {
            boolean useWavey = remoteLoadout == null && cosmetics.hasWavePhysicsPermission() && cosmetics.isCapeWindSway();
            if (useWavey) {
                renderWaveyCape(poseStack, submitNodeCollector, packedLight, state, cosmetics, cape);
            } else {
                renderVanillaCape(poseStack, submitNodeCollector, packedLight, state, cape);
            }
        }

        // 2. Render 3D Wings (with Smart Elytra Auto-Hide when wearing Elytra in world)
        String wingsId = isGuiPreview
                ? cosmetics.getPreviewOrEquippedWings()
                : (remoteLoadout != null ? remoteLoadout.wingsId() : cosmetics.getEquippedWings());
        if (wingsId != null && !wingsId.isEmpty() && !"none".equals(wingsId)
                && (isGuiPreview || !(cosmetics.isAutoHideElytraWings() && isWearingElytra(state.chestEquipment)))) {
            poseStack.pushPose();
            this.getParentModel().body.translateAndRotate(poseStack);
            Cosmetic3DModels.renderWings(poseStack, submitNodeCollector, packedLight, state, wingsId);
            poseStack.popPose();
        }

        // 3. Render 3D Headwear (with Smart Helmet Auto-Hide when wearing a helmet in world)
        String headwearId = isGuiPreview
                ? cosmetics.getPreviewOrEquippedHeadwear()
                : (remoteLoadout != null ? remoteLoadout.headwearId() : cosmetics.getEquippedHeadwear());
        if (headwearId != null && !headwearId.isEmpty() && !"none".equals(headwearId)
                && (isGuiPreview || !(cosmetics.isAutoHideHelmetHeadwear() && !state.headEquipment.isEmpty()))) {
            poseStack.pushPose();
            this.getParentModel().head.translateAndRotate(poseStack);
            Cosmetic3DModels.renderHeadwear(poseStack, submitNodeCollector, packedLight, headwearId);
            poseStack.popPose();
        }

        // 4. Render 3D Companion Pet (hidden in 1st-person; studio preview sits beside player)
        String petId = isGuiPreview
                ? cosmetics.getPreviewOrEquippedPet()
                : (remoteLoadout != null ? remoteLoadout.petId() : cosmetics.getEquippedPet());
        if (petId != null && !petId.isEmpty() && !"none".equals(petId)) {
            renderCompanionPet(poseStack, submitNodeCollector, packedLight, state, client, petId, isGuiPreview);
        }

        // 5. Render 3D Hybrid Aura around player (Studio preview & 3rd-person world; 1st-person handled via ground-ring particles)
        String auraId = isGuiPreview
                ? cosmetics.getPreviewOrEquippedAura()
                : (remoteLoadout != null ? remoteLoadout.auraId() : cosmetics.getEquippedAura());
        if (auraId != null && !auraId.isEmpty() && !"none".equals(auraId)) {
            renderAura(poseStack, submitNodeCollector, packedLight, state, client, cosmetics, auraId, isGuiPreview);
        }
    }

    private void renderWaveyCape(PoseStack poseStack, SubmitNodeCollector submitNodeCollector, int packedLight,
                                AvatarRenderState state, CosmeticManager cosmetics, CapeCosmetic cape) {
        poseStack.pushPose();
        this.getParentModel().body.translateAndRotate(poseStack);

        // Position on back at shoulders
        poseStack.translate(0.0f, 0.0f, 0.125f);

        float speed = cosmetics.getCapeWaveSpeed();
        float amp = cosmetics.getCapeWaveAmplitude();
        boolean wind = cosmetics.isCapeWindSway();

        int segments = 16;
        float segHeight = 0.0625f;

        float[] yPts = new float[segments + 1];
        float[] zPts = new float[segments + 1];
        float[] xPts = new float[segments + 1];

        yPts[0] = 0.0f;
        zPts[0] = 0.0f;
        xPts[0] = 0.0f;

        float t = (System.currentTimeMillis() % 10000000) * 0.001f;
        float lean = state.capeLean * 0.5f;
        if (state.fallFlyingScale() > 0.0f) {
            lean *= (1.0f - state.fallFlyingScale());
        }
        float flapDeg = Math.clamp(6.0f + lean + state.capeFlap * 0.6f, -10.0f, 92.0f);
        float baseAngle = (float) Math.toRadians(flapDeg);

        for (int i = 0; i < segments; i++) {
            float segRatio = i / 15.0f;
            float wave = (float) Math.sin(t * 6.0f * speed - i * 0.42f) * 0.08f * amp;
            float bend = (float) Math.pow(segRatio, 1.35) * (float) Math.toRadians(state.capeFlap * 0.55f);
            float windSway = wind ? (float) Math.sin(t * 2.8f * speed + i * 0.25f) * 0.04f * amp : 0.0f;

            float angle = baseAngle + bend + wave + windSway;
            yPts[i + 1] = yPts[i] + (float) Math.cos(angle) * segHeight;
            zPts[i + 1] = zPts[i] + (float) Math.sin(angle) * segHeight;

            xPts[i + 1] = (float) Math.sin(Math.toRadians(state.capeLean2)) * (i * 0.012f);
        }

        float halfW = 0.3125f;
        float thickness = 0.04f;

        RenderType renderType = RenderTypes.entitySolid(cape.textureId());

        submitNodeCollector.submitCustomGeometry(poseStack, renderType, (pose, consumer) -> {
            for (int i = 0; i < segments; i++) {
                float v0 = i / 32.0f;
                float v1 = (i + 1) / 32.0f;

                float yA = yPts[i];
                float zA = zPts[i];
                float xOffA = xPts[i];

                float yB = yPts[i + 1];
                float zB = zPts[i + 1];
                float xOffB = xPts[i + 1];

                // 1. Outer Face (visible top of cape)
                float u0Outer = 1.0f / 64.0f;
                float u1Outer = 10.0f / 64.0f;
                addDoubleSidedQuad(pose, consumer,
                        -halfW + xOffA, yA, zA, u0Outer, v0,
                        halfW + xOffA, yA, zA, u1Outer, v0,
                        halfW + xOffB, yB, zB, u1Outer, v1,
                        -halfW + xOffB, yB, zB, u0Outer, v1,
                        packedLight);

                // 2. Inner Face (underside facing player's back)
                float u0Inner = 12.0f / 64.0f;
                float u1Inner = 21.0f / 64.0f;
                addDoubleSidedQuad(pose, consumer,
                        halfW + xOffA, yA, zA - thickness, u1Inner, v0,
                        -halfW + xOffA, yA, zA - thickness, u0Inner, v0,
                        -halfW + xOffB, yB, zB - thickness, u0Inner, v1,
                        halfW + xOffB, yB, zB - thickness, u1Inner, v1,
                        packedLight);

                // 3. Left Edge Strip
                addDoubleSidedQuad(pose, consumer,
                        -halfW + xOffA, yA, zA - thickness, 0.0f, v0,
                        -halfW + xOffA, yA, zA, 1.0f / 64.0f, v0,
                        -halfW + xOffB, yB, zB, 1.0f / 64.0f, v1,
                        -halfW + xOffB, yB, zB - thickness, 0.0f, v1,
                        packedLight);

                // 4. Right Edge Strip
                addDoubleSidedQuad(pose, consumer,
                        halfW + xOffA, yA, zA, 11.0f / 64.0f, v0,
                        halfW + xOffA, yA, zA - thickness, 12.0f / 64.0f, v0,
                        halfW + xOffB, yB, zB - thickness, 12.0f / 64.0f, v1,
                        halfW + xOffB, yB, zB, 11.0f / 64.0f, v1,
                        packedLight);
            }

            // Top Cap (u: 1..10/64, v: 0..1/32)
            addDoubleSidedQuad(pose, consumer,
                    -halfW + xPts[0], yPts[0], zPts[0], 1.0f / 64.0f, 0.0f,
                    halfW + xPts[0], yPts[0], zPts[0], 10.0f / 64.0f, 0.0f,
                    halfW + xPts[0], yPts[0], zPts[0] - thickness, 10.0f / 64.0f, 1.0f / 32.0f,
                    -halfW + xPts[0], yPts[0], zPts[0] - thickness, 1.0f / 64.0f, 1.0f / 32.0f,
                    packedLight);

            // Bottom Cap (u: 11..20/64, v: 0..1/32)
            int last = segments;
            addDoubleSidedQuad(pose, consumer,
                    -halfW + xPts[last], yPts[last], zPts[last] - thickness, 11.0f / 64.0f, 0.0f,
                    halfW + xPts[last], yPts[last], zPts[last] - thickness, 20.0f / 64.0f, 0.0f,
                    halfW + xPts[last], yPts[last], zPts[last], 20.0f / 64.0f, 1.0f / 32.0f,
                    -halfW + xPts[last], yPts[last], zPts[last], 11.0f / 64.0f, 1.0f / 32.0f,
                    packedLight);
        });

        poseStack.popPose();
    }

    private void renderVanillaCape(PoseStack poseStack, SubmitNodeCollector submitNodeCollector, int packedLight,
                                  AvatarRenderState state, CapeCosmetic cape) {
        poseStack.pushPose();
        if (!state.chestEquipment.isEmpty()) {
            poseStack.translate(0.0f, -0.053125f, 0.06875f);
        }
        RenderType renderType = RenderTypes.entitySolid(cape.textureId());
        //? if >=26.3 {
        /*
        submitNodeCollector.submitModel(this.vanillaCapeModel, state, poseStack, renderType, packedLight, OverlayTexture.NO_OVERLAY, state.outlineColor);
        */
        //?} else {
        submitNodeCollector.submitModel(this.vanillaCapeModel, state, poseStack, renderType, packedLight, OverlayTexture.NO_OVERLAY, state.outlineColor, null);
        //?}
        poseStack.popPose();
    }

    private void renderCompanionPet(
            PoseStack poseStack,
            SubmitNodeCollector submitNodeCollector,
            int packedLight,
            AvatarRenderState state,
            Minecraft client,
            String petId,
            boolean isGuiPreview
    ) {
        if (isGuiPreview) {
            boolean aerial = PetCompanionManager.isAerial(petId);
            float t = (System.currentTimeMillis() % 1_000_000L) * 0.0035f;
            float bob = aerial ? (float) Math.sin(t) * 0.06f : 0.0f;

            poseStack.pushPose();
            // Undo LivingEntityRenderer model-origin flip so +Y is up and pet stands beside feet
            poseStack.translate(0.0f, 1.501f, 0.0f);
            poseStack.scale(-1.0f, -1.0f, 1.0f);
            poseStack.translate(-0.68f, aerial ? (1.35f + bob) : 0.0f, 0.10f);
            PoseCompat.rotate(poseStack, new Quaternionf().rotateY((float) Math.PI + 0.25f));
            Cosmetic3DModels.renderPet(poseStack, submitNodeCollector, packedLight, petId, t * 2.0f, 0.35f, false, 0.0f);
            poseStack.popPose();
            return;
        }

        if (client.options.getCameraType().isFirstPerson() || state.isSpectator) {
            return;
        }

        PetCompanionManager.PetRenderSnapshot snap = PetCompanionManager.getSnapshot(petId);
        if (snap == null) {
            return;
        }

        poseStack.pushPose();
        // Undo LivingEntityRenderer translate(0, -1.501, 0) back to entity root (state.x, state.y + crouchOffset, state.z)
        poseStack.translate(0.0f, 1.501f, 0.0f);
        // Reset orientation & scale to pure camera-relative world axes so pet never pitches with player crouch/elytra
        org.joml.Matrix4f poseMat = poseStack.last().pose();
        float tx = poseMat.m30();
        float ty = poseMat.m31();
        float tz = poseMat.m32();
        poseMat.identity().translation(tx, ty, tz);
        poseStack.last().normal().identity();

        if (state.isCrouching) {
            poseStack.translate(0.0f, 0.125f * Math.max(0.1f, state.scale), 0.0f);
        }
        poseStack.translate(
                (float) (snap.x() - state.x),
                (float) (snap.y() - state.y),
                (float) (snap.z() - state.z)
        );
        // Rotate by Minecraft entity yaw (yaw 0 faces +Z)
        PoseCompat.rotate(poseStack, new Quaternionf().rotateY((float) Math.toRadians(-snap.yaw())));
        Cosmetic3DModels.renderPet(
                poseStack,
                submitNodeCollector,
                packedLight,
                petId,
                snap.walkPhase(),
                snap.speed(),
                snap.afk(),
                snap.celebrateFactor()
        );
        poseStack.popPose();
    }

    private void renderAura(
            PoseStack poseStack,
            SubmitNodeCollector submitNodeCollector,
            int packedLight,
            AvatarRenderState state,
            Minecraft client,
            CosmeticManager cosmetics,
            String auraId,
            boolean isGuiPreview
    ) {
        if (!isGuiPreview) {
            if (client.options.getCameraType().isFirstPerson() || state.isSpectator) {
                return;
            }
            if (!CosmeticAuraManager.shouldRenderWorldAura(client.player, cosmetics)) {
                return;
            }
        }

        poseStack.pushPose();
        // Undo LivingEntityRenderer translate(0, -1.501, 0) back to upright feet origin (y=0 feet -> y=1.8 head)
        poseStack.translate(0.0f, 1.501f, 0.0f);
        if (isGuiPreview) {
            poseStack.scale(-1.0f, -1.0f, 1.0f);
        } else {
            org.joml.Matrix4f poseMat = poseStack.last().pose();
            float tx = poseMat.m30();
            float ty = poseMat.m31();
            float tz = poseMat.m32();
            poseMat.identity().translation(tx, ty, tz);
            poseStack.last().normal().identity();
            if (state.isCrouching) {
                poseStack.translate(0.0f, 0.125f * Math.max(0.1f, state.scale), 0.0f);
            }
        }
        Cosmetic3DModels.renderAura(poseStack, submitNodeCollector, packedLight, state, auraId, cosmetics.getAuraIntensity(), isGuiPreview);
        poseStack.popPose();
    }

    private static void addDoubleSidedQuad(PoseStack.Pose pose, VertexConsumer consumer,
                                           float x0, float y0, float z0, float u0, float v0,
                                           float x1, float y1, float z1, float u1, float v1,
                                           float x2, float y2, float z2, float u2, float v2,
                                           float x3, float y3, float z3, float u3, float v3,
                                           int light) {
        // Front face
        consumer.addVertex(pose, x0, y0, z0).setColor(255, 255, 255, 255).setUv(u0, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0.0f, 1.0f, 0.0f);
        consumer.addVertex(pose, x1, y1, z1).setColor(255, 255, 255, 255).setUv(u1, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0.0f, 1.0f, 0.0f);
        consumer.addVertex(pose, x2, y2, z2).setColor(255, 255, 255, 255).setUv(u2, v2).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0.0f, 1.0f, 0.0f);
        consumer.addVertex(pose, x3, y3, z3).setColor(255, 255, 255, 255).setUv(u3, v3).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0.0f, 1.0f, 0.0f);

        // Back face (reverse vertex order)
        consumer.addVertex(pose, x3, y3, z3).setColor(255, 255, 255, 255).setUv(u3, v3).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0.0f, -1.0f, 0.0f);
        consumer.addVertex(pose, x2, y2, z2).setColor(255, 255, 255, 255).setUv(u2, v2).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0.0f, -1.0f, 0.0f);
        consumer.addVertex(pose, x1, y1, z1).setColor(255, 255, 255, 255).setUv(u1, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0.0f, -1.0f, 0.0f);
        consumer.addVertex(pose, x0, y0, z0).setColor(255, 255, 255, 255).setUv(u0, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0.0f, -1.0f, 0.0f);
    }
}
