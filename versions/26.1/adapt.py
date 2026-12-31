"""Adapt the unified Gui and the original contextual bar renderer interfaces."""
import json
import re


def adapt(java, resources):
    for path, source in java.items():
        if b"net.minecraft.client.gui.Hud" in source or b"@Mixin(Hud.class)" in source:
            source = re.sub(rb"\bHud\b", b"Gui", source)
        for old, new in [
            (b"net/minecraft/client/gui/Hud;", b"net/minecraft/client/gui/Gui;"),
            (b".gui.hud", b".gui"),
            (b".gui.isHidden()", b".options.hideGui"),
            (b".gui.screen()", b".screen"),
            (b".gui.setScreen(", b".setScreen("),
            (b".gui.toastManager()", b".getToastManager()"),
            (b".gui.overlay()", b".getOverlay()"),
            (b"EntityTypes", b"EntityType"),
            (b"MenuTabBar", b"TabNavigationBar"),
            (b"ScreenEvents.afterForeground(", b"dev.hudinfo.compat.ScreenHooks.afterForeground("),
            (b"ScreenKeyboardEvents.allowCharType(", b"dev.hudinfo.compat.ScreenHooks.allowCharType("),
        ]:
            source = source.replace(old, new)
        source = re.sub(rb"\b(ExperienceBar|ContextualBar|JumpableVehicleBar)\b", rb"\1Renderer", source)
        if path.endswith("/AdvancementPresentation.java"):
            # In 26.1 the original screen computes the window origin as locals in the render method.
            source = source.replace(b"a.hudinfo$left()", b"((((AdvancementsScreen)(Object)a).width-252)/2)")
            source = source.replace(b"a.hudinfo$top()", b"((((AdvancementsScreen)(Object)a).height-140)/2)")
        java[path] = source
    mixins = json.loads(resources["hudinfo.mixins.json"])
    mixins["client"].extend(["ScreenHooksMixin", "CharacterHooksMixin", "ScopedTooltipMixin"])
    resources["hudinfo.mixins.json"] = (json.dumps(mixins, indent=2) + "\n").encode("utf8")
    for name in ("net/minecraft/client/gui/screens/advancements/AdvancementTabType",
                 "net/minecraft/world/inventory/ArmorSlot"):
        resources["hudinfo.accesswidener"] += f"\naccessible class {name}\n".encode("ascii")
