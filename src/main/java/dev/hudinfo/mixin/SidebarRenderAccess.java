package dev.hudinfo.mixin;
import net.minecraft.client.gui.*;import net.minecraft.world.scores.Objective;import org.spongepowered.asm.mixin.Mixin;import org.spongepowered.asm.mixin.gen.Invoker;
/** Exact vanilla oracle for an Actual Canvas with no customized presentation. */
@Mixin(Hud.class) public interface SidebarRenderAccess { @Invoker("displayScoreboardSidebar") void hudinfo$sidebar(GuiGraphicsExtractor g,Objective objective); }
