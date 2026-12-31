"""Source adaptations for the 26.4.1 extraction and input contracts."""
import json
import re

FRAME = "dev.hudinfo.platform.Frame"
LEASE = "dev.hudinfo.inventory.container.PresentationLease"
GRAPHICS = r"(?:net\.minecraft\.client\.gui\.)?GuiGraphicsExtractor"
WIDGET = re.compile(
    r"(\bvoid (?:extractContents|extractWidgetRenderState|extractRenderState|extractTooltipForNextRenderPass)"
    r"\(" + GRAPHICS + r" (\w+)),\s*int (\w+),\s*int (\w+)(?:,\s*float (\w+))?\)\s*\{")


def signature(m):
    head, g, x, y, dt = m.groups()
    time = f" float {dt}={g}.partialTicks();" if dt else ""
    return f"{head}){{ int {x}={g}.mouseX(), {y}={g}.mouseY();{time}"


def screens(name, s):
    s = WIDGET.sub(signature, s)
    s = re.sub(r"ScreenEvents\.afterForeground\((\w+)\)\.register\(", FRAME + r".after(\1,", s)
    s = re.sub(r"((?:super|search|pin|w|box)\.extract(?:Contents|WidgetRenderState|RenderState|TooltipForNextRenderPass)"
               r"\((?:g|graphics)),\s*(?:mx|mouseX|x),\s*(?:my|mouseY|y)(?:,\s*(?:dt|delta|0))?\)", r"\1)", s)
    s = s.replace("history.extractRenderStateWithTooltipAndSubtitles(g,mx,my,delta)",
                  "history.extractRenderStateWithTooltipAndSubtitles(g)")
    s = s.replace("editor.extractRenderState(graphics, (int)localX(mouseX), (int)localY(mouseY), 0)",
                  FRAME + ".nested(graphics, (int)localX(mouseX), (int)localY(mouseY), editor::extractRenderState)")
    for parent, args in [("parent", "-100,-100,dt"), ("known", "-1,-1,0"),
                         ("samples.get(visibleBoxes.indexOf(box))", "-1,-1,0")]:
        s = s.replace(f"{parent}.extractRenderState(g,{args})",
                      f"g.extractWithoutMouse(() -> {parent}.extractRenderState(g))")
    s = re.sub(r"(?:net\.minecraft\.client\.gui\.screens\.inventory\.)?InventoryScreen"
               r"\.extractEntityInInventoryFollowsMouse\(", FRAME + ".entity(", s)
    s = s.replace("isHoveredOrFocused()", "isHighlighted()")
    return s


def pointer(m):
    obj, axis = m.group(1), m.group(2).upper()
    return f"{obj}.mouseHandler.getScaled{axis}Pos({obj}.getWindow())"


def input_mapping(s):
    s = re.sub(r"(\w+)\.mouseHandler\.([xy])pos\(\)\*[\w.()]+\.(?:width|height)/"
               r"(?:Math\.max\(1,(?:\w+\.getWindow\(\)|window)\.get(?:Width|Height)\(\)\)|"
               r"\w+\.getWindow\(\)\.get(?:Width|Height)\(\))", pointer, s)
    return re.sub(r"(?:Minecraft\.getInstance\(\)\.mouseHandler|mc\.mouseHandler|mouse)"
                  r"\.is(Left|Middle|Right)Pressed\(\)",
                  lambda m: LEASE + ".down(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_"
                  + m.group(1).upper() + ")", s)


def hud(name, s):
    if name == "HudInfoClient":
        s = re.sub(r"\(graphics,\s*delta\)\s*->\s*\{", "graphics -> { var delta = graphics.deltaTracker();", s)
    return re.sub(r"((?:original|callback)\.extractRenderState\(\w+),\s*delta\)", r"\1)", s)


def other(name, s):
    if name in ("HudText", "PreviewCard", "PreviewReader"):
        s = s.replace(".visit(", ".visitUnbounded(")
    if name in ("ContainerScreenAdapter", "InventoryLayoutEditor"):
        s = re.sub(r"(\.substrByWidth\([^;\n]+?\))\.getString\(\)", r"\1.getString(32767)", s)
    if name == "CreativeScreenAdapter":
        s = s.replace("screen.get().getTooltipFromContainerItem(stack)",
                      "net.minecraft.client.gui.screens.Screen.getTooltipFromItem(c,stack)")
    if name == "StandardContainerAdapter":
        s = re.sub(r"(\(\(ShulkerBoxBlock\).+?getColor\(\))\.getTextureDiffuseColor\(\)",
                   lambda m: m.group(1).split("0x986DAB:")[0] + "0x986DAB:net.minecraft.util.CommonColors."
                   "TEXTURE_TINT_COLORS.pick(" + m.group(1).split("0x986DAB:")[-1] + ")", s)
    if name == "StationInfo":
        s = s.replace("getNumberOfVisibleRecipes()", "getVisibleRecipes().size()")
    if name == "EnvironmentInfo":
        s = s.replace("import net.minecraft.world.level.biome.BiomeManager;", "")
        s = s.replace("private BiomeManager biomes;", "private boolean tracking;")
        s = s.replace("biomes != null", "tracking").replace("biomes = null;", "tracking = false;")
        start = s.index("biomes = level.getBiomeManager()")
        end = s.index("});", start) + 3
        s = s[:start] + "tracking = true;" + s[end:]
        s = s.replace("var holder = biomes.getBiome(pos);",
            """// Do not request missing terrain or report an unloaded neighbour as a known biome.
            boolean received = true;
            for (int cx = (x - 2) >> 4; cx <= (x + 2) >> 4; cx++)
                for (int cz = (z - 2) >> 4; cz <= (z + 2) >> 4; cz++)
                    if (level.getChunkSource().getChunk(cx, cz, ChunkStatus.FULL, false) == null)
                        received = false;
            var holder = received ? level.getBiome(pos) : null;""")
    return s.replace("RecipeBookTabButton", "ItemTabButton")


def transform(name, s):
    s = s.replace("net.minecraft.client.renderer.RenderPipelines", "net.minecraft.client.gui.GuiPipeline")
    s = s.replace("com.mojang.renderpearl.api.pipeline.RenderPipeline", "net.minecraft.client.gui.GuiPipeline")
    s = s.replace("Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;", "Lnet/minecraft/client/gui/GuiPipeline;")
    s = s.replace("RenderPipelines.GUI_TEXTURED", "GuiPipeline.TEXTURED")
    s = s.replace("RenderPipelines.GUI", "GuiPipeline.DEFAULT")
    s = s.replace("GuiPipeline.GUI_TEXTURED", "GuiPipeline.TEXTURED")
    s = re.sub(r"\bRenderPipeline\b", "GuiPipeline", s)
    s = re.sub(r"(GuiGraphicsExtractor g),int (\w+),int (\w+),(boolean hover,)?float (\w+),"
               r"(CallbackInfo \w+\)\s*\{)",
               lambda m: m[1] + "," + (m[4] or "") + m[6] + "int " + m[2] + "=g.mouseX(),"
               + m[3] + "=g.mouseY();float " + m[5] + "=g.partialTicks();", s)
    s = re.sub(r"(GuiGraphicsExtractor g),DeltaTracker delta,(CallbackInfo \w+\)\s*\{)",
               r"\1,\2var delta=g.deltaTracker();", s)
    s = screens(name, s)
    s = input_mapping(s)
    s = hud(name, s)
    return other(name, s)


def adapt(java, resources):
    # The new scroll areas receive native child events through the container.
    retired = ("NativeWidgetSelectorClickMixin", "NativeWidgetSelectorScrollMixin")
    for name in retired:
        del java["dev/hudinfo/mixin/" + name + ".java"]
    for path, data in java.items():
        name = path.rsplit("/", 1)[-1][:-5]
        java[path] = transform(name, data.decode("utf8")).encode("utf8")
    key = "hudinfo.mixins.json"
    desc = json.loads(resources[key])
    desc["client"] = [k for k in desc["client"] if k not in retired]
    desc["client"].extend(["FramePointerMixin", "SlotProjectionMixin", "SlotBoundsMixin",
                           "TabIdentity", "CreativeTabPaintMixin"])
    resources[key] = (json.dumps(desc, indent=2) + "\n").encode()
    resources["hudinfo.accesswidener"] += (
        b"\naccessible field net/minecraft/client/gui/components/AbstractWidget visible Z\n")
