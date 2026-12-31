"""Rendering and input names used before the 26.x game releases."""
import json
import re


def adapt(java, resources):
    names = {
        "GuiGraphicsExtractor": "GuiGraphics",
        "handleContainerInput": "handleInventoryMouseClick",
        "net.minecraft.client.multiplayer.chat.GuiMessage": "net.minecraft.client.GuiMessage",
        "net/minecraft/client/multiplayer/chat/GuiMessage": "net/minecraft/client/GuiMessage",
        "net.minecraft.client.renderer.state.gui": "net.minecraft.client.gui.render.state",
        "net/minecraft/client/renderer/state/gui": "net/minecraft/client/gui/render/state",
        "Screens.getWidgets(": "Screens.getButtons(",
        "VanillaHudElements.MOB_EFFECTS": "VanillaHudElements.STATUS_EFFECTS",
        "FarmlandBlock": "FarmBlock",
        "Reader.of(json)": "new java.io.StringReader(json.toString())",
        "PlayerFaceExtractor.extractRenderState": "PlayerFaceRenderer.draw",
        "registerReloadListener(": "registerReloader(",
        "client.getWindow().isFocused()": "client.isWindowActive()",
        ".addGuiElement(": ".submitGuiElement(",
        ".getSelectedItemIndex(": ".getSelectedItem(",
        ".allItemsCopyStream()": ".stream()",
        ".graphics().outline(": ".graphics().renderOutline(",
        ".horizontalLine(": ".hLine(",
        ".verticalLine(": ".vLine(",
        "net.fabricmc.fabric.api.client.keymapping": "net.fabricmc.fabric.api.client.keybinding",
        "KeyMappingHelper": "KeyBindingHelper",
        "registerKeyMapping": "registerKeyBinding",
        "net.fabricmc.fabric.api.client.creativetab": "net.fabricmc.fabric.api.client.itemgroup",
        "FabricCreativeModeInventoryScreen": "FabricCreativeInventoryScreen",
        "getCreativeModeTabsOnPage": "getItemGroupsOnPage",
        "getSelectedCreativeModeTab": "getSelectedItemGroup",
        "setSelectedCreativeModeTab": "setSelectedItemGroup",
        "extractRenderStateWithTooltipAndSubtitles": "renderWithTooltipAndSubtitles",
        "extractWidgetRenderState": "renderWidget",
        "extractRenderState": "render",
        "extractDeferredElements(IIF)": "renderDeferredElements()",
        "beforeExtract": "beforeRender",
        "afterExtract": "afterRender",
    }
    graphics = {
        "text": "drawString", "outline": "renderOutline", "centeredText": "drawCenteredString",
        "item": "renderItem", "fakeItem": "renderFakeItem", "itemDecorations": "renderItemDecorations",
        "tooltip": "renderTooltip", "entity": "submitEntityRenderState",
    }
    for name, data in list(java.items()):
        text = data.decode("utf8")
        for old, new in names.items():
            text = text.replace(old, new)
        if "FabricCreativeInventoryScreen" in text:
            text = text.replace(".getSelectedTab()", ".getSelectedItemGroup()")
            text = text.replace(".setSelectedTab(", ".setSelectedItemGroup(")
            text = text.replace(".getTabsOnPage(", ".getItemGroupsOnPage(")
        text = re.sub(r'\bContainerInput\b', 'ClickType', text)
        text = re.sub(r'\bextract([A-Z]\w*)', r'render\1', text)
        for old, new in graphics.items():
            text = re.sub(r'\b(g|graphics|target)\.' + old + r'\(', r'\1.' + new + '(', text)
            text = text.replace("GuiGraphics;" + old + "(", "GuiGraphics;" + new + "(")
        if "ItemStackTemplate" in text:
            text = text.replace("net.minecraft.world.item.ItemStackTemplate", "dev.hudinfo.compat.StackSnapshot")
            text = text.replace("ItemStackTemplate", "StackSnapshot")
            text = text.replace(";", ";\nimport dev.hudinfo.compat.StackSnapshot;", 1)
        if name.endswith("ItemTooltipPresentationMixin.java"):
            text = text.replace('method="tooltip"', 'method="renderTooltip"')
        java[name] = text.encode("utf8")

        java[name] = legacy(name.split("/")[-1], java[name].decode("utf8")).encode("utf8")
    mixins = json.loads(resources["hudinfo.mixins.json"])
    mixins["client"].append("ChatLineOwnerMixin")
    split_owners(java, mixins["client"])
    resources["hudinfo.accesswidener"] = resources["hudinfo.accesswidener"].rstrip() + b"""
accessible class net/minecraft/client/gui/GuiGraphics$ScissorStack
accessible field net/minecraft/client/gui/GuiGraphics guiRenderState Lnet/minecraft/client/gui/render/state/GuiRenderState;
accessible field net/minecraft/client/gui/GuiGraphics scissorStack Lnet/minecraft/client/gui/GuiGraphics$ScissorStack;
"""
    resources["hudinfo.mixins.json"] = (json.dumps(mixins, indent=2) + "\n").encode("utf8")


def legacy(name, text):
    if name == "EnvironmentInfo.java":
        text = text.replace("import net.minecraft.world.clock.WorldClocks;", "")
        text = text.replace("type.defaultClock().filter(clock -> clock.is(WorldClocks.OVERWORLD)).isPresent()",
                            "level.dimension().equals(net.minecraft.world.level.Level.OVERWORLD)")
        text = text.replace("level.getDefaultClockTime()", "level.getDayTime()")
    if name == "AdvancementData.java":
        text = text.replace("StackSnapshot.fromNonEmptyStack(new ItemStack(Items.IRON_PICKAXE))", "new ItemStack(Items.IRON_PICKAXE)")
    if name == "AdvancementPresentation.java":
        text = text.replace("new ItemStack(template.item(),template.count(),template.components())", "template.copy()")
        text = text.replace("t.renderIcon(", "t.drawIcon(")
    if name in {"AdvancementWidgetMixin.java", "AdvancementTabMixin.java"}:
        for old, new in [("renderHover","drawHover"), ("renderConnectivity","drawConnectivity"),
                         ("renderContents","drawContents"),("renderTab","drawTab"), ("renderIcon","drawIcon"),
                         ("renderTooltips","drawTooltips"), ('method="render"', 'method="draw"'),
                         ("child.render(", "child.draw(")]:
            text = text.replace(old, new)
    if name == "FoodInfo.java":
        text = text.replace("value.sprite())),Component.empty()).withColor", "value.sprite()))).withColor")
    if name == "NearbyPanel.java":
        text = text.replace("java.util.Optional.empty(),tooltipPositioner(r),x,y,true,null",
                            "tooltipPositioner(r),x,y,true")
    if name == "ContainerSyncObserver.java":
        text = text.replace("p.pos().x(),p.pos().z()", "p.pos().x,p.pos().z")
    if name == "StandardContainerAdapter.java":
        text = text.replace("bag?bundle.items():container.nonEmptyItems()",
            "(bag?bundle.itemCopyStream():container.nonEmptyStream()).map(StackSnapshot::fromNonEmptyStack).toList()")
        text = text.replace("bundle.weight().result().map(f->f.doubleValue()).orElse(null)", "bundle.weight().doubleValue()")
        text = text.replace("var t=bundle.items().get(i);result.add(new SlotData(i,new ItemStack(t.item(),t.count(),t.components())))",
                            "result.add(new SlotData(i,bundle.getItemUnsafe(i).copy()))")
    if name == "BundleActionAdapter.java":
        text = text.replace("contents.weight().result()", "java.util.Optional.of(contents.weight())")
    if name == "CropGrowthAdapter.java":
        text = text.replace("soil.is(farmland ? BlockTags.SUPPORTS_CROPS : this == WART ? BlockTags.SUPPORTS_NETHER_WART", 
                            "farmland ? soil.is(Blocks.FARMLAND) : this == WART ? soil.is(Blocks.SOUL_SAND)")
        text = text.replace(": this == COCOA ? BlockTags.SUPPORTS_COCOA : BlockTags.SUPPORTS_VEGETATION);",
                            ": this == COCOA ? soil.is(BlockTags.JUNGLE_LOGS) : soil.is(BlockTags.DIRT)||soil.is(Blocks.FARMLAND);")
        text = text.replace("BlockTags.GROWS_CROPS", "Blocks.FARMLAND")
    if name == "ExpandedCropAdapters.java":
        text = text.replace("ground.is(melon?BlockTags.SUPPORTS_MELON_STEM_FRUIT:BlockTags.SUPPORTS_PUMPKIN_STEM_FRUIT)",
                            "(ground.is(BlockTags.DIRT)||ground.is(Blocks.FARMLAND))")
        text = text.replace("soil.is(melon?BlockTags.SUPPORTS_MELON_STEM:BlockTags.SUPPORTS_PUMPKIN_STEM)",
                            "soil.is(Blocks.FARMLAND)")
        text = text.replace("BlockTags.OVERRIDES_MUSHROOM_LIGHT_REQUIREMENT", "BlockTags.MUSHROOM_GROW_BLOCK")
    if name == "ChatNativeAccess.java":
        text = text.replace('@Accessor("visibleMessageFilter")Predicate<GuiMessage> hudinfo$filter();', '')
    if name == "ChatPresentation.java":
        text = re.sub(r" +var filter=access\(\)\.hudinfo\$filter\(\);\n +if\(filter!=FILTER[^\n]+\n", "", text)
        text = text.replace("nativeChat().setVisibleMessageFilter(FILTER)", "access().hudinfo$refresh()")
        text = text.replace("m.source()==GuiMessageSource.PLAYER", "m.signature()!=null")
        text = text.replace("m.source()!=GuiMessageSource.PLAYER", "m.signature()==null")
        for item in ("line", "list.get(i)"):
            text = text.replace(item + ".parent()", "dev.hudinfo.compat.ChatLineOwner.parent(" + item + ")")
    if name == "ChatPresentationMixin.java":
        text = text.replace("IILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;", "IIZ")
        text = text.replace("public abstract class ChatPresentationMixin {", """public abstract class ChatPresentationMixin {
 @Inject(method="addMessageToDisplayQueue",at=@At("HEAD"),cancellable=true)
 private void hudinfo$filter(GuiMessage m,CallbackInfo ci){if(!ChatPresentation.visible(m))ci.cancel();}
""")
        text = text.replace("hudinfo$line(GuiMessage m,CallbackInfo ci){ChatPresentation.linesChanged();}", """hudinfo$line(GuiMessage m,CallbackInfo ci){
     for(var line:((ChatNativeAccess)this).hudinfo$lines()){
         var owner=(dev.hudinfo.compat.ChatLineOwner)(Object)line;
         if(owner.hudinfo$parent()!=null)break;
         owner.hudinfo$parent(m);
     }
     ChatPresentation.linesChanged();
 }""")
    if name in {"NativeSlotBackgroundMixin.java", "CreativeNativeCatalogMixin.java", "ChestPresentationMixin.java",
                "StationPresentationMixin.java", "FurnacePresentationProgressMixin.java", "BrewingPresentationProgressMixin.java"}:
        text = text.replace('method="renderBackground"', 'method="renderBg"')
        text = text.replace('GuiGraphics g,int mx,int my,float delta,CallbackInfo', 'GuiGraphics g,float delta,int mx,int my,CallbackInfo')
    if name == "InventoryScreenAccess.java":
        text = text.replace('@Invoker("shouldAddSlotToQuickCraft")', '@Accessor("quickCraftingType") int hudinfo$quickCraftType();')
        text = text.replace("boolean hudinfo$canAddQuickCraftSlot(Slot slot, net.minecraft.world.item.ItemStack carried);", "")
    if name == "ContainerScreenAdapter.java":
        text = text.replace("return input.hudinfo$canAddQuickCraftSlot(slot,pressedMenu.getCarried());", """var carried=pressedMenu.getCarried();
        return !carried.isEmpty() && (carried.getCount()>input.hudinfo$quickCraftSlots().size() || input.hudinfo$quickCraftType()==2)
            && AbstractContainerMenu.canItemQuickReplace(slot, carried, true) && slot.mayPlace(carried) && pressedMenu.canDragTo(slot);""")
    if name == "RecipeBookTooltipMixin.java":
        text = text.replace("Ljava/util/Optional;", "").replace("IIZLnet/minecraft/resources/Identifier;", "IIZ")
        text = text.replace("Optional<?> component,", "").replace("Identifier style,", "")
        text = text.replace("lines,component,positioner", "lines,positioner").replace("focused,style);", "focused);")
    if name == "VillagerTradeInputObserver.java":
        text = text.replace("EntityHitResult hit, InteractionHand hand", "InteractionHand hand")
    if name == "NativeWidgetPipMixin.java":
        for old, new in [("entity","submitEntityRenderState"), ("book","submitBookModelRenderState"),
                         ("bannerPattern","submitBannerPatternRenderState")]:
            text = text.replace('method="'+old+'"', 'method="'+new+'"')
    if name == "AdvancementWidgetMixin.java":
        text = text.replace(";horizontalLine(", ";hLine(").replace(";verticalLine(", ";vLine(")
    if name == "AvatarArmorExtractMixin.java":
        text = text.replace('method="render(', 'method="extractRenderState(')
    if name == "ServerEntryPartsMixin.java":
        text = text.replace('method="renderIcon"', 'method="drawIcon"')
    if name == "MenuTitlePresentationMixin.java":
        text = text.replace("LogoRenderer;render(", "LogoRenderer;renderLogo(")
    if name == "ToastNativeAccess.java":
        text = text.replace('@Accessor("iconItem")ItemStack hudinfo$item();', "")
    if name == "InventoryToastSpace.java":
        text = text.replace("((ToastNativeAccess.Advancement)toast).hudinfo$item()",
            "((ToastNativeAccess.Advancement)toast).hudinfo$advancement().value().display().map(d->d.getIcon()).orElse(net.minecraft.world.item.ItemStack.EMPTY)")
    if name == "NativeNotifications.java":
        text = text.replace("icon=a.hudinfo$item().copy();", "icon=display.map(d->d.getIcon().copy()).orElse(ItemStack.EMPTY);")
    if name == "ToastBackgroundMixin.java":
        text = text.replace(',"renderTextLines"', '').replace('"renderTextLines",', '')
    if name == "ContainerPresentationDescriptor.java":
        base = "net.minecraft.world.inventory.BrewingStandMenu$"
        text = text.replace('Set.of("PotionSlot","IngredientsSlot","FuelSlot").stream().anyMatch(n->slot.getClass().getName().equals("' + base + '"+n))',
                'Set.of("' + base + 'PotionSlot","' + base + 'IngredientsSlot","' + base + 'FuelSlot").contains(slot.getClass().getName())')
    if name == "RecipeBookAdapter.java":
        base = "net.minecraft.client.gui.screens.recipebook.OverlayRecipeComponent$"
        text = text.replace('"'+base+'"+(context', '(context')
        for kind in ["Crafting", "Smelting"]:
            text = text.replace('"Overlay'+kind+'RecipeButton"', '"'+base+'Overlay'+kind+'RecipeButton"')
    return text


def split_owners(java, clients):
    """Distinct Intermediary field names need a distinct mixin for each declaring class."""
    package = "dev/hudinfo/mixin/"
    prefix = package + "NativeWidgetScrollAccess"
    java.pop(prefix+".java")
    for name in java:
        java[name] = java[name].replace(b"dev.hudinfo.mixin.NativeWidgetScrollAccess", b"dev.hudinfo.compat.NativeWidgetScrollAccess")
    java["dev/hudinfo/compat/NativeWidgetScrollAccess.java"] = b"""package dev.hudinfo.compat;
public interface NativeWidgetScrollAccess { void hudinfo$scrolling(boolean value); }
"""
    clients.remove("NativeWidgetScrollAccess")
    for screen in ("Stonecutter", "Loom"):
        mix = screen + "ScrollMixin"
        clients.append(mix)
        java[package+mix+".java"] = ("""package dev.hudinfo.mixin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
@Mixin(net.minecraft.client.gui.screens.inventory.""" + screen + """Screen.class)
public interface """+mix+""" extends dev.hudinfo.compat.NativeWidgetScrollAccess {
    @Accessor("scrolling") void hudinfo$scrolling(boolean value);
}
""").encode("utf8")
    old = "StatsListOwnerMixin"
    source = java.pop(package+old+".java").decode("utf8")
    clients.remove(old)
    for kind in ("General", "Item", "Mobs"):
        mix = kind + old
        clients.append(mix)
        target = "net.minecraft.client.gui.screens.achievement.StatsScreen$"+kind+"StatisticsList"
        separate = re.sub(r'@Mixin\(targets=\{[^}]+\}\)', '@Mixin(targets="'+target+'")', source)
        java[package+mix+".java"] = separate.replace(old, mix).replace("@Shadow(remap=false)", "@Shadow").encode("utf8")
