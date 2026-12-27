package cn.howxu.fcitx5imex;

import java.util.BitSet;

import static org.lwjgl.glfw.GLFW.*;

final class CompositionState {
    private final BitSet blocked = new BitSet();
    private boolean composing;
    private long graceUntil;
    private long handledUntil;

    synchronized void reset() {
        blocked.clear();
        composing = false;
        graceUntil = handledUntil = 0;
    }

    synchronized void update(boolean active, boolean x11) {
        if (active == composing) return;
        composing = active;
        long now = System.nanoTime();
        // XIM can unmap the candidate window before GLFW reports the ending key.
        graceUntil = !active && x11 && (handledUntil == 0 || now - handledUntil >= 0)
                ? now + 1_500_000_000L : 0;
        if (active) handledUntil = 0;
    }

    synchronized void committed() {
        graceUntil = 0;
        if (composing) handledUntil = System.nanoTime() + 250_000_000L;
    }

    synchronized boolean filter(int key, int action) {
        boolean control = switch (key) {
            case GLFW_KEY_BACKSPACE, GLFW_KEY_ESCAPE, GLFW_KEY_ENTER, GLFW_KEY_KP_ENTER,
                 GLFW_KEY_TAB, GLFW_KEY_LEFT, GLFW_KEY_RIGHT, GLFW_KEY_UP, GLFW_KEY_DOWN,
                 GLFW_KEY_DELETE, GLFW_KEY_HOME, GLFW_KEY_END, GLFW_KEY_PAGE_UP,
                 GLFW_KEY_PAGE_DOWN -> true;
            default -> false;
        };
        boolean candidate = (key >= GLFW_KEY_0 && key <= GLFW_KEY_9)
                || (key >= GLFW_KEY_KP_0 && key <= GLFW_KEY_KP_9)
                || key == GLFW_KEY_SPACE || key == GLFW_KEY_MINUS || key == GLFW_KEY_EQUAL
                || key == GLFW_KEY_LEFT_BRACKET || key == GLFW_KEY_RIGHT_BRACKET;
        if (!control && !candidate) {
            if (action == GLFW_PRESS) graceUntil = 0;
            return false;
        }
        if (action == GLFW_RELEASE) {
            boolean swallowed = blocked.get(key);
            blocked.clear(key);
            return swallowed;
        }
        long now = System.nanoTime();
        // Printable selection keys must not swallow fresh input after composition ends.
        boolean suppress = composing || (control && graceUntil != 0 && now - graceUntil < 0);
        graceUntil = 0;
        if (composing) handledUntil = now + 250_000_000L;
        if (action == GLFW_PRESS) blocked.set(key, suppress);
        // A press delivered to the game must also get its matching release.
        return suppress || blocked.get(key);
    }
}
