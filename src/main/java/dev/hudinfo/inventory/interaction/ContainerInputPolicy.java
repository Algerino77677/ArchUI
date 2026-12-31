package dev.hudinfo.inventory.interaction;

import com.mojang.blaze3d.platform.InputConstants;

/** Lock-key state is not an alternate inventory gesture. Other modifiers remain unsupported. */
public final class ContainerInputPolicy {
    public static boolean plain(int modifiers){return (modifiers & ~(InputConstants.MOD_CAPS_LOCK|InputConstants.MOD_NUM_LOCK))==0;}
    private ContainerInputPolicy(){}
}
