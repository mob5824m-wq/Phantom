package org.lwjgl.glfw;

import com.mojang.blaze3d.platform.InputConstants;

/**
 * 26.x-era stand-in for LWJGL's GLFW class: Minecraft 26 replaced GLFW with SDL, so the
 * GLFW classes are no longer on the classpath. The shared Phantom code keeps the historical
 * GLFW names for key constants and press/release actions, so this shim is compiled into 26.x
 * builds only and maps them onto the SDL-era values in {@link InputConstants}.
 */
public final class GLFW {
    private GLFW() {}

    public static final int GLFW_PRESS = InputConstants.PRESS;
    public static final int GLFW_RELEASE = InputConstants.RELEASE;
    public static final int GLFW_REPEAT = InputConstants.REPEAT;

    /** No key. Vanilla 26.x uses 0 for the unknown key (pre-26.x GLFW used -1). */
    public static final int GLFW_KEY_UNKNOWN = 0;

    // Key constants in GLFW naming, backed by the 26.x SDL scancodes.
    public static final int GLFW_KEY_A = InputConstants.KEY_A;
    public static final int GLFW_KEY_B = InputConstants.KEY_B;
    public static final int GLFW_KEY_D = InputConstants.KEY_D;
    public static final int GLFW_KEY_E = InputConstants.KEY_E;
    public static final int GLFW_KEY_F = InputConstants.KEY_F;
    public static final int GLFW_KEY_G = InputConstants.KEY_G;
    public static final int GLFW_KEY_H = InputConstants.KEY_H;
    public static final int GLFW_KEY_I = InputConstants.KEY_I;
    public static final int GLFW_KEY_J = InputConstants.KEY_J;
    public static final int GLFW_KEY_K = InputConstants.KEY_K;
    public static final int GLFW_KEY_L = InputConstants.KEY_L;
    public static final int GLFW_KEY_M = InputConstants.KEY_M;
    public static final int GLFW_KEY_N = InputConstants.KEY_N;
    public static final int GLFW_KEY_O = InputConstants.KEY_O;
    public static final int GLFW_KEY_P = InputConstants.KEY_P;
    public static final int GLFW_KEY_Q = InputConstants.KEY_Q;
    public static final int GLFW_KEY_R = InputConstants.KEY_R;
    public static final int GLFW_KEY_S = InputConstants.KEY_S;
    public static final int GLFW_KEY_T = InputConstants.KEY_T;
    public static final int GLFW_KEY_U = InputConstants.KEY_U;
    public static final int GLFW_KEY_V = InputConstants.KEY_V;
    public static final int GLFW_KEY_W = InputConstants.KEY_W;
    public static final int GLFW_KEY_X = InputConstants.KEY_X;
    public static final int GLFW_KEY_Y = InputConstants.KEY_Y;
    public static final int GLFW_KEY_Z = InputConstants.KEY_Z;

    public static final int GLFW_KEY_UP = InputConstants.KEY_UP;
    public static final int GLFW_KEY_DOWN = InputConstants.KEY_DOWN;
    public static final int GLFW_KEY_LEFT = InputConstants.KEY_LEFT;
    public static final int GLFW_KEY_RIGHT = InputConstants.KEY_RIGHT;

    public static final int GLFW_KEY_ESCAPE = InputConstants.KEY_ESCAPE;
    public static final int GLFW_KEY_SPACE = InputConstants.KEY_SPACE;
    public static final int GLFW_KEY_ENTER = InputConstants.KEY_RETURN;
    public static final int GLFW_KEY_BACKSPACE = InputConstants.KEY_BACKSPACE;
    public static final int GLFW_KEY_DELETE = InputConstants.KEY_DELETE;
    public static final int GLFW_KEY_INSERT = InputConstants.KEY_INSERT;

    public static final int GLFW_KEY_LEFT_SHIFT = InputConstants.KEY_LSHIFT;
    public static final int GLFW_KEY_RIGHT_SHIFT = InputConstants.KEY_RSHIFT;
    public static final int GLFW_KEY_LEFT_CONTROL = InputConstants.KEY_LCONTROL;
    public static final int GLFW_KEY_RIGHT_CONTROL = InputConstants.KEY_RCONTROL;

    /** Keypad Enter has no constant in 26.x's InputConstants; 88 is the SDL keypad-Enter scancode. */
    public static final int GLFW_KEY_KP_ENTER = 88;

    /**
     * Polls a key's state. The window handle is ignored on the SDL era — the keyboard state is
     * global (the game window owns the keyboard while it is focused, matching the pre-26.x
     * behaviour for Phantom's use).
     */
    public static int glfwGetKey(long window, int key) {
        return InputConstants.isKeyDown(key) ? GLFW_PRESS : GLFW_RELEASE;
    }
}
