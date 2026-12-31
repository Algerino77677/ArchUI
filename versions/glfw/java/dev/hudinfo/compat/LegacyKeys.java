package dev.hudinfo.compat;

import com.mojang.blaze3d.platform.InputConstants;

/** The shared profile stores SDL scancodes. GLFW KeyMapping uses key symbols.
 * Unknown symbols stay unbound so a profile never binds a different key by accident. */
public final class LegacyKeys {
    private static final int[] KEYS = new int[232];
    static {
        java.util.Arrays.fill(KEYS, -1);
        range(4, 26, InputConstants.KEY_A);
        range(30, 9, InputConstants.KEY_1);
        set(39, 48, 257, 256, 259, 258, 32, 45, 61, 91, 93, 92, -1, 59, 39, 96, 44, 46, 47, 280);
        range(58, 12, InputConstants.KEY_F1);
        set(70, 283, 281, 284, 260, 268, 266, 261, 269, 267, 262, 263, 264, 265, 282, 331, 332, 333, 334, 335);
        range(89, 9, InputConstants.KEY_NUMPAD1);
        set(98, 320, 330, -1, 348, -1, 336);
        range(104, 12, InputConstants.KEY_F13);
        set(224, 341, 340, 342, 343, 345, 344, 346, 347);
    }

    private LegacyKeys() {}

    private static void range(int code, int count, int key) {
        for (int i = 0; i < count; i++) KEYS[code + i] = key + i;
    }

    private static void set(int code, int... values) {
        System.arraycopy(values, 0, KEYS, code, values.length);
    }

    public static InputConstants.Key binding(int code) {
        int symbol = code >= 0 && code < KEYS.length ? KEYS[code] : -1;
        return symbol < 0 ? InputConstants.UNKNOWN : InputConstants.Type.KEYSYM.getOrCreate(symbol);
    }

    public static int code(int symbol) {
        if (symbol >= 0)
            for (int i = 4; i < KEYS.length; i++) if (KEYS[i] == symbol) return i;
        return -1;
    }
}
