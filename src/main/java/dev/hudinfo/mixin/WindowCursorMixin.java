package dev.hudinfo.mixin;

import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.platform.cursor.CursorType;
import dev.hudinfo.HudInfoClient;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(Window.class)
abstract class WindowCursorMixin {
    @ModifyVariable(method = "selectCursor", at = @At("HEAD"), argsOnly = true)
    private CursorType hudinfo$menuCursor(CursorType original) {
        var app = HudInfoClient.instance();
        var client = Minecraft.getInstance();
        return app == null || app.inventoryInfo() == null || client == null || !client.isSameThread()
            ? original : app.menuCursor().resolve(original, client, app);
    }
}
