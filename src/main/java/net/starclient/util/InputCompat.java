package net.starclient.util;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;
//? if >=26.3 {
/*
import org.lwjgl.sdl.SDLMouse;
*/
//?} else {
import org.lwjgl.glfw.GLFW;
//?}

public final class InputCompat {
    public static final int KEY_UNKNOWN = -1;

    //? if >=26.3 {
    /*
    public static final int KEY_KP_SUBTRACT = 86;
    */
    //?} else {
    public static final int KEY_KP_SUBTRACT = 333;
    //?}

    private InputCompat() {
    }

    public static InputConstants.Type keyboardType() {
        //? if >=26.3 {
        /*
        return InputConstants.Type.KEYBOARD;
        */
        //?} else {
        return InputConstants.Type.KEYSYM;
        //?}
    }

    public static InputConstants.Key getKey(int key) {
        return keyboardType().getOrCreate(key);
    }

    public static boolean isKeyDown(int key) {
        if (key <= 0) {
            return false;
        }
        //? if >=26.3 {
        /*
        try {
            return InputConstants.isKeyDown(key);
        } catch (IndexOutOfBoundsException ignored) {
            return false;
        }
        */
        //?} else {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getWindow() == null) {
            return false;
        }
        return InputConstants.isKeyDown(mc.getWindow(), key);
        //?}
    }

    public static boolean isKeyDown(Window window, int key) {
        if (key <= 0) {
            return false;
        }
        //? if >=26.3 {
        /*
        return isKeyDown(key);
        */
        //?} else {
        if (window == null) {
            return false;
        }
        return InputConstants.isKeyDown(window, key);
        //?}
    }

    public static boolean isMouseButtonDown(int button) {
        //? if >=26.3 {
        /*
        if (button <= 0) {
            return false;
        }
        return (SDLMouse.nSDL_GetMouseState(0L, 0L) & (1 << (button - 1))) != 0;
        */
        //?} else {
        if (button < 0) {
            return false;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getWindow() == null) {
            return false;
        }
        return GLFW.glfwGetMouseButton(mc.getWindow().handle(), button) == GLFW.GLFW_PRESS;
        //?}
    }

    public static boolean isLeftMouseDown(Minecraft client) {
        //? if >=26.4 {
        /*
        return isMouseButtonDown(InputConstants.MOUSE_BUTTON_LEFT);
        */
        //?} else {
        return client != null && client.mouseHandler != null && client.mouseHandler.isLeftPressed();
        //?}
    }

    public static boolean isRightMouseDown(Minecraft client) {
        //? if >=26.4 {
        /*
        return isMouseButtonDown(InputConstants.MOUSE_BUTTON_RIGHT);
        */
        //?} else {
        return client != null && client.mouseHandler != null && client.mouseHandler.isRightPressed();
        //?}
    }

    public static String getKeyName(int key) {
        if (key <= 0) {
            return null;
        }
        //? if >=26.3 {
        /*
        String s = InputConstants.Type.KEYBOARD.getOrCreate(key).getDisplayName().getString();
        return (s == null || s.isBlank()) ? null : s;
        */
        //?} else {
        return GLFW.glfwGetKeyName(key, 0);
        //?}
    }
}
