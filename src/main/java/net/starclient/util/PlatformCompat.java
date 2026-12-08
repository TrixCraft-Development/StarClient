package net.starclient.util;

import net.minecraft.util.Util;
//? if >=26.3 {
/*
import org.lwjgl.sdl.SDLMisc;
*/
//?}

import java.io.File;
import java.net.URI;
import java.nio.file.Path;

public final class PlatformCompat {
    private PlatformCompat() {
    }

    public static void openUri(String url) {
        if (url == null || url.isBlank()) {
            return;
        }
        //? if >=26.3 {
        /*
        SDLMisc.SDL_OpenURL(url);
        */
        //?} else {
        Util.getPlatform().openUri(url);
        //?}
    }

    public static void openUri(URI uri) {
        if (uri == null) {
            return;
        }
        //? if >=26.3 {
        /*
        SDLMisc.SDL_OpenURL(uri.toString());
        */
        //?} else {
        Util.getPlatform().openUri(uri);
        //?}
    }

    public static void openFile(File file) {
        if (file == null) {
            return;
        }
        //? if >=26.3 {
        /*
        openPath(file.toPath());
        */
        //?} else {
        Util.getPlatform().openFile(file);
        //?}
    }

    public static void openPath(Path path) {
        if (path == null) {
            return;
        }
        //? if >=26.3 {
        /*
        try {
            if (SDLMisc.SDL_OpenURL(path.toAbsolutePath().toUri().toString())) {
                return;
            }
        } catch (Throwable ignored) {
        }
        try {
            String target = path.toAbsolutePath().toString();
            Util.OS os = Util.getPlatform();
            if (os == Util.OS.WINDOWS) {
                new ProcessBuilder("explorer.exe", target).start();
            } else if (os == Util.OS.OSX) {
                new ProcessBuilder("open", target).start();
            } else {
                new ProcessBuilder("xdg-open", target).start();
            }
        } catch (Throwable ignored) {
        }
        */
        //?} else {
        Util.getPlatform().openPath(path);
        //?}
    }
}
