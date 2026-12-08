package net.starclient.util;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import org.joml.Quaternionf;

public final class PoseCompat {
    private PoseCompat() {
    }

    public static void rotate(PoseStack poseStack, Quaternionf q) {
        //? if >=26.3 {
        /*
        poseStack.rotate(q);
        */
        //?} else {
        poseStack.mulPose(q);
        //?}
    }

    public static void rotateDegrees(PoseStack poseStack, Axis axis, float degrees) {
        //? if >=26.3 {
        /*
        poseStack.rotateDegrees(axis, degrees);
        */
        //?} else {
        poseStack.mulPose(axis.rotationDegrees(degrees));
        //?}
    }
}
