package cn.howxu.fcitx5imex;

import org.lwjgl.glfw.GLFW;
import org.lwjgl.system.JNI;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.function.IntConsumer;

final class NativeBridge {
    private static boolean loaded;
    private static boolean x11;
    private static IntConsumer commit;

    private static native boolean startX11(long xid);
    private static native void stopX11();
    private static native boolean startWayland(long display, long surface);
    private static native void stopWayland();

    private static void load() throws IOException {
        try (var stream = NativeBridge.class.getResourceAsStream("/native/linux-x86_64/libfcitx5imex.so")) {
            if (stream == null) throw new IOException("Missing libfcitx5imex.so");
            var dir = Files.createTempDirectory("fcitx5imex-");
            var file = dir.resolve("libfcitx5imex.so");
            dir.toFile().deleteOnExit();
            file.toFile().deleteOnExit();
            Files.copy(stream, file);
            System.load(file.toString());
        }
        // Only X11 owns a thread. GLFW owns the Wayland display and its event loop.
        Runtime.getRuntime().addShutdownHook(new Thread(NativeBridge::stopX11, "fcitx5imex-stop"));
        loaded = true;
    }

    static void bind(long window, IntConsumer sink) throws IOException {
        if (!loaded) load();
        else if (x11) stopX11();
        else stopWayland();
        InputHooks.STATE.reset();
        commit = sink;
        var lib = GLFW.getLibrary();
        long platform = lib.getFunctionAddress("glfwGetPlatform");
        long xWindow = lib.getFunctionAddress("glfwGetX11Window");
        long wlDisplay = lib.getFunctionAddress("glfwGetWaylandDisplay");
        long wlWindow = lib.getFunctionAddress("glfwGetWaylandWindow");
        // GLFW 3.3 uses single-backend builds. Calling the wrong native accessor
        // on 3.4 raises GLFW_PLATFORM_UNAVAILABLE, so query the platform first.
        int backend = platform == 0 ? 0 : JNI.invokeI(platform);
        x11 = backend == 0x60004 || (platform == 0 && xWindow != 0 && wlDisplay == 0);
        boolean ok;
        if (x11 && xWindow != 0) {
            ok = startX11(JNI.invokePP(window, xWindow));
        } else if ((backend == 0x60003 || (platform == 0 && xWindow == 0))
                && wlDisplay != 0 && wlWindow != 0) {
            if (lib.getFunctionAddress("glfwSetPreeditCallback") != 0
                    || lib.getFunctionAddress("glfwSetIMEStatusCallback") != 0) {
                throw new IOException("GLFW already provides IME integration; not taking over");
            }
            ok = startWayland(JNI.invokeP(wlDisplay), JNI.invokePP(window, wlWindow));
        } else {
            throw new IOException("Cannot identify GLFW platform");
        }
        String name = x11 ? "X11/XWayland" : "Wayland text-input-v3";
        if (!ok) throw new IOException("Cannot initialize " + name);
        System.getLogger("fcitx5imex").log(System.Logger.Level.INFO, "Using " + name);
    }

    private static void onCompositionChanged(boolean active) {
        InputHooks.STATE.update(active, x11);
    }

    private static void onFocusLost() {
        InputHooks.STATE.reset();
    }

    private static void onCommit(byte[] utf8) {
        new String(utf8, StandardCharsets.UTF_8).codePoints().forEach(commit);
    }
}
