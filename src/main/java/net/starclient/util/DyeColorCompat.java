package net.starclient.util;

import net.minecraft.world.item.DyeColor;

public final class DyeColorCompat {
    private DyeColorCompat() {
    }

    public static int getTextColor(DyeColor color) {
        if (color == null) {
            return 0xFFFFFF;
        }
        return switch (color) {
            case WHITE -> 16777215;
            case ORANGE -> 16738335;
            case MAGENTA -> 16711935;
            case LIGHT_BLUE -> 10141901;
            case YELLOW -> 16776960;
            case LIME -> 12582656;
            case PINK -> 16738740;
            case GRAY -> 8421504;
            case LIGHT_GRAY -> 13882323;
            case CYAN -> 65535;
            case PURPLE -> 10494192;
            case BLUE -> 255;
            case BROWN -> 9127187;
            case GREEN -> 65280;
            case RED -> 16711680;
            case BLACK -> 0;
        };
    }
}
