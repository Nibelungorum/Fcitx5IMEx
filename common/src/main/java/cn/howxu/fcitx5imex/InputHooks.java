package cn.howxu.fcitx5imex;

import java.util.function.IntConsumer;

public final class InputHooks {
    static final CompositionState STATE = new CompositionState();
    private static long window;

    private InputHooks() {}

    public static void install(long handle, IntConsumer commit) {
        if (handle == window || !System.getProperty("os.name").equals("Linux")) return;
        try {
            window = 0;
            NativeBridge.bind(handle, commit);
            window = handle;
        } catch (LinkageError | Exception e) {
            System.getLogger("fcitx5imex").log(System.Logger.Level.WARNING,
                    "Input filtering disabled: " + e);
        }
    }

    public static boolean filterKey(long handle, int key, int scancode, int action, int mods) {
        return handle == window && window != 0 && STATE.filter(key, action);
    }

    public static void onChar(long handle, int codePoint, int mods) {
        if (handle == window && window != 0) STATE.committed();
    }
}
