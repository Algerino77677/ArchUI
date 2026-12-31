"""Shared hooks for the immediate-mode GuiGraphics API."""
import json
import re

def adapt(java, resources):
    for name, data in java.items():
        text = data.decode("utf8")
        text = text.replace("Button$Plain", "Button")
        text = text.replace("OverlayCraftingRecipeButton", "OverlayRecipeButton")
        text = re.sub(r"\bIdentifier\b", "ResourceLocation", text)
        text = text.replace("net/minecraft/resources/Identifier;", "net/minecraft/resources/ResourceLocation;")
        text = text.replace("net.minecraft.client.gui.components.toasts.ToastManager", "net.minecraft.client.gui.components.toasts.ToastComponent")
        text = re.sub(r"\bToastManager\b", "ToastComponent", text)
        stem=name.split("/")[-1][:-5]
        text = dispatch(stem,common(stem,draw_layer(stem,data_layer(stem,text))))
        text=chat_layer(stem,overlays(stem,more(stem,hud_layer(stem,text))))
        text=toast(stem,lists(stem,text))
        text=input_hooks(stem,view_hooks(stem,text))
        text=studio_frame(stem,menu_hooks(stem,text))
        java[name] = text.encode("utf8")
    primitives(java)
    desc=json.loads(resources['hudinfo.mixins.json'])
    desc['client']+=['LegacyDragMixin','DragHandlerMixin']
    variants(java,desc)
    owners(java,desc)
    toast_sources(java,desc)
    event_types(java,desc)
    scissor(java,desc)
    resources['hudinfo.mixins.json']=(json.dumps(desc,indent=2)+'\n').encode()
    key="hudinfo.accesswidener"
    resources[key]=b"\n".join(s for s in resources[key].splitlines() if b"guiRenderState" not in s)+b"\n"

def source(java, key, body, mix=False):
    base="dev.hudinfo.mixin" if mix else "dev.hudinfo.compat.classic"
    java[base.replace(".", "/")+"/"+key+".java"]=("package "+base+";\n"+body.rstrip()+"\n").encode("utf8")


def primitives(java):
    source(java,"MouseButtonInfo","""public record MouseButtonInfo(int button,int modifiers) {}""")
    source(java,"MouseButtonEvent","""public record MouseButtonEvent(double x,double y,MouseButtonInfo buttonInfo) {
    public int button(){return buttonInfo.button();}
    public int modifiers(){return buttonInfo.modifiers();}
    public boolean hasShiftDown(){return (modifiers()&1)!=0;}
    public boolean hasControlDown(){return (modifiers()&2)!=0;}
}""")
    source(java,"CharacterEvent","""public record CharacterEvent(int codepoint,int modifiers) {
    public String codepointAsString(){return Character.toString(codepoint);}
}""")
    source(java,"KeyEvent","""public record KeyEvent(int key,int scancode,int modifiers) {
    public boolean hasShiftDown(){return (modifiers&1)!=0;}
    public boolean hasControlDown(){return (modifiers&2)!=0;}
    public boolean hasAltDown(){return (modifiers&4)!=0;}
    public boolean isEscape(){return key==256;}
    public boolean isConfirmation(){return key==257 || key==335;}
    public boolean isSelection(){return isConfirmation() || key==32;}
}""")
    source(java,"Pose","""import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector2f;

public record Pose(PoseStack stack) {
    public Pose translate(double x,double y){stack.translate(x,y,0);return this;}
    public Pose scale(float s){return scale(s,s);}
    public Pose scale(float x,float y){stack.scale(x,y,1);return this;}
    public void pushPose(){stack.pushPose();}
    public void popPose(){stack.popPose();}
    public void setIdentity(){stack.setIdentity();}
    public Pose identity(){stack.setIdentity();return this;}
    public void pushMatrix(){stack.pushPose();}
    public void popMatrix(){stack.popPose();}
    public void set(Pose p){stack.last().pose().set(p.stack.last().pose());}
    public Vector2f transformPosition(float x,float y,Vector2f dest){
        var m=stack.last().pose();
        return dest.set(m.m00()*x+m.m10()*y+m.m30(),m.m01()*x+m.m11()*y+m.m31());
    }
}
""")
    source(java,"Tooltips","""import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.tooltip.*;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

public final class Tooltips {
    public static void show(GuiGraphics g,Component text,int x,int y){
        var s=Minecraft.getInstance().screen;
        if(s!=null)s.setTooltipForNextRenderPass(text); else g.renderTooltip(Minecraft.getInstance().font,text,x,y);
    }
    public static void show(GuiGraphics g,List<FormattedCharSequence> lines,int x,int y){
        var s=Minecraft.getInstance().screen;
        if(s!=null)s.setTooltipForNextRenderPass(lines); else g.renderTooltip(Minecraft.getInstance().font,lines,x,y);
    }
    public static void show(GuiGraphics g,Font font,List<Component> lines,Optional<net.minecraft.world.inventory.tooltip.TooltipComponent> part,int x,int y){g.renderTooltip(font,lines,part,x,y);}
    public static void show(GuiGraphics g,Font font,ItemStack stack,int x,int y){
        if(!stack.isEmpty())g.renderTooltip(font,stack,x,y);
    }
    public static void show(GuiGraphics g,Font font,List<?> lines,int x,int y){
        List<FormattedCharSequence> formatted=new ArrayList<>();
        for(var line:lines){
            if(line instanceof Component c)formatted.add(c.getVisualOrderText());
            if(line instanceof FormattedCharSequence f)formatted.add(f);
        }
        show(g,formatted,x,y);
    }
    public static void show(GuiGraphics g,Font font,Component text,int x,int y){show(g,text,x,y);}
    public static void show(GuiGraphics g,Font font,List<FormattedCharSequence> lines,ClientTooltipPositioner p,int x,int y,boolean force){
        var s=Minecraft.getInstance().screen;
        if(s!=null)s.setTooltipForNextRenderPass(lines,p,force);else g.renderTooltip(font,lines,p,x,y);
    }
}""")
    source(java,"TooltipDisplay","""import net.minecraft.core.component.*;
import net.minecraft.world.item.ItemStack;
public record TooltipDisplay(ItemStack item) {
    public boolean hideTooltip(){return item.has(DataComponents.HIDE_TOOLTIP);}
    public boolean shows(DataComponentType<?> type){
        if(hideTooltip()||type==null)return false;
        if(type==DataComponents.ATTRIBUTE_MODIFIERS){
            var entry=item.get(DataComponents.ATTRIBUTE_MODIFIERS);
            return entry==null||entry.showInTooltip();
        }
        if(type==DataComponents.ENCHANTMENTS||type==DataComponents.STORED_ENCHANTMENTS){
            var entry=item.get(type==DataComponents.ENCHANTMENTS?DataComponents.ENCHANTMENTS:DataComponents.STORED_ENCHANTMENTS);
            return entry==null||entry.showInTooltip();
        }
        return !item.has(DataComponents.HIDE_ADDITIONAL_TOOLTIP);
    }
}""")

    source(java,"Events","""import net.fabricmc.fabric.api.client.screen.v1.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.Minecraft;
import com.mojang.blaze3d.platform.InputConstants;
public final class Events {
    public interface Button { boolean allow(Screen s,MouseButtonEvent e); }
    public interface Drag { boolean allow(Screen s,MouseButtonEvent e,double x,double y); }
    public interface Keyboard { boolean allow(Screen s,KeyEvent e); }
    public interface Callback<T> { void register(T listener); }
    public interface DragOwner { java.util.List<Drag> hudinfo$drags(); }
    public static MouseButtonEvent event(double x,double y,int button){
        return new MouseButtonEvent(x,y,new MouseButtonInfo(button,
            (Screen.hasShiftDown()?1:0)|(Screen.hasControlDown()?2:0)|(Screen.hasAltDown()?4:0)));
    }
    public static boolean debug(){return InputConstants.isKeyDown(Minecraft.getInstance().getWindow().getWindow(),292);}
    public static Callback<Button> allowMouseClick(Screen s){
        return listener->ScreenMouseEvents.allowMouseClick(s).register((screen,x,y,b)->listener.allow(screen,event(x,y,b)));
    }
    public static Callback<Button> allowMouseRelease(Screen s){
        return listener->ScreenMouseEvents.allowMouseRelease(s).register((screen,x,y,b)->listener.allow(screen,event(x,y,b)));
    }
    public static Callback<Keyboard> allowKeyPress(Screen s){
        return listener->ScreenKeyboardEvents.allowKeyPress(s).register((screen,k,scan,m)->listener.allow(screen,new KeyEvent(k,scan,m)));
    }
    public static Callback<Keyboard> allowKeyRelease(Screen s){
        return listener->ScreenKeyboardEvents.allowKeyRelease(s).register((screen,k,scan,m)->listener.allow(screen,new KeyEvent(k,scan,m)));
    }
    public static Callback<Drag> allowMouseDrag(Screen s){return listener->((DragOwner)s).hudinfo$drags().add(listener);}
}""")
    source(java,"LegacyDragMixin","""import dev.hudinfo.compat.classic.Events;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.client.gui.screens.Screen;
@Mixin(Screen.class)
public abstract class LegacyDragMixin implements Events.DragOwner {
    @Unique private final java.util.List<Events.Drag> hudinfo$listeners=new java.util.ArrayList<>();
    public java.util.List<Events.Drag> hudinfo$drags(){return hudinfo$listeners;}
    @Inject(method="clearWidgets",at=@At("HEAD"))
    private void hudinfo$reset(CallbackInfo ci){hudinfo$listeners.clear();}
}
""",True)
    source(java,"DragHandlerMixin","""import dev.hudinfo.compat.classic.Events;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import net.minecraft.client.gui.screens.Screen;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
@Mixin(net.minecraft.client.MouseHandler.class)
public abstract class DragHandlerMixin {
    @WrapOperation(method="lambda$handleAccumulatedMovement$11",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/screens/Screen;mouseDragged(DDIDD)Z"))
    private boolean hudinfo$drag(Screen screen,double x,double y,int b,double dx,double dy,Operation<Boolean> original){
        for(var drag:((Events.DragOwner)screen).hudinfo$drags())if(!drag.allow(screen,Events.event(x,y,b),dx,dy))return true;
        return original.call(screen,x,y,b,dx,dy);
    }
}
""",True)

def common(name, text):
    parent="dev.hudinfo.compat.classic."
    text=text.replace("net.minecraft.client.input.",parent)
    text=text.replace("net.minecraft.world.item.component.TooltipDisplay",parent+"TooltipDisplay")
    text=re.sub(r'([\w.]+)\.getOrDefault\((?:[\w.]+\.)?TOOLTIP_DISPLAY,\s*[\w.]+\.DEFAULT\)',r'new '+parent+r'TooltipDisplay(\1)',text)
    text=re.sub(r'((?:painter\.graphics\(\)|p\.graphics\(\)|g|target|staged|graphics)\.pose\(\))',r'new '+parent+r'Pose(\1)',text)
    text=re.sub(r'\b(g|graphics)\.setTooltipForNextFrame\(',parent+r'Tooltips.show(\1,',text)
    text=re.sub(r'(?:ScreenMouseEvents|ScreenKeyboardEvents)\.(allow(?:Mouse(?:Drag|Click|Release)|Key(?:Press|Release)))\(',parent+r'Events.\1(',text)
    text=re.sub(r'(?:Minecraft\.getInstance\(\)\.options|(?:\w+\.)?options|o|debug)\.keyDebugModifier\.isDown\(\)',parent+'Events.debug()',text)
    text=re.sub(r'(?:Minecraft\.getInstance\(\)\.options|(?:\w+\.)?options|o|debug)\.keyDebug(Modifier|ReloadResourcePacks)\.matches\((e|event)\)',
                lambda m:'('+m[2]+'.key()=='+('292' if m[1]=='Modifier' else '84')+')',text)
    text=re.sub(r'\.matches\((e|event)\)',r'.matches(\1.key(),\1.scancode())',text)
    text=re.sub(r'(isKeyDown\([^,;]*?getWindow\(\))\s*,',r'\1.getWindow(),',text)
    text=text.replace('.getWindow().handle()', '.getWindow().getWindow()')
    text=text.replace('.getToastManager()', '.getToasts()')
    text=text.replace('.identifier()', '.location()')
    text=text.replace('.renderWithTooltipAndSubtitles(','.renderWithTooltip(')
    text=text.replace('RecipeBookComponent<?, ?>','RecipeBookComponent')
    text=re.sub(r'RecipeBookComponent<[^>]*>','RecipeBookComponent',text)
    text=text.replace('net.minecraft.world.entity.npc.villager.Villager','net.minecraft.world.entity.npc.Villager')
    text=text.replace('net.minecraft.world.entity.animal.equine.', 'net.minecraft.world.entity.animal.horse.')
    text=text.replace('net.minecraft.world.level.gamerules.GameRules','net.minecraft.world.level.GameRules')
    text=text.replace('MobEffects.SPEED','MobEffects.MOVEMENT_SPEED')
    text=text.replace('net.minecraft.client.gui.components.Button.Plain','net.minecraft.client.gui.components.Button')
    text=text.replace('Button.Plain','Button')
    text=text.replace('onPress(InputWithModifiers input)','onPress()')
    text=re.sub(r'import (?:net\.minecraft\.client\.renderer\.RenderPipelines|com\.mojang\.blaze3d\.pipeline\.RenderPipeline);','',text)
    text=re.sub(r'(\.blit(?:Sprite)?\()(?:net\.minecraft\.client\.renderer\.)?RenderPipelines\.GUI_TEXTURED,\s*',r'\1',text)
    return text

def dispatch(name, text):
    # Retain the typed internal API. Only legacy Screen entry points use primitive parameters.
    c="dev.hudinfo.compat.classic."
    def event(m):
        public,kind=m[1],m[2]
        if kind in ("keyPressed","keyReleased"):
            return f"@Override public boolean {kind}(int key,int scan,int mods){{return {kind}(new {c}KeyEvent(key,scan,mods));}}\n    public boolean {kind}("
        tail=',double dx,double dy' if kind=='mouseDragged' else ''
        forward=',dx,dy' if tail else ',false' if kind in ("mouseClicked","onClick") else ''
        button=',int button' if kind!='onClick'else ''
        call='return 'if 'boolean'in public else ''
        return f'@Override {public}{kind}(double x,double y{button}{tail})'+'{'+call+kind+'('+c+'Events.event(x,y,'+('button' if button else '0')+')'+forward+');}\n    '+public+kind+'('
    text=re.sub(r'@Override\s+(public (?:boolean|void) )(mouseClicked|mouseReleased|mouseDragged|keyPressed|keyReleased|onClick)\((?=(?:[\w.]+\.)?(?:MouseButtonEvent|KeyEvent) )',event,text)
    text=text.replace('action.onPress(null)','action.onPress()')
    text=text.replace('known.init(parent.width,parent.height)', 'known.init(Minecraft.getInstance(),parent.width,parent.height)')
    text=text.replace('.matchesMouse(event)', '.matchesMouse(event.button())').replace('.matchesMouse(e)', '.matchesMouse(e.button())')
    text=re.sub(r'((?:getFocused\(\)|super|input|search|known)\.key(?:Pressed|Released))\((key|e|event)\)',r'\1(\2.key(),\2.scancode(),\2.modifiers())',text)
    text=re.sub(r'((?:getFocused\(\)|super|input|search|known)\.charTyped)\((e|event)\)',r'\1((char)\2.codepoint(),\2.modifiers())',text)
    text=re.sub(r'((?:super|search|input|w|pin\(\))\.mouseClicked)\((e|event|StudioCoordinates.event\(\w+\)),\s*(?:twice|doubleClick|false)\)',r'\1(\2.x(),\2.y(),\2.button())',text)
    text=re.sub(r'((?:super|search|input|w)\.mouseReleased)\((e|event|StudioCoordinates.event\(\w+\))\)',r'\1(\2.x(),\2.y(),\2.button())',text)
    text=re.sub(r'((?:super|search|input|w)\.mouseDragged)\((e|event|StudioCoordinates.event\(\w+\)),',r'\1(\2.x(),\2.y(),\2.button(),',text)
    text=text.replace('search.mouseClicked(new MouseButtonEvent(search.getX()','search.mouseClicked(search.getX()').replace('/scale,new MouseButtonInfo(e.button(),e.modifiers())),false);','/scale,e.button());')
    text=text.replace('KeyMapping.Category.register(id("general"))','"key.categories.hudinfo.general"').replace('KeyMapping.Category category','String category')
    text=text.replace('new net.minecraft.client.gui.screens.ChatScreen("",false)','new net.minecraft.client.gui.screens.ChatScreen("")')
    text=text.replace('com.mojang.blaze3d.platform.InputConstants.MOD_','InputConstants.MOD_')
    text=text.replace('InputConstants.MOD_SHIFT','1').replace('InputConstants.MOD_CAPS_LOCK','16').replace('InputConstants.MOD_NUM_LOCK','32')
    text=text.replace('net.minecraft.client.Minecraft.getInstance(),dev.hudinfo.theme.NativeTypography.font(),','')
    text=text.replace('getAlpha()!=1','alpha!=1').replace('setTextShadow(false);','').replace('.withoutShadow()','')
    if name=="HudInfoClient":
        text=text.replace('net.fabricmc.fabric.api.resource.v1.ResourceLoader','net.fabricmc.fabric.api.resource.ResourceManagerHelper')
        text=text.replace('ResourceLoader.get(PackType.CLIENT_RESOURCES).registerReloader(id("themes"), (ResourceManagerReloadListener) manager -> {',
            '''ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(new net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener() {
            public ResourceLocation getFabricId(){return id("themes");}
            public void onResourceManagerReload(net.minecraft.server.packs.resources.ResourceManager manager) {''')
        text=text.replace('registry.resourcesReloaded();','registry.resourcesReloaded(); }')
    if name=="KnownStorageBrowser":
        text=text.replace('public void onPress(){\n            if(input instanceof KeyEvent key&&','public boolean keyPressed(int pressed,int scan,int mods){\n            var key=new KeyEvent(pressed,scan,mods);\n            if(key.isConfirmation()&&')
        text=text.replace("return;\n            }\n            super.onPress(input);","return true;\n            }\n            return super.keyPressed(pressed,scan,mods);")
    if name=="StudioChrome":
        text=text.replace('protected void renderContents(GuiGraphics g,int mx,int my,float delta)','public void renderString(GuiGraphics g,net.minecraft.client.gui.Font font,int color)')
        text=text.replace('super.renderContents(g,mx,my,delta);','super.renderString(g,font,color);').replace('renderDefaultSprite(g);','')
    text=text.replace('protected void renderContents(GuiGraphics ', 'protected void renderWidget(GuiGraphics ')
    text=text.replace('super.renderContents(', 'super.renderWidget(')
    return text

def data_layer(name,t):
    def replace(old,new):
        nonlocal t
        t=t.replace(old,new)
    for missing in ["net.minecraft.data.AtlasIds","net.minecraft.world.item.consume_effects.*","net.minecraft.world.attribute.EnvironmentAttributes"]:
        replace("import "+missing+";","")
    if name in ["BoundedJson","RootConfigInput"]:
        replace("import com.google.gson.Strictness;", "")
        replace("Strictness.STRICT","false")
        replace("Strictness.LENIENT","true")
        replace("Strictness syntax","boolean syntax")
        replace("reader.setStrictness(","reader.setLenient(")
    replace("getInventory().getSelectedSlot()","getInventory().selected")
    replace("com.mojang.blaze3d.platform.InputConstants.MOD_CONTROL","2")
    replace("getVillagerData().level()", "getVillagerData().getLevel()")
    replace("isWithinEntityInteractionRange", "canInteractWithEntity")
    replace("s.getNumberOfVisibleRecipes()", "s.getNumRecipes()")
    replace("registry.get(menu.enchantClue[i])", "registry.getHolder(menu.enchantClue[i])")
    replace("BuiltInRegistries.BLOCK.getValue(id)", "BuiltInRegistries.BLOCK.get(id)")
    replace("net.minecraft.world.entity.animal.bee.Bee","net.minecraft.world.entity.animal.Bee")
    replace("b.getPersistentAngerEndTime()>b.level().getGameTime()", "b.getRemainingPersistentAngerTime()>0")
    replace("!e.getItemBySlot(EquipmentSlot.SADDLE).isEmpty()?true:h.canUseSlot(EquipmentSlot.SADDLE)?false:null", "h.isSaddled()?true:h.isSaddleable()?false:null")
    replace("h.canUseSlot(EquipmentSlot.BODY)", "h.isWearingBodyArmor()||h.canUseSlot(EquipmentSlot.BODY)")
    replace("ground.getValueOrElse(FarmBlock.MOISTURE,0)","ground.getValue(FarmBlock.MOISTURE)")
    replace(".lightOnInColumn(SectionPos.getZeroNode(SectionPos.asLong(lightPos)))",".lightOnInSection(SectionPos.of(lightPos))")
    replace(".lightOnInColumn(SectionPos.getZeroNode(SectionPos.asLong(p)))",".lightOnInSection(SectionPos.of(p))")
    replace(".lightOnInColumn(column)",".lightOnInSection(SectionPos.of(pos))")
    replace("getGameRules().get(GameRules.RANDOM_TICK_SPEED)","getGameRules().getInt(GameRules.RULE_RANDOMTICKING)")
    replace("level.environmentAttributes().getDimensionValue(EnvironmentAttributes.MOON_PHASE).getSerializedName()",
          'new String[]{"full_moon","waning_gibbous","last_quarter","waning_crescent","new_moon","waxing_crescent","first_quarter","waxing_gibbous"}[level.getMoonPhase()]')
    replace("level.canHaveWeather()", "level.dimension().equals(net.minecraft.world.level.Level.OVERWORLD)")
    replace("Items.COPPER_PICKAXE,","")
    replace(",Blocks.PALE_OAK_SAPLING","")
    replace("soil.isSolidRender()", "soil.isSolidRender(level,pos.below())")
    replace('if(this==CACTUS && next!=null && next.is(Blocks.CACTUS_FLOWER))status="cactus_flower";\n        else if(possibleFlower)', 'if(possibleFlower && this!=CACTUS)')
    replace('s.has(DataComponents.WEAPON)', 's.getItem() instanceof net.minecraft.world.item.SwordItem')
    replace('{var e=s.get(DataComponents.EQUIPPABLE);return e!=null && e.slot().isArmor();}',
            's.getItem() instanceof net.minecraft.world.item.ArmorItem || s.getItem() instanceof net.minecraft.world.item.ElytraItem')
    replace('font.splitIgnoringLanguage(text, width)', 'font.getSplitter().splitLines(text,width,net.minecraft.network.chat.Style.EMPTY)')
    replace('font.splitIgnoringLanguage(title,textWidth)', 'font.getSplitter().splitLines(title,textWidth,net.minecraft.network.chat.Style.EMPTY)')
    replace('box.setTextShadow(ink.shadow());','')
    if name=="InteractionInfo":
        replace('data.profession().unwrapKey().map(key -> key.location()).orElse(null)', 'net.minecraft.core.registries.BuiltInRegistries.VILLAGER_PROFESSION.getKey(data.getProfession())')
        replace('data.type().unwrapKey().map(key -> key.location()).orElse(null)', 'net.minecraft.core.registries.BuiltInRegistries.VILLAGER_TYPE.getKey(data.getType())')
        replace("data.level()","data.getLevel()")
    if name=="EquipmentInfo":
        t=re.sub(r'var display = ItemAttributeModifiers\.Display\..*?boolean standard = display\.type\(\) == ItemAttributeModifiers\.Display.Type.DEFAULT;', 'boolean standard = component.showInTooltip();',t,flags=re.S)
    if name=="ItemComparison":
        t=re.sub(r'(\w+)\.get\(DataComponents.EQUIPPABLE\)',r'(\1.getItem() instanceof net.minecraft.world.item.ArmorItem armor?armor.getEquipmentSlot():\1.getItem() instanceof net.minecraft.world.item.ElytraItem?EquipmentSlot.CHEST:null)',t)
        t=re.sub(r'\b(first|second|equippable)\.slot\(\)',r'\1',t)
        t=re.sub(r'for \(var entry : component\.modifiers\(\)\) if \(entry.slot\(\).test\(slot\).*?&& entry.display\(\).+?bucket.invalid = true;', 'if(!component.showInTooltip())bucket.invalid=true;',t,flags=re.S)
    if name=="PreviewReader":
        t=re.sub(r'        var model=from\.get\(DataComponents.ITEM_MODEL[^\n]+\n','',t)
        t=re.sub(r'var custom=from\.get\(DataComponents.CUSTOM_MODEL_DATA[^\n]+','copy(from,to,DataComponents.CUSTOM_MODEL_DATA);',t)
        t=re.sub(r'else to.set\(DataComponents.TOOLTIP_DISPLAY,\s+[^;]+;', 'else to.set(DataComponents.HIDE_ADDITIONAL_TOOLTIP, net.minecraft.util.Unit.INSTANCE);',t)
    replace('get(DataComponents.TOOLTIP_DISPLAY)','get(DataComponents.HIDE_TOOLTIP)')
    if name=="NativeSlotAdapter":
        replace('g.blitSprite(RenderPipelines.GUI_TEXTURED,icon,1,1,16,16);','g.blit(1,1,0,16,16,net.minecraft.client.Minecraft.getInstance().getTextureAtlas(icon.getFirst()).apply(icon.getSecond()));')
    if name=="ContainerSyncObserver":
        replace('p.containerId()', 'p.getContainerId()')
        replace('p.items()', 'p.getItems()')
        t=re.sub(r'    @Inject\(method="handleSetCursorItem".+?(?=    @Inject\(method="handleBlockChangedAck")','',t,flags=re.S)
        replace('PinnedContainerSession.received(p.getContainerId(),p.getSlot(),false,false);', '''int id=p.getContainerId(),slot=p.getSlot();
        if(id==-1)PinnedContainerSession.received(-1,-1,false,true);
        else if(id==-2)PinnedContainerSession.received(0,slot<9?36+slot:slot<36?slot:slot==40?45:slot<40?44-slot:-1,false,false);
        else PinnedContainerSession.received(id,slot,false,false);''')
    if name=="BundleActionAdapter":
        replace('import dev.hudinfo.mixin.BundleSelectionAccess;', '')
        replace('import net.minecraft.client.gui.BundleMouseActions;', '')
        t=t[:t.index('    private final')] + '''    // This game has no synchronized indexed bundle selection. Keep actions with the native menu.
    public Set<Action> capabilities(ItemStack source, ItemStack cursor){return Set.of(Action.READ);}
    public boolean execute(Action action,int selection,int slot,ItemStack source){return false;}
}
'''
    replace("BundleItem.getNumberOfItemsToShow(located.stack())","0")
    if name=="FoodReader":
        t=t[:t.index("        var consumable=")]+'''        boolean standard=stack.getItem().getClass()==Item.class;
        boolean hidden=false;
        var effects=new ArrayList<FoodValue.Effect>();var actions=new ArrayList<String>();
        for(var possible:food.effects())effects.add(effect(possible.effect(),possible.probability(),false,client));
        var stew=stack.get(DataComponents.SUSPICIOUS_STEW_EFFECTS);
        if(stew!=null){
            if(display.shows(DataComponents.SUSPICIOUS_STEW_EFFECTS))
                for(var entry:stew.effects())effects.add(effect(entry.createEffectInstance(),1f,true,client));
            else hidden=true;
        }
        if(stack.is(net.minecraft.world.item.Items.CHORUS_FRUIT))actions.add(Component.translatable("hudinfo.food.teleport").getString());
''' +t[t.index('        // Registered custom'):]
        replace("consumable!=null,standard", "true,standard")
        t=re.sub('var sprite=Gui.getMobEffectSprite.*?String icon=[^;]*;', 'String icon=id==null?null:id.toString();',t,flags=re.S)
    if name=="FoodInfo":
        replace('DataComponents.CONSUMABLE','DataComponents.FOOD')
        t=re.sub(r'if\(value.sprite\(\)!=null\)line.append\(Component.object.*?\.append\(" "\);','',t,flags=re.S)
    if name=="EffectReader":
        t=re.sub(r'var sprite = Gui\.getMobEffectSprite.*?boolean available = [^;]*;', 'var sprite=BuiltInRegistries.MOB_EFFECT.getKey(effect); boolean available=sprite!=null;', t, flags=re.S)
    if name=="EffectInfo":
        replace("Gui.getMobEffectSprite(effect).toString()", "net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.getKey(effect.value()).toString()")
    if name=="VanillaPreview":
        replace('g.blitSprite(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED,net.minecraft.client.gui.Gui.getMobEffectSprite(net.minecraft.world.effect.MobEffects.SPEED),3,3,18,18)', 'g.blit(3,3,0,18,18,net.minecraft.client.Minecraft.getInstance().getMobEffectTextures().get(net.minecraft.world.effect.MobEffects.MOVEMENT_SPEED))')
    return t

def draw_layer(name,t):
    def replace(old,new):
        nonlocal t
        t=t.replace(old,new)
    replace('public void renderContents(GuiGraphics ', 'public void renderWidget(GuiGraphics ')
    replace("init(width,height)", "init(net.minecraft.client.Minecraft.getInstance(),width,height)")
    replace("screen.init(screen.width,screen.height)", "screen.init(net.minecraft.client.Minecraft.getInstance(),screen.width,screen.height)")
    replace("init(width, height);", "init(net.minecraft.client.Minecraft.getInstance(),width, height);")
    if name=="JadeContextPlugin":
        replace(".general().", ".getGeneral().")
        replace("valid(a)&&animation.alpha>0", "valid(a)&&b.getWidth()>0&&b.getHeight()>0")
    if name=="NativeTypography":
        return '''package dev.hudinfo.theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.resources.ResourceLocation;
import dev.hudinfo.mixin.FontProviderAccess;
public final class NativeTypography {
    public record Metrics(float top,float bottom,int height){}
    private static Font source,ui;
    public static Font font(){
        var current=Minecraft.getInstance().font;
        if(current==null)return null;
        if(source!=current||ui==null){
            var sets=((FontProviderAccess)(Object)current).hudinfo$provider();
            var key=ResourceLocation.fromNamespaceAndPath("hudinfo","ui");
            ui=new Font(id->sets.apply(id.equals(Minecraft.DEFAULT_FONT)?key:id),false);
            source=current;
        }
        return ui;
    }
    public static Font normalize(Font f){return f;}
    public static Font input(Font f){return f;}
    public static Metrics metrics(Font f){return new Metrics(0,f.lineHeight,f.lineHeight);}
    public static int lineHeight(Font f){return f.lineHeight;}
    public static int centeredY(Font f,int top,int height){return top+(height-f.lineHeight)/2;}
    public static void resourcesReloaded(){ui=null;source=null;}
}'''
    if name=="FontProviderAccess":
        replace('@Accessor("provider") Font.Provider', '@Accessor("fonts") java.util.function.Function<net.minecraft.resources.ResourceLocation,net.minecraft.client.gui.font.FontSet>')
    if name=="HudPainter":
        replace('stack.nextDamageWillBreak()','stack.getDamageValue()>=stack.getMaxDamage()-1')
        t=t[:t.index("        var pose=g.pose();")]+'''        if(fill)g.fill(x,y,x+w,y+h,bg);
        for(int i=0;i<thickness;i++)g.renderOutline(x+i,y+i,w-2*i,h-2*i,border);
    }
''' +t[t.index("    public static String itemFrame("):]
        t=re.sub(r'graphics.blitSprite\(RenderPipelines.GUI_TEXTURED, id, x, y, width, height,.*?;', '''dev.hudinfo.compat.classic.LegacyDraw.sprite(graphics,id,x,y,width,height,(float)(opacity*style.indicatorOpacity));''',t,flags=re.S)
    replace("graphics.blitSprite(RenderPipelines.GUI_TEXTURED,sprite, x, y, 9, 9, 0.65f)", "dev.hudinfo.compat.classic.LegacyDraw.sprite(graphics,sprite,x,y,9,9,0.65f)")
    replace("g.blitSprite(RenderPipelines.GUI_TEXTURED,sprite,x,y,w,h,alpha)", "dev.hudinfo.compat.classic.LegacyDraw.sprite(g,sprite,x,y,w,h,alpha)")
    if name in ("StatusHud","NativeTabList","NativeMessages","NativeContextHud","NativePanels","TooltipPresentation"):
        t=re.sub('import net.minecraft.client.gui.render.state.GuiRenderState;', '',t)
        replace("import dev.hudinfo.mixin.StatusRenderTransaction;","")
        replace("import dev.hudinfo.vanilla.StatusRenderTransaction;","")
        if name=="StatusHud":
            t=re.sub(r'var area=new ScreenRectangle.*?\.hudinfo\$append\(state\);','''if(plan.bounds.x()<0 || plan.bounds.y()<0 || plan.bounds.x()+plan.bounds.width()>target.guiWidth() ||
                    plan.bounds.y()+plan.bounds.height()>target.guiHeight())return false;
            target.pose().pushPose();
            try{draw(target,p,plan,false);}finally{target.pose().popPose();}''',t,flags=re.S)
        else:
            def direct(m):
                body=m[1].replace('if(p==VanillaPart.OFFHAND)','')
                reset='g.pose().setIdentity();' if name in ('NativeContextHud','TooltipPresentation') else ''
                return "var g=target;g.pose().pushPose();try{"+reset+body+"}finally{g.pose().popPose();}"
            t=re.sub(r'var state=new GuiRenderState\(\);var g=new GuiGraphics\([^;]+;g.pose\(\)\..*?if\(clip!=null\)g.scissorStack.push\(clip\);(.*?)\(\(StatusRenderTransaction\)target.guiRenderState\).hudinfo\$append(?:Items)?\(state\);(?:else \(\(StatusRenderTransaction\)target.guiRenderState\).hudinfo\$append\(state\);)?',direct,t,flags=re.S)
    replace('.getDeltaTracker()', '.getTimer()')
    replace('.getGameProfile().id()', '.getGameProfile().getId()')
    replace(".getSkin().body().texturePath()",".getSkin().texture()")
    if name in ("AdvancementWidgetMixin","AdvancementPresentation"):
        for axis,dimension in (("X","Width"),("Y","Height")):
            for mc in ("Minecraft.getInstance()","mc"):
                replace(mc+".mouseHandler.getScaled"+axis+"Pos("+mc+".getWindow())","("+mc+".mouseHandler."+axis.lower()+"pos()/"+mc+".getWindow().getGuiScale())")
        replace('t.getType().getWidth()', '((dev.hudinfo.mixin.LegacyTabSize)(Object)t.getType()).hudinfo$width()')
        replace('t.getType().getHeight()', '((dev.hudinfo.mixin.LegacyTabSize)(Object)t.getType()).hudinfo$height()')
    if name=="ContainerScreenAdapter":
        replace("new dev.hudinfo.compat.classic.Pose(g.pose()).scale(", "new dev.hudinfo.compat.classic.Pose(g.pose()).scale(")
    return t

def draw_types(java):
    source(java,"LegacyTabSize","""import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
@Mixin(net.minecraft.client.gui.screens.advancements.AdvancementTabType.class)
public interface LegacyTabSize {
    @Accessor("width") int hudinfo$width();
    @Accessor("height") int hudinfo$height();
}
""",True)
    source(java,"LegacyDraw","""import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.registries.BuiltInRegistries;
public final class LegacyDraw {
    public static void sprite(GuiGraphics g,ResourceLocation id,int x,int y,int w,int h,float alpha){
        if(alpha<=0)return;
        g.setColor(1,1,1,alpha);
        try{
            var effect=BuiltInRegistries.MOB_EFFECT.getHolder(id);
            if(effect.isPresent())g.blit(x,y,0,w,h,Minecraft.getInstance().getMobEffectTextures().get(effect.get()));
            else g.blitSprite(id,x,y,w,h);
        } finally {g.setColor(1,1,1,1);}
    }
}""")

def variants(java,desc):
    draw_types(java)
    layers(java,desc)
    more_types(java,desc)
    desc['client']+=['LegacyTabSize']
    for key in ["StatusRenderStateMixin","BundleSelectionAccess","TabLayerOwnershipMixin"]:
        java.pop("dev/hudinfo/mixin/"+key+".java")
        desc["client"].remove(key)
    for key in list(java):
        if key.endswith("/StatusRenderTransaction.java"):java.pop(key)
    for key in list(java):
        if key.endswith("/TooltipDisplay.java"):
            java[key]=java[key].replace(b'var entry=item.get(type==DataComponents.ENCHANTMENTS?DataComponents.ENCHANTMENTS:DataComponents.STORED_ENCHANTMENTS);\n            return entry==null||entry.showInTooltip();',b'var entry=item.get(type==DataComponents.ENCHANTMENTS?DataComponents.ENCHANTMENTS:DataComponents.STORED_ENCHANTMENTS);\n            return entry==null||entry.withTooltip(true).equals(entry);')

def hud_layer(n,t):
    def rep(old,new):
        nonlocal t
        t=t.replace(old,new)
    rep("net.fabricmc.fabric.api.client.rendering.v1.hud.", "dev.hudinfo.compat.layers.")
    rep("import net.minecraft.client.gui.contextualbar.ExperienceBarRenderer;","")
    rep("import net.minecraft.client.gui.contextualbar.JumpableVehicleBarRenderer;","")
    rep("import net.minecraft.client.gui.contextualbar.ContextualBarRenderer;","")
    rep("import net.minecraft.client.gui.render.state.GuiRenderState;","")
    if n=="StatusHudAccess":
        rep("    ContextualBarRenderer hudinfo$contextualBar();","")
    if n=="StatusHudMixin":
        rep("    @Shadow private Pair<?,ContextualBarRenderer> contextualInfoBar;","")
        rep('method="renderAirBubbles"', 'method="renderPlayerHealth"')
        rep("require=3","require=2")
        rep('public ContextualBarRenderer hudinfo$contextualBar(){return contextualInfoBar.getRight();}',"")
    if n=="StatusHud":
        rep('((StatusHudAccess)c.gui).hudinfo$contextualBar().getClass()==ExperienceBarRenderer.class', 'c.gameMode!=null&&c.gameMode.hasExperience()&&c.player!=null&&c.player.jumpableVehicle()==null')
    if n=="MountJumpHudMixin":
        rep('JumpableVehicleBarRenderer.class','net.minecraft.client.gui.Gui.class')
        rep('method="renderBackground"', 'method="renderJumpMeter"')
        rep("GuiGraphics g,DeltaTracker delta,CallbackInfo ci", "net.minecraft.world.entity.PlayerRideableJumping vehicle,GuiGraphics g,int x,CallbackInfo ci")
    if n=="VanillaHud":
        rep('&&!c.player.connection.getWaypointManager().hasWaypoints()', '')
        rep('callback.getClass().getName().startsWith("net.minecraft.")','callback instanceof dev.hudinfo.compat.layers.HudElement.Native')
    if n=="NativeContextHud":
        rep("!mc.gameMode.isSpectator()", "!player.isSpectator()")
        rep("jump!=null&&((StatusHudAccess)mc.gui).hudinfo$contextualBar().getClass()==JumpableVehicleBarRenderer.class","jump!=null")
        t=re.sub(r'var range=player.getActiveItem\(\).*?isInRange\(player,mc.hitResult.getLocation\(\)\);','ready=true;',t)
    if n=="StudioNativeProjection":
        # No retained GUI data on this client. A drawn native layer cannot be replayed without invoking it twice.
        t=t[:t.index(" private static GuiRenderState")] + ''' private static boolean limited;
 public static void beginFrame(){limited=false;}
 public static void clear(){limited=false;}
 public static boolean capture(VanillaHud hud,VanillaPart part,HudElement original,GuiGraphics target,DeltaTracker delta){
    if(!(Minecraft.getInstance().screen instanceof StudioScreen screen)||screen.actualViewport()==null)return false;
    if(part.panel()||StatusOptions.supported(part)&&StatusOptions.read(screen.projectionConfig(),part).custom())return true;
    if(screen.projectsNative(part))limited=true;
    return true;
 }
 public static boolean captureEffects(HudElement original,GuiGraphics target,DeltaTracker delta){
    if(!(Minecraft.getInstance().screen instanceof StudioScreen screen)||screen.actualViewport()==null)return false;
    if(screen.projectsEffects())limited=true;
    return true;
 }
 public static boolean limited(){return limited;}
}
'''
    if n=='StudioCanvas':
        rep("dev.hudinfo.vanilla.StudioNativeProjection.append(studio,graphics);","")
        rep("if(!studio.demoCanvas())dev.hudinfo.vanilla.StudioNativeProjection.appendEffects(studio,graphics);","")
    if n.endswith('Mixin') and 'RenderPipeline ' in t:
        rep("Lcom/mojang/blaze3d/pipeline/RenderPipeline;","")
        for var in (['p'] if n=="ToastBackgroundMixin"else ['pipe','pipeline']):
            t=re.sub(r'(?:com\.mojang\.blaze3d\.pipeline\.)?RenderPipeline '+var+r',\s*','',t)
            t=re.sub(r'(?<=,)\s*'+var+r',\s*','',t)
    return t

def layers(java,desc):
    def layer(key,body):
        src="package dev.hudinfo.compat.layers;\n"+body+"\n"
        java["dev/hudinfo/compat/layers/"+key+".java"]=src.encode()
    layer("HudElement", """import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
public interface HudElement {
    interface Native extends HudElement {}
    void render(GuiGraphics graphics, DeltaTracker delta);
}""")
    layer("HudElementRegistry","""import java.util.*;
import java.util.function.Function;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
public final class HudElementRegistry {
    private static final Map<ResourceLocation,List<Function<HudElement,HudElement>>> layers=new HashMap<>();
    private static final Map<ResourceLocation,HudElement> before=new HashMap<>();
    private static final List<HudElement> last=new ArrayList<>();
    public static void addLast(ResourceLocation id,HudElement value){last.add(value);}
    public static void attachElementBefore(ResourceLocation layer,ResourceLocation id,HudElement value){before.put(layer,value);}
    public static void replaceElement(ResourceLocation key,Function<HudElement,HudElement> apply){
        layers.computeIfAbsent(key,k->new ArrayList<>()).add(apply);
    }
    public static void draw(ResourceLocation id,GuiGraphics g,DeltaTracker delta,HudElement.Native vanilla) {
        var first=before.get(id);
        if(first!=null)first.render(g,delta);
        HudElement callback=vanilla;
        var stack=layers.get(id);
        if(stack!=null)for(var apply:stack)callback=apply.apply(callback);
        callback.render(g,delta);
    }
    public static void end(GuiGraphics g,DeltaTracker delta){for(var element:last)element.render(g,delta);}
}""")
    layer("HudStatusBarHeightRegistry","""import net.minecraft.resources.ResourceLocation;
public final class HudStatusBarHeightRegistry {
    public static int getHeight(ResourceLocation id){
        if(id.equals(VanillaHudElements.ARMOR_BAR))return 39+dev.hudinfo.compat.LegacyHud.height(VanillaHudElements.HEALTH_BAR);
        if(id.equals(VanillaHudElements.AIR_BAR))return 49;
        return 39;
    }
}""")
    calls=[
        ("STATUS_EFFECTS","renderEffects","GD"),("CROSSHAIR","renderCrosshair","GD"),
        ("MOUNT_HEALTH","renderVehicleHealth","G"),("PLAYER_LIST","renderTabList","GD"),
        ("OVERLAY_MESSAGE","renderOverlayMessage","GD"),("TITLE_AND_SUBTITLE","renderTitle","GD"),
        ("BOSS_BAR","render","G"),("SCOREBOARD","renderScoreboardSidebar","GD"),
        ("HOTBAR","renderItemHotbar","GD"),("HELD_ITEM_TOOLTIP","renderSelectedItemName","G"),
        ("HEALTH_BAR","renderHearts","GPIIIIFIIIZ"),("ARMOR_BAR","renderArmor","GPIIII"),
        ("FOOD_BAR","renderFood","GPII"),("INFO_BAR","renderExperienceBar","GI"),
        ("EXPERIENCE_LEVEL","renderExperienceLevel","GD")]
    layer("VanillaHudElements","import net.minecraft.resources.ResourceLocation;\npublic final class VanillaHudElements {\n"+''.join(
        '    public static final ResourceLocation '+id+'=ResourceLocation.withDefaultNamespace("'+id.lower()+'");\n'
        for id in ['AIR_BAR']+[row[0]for row in calls])+"}")
    prefix="""import dev.hudinfo.compat.layers.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
"""
    code=prefix+"""@Mixin(net.minecraft.client.gui.Gui.class)
public abstract class ImmediateHudMixin {
    @Inject(method="render",at=@At("RETURN"))
    private void hudinfo$end(GuiGraphics g,DeltaTracker delta,CallbackInfo ci){
        if(!Minecraft.getInstance().options.hideGui)HudElementRegistry.end(g,delta);
    }
"""
    for id,method,args in calls:
        types={"G":"GuiGraphics","P":"Player","I":"int","F":"float","Z":"boolean","D":"DeltaTracker"}
        params=",".join(types[c]+" p"+str(i)for i,c in enumerate(args))
        values=",".join("canvas" if c=="G"else "timer" if c=="D"else "p"+str(i)for i,c in enumerate(args))
        timer="p1" if args=="GD"else "Minecraft.getInstance().getTimer()"
        modifier="static " if method=="renderArmor" else ""
        chunk=f'''    @WrapMethod(method="{method}")
    private {modifier}void hudinfo$wrap{method}({params},Operation<Void> vanilla){{
        HudElementRegistry.draw(VanillaHudElements.{id},p0,{timer},(canvas,timer)->vanilla.call({values}));
    }}
'''
        if id=="BOSS_BAR":
            source(java,"ImmediateBossMixin",prefix+"@Mixin(net.minecraft.client.gui.components.BossHealthOverlay.class)\npublic abstract class ImmediateBossMixin {\n"+chunk+"}\n",True)
        else:code+=chunk
    source(java,"ImmediateHudMixin",code+"}\n",True)
    desc["client"]+=["ImmediateHudMixin","ImmediateBossMixin"]

def more(n,t):
    for old,new in [("key -> key.identifier()", "key -> key.location()"),
                    ("float scale=window.getGuiScale()", "float scale=(float)window.getGuiScale()"),
                    ("int guiScale = client.getWindow().getGuiScale()", "int guiScale = (int)client.getWindow().getGuiScale()"),
                    ("getProfile().id()", "getProfile().getId()"),
                    ("net.minecraft.client.renderer.entity.player.AvatarRenderer.isPlayerUpsideDown", "net.minecraft.client.renderer.entity.LivingEntityRenderer.isEntityUpsideDown"),
                    ("r.player.showHat(),flip,-1", "entity==null||entity.isModelPartShown(net.minecraft.world.entity.player.PlayerModelPart.HAT),flip"),
                    ("getResultSlot()!=s.getMenu().getSlot(0)", "getResultSlotIndex()!=0"),
                    ("client.level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)","client.level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)"),
                    ("AbstractRecipeBookScreen<?>","AbstractContainerScreen<?>"),
                    ("CraftingRecipeBookComponent.class","RecipeBookComponent.class"),
                    ("FurnaceRecipeBookComponent.class","SmeltingRecipeBookComponent.class"),
                    ("graphics.blitSprite(sprite, x, y, 9, 9, 0.65f)", "dev.hudinfo.compat.classic.LegacyDraw.sprite(graphics,sprite,x,y,9,9,0.65f)"),
                    ("g.blitSprite(sprite,x,y,w,h,alpha)", "dev.hudinfo.compat.classic.LegacyDraw.sprite(g,sprite,x,y,w,h,alpha)"),
                    ("g.blitSprite(net.minecraft.client.gui.Gui.getMobEffectSprite(net.minecraft.world.effect.MobEffects.MOVEMENT_SPEED),3,3,18,18)","g.blit(3,3,0,18,18,net.minecraft.client.Minecraft.getInstance().getMobEffectTextures().get(net.minecraft.world.effect.MobEffects.MOVEMENT_SPEED))")]:
        t=t.replace(old,new)
    if n=="EquipmentInfo":
        t=t.replace("display.apply(line ->", "((dev.hudinfo.mixin.ModifierLines)(Object)copy).hudinfo$modifier(line ->")
    if n=="InteractionInfo":
        t=t.replace("data.profession().unwrapKey().map(key -> key.location()).orElse(null)", "net.minecraft.core.registries.BuiltInRegistries.VILLAGER_PROFESSION.getKey(data.getProfession())")
        t=t.replace("data.type().unwrapKey().map(key -> key.location()).orElse(null)", "net.minecraft.core.registries.BuiltInRegistries.VILLAGER_TYPE.getKey(data.getType())")
    if n=="StatusHudMixin":
        t=t.replace("if(!hudinfo$hideAirIcons)original.call(g,icon,x,y,w,h);",'''if(!hudinfo$hideAirIcons)dev.hudinfo.compat.layers.HudElementRegistry.draw(
            dev.hudinfo.compat.layers.VanillaHudElements.AIR_BAR,g,net.minecraft.client.Minecraft.getInstance().getTimer(),
            (graphics,timer)->{if(!hudinfo$hideAirIcons)original.call(graphics,icon,x,y,w,h);});''')
    return t
def more_types(java,desc):
    source(java,"ModifierLines","""import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;
@Mixin(net.minecraft.world.item.ItemStack.class)
public interface ModifierLines {
    @Invoker("addModifierTooltip")
    void hudinfo$modifier(java.util.function.Consumer<net.minecraft.network.chat.Component> lines,
        net.minecraft.world.entity.player.Player player,
        net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> type,
        net.minecraft.world.entity.ai.attributes.AttributeModifier value);
}
""",True)
    desc["client"].append("ModifierLines")

def overlays(n,t):
    def rep(a,b):
        nonlocal t
        t=t.replace(a,b)
    rep('!callback instanceof dev.hudinfo.compat.layers.HudElement.Native','!(callback instanceof dev.hudinfo.compat.layers.HudElement.Native)')
    rep('ManageServerScreen', 'EditServerScreen')
    rep('net.minecraft.client.gui.screens.multiplayer.EditServerScreen', 'net.minecraft.client.gui.screens.EditServerScreen')
    rep('original.call(pipeline,sprite','original.call(sprite')
    rep('g.blitSprite(p,id,','g.blitSprite(id,')
    rep('screen.showsActiveEffects()', 'screen.canSeeEffects()')
    rep('import net.minecraft.client.gui.screens.recipebook.CraftingRecipeBookComponent;', 'import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;')
    rep('import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;', '')
    rep('import net.minecraft.client.gui.ActiveTextCollector;', '')
    rep('import com.mojang.blaze3d.platform.cursor.CursorType;', '')
    rep('import dev.hudinfo.mixin.CursorTypeAccess;', '')
    if n=="MenuCursor":
        rep("private CursorType transparent;", "")
        t=t[:t.index("    public CursorType resolve(")]+t[t.index("    private void create()"):]
        t=re.sub(r'            if\(handle!=0\)transparent=.*?;','',t)
        t=t[:t.index("    public void tick(")] + '''    public void tick(Minecraft client,HudInfoClient app){
        var window=client.getWindow().getWindow();
        if(!allowed(client,app)||window==0||GLFW.glfwGetWindowAttrib(window,GLFW.GLFW_VISIBLE)==0||
                GLFW.glfwGetWindowAttrib(window,GLFW.GLFW_FOCUSED)==0){restore();return;}
        var options=view(client,app);
        if(options.shape()==PointerOptions.Shape.VANILLA&&options.visible()){restore();return;}
        if(handle==0)create();
        if(handle!=0&&!selected){GLFW.glfwSetCursor(window,handle);selected=true;}
    }
    public void restore(){
        if(selected){var w=Minecraft.getInstance().getWindow();if(w!=null&&w.getWindow()!=0)GLFW.glfwSetCursor(w.getWindow(),0);}
        selected=false;pressed=false;
    }
''' +t[t.index("    public void close()"):]
        rep("transparent=null;","")
    if n=="EntityPortrait":
        rep('var state=renderer.createRenderState(entity,0);ResourceLocation texture=living.getTextureLocation((LivingEntityRenderState)state);','ResourceLocation texture=living.getTextureLocation(entity);')
        t=t[:t.index('g.blit(texture,left,top,u,v')]+'''g.setColor(((color>>16)&255)/255f,((color>>8)&255)/255f,(color&255)/255f,(color>>>24)/255f);
        try{g.blit(texture,left,top,w,h,(float)u,(float)v,width,height,atlas,atlasHeight);
            if(hat)g.blit(texture,left,top,w,h,40F,8F,8,8,64,64);
        } finally{g.setColor(1,1,1,1);}
    }
}
'''
    if n=="ArmorVisibility":
        t=re.sub(r'import net.minecraft.client.renderer.entity.state.[^;]*;', '', t)
        t=t[:t.index(' public interface State')] + ''' public static boolean hide(net.minecraft.world.entity.LivingEntity entity,EquipmentSlot slot){
    if(entity==null||entity.getItemBySlot(slot).isEmpty()||key(slot)==null)return false;
    var o=CANVAS.get();
    if(o==null){
        if(entity!=Minecraft.getInstance().player||!InventoryProtection.enabled())return false;
        o=InventoryProtection.options();
    }
    int index=slot.ordinal()-EquipmentSlot.FEET.ordinal();
    boolean hide=!o.flag(key(slot));
    if(index>=0 && index<4){if(hide)hidden[index]++;else shown[index]++;}
    return hide;
 }
''' +t[t.index(" public static long hidden"):]
    if n=="ArmorVisibilityMixin":
        t=re.sub(r'import [\w.]+(?:SubmitNodeCollector|HumanoidRenderState);','',t)
        t=t[:t.index(' private void piece')] + ''' private void piece(PoseStack pose,net.minecraft.client.renderer.MultiBufferSource buffers,
        net.minecraft.world.entity.LivingEntity entity,EquipmentSlot slot,int light,
        net.minecraft.client.model.HumanoidModel<?> model,CallbackInfo ci){
    if(getClass()==(Class<?>)HumanoidArmorLayer.class&&ArmorVisibility.hide(entity,slot))ci.cancel();
 }
}
'''
    if n=="DeathPresentation":
        rep("visit(DeathScreen s,ActiveTextCollector c)", "visit(DeathScreen s,GuiGraphics c)")
        rep('var p=c.defaultParameters();','')
        rep('c.accept(TextAlignment.CENTER,','line(c,')
        t=re.sub(r'p.withScale\((\w+)\).withOpacity\(\(float\)o.opacity\)', r'\1,(float)o.opacity',t)
        rep(" public static boolean visit(",''' private static void line(GuiGraphics g,int x,int y,float scale,float alpha,Object line){
     int color=0xFFFFFF|((int)(alpha*255)<<24);
     g.pose().pushPose();
     try{
         g.pose().scale(scale,scale,1);
         var font=Minecraft.getInstance().font;
         if(line instanceof Component value)g.drawCenteredString(font,value,x,y,color);
         else if(line instanceof FormattedCharSequence value)g.drawCenteredString(font,value,x,y,color);
     }finally{g.pose().popPose();}
 }
 public static boolean visit(''')
    if n=="DeathMenuPresentationMixin":
        rep('@Shadow @Final private Component deathScore;', '@Shadow private Component deathScore;')
        t=t[:t.index(' @Inject(method="visitText"')]+''' @org.spongepowered.asm.mixin.Unique private boolean hudinfo$drawn;
 @Inject(method="render",at=@At("HEAD"))private void hudinfo$begin(CallbackInfo ci){hudinfo$drawn=false;}
 @WrapOperation(method="render",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/GuiGraphics;drawCenteredString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)V"))
 private void hudinfo$text(net.minecraft.client.gui.GuiGraphics g,net.minecraft.client.gui.Font f,Component line,int x,int y,int color,Operation<Void> original){
     if(hudinfo$drawn)return;
     var screen=(DeathScreen)(Object)this;
     if(line==screen.getTitle()&&causeOfDeath==null){
         g.pose().pushPose();
         try{g.pose().scale(.5f,.5f,1);hudinfo$drawn=DeathPresentation.visit(screen,g);}finally{g.pose().popPose();}
     }
     if(!hudinfo$drawn)original.call(g,f,line,x,y,color);
 }
}
'''
    return t

def chat_layer(n,t):
    if n=="ChatPresentation":
        t=t[:t.index(" public static ChatComponent.ChatGraphicsAccess wrap")] + ''' public static Paint start(GuiGraphics g){return custom()?new Paint(g,options,plan()):null;}
 public static final class Paint {
    final GuiGraphics graphics;
    private final MenuOptions o;private final Layout p;
    private final float bottom,spacing;
    private final int inset;
    private float dx;
    Paint(GuiGraphics g,MenuOptions o,Layout p){graphics=g;''' +t.split('this.d=d;',1)[1]
        t=re.sub(r'  public void updatePose.*?\n','''  public void translate(com.mojang.blaze3d.vertex.PoseStack stack,float z){
      stack.translate(p.x/p.scale+inset,p.bottom/p.scale-bottom,z);
  }
  private boolean draw(int y,float opacity,FormattedCharSequence text){
      int a=(int)Math.min(255,Math.max(0,opacity*255));
      if(a>3)graphics.drawString(Minecraft.getInstance().font,text,0,y,(a<<24)|0xffffff,o.flag("textShadow"));
      return false;
  }
''',t)
        t=t.replace("d.fill(","graphics.fill(").replace("d.handleMessage(","draw(")
        t=re.sub(r'd.updatePose\(m->m\.translate\(([^,]+),0\)\)',r'graphics.pose().translate(\1,0,0)',t)
        t=re.sub(r'  public void handleTag[^\n]*\n','',t)
        t=t.replace('.withShadowColor(o.flag("textShadow")?0xFF000000:Style.NO_SHADOW)','')
        t=t.replace("package dev.hudinfo.chat;", "package dev.hudinfo.chat;\nimport net.minecraft.client.gui.GuiGraphics;")
    if n=="ChatPresentationMixin":
        t=re.sub(r' @ModifyVariable\(method="render\([^\n]*\n','',t)
        t=t[:t.index(' @ModifyArg(method="render(')]+''' @org.spongepowered.asm.mixin.Unique private ChatPresentation.Paint hudinfo$paint;
 @Inject(method="render",at=@At("HEAD"))
 private void hudinfo$start(net.minecraft.client.gui.GuiGraphics g,int tick,int x,int y,boolean focused,CallbackInfo ci){hudinfo$paint=ChatPresentation.start(g);}
 @Inject(method="render",at=@At("RETURN"))
 private void hudinfo$end(CallbackInfo ci){hudinfo$paint=null;}
 @ModifyArg(method="render",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/components/ChatComponent;getTimeFactor(I)D"),index=0)
 private int hudinfo$age(int age){return hudinfo$paint!=null&&!ChatPresentation.options().flag("chatFade")?0:age;}
 @Redirect(method="render",at=@At(value="INVOKE",target="Lcom/mojang/blaze3d/vertex/PoseStack;translate(FFF)V",ordinal=0))
 private void hudinfo$move(com.mojang.blaze3d.vertex.PoseStack pose,float x,float y,float z){
    if(hudinfo$paint==null)pose.translate(x,y,z);else hudinfo$paint.translate(pose,z);
 }
 @Redirect(method="render",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/GuiGraphics;fill(IIIII)V",ordinal=0))
 private void hudinfo$bg(net.minecraft.client.gui.GuiGraphics g,int x,int y,int r,int b,int color){
    if(hudinfo$paint==null)g.fill(x,y,r,b,color);else hudinfo$paint.fill(x,y,r,b,color);
 }
 @Redirect(method="render",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/GuiGraphics;drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;III)I"))
 private int hudinfo$draw(net.minecraft.client.gui.GuiGraphics g,net.minecraft.client.gui.Font f,net.minecraft.util.FormattedCharSequence text,int x,int y,int color){
    if(hudinfo$paint==null)return g.drawString(f,text,x,y,color);
    hudinfo$paint.handleMessage(y,(color>>>24)/255f,text);return x+f.width(text);
 }
}
'''
    return t

def owners(java,desc):
    def discard(key):
        path=next(n for n in java if n.endswith('/'+key+'.java'))
        data=java.pop(path).decode()
        desc['client'].remove(key)
        return data
    for key in ["AvatarArmorStateMixin","AvatarArmorExtractMixin","WindowCursorMixin","CursorTypeAccess","NativeWidgetPipMixin","ListContentBoundsMixin"]:
        discard(key)
    book=discard("RecipeBookScreenMixin")
    for kind,field in (("InventoryScreen","RecipeBookComponent"),("CraftingScreen","RecipeBookComponent"),("AbstractFurnaceScreen","AbstractFurnaceRecipeBookComponent")):
        name=kind+"BookMixin"
        desc['client'].append(name)
        text=book.replace('AbstractRecipeBookScreen',kind).replace('RecipeBookScreenMixin',name)
        text=text.replace('private RecipeBookComponent recipeBookComponent;', 'private net.minecraft.client.gui.screens.recipebook.'+field+' recipeBookComponent;')
        text=text.replace("MouseButtonEvent e,boolean twice,Operation<Boolean> original","double x,double y,int button,Operation<Boolean> original")
        text=text.replace("original.call(e,twice)","original.call(x,y,button)")
        text=re.sub(r'    @WrapMethod\(method="mouseDragged"\)\n[^\n]+\n','',text)
        text=text.replace("Lnet/minecraft/client/input/KeyEvent;","III").replace("Lnet/minecraft/client/input/CharacterEvent;","CI")
        text=text.replace("KeyEvent e,Operation<Boolean> original){","int key,int scan,int mods,Operation<Boolean> original){var e=new KeyEvent(key,scan,mods);")
        text=text.replace("CharacterEvent e,Operation<Boolean> original){","char letter,int mods,Operation<Boolean> original){")
        text=text.replace("original.call(book,e)","original.call(book,key,scan,mods)").replace("original.call(e)","original.call(key,scan,mods)")
        split=text.split("private boolean character(")
        text=split[0]+"private boolean character("+split[1].replace("original.call(book,key,scan,mods)","original.call(book,letter,mods)")
        if field!="RecipeBookComponent":text=text.replace("/RecipeBookComponent;", "/"+field+";").replace("boolean key(RecipeBookComponent book","boolean key(net.minecraft.client.gui.screens.recipebook."+field+" book").replace("boolean character(RecipeBookComponent book","boolean character(net.minecraft.client.gui.screens.recipebook."+field+" book")
        java['dev/hudinfo/mixin/'+name+'.java']=text.encode()
    src=discard('NativeGhostSlotsMixin')
    source(java,'LegacyGhostMixin','''import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import net.minecraft.client.gui.screens.recipebook.GhostRecipe;
import net.minecraft.client.Minecraft;
@Mixin(GhostRecipe.class)
public abstract class LegacyGhostMixin {
    @org.spongepowered.asm.mixin.Unique
    private static int hudinfo$coord(GhostRecipe.GhostIngredient ghost,boolean horizontal) {
        int x=ghost.getX(),y=ghost.getY();
        if(Minecraft.getInstance().screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> s){
            var c=dev.hudinfo.inventory.container.ContainerScreenAdapter.get(s);
            var a=dev.hudinfo.inventory.studio.NativeSlotAdapter.get(s);
            for(var slot:s.getMenu().slots){
                if(slot.x!=x||slot.y!=y)continue;
                if(a!=null&&a.box(slot)!=null){
                    var r=a.box(slot).rect();
                    var geometry=(dev.hudinfo.mixin.InventoryScreenAccess)s;
                    return horizontal?r.x()-geometry.hudinfo$left()+1:r.y()-geometry.hudinfo$top()+1;
                }
                if(c!=null&&c.moved(slot)&&c.nativeWidgets()!=null){
                    var box=c.nativeWidgets().slots().get(slot.index);
                    if(box!=null)return horizontal?box.rect().x()-c.left()+1:box.rect().y()-c.top()+1;
                }
            }
        }
        return horizontal?x:y;
    }
    @Redirect(method="render",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/screens/recipebook/GhostRecipe$GhostIngredient;getX()I"))
    private int hudinfo$x(GhostRecipe.GhostIngredient value){return hudinfo$coord(value,true);}
    @Redirect(method="render",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/screens/recipebook/GhostRecipe$GhostIngredient;getY()I"))
    private int hudinfo$y(GhostRecipe.GhostIngredient value){return hudinfo$coord(value,false);}
}
''',True)
    desc['client'].append('LegacyGhostMixin')

def lists(n,t):
    def rep(a,b):
        nonlocal t
        t=t.replace(a,b)
    if n=="ListAccess":
        rep("void hudinfo$reposition();", """void hudinfo$reposition();
    int hudinfo$rowTop(int i);
    int hudinfo$rowHeight();
    void hudinfo$uniformHeight(int h);
    void hudinfo$entries(java.util.Collection<?> entries);""")
    if n=="ListLayoutMixin":
        rep('@Invoker("scrollBarX")','@Invoker("getScrollbarPosition")')
        rep('@Invoker("repositionEntries")public abstract void hudinfo$reposition();','''@Shadow @Final @Mutable protected int itemHeight;
    public int hudinfo$rowHeight(){return itemHeight;}
    public void hudinfo$uniformHeight(int h){itemHeight=Math.max(1,h);}
    @Invoker("getRowTop")public abstract int hudinfo$rowTop(int i);
    @Invoker("replaceEntries")public abstract void hudinfo$entries(java.util.Collection<?> entries);
    public void hudinfo$reposition(){var list=(AbstractSelectionList<?>)(Object)this;list.setScrollAmount(list.getScrollAmount());}''')
    if n=="ListScreens":
        rep('public final class ListScreens {','''public final class ListScreens {
 public static int geometry(AbstractSelectionList.Entry e,int axis){
    var list=((dev.hudinfo.mixin.ListEntryAccess)e).hudinfo$list();
    if(list==null)return 0;
    var a=(ListAccess)list;var style=rowOptions(e);
    int pad=style==null?0:(int)style.number("entryPadding");
    return switch(axis){
        case 0->list.getRowLeft();
        case 1->a.hudinfo$rowTop(list.children().indexOf(e));
        case 2->list.getRowWidth();
        case 3->a.hudinfo$rowHeight();
        case 4->list.getRowLeft()+pad;
        case 5->a.hudinfo$rowTop(list.children().indexOf(e))+pad;
        default->list.getRowRight()-pad;
    };
 }
''')
        rep('widget.scrollAmount()', 'widget.getScrollAmount()')
        rep('e.setHeight(header?base:body+2*(int)options.number("entryPadding")+(int)options.number("rowGap"));',
            'if(!header)((ListAccess)widget).hudinfo$uniformHeight(body+2*(int)options.number("entryPadding")+(int)options.number("rowGap"));')
        rep('widget.updateSizeAndPosition(width,height,x,y);','widget.updateSizeAndPosition(width,height,y);widget.setX(x);')
        rep('widget.replaceEntries(visible);','((ListAccess)widget).hudinfo$entries(visible);')
        rep('for(var e:all)e.setHeight(heights.getOrDefault(e,e.getHeight()));','if(!heights.isEmpty())((ListAccess)widget).hudinfo$uniformHeight(heights.values().iterator().next());')
        rep('if(e.getHeight()>0)heights.putIfAbsent(e,e.getHeight());','if(list.get()!=null)heights.putIfAbsent(e,((ListAccess)list.get()).hudinfo$rowHeight());')
    if n in ('ListScreens','ListRowPaintMixin'):
        for i,attr in enumerate(('X','Y','Width','Height','ContentX','ContentY','ContentRight')):
            for var in ('e','entry','header'):
                t=re.sub(r'\b'+var+r'\.get'+attr+r'\(\)', 'dev.hudinfo.menu.ListScreens.geometry('+var+','+str(i)+')',t)
    if n=="ListFramePaintMixin":rep('.maxScrollAmount()','.getMaxScroll()')
    if n=="TooltipPresentation":
        rep('.getHeight(font)', '.getHeight()')
        rep('public int getHeight(Font f)', 'public int getHeight()')
        rep('public void renderImage(Font f,int x,int y,int w,int h,GuiGraphics g)', 'public void renderImage(Font f,int x,int y,GuiGraphics g)')
        rep('&&style.getFont() instanceof FontDescription.Resource','')
        rep('new FontDescription.Resource(ResourceLocation.withDefaultNamespace("uniform"))','ResourceLocation.withDefaultNamespace("uniform")')
        rep('w-p.pad*2,h-p.pad*2,null)', 'w-p.pad*2,h-p.pad*2,0)')
        rep('c.renderText(g,font,p.pad,y);','c.renderText(font,p.pad,y,g.pose().last().pose(),g.bufferSource());g.flush();')
        rep('c.renderImage(font,p.pad,y,p.width,p.height,g);','c.renderImage(font,p.pad,y,g);')
    return t


def toast(n,t):
    def rep(a,b):
        nonlocal t
        t=t.replace(a,b)
    if n=="ToastNativeAccess":
        rep('"visibleToasts"','"visible"')
        rep('"firstSlotIndex"','"index"')
        rep('@Accessor("visiblePortion")float hudinfo$portion();@Accessor("hasFinishedRendering")boolean hudinfo$finished();',
            '@org.spongepowered.asm.mixin.gen.Invoker("getVisibility")float hudinfo$portion(long time);@Accessor("visibility")Toast.Visibility hudinfo$state();')
        rep('@Accessor("recipeItems")List<?> hudinfo$entries();@Accessor("displayedRecipeIndex")int hudinfo$index();','@Accessor("recipes")List<?> hudinfo$entries();')
        t=re.sub(r' @Mixin\(targets="[^"]*RecipeToast\$Entry".*?\n',' @Mixin(net.minecraft.world.item.crafting.RecipeHolder.class)public interface Entry {@Accessor("value")net.minecraft.world.item.crafting.Recipe<?> hudinfo$value();}\n',t)
        rep('@Accessor("lines")List<FormattedCharSequence> hudinfo$lines();','@Accessor("title")net.minecraft.network.chat.Component hudinfo$title();@Accessor("message")net.minecraft.network.chat.Component hudinfo$message();')
    if n=="ToastPresentationMixin":
        t=t[:t.index(' @Redirect')]+''' @Redirect(method="render",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/components/toasts/Toast;render(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/gui/components/toasts/ToastComponent;J)Lnet/minecraft/client/gui/components/toasts/Toast$Visibility;"))
 private Toast.Visibility hudinfo$toast(Toast toast,GuiGraphics g,net.minecraft.client.gui.components.toasts.ToastComponent manager,long time,int width,GuiGraphics original){
    return NativeNotifications.render((ToastNativeAccess.Instance)(Object)this,toast,g,net.minecraft.client.Minecraft.getInstance().font,time,width);
 }
}
'''
    if n in ('NativeNotifications','InventoryToastSpace'):
        rep('lines.addAll(a.hudinfo$lines().subList(0,Math.min(8,a.hudinfo$lines().size())));',
            'lines.add(a.hudinfo$title().getVisualOrderText());if(a.hudinfo$message()!=null)lines.add(a.hudinfo$message().getVisualOrderText());')
        rep('if(!a.hudinfo$entries().isEmpty())','if(Minecraft.getInstance().level!=null&&!a.hudinfo$entries().isEmpty())')
        rep('if (!entries.isEmpty())', 'if (net.minecraft.client.Minecraft.getInstance().level!=null&&!entries.isEmpty())')
        for v in ('a','recipes'):
            rep(v+'.hudinfo$index()','((dev.hudinfo.compat.classic.RecipeView)(Object)'+v+').hudinfo$index()')
        rep('.hudinfo$category()','.hudinfo$value().getToastSymbol()')
        rep('.hudinfo$item()','.hudinfo$value().getResultItem(net.minecraft.client.Minecraft.getInstance().level.registryAccess())')
        rep('toast.yPos(item.slot())','(item.slot()*32.)')
        for v in ('i','instance'):
            rep('toast.yPos('+v+'.hudinfo$slot())','('+v+'.hudinfo$slot()*32.)')
            rep(v+'.hudinfo$finished()', '('+v+'.hudinfo$state()==Toast.Visibility.HIDE&&'+v+'.hudinfo$portion()<=0)')
        t=re.sub(r'toast.xPos\((\w+),\s*((?:supported\(toast\) \? 1f : )?instance.hudinfo\$portion\(\))\)',r'(\1-toast.width()*(\2))',t)
        rep('.hudinfo$portion()', '.hudinfo$portion(net.minecraft.Util.getMillis())')
    if n=="NativeNotifications":
        rep('top,client.getWindow().getGuiScale(),client.font,o','top,(int)client.getWindow().getGuiScale(),client.font,o')
        rep('.withShadowColor(o.flag("textShadow")?0xFF000000:net.minecraft.network.chat.Style.NO_SHADOW)','')
        i=t.index("public static void render(ToastNativeAccess.Instance")
        j=t.index("private static MenuOptions palette",i)
        chunk=t[i:j].replace('void render(', 'Toast.Visibility render(').replace('{observe(toast);','{Toast.Visibility state;observe(toast);')
        call='toast.render(g,Minecraft.getInstance().getToasts(),time)'
        chunk=chunk.replace('toast.render(g,font,time);','state='+call+';').replace('return;','return state;')
        chunk=chunk.replace('draws++;}finally','draws++;return state;}finally')
        chunk=chunk.replace('wrapped.draw(instance,toast,g,font,width,o);','g.enableScissor(0,0,0,0);try{state='+call+';}finally{g.disableScissor();}\n        wrapped.draw(instance,toast,g,font,width,o);')
        t=t[:i]+chunk+t[j:]
    return t

def toast_sources(java,desc):
    source(java,"RecipeView","public interface RecipeView {int hudinfo$index();}")
    desc["client"].append("RecipeToastIndexMixin")
    source(java,"RecipeToastIndexMixin",'''import net.minecraft.client.gui.components.toasts.RecipeToast;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
@Mixin(RecipeToast.class)
public abstract class RecipeToastIndexMixin implements dev.hudinfo.compat.classic.RecipeView {
    @Unique private int hudinfo$recipe;
    public int hudinfo$index(){return hudinfo$recipe;}
    @ModifyArg(method="render",at=@At(value="INVOKE",target="Ljava/util/List;get(I)Ljava/lang/Object;"),index=0)
    private int hudinfo$recordIndex(int index){hudinfo$recipe=index;return index;}
}''',True)

def input_hooks(n,t):
    def rep(a,b):
        nonlocal t
        t=t.replace(a,b)
    package='dev.hudinfo.compat.classic.'
    if n=='ContainerGestureMouseAccess':
        # A new press creates a distinct token, even on the same physical button.
        t=t[:t.index('@Mixin(MouseHandler.class)')]+'''@Mixin(MouseHandler.class)
abstract class ContainerGestureEdges implements dev.hudinfo.compat.classic.ButtonOwner {
    @org.spongepowered.asm.mixin.Shadow private int activeButton;
    @org.spongepowered.asm.mixin.Unique private MouseButtonInfo hudinfo$press;
    public MouseButtonInfo hudinfo$activeButton(){
        if(activeButton<0)return null;
        if(hudinfo$press==null||hudinfo$press.button()!=activeButton)
            hudinfo$press=new MouseButtonInfo(activeButton,0);
        return hudinfo$press;
    }
    @Inject(method="onPress",at=@At("HEAD"))
    private void hudinfo$observe(long window,int button,int action,int mods,CallbackInfo ci){
        var mc=net.minecraft.client.Minecraft.getInstance();
        if(window!=0&&mc!=null&&mc.getWindow()!=null&&window==mc.getWindow().getWindow()){
            if(action==1)hudinfo$press=new MouseButtonInfo(button,mods);
            dev.hudinfo.inventory.container.PresentationLease.edge(button,action);
        }
    }
}
'''
    if n in ('PresentationLease','ContainerScreenAdapter'):
        rep('dev.hudinfo.mixin.ContainerGestureMouseAccess',package+'ButtonOwner')
        rep('ContainerGestureMouseAccess','ButtonOwner')
    if n=='InventoryScreenAccess':
        rep('@Invoker("onStopHovering") void hudinfo$endHover(Slot slot);','')
        rep('@Invoker("getHoveredSlot")','@Invoker("findSlot")')
    if n=='PinnedContainerSession':rep('access.hudinfo$endHover(source);','')
    if n=='HudInfoClient':
        rep('dev.hudinfo.advancement.AdvancementPresentation.attach(screen);','dev.hudinfo.advancement.AdvancementPresentation.attach(screen);\n            '+package+'MenuInput.attach(screen);')
    if n=='NativeSlotScreenMixin':
        t=re.sub(r'    @Inject\(method="mouseScrolled".*?\n    private void scroll.*?\n','',t)
    if n=="RecipeBookContainerMixin":
        t=re.sub(r'    @WrapMethod\(method="mouseScrolled"\)\s+private boolean scroll.*?\n','',t)
    if n=='NativeWidgetSelectorScrollMixin':
        t=re.sub(r' *?@WrapMethod\(method="mouseReleased"\).*?\n','',t)
    if n in ('NativeSlotScreenMixin','ContainerScreenMixin','CreativeNativeSlotsMixin','ProtectionScreenMixin'):
        rep('getHoveredSlot(', 'findSlot(')
        rep('"renderContents"', '"render"')
        t=re.sub(r'(GuiGraphics g,Slot slot),int (?:m?x),int (?:m?y),',r'\1,',t)
        t=re.sub(r'original.call\(g,slot,(?:mx,my|x,y)\)',r'original.call(g,slot)',t)
        rep('@WrapMethod(method={"renderSlotHighlightBack","renderSlotHighlightFront"})',
            '@com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method="render",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;renderSlotHighlight(Lnet/minecraft/client/gui/GuiGraphics;III)V"))')
        def high(m):
            return m[0].replace('GuiGraphics g,Operation','GuiGraphics g,int sx,int sy,int depth,Operation').replace('original.call(g);','original.call(g,sx,sy,depth);')
        t=re.sub(r'private void highlight\(.*?\n *\}',high,t,flags=re.S) if n=='NativeSlotScreenMixin' else re.sub(r'private void highlight\(.*',high,t)
        rep('hasClickedOutside(DDII)','hasClickedOutside(DDIII)')
        rep('int left,int top,Operation<Boolean>','int left,int top,int button,Operation<Boolean>')
        rep(',x,y,left,top);',',x,y,left,top,button);')
    if n=='ContainerScreenMixin':
        rep('{"renderCarriedItem","renderTooltip"}','"renderTooltip"')
        rep('@At(value="INVOKE",target="Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;renderSlotHighlightBack(Lnet/minecraft/client/gui/GuiGraphics;)V")',
            '@At(value="FIELD",opcode=181,target="Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;hoveredSlot:Lnet/minecraft/world/inventory/Slot;",ordinal=0,shift=At.Shift.AFTER)')
        # 1.21.1 has no super.mouseDragged call on the container.
        t=re.sub(r'    @WrapOperation\(method="mouseDragged".*?\n    private boolean nativeChildDrag.*?\n','',t)
        rep('if(a.widgets().gesture())return true;', '''if(a.widgets().gesture()){
                if((Object)this instanceof net.minecraft.client.gui.screens.inventory.StonecutterScreen||(Object)this instanceof net.minecraft.client.gui.screens.inventory.LoomScreen){
                    if(!a.widgets().active()){a.widgets().finish();return true;}
                    return a.widgets().release(e,p->original.call(p));
                }
                return true;
            }''')
    if n=='CreativeNativeCursorMixin':
        rep('"renderCarriedItem"','"renderFloatingItem"')
        rep('GuiGraphics g,int x,int y,Operation','GuiGraphics g,net.minecraft.world.item.ItemStack stack,int x,int y,String label,Operation')
        rep('original.call(g,x,y);','original.call(g,stack,x,y,label);')
        rep('original.call(g,a.mouseX(),a.mouseY());','original.call(g,stack,x+a.mouseX()-a.nativeX(a.mouseX()),y+a.mouseY()-a.nativeY(a.mouseY()),label);')
    if n=='CreativeNativeInputMixin':
        rep('checkHotbarKeyPressed(Lnet/minecraft/client/input/KeyEvent;)', 'checkHotbarKeyPressed(II)')
        rep(package+'KeyEvent e,Operation<Boolean>', 'int key,int scan,Operation<Boolean>')
        rep('original.call(s,e)', 'original.call(s,key,scan)')
    if n=='AdvancementScreenMixin':
        t=re.sub(r' @WrapMethod\(method="mouseReleased"\).*?\n','',t)
        rep('private void inside(GuiGraphics g,int left,int top,','private void inside(GuiGraphics g,int mx,int my,int left,int top,')
        rep('original.call(g,left,top);return;}b.plan().push(g);try{original.call(g,left,top);',
            'original.call(g,mx,my,left,top);return;}b.plan().push(g);try{original.call(g,(int)b.plan().ix(mx),(int)b.plan().iy(my),left,top);')
        rep('private void window(GuiGraphics g,int left,int top,int mx,int my,','private void window(GuiGraphics g,int left,int top,')
        rep('original.call(g,left,top,mx,my);','original.call(g,left,top);')
        rep('try{AdvancementPresentation.frame','try{var mc=net.minecraft.client.Minecraft.getInstance();double mx=mc.mouseHandler.xpos()*width/mc.getWindow().getWidth(),my=mc.mouseHandler.ypos()*height/mc.getWindow().getHeight();AdvancementPresentation.frame')
        rep('new MouseButtonEvent(b.plan().ix(e.x()),b.plan().iy(e.y()),e.buttonInfo()),twice','b.plan().ix(e.x()),b.plan().iy(e.y()),e.button()')
        rep('new MouseButtonEvent(b.plan().ix(e.x()),b.plan().iy(e.y()),e.buttonInfo()),dx','b.plan().ix(e.x()),b.plan().iy(e.y()),e.button(),dx')
    if n=='AdvancementPresentation':
        pos=t.index('{',t.index('class AdvancementPresentation'))
        t=t[:pos+1]+'\n public static void stopDragging(){var b=binding();if(b!=null)b.dragging=false;}\n'+t[pos+1:]
    if n=='ProtectionShortcutMixin':
        rep('long window,int action,KeyEvent event,CallbackInfo ci){','long window,int key,int scan,int action,int mods,CallbackInfo ci){var event=new KeyEvent(key,scan,mods);')
    if n in ('ContainerScreenMixin','NativeSlotScreenMixin','ProtectionScreenMixin','CreativeProtectionControlsMixin','CreativeNativeInputMixin','CreativeScreenMixin','AdvancementScreenMixin','RecipeBookComponentMixin','RecipeBookContainerMixin','NativeWidgetSelectorClickMixin','NativeWidgetSelectorScrollMixin','ChatScreenMixin'):
        rep('Lnet/minecraft/client/input/MouseButtonEvent;Z)', 'DDI)')
        def mouse(m):
            v=m['e']
            return 'double hudX,double hudY,int hudButton,'+m['tail']+'var '+v+'='+package+'Events.event(hudX,hudY,hudButton);'+('boolean twice=false;' if m['twice']else '')
        t=re.sub(r'(?:dev\.hudinfo\.compat\.classic\.)?MouseButtonEvent (?P<e>e|event),(?:boolean (?P<twice>twice),)?(?P<tail>(?:double \w+,double \w+,)?(?:Operation<Boolean>|CallbackInfoReturnable<Boolean>) \w+\)\s*\{)',mouse,t)
        t=re.sub(r'(?:dev\.hudinfo\.compat\.classic\.)?KeyEvent (e|event),(CallbackInfoReturnable<Boolean> \w+\)\s*\{)',r'int hudKey,int hudScan,int hudMods,\2var \1=new '+package+r'KeyEvent(hudKey,hudScan,hudMods);',t)
        t=re.sub(r'original\.call\((screen,)?(e|p|mapped)(?:,(?:twice|doubled|d))?(?=[,)])',r'original.call(\1\2.x(),\2.y(),\2.button()',t)
    return t

def event_types(java,desc):
    desc['client'].remove("ContainerGestureMouseAccess")
    java["dev/hudinfo/mixin/ContainerGestureEdges.java"]=java.pop("dev/hudinfo/mixin/ContainerGestureMouseAccess.java")
    source(java,'ButtonOwner','public interface ButtonOwner {MouseButtonInfo hudinfo$activeButton();}')
    source(java,'MenuInput','''import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.advancements.AdvancementsScreen;
import dev.hudinfo.inventory.studio.NativeSlotAdapter;
import dev.hudinfo.mixin.InventoryScreenAccess;
public final class MenuInput {
    public static void attach(Screen screen){
        if(screen instanceof AdvancementsScreen)
            ScreenMouseEvents.allowMouseRelease(screen).register((s,x,y,b)->{
                dev.hudinfo.advancement.AdvancementPresentation.stopDragging();
                return true;
            });
        if(!(screen instanceof AbstractContainerScreen<?>))return;
        ScreenMouseEvents.allowMouseScroll(screen).register((s,x,y,h,v)->{
            var a=NativeSlotAdapter.get(s);
            if(a!=null){
                a.prepare();
                if(!a.canOperate()||a.holding()){a.cancel();return false;}
                if(a.active()){
                    var access=(InventoryScreenAccess)s;
                    access.hudinfo$hoveredSlot(access.hudinfo$slotAt(x,y));
                }
            }
            var book=RECIPE_PACKAGE.RecipeBookAdapter.get(s);
            if(book!=null){book.beforeInput();if(book.scroll(x,y))return false;}
            return true;
        });
    }
}'''.replace('RECIPE_PACKAGE',next(p.rsplit('/',1)[0].replace('/','.')for p in java if p.endswith('/RecipeBookAdapter.java'))))


def view_hooks(n,t):
    def rep(a,b):
        nonlocal t
        t=t.replace(a,b)
    rep("renderWithTooltipAndSubtitles","renderWithTooltip")
    if n=="StudioScreenCoordinatesMixin":
        rep('init(II)V','init(Lnet/minecraft/client/Minecraft;II)V')
        rep('resize(II)V','resize(Lnet/minecraft/client/Minecraft;II)V')
    if n=='ScreenHooksMixin':
        rep('target = "Lnet/minecraft/client/gui/GuiGraphics;renderDeferredElements()V"',
            'target = "Lnet/minecraft/client/gui/screens/Screen;render(Lnet/minecraft/client/gui/GuiGraphics;IIF)V",shift=At.Shift.AFTER')
    if n=="CharacterHooksMixin":
        rep('method = "charTyped"','method = {"lambda$charTyped$6","lambda$charTyped$7"}')
        rep('Lnet/minecraft/client/gui/screens/Screen;charTyped(Lnet/minecraft/client/input/CharacterEvent;)', 'Lnet/minecraft/client/gui/components/events/GuiEventListener;charTyped(CI)')
        rep('private boolean hudinfo$typed(Screen screen, CharacterEvent event,','private static boolean hudinfo$typed(net.minecraft.client.gui.components.events.GuiEventListener receiver, char c,int mods,')
        rep('!ScreenHooks.allow(screen, event) || original.call(screen, event)', '(receiver instanceof Screen screen&&!ScreenHooks.allow(screen,new CharacterEvent(c,mods)))||original.call(receiver,c,mods)')
    if n=="ScopedTooltipMixin":
        rep('refreshTooltipForNextRenderPass(Lnet/minecraft/client/gui/GuiGraphics;IIZZ','refreshTooltipForNextRenderPass(ZZ')
        rep('holder, GuiGraphics graphics, int x, int y,','holder,')
        rep('holder, graphics, x, y,','holder,')
    if n=='NativeWidgetScreenMixin':
        rep('@WrapOperation(method="renderWithTooltip",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/screens/Screen;renderBackground', '@WrapOperation(method="render",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/screens/Screen;renderBackground')
        # Screen.render already runs under the creative foreground pose. Apply it once.
        t=re.sub(r'if\(creative!=null&&creative.active\(\)\)\{creative.beginRender\(x,y,true\).*?return;\}',
            'if(creative!=null&&creative.rendering()){original.call(screen,g,x,y,delta);return;}',t)
        rep('if(a==null||!a.widgets().active()){original.call(screen,g,x,y,delta);','if(a!=null)a.prepare();if(a==null||!a.widgets().active()){original.call(screen,g,x,y,delta);')
    if n=="RecipeBookTooltipMixin":
        # Mouse position is supplied by Screen.renderWithTooltip after the book has returned.
        t=t[:t.index("    @WrapOperation",t.index("private ClientTooltipPositioner positioner"))]+'}\n'
    if n=="NativeSlotBackgroundMixin":
        # The button is positioned by NativeSlotAdapter.positionButton after legacy init.
        t=re.sub(r'    @Inject\(method="getRecipeBookButtonPosition".*?\n    private void bookButton.*?\n','',t)
    if n in ("RecipeBookComponentMixin","RecipeBookAdapter","RecipeBookAccess","RecipeBookPageAccess"):
        rep("CycleButton<Boolean>", "net.minecraft.client.gui.components.StateSwitchingButton")
        rep("CycleButton.class","net.minecraft.client.gui.components.StateSwitchingButton.class")
        rep("ImageButton.class","net.minecraft.client.gui.components.StateSwitchingButton.class")
        if n=="RecipeBookPageAccess":rep("ImageButton","StateSwitchingButton")
    if n=="RecipeBookComponentMixin":
        rep('@Shadow private int getXOrigin(){throw new AssertionError();}', '@Shadow private int xOffset;\n    @Shadow private int width;')
        rep('@Shadow private int getYOrigin(){throw new AssertionError();}', '@Shadow private int height;')
        rep('return getXOrigin();','return (width-147)/2-xOffset;')
        rep('return getYOrigin();','return (height-166)/2;')
        rep('@Shadow @Final protected RecipeBookMenu menu;','@Shadow protected RecipeBookMenu menu;')
        rep('"replaceSelected","recipesUpdated","fillGhostRecipe(Lnet/minecraft/world/item/crafting/display/RecipeDisplay;)V"','"recipesUpdated","setupGhostRecipe"')
        rep('tooltip(GuiGraphics g,int x,int y,Slot slot,','tooltip(GuiGraphics g,int left,int top,int x,int y,')
        rep('original.call(g,x,y,slot)','original.call(g,left,top,x,y)')
        rep('original.call(g,a.mouseX(),a.mouseY(),slot)','original.call(g,left,top,a.mouseX(),a.mouseY())')
        t=re.sub(r'    @WrapMethod\(method="mouseDragged"\)\s+private boolean drag.*?\n','',t)
        rep('int w,int h,Operation<Boolean>','int w,int h,int button,Operation<Boolean>')
        rep('original.call(x,y,left,top,w,h);','original.call(x,y,left,top,w,h,button);')
    if n in ("NativeSlotBackgroundMixin","RecipeBookComponentMixin","StationPresentationMixin","ChestPresentationMixin","CreativeNativeCatalogMixin"):
        rep('blit(Lnet/minecraft/resources/ResourceLocation;IIFFIIII)V','blit(Lnet/minecraft/resources/ResourceLocation;IIIIII)V')
        rep('int x,int y,float u,float v,int ','int x,int y,int u,int v,int ')
        rep(',int tw,int th,Operation<Void>',',Operation<Void>')
        rep(',tw,th);',');')
    if n in ('ContainerScreenMixin','NativeSlotBackgroundMixin','CreativeNativeCatalogMixin'):
        rep('Component;IIIZ)V','Component;IIIZ)I')
        def int_draw(m):
            return m[0].replace("private void","private int").replace("Operation<Void>","Operation<Integer>").replace('return;','return 0;').replace('original.call(','return original.call(')
        t=re.sub(r'private void labels?\(GuiGraphics g,net.*',int_draw,t)
    return t


def menu_hooks(n,t):
    def rep(a,b):
        nonlocal t
        t=t.replace(a,b)
    if n=="ItemTooltipPresentationMixin":
        # In the immediate path renderTooltipInternal consumes the request in this same call.
        t=re.sub(r' @Unique private final Map<.*?\n','',t)
        t=re.sub(r' @Inject\(method="setTooltipForNextFrameInternal.*?\n private void hudinfo\$list.*?\n','',t)
        rep('setTooltipForNextFrame(', 'renderTooltip(')
        rep('IILnet/minecraft/resources/ResourceLocation;)V','II)V')
        rep(',ResourceLocation style,',',')
        rep('&&style==null','')
        rep('BundleContents.class','net.minecraft.world.inventory.tooltip.BundleTooltip.class')
        rep('image,x,y,style);','image,x,y);')
        rep('method="renderTooltip",','method="renderTooltipInternal",')
        rep('var r=hudinfo$requests.remove(lines);','var r=hudinfo$pending;hudinfo$pending=null;')
        rep('p,style,r','p,null,r')
        rep('List<ClientTooltipComponent> lines,\n            @com.llamalad7.mixinextras.sugar.Local(argsOnly=true) ResourceLocation style){','List<ClientTooltipComponent> lines){')
        rep('provider,style)','provider,null)')
    if n=="MenuButtonPresentationMixin":
        t=re.sub(r' @Inject\(method="renderDefaultSprite".*?\n',''' @org.spongepowered.asm.mixin.injection.Redirect(method="renderWidget",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lnet/minecraft/resources/ResourceLocation;IIII)V"))
 private void hudinfo$menuSprite(GuiGraphics g,net.minecraft.resources.ResourceLocation texture,int x,int y,int w,int h){
    var binding=NativeMenus.binding(Minecraft.getInstance().screen);
    if(binding==null||!binding.drawSpriteBackground((AbstractWidget)(Object)this,g))g.blitSprite(texture,x,y,w,h);
 }
''',t)
    if n=="MenuTitlePresentationMixin":
        rep('ILnet/minecraft/client/gui/Font;F)V','ILnet/minecraft/client/gui/Font;I)V')
        rep('Font font,float alpha','Font font,int alpha')
    if n=="MenuHeaderPresentationMixin":rep('AbstractStringWidget.class','StringWidget.class')
    if n=="TerrainPresentationMixin":
        t=t[:t.index(' @Inject')]+''' @org.spongepowered.asm.mixin.Shadow @org.spongepowered.asm.mixin.Final private net.minecraft.server.level.progress.StoringChunkProgressListener progressListener;
 @Inject(method="render",at=@At("RETURN"))
 private void hudinfo$bar(GuiGraphics g,int mx,int my,float delta,CallbackInfo ci){
    var s=(LevelLoadingScreen)(Object)this;
    if(s.getClass()!=LevelLoadingScreen.class||!s.children().isEmpty())return;
    var o=LoadingPresentation.options(s);
    int width=Math.min(182,s.width-32),progress=progressListener.getProgress();
    if(o!=null&&width>0&&s.height>progressListener.getDiameter()*2+52&&progress>=0&&progress<=100)
        LoadingPresentation.bar(g,o,(s.width-width)/2,s.height-20,width,5,progress);
 }
}
'''
    if n=="ListNativeAccess":rep('@Accessor("tabNavigationBar")TabNavigationBar hudinfo$tabs();','')
    if n=="ListScreens":rep('!(s instanceof StatsScreen && child==((ListNativeAccess.Stats)s).hudinfo$tabs()) && ','')
    if n=="ListScreenOriginsMixin":
        rep('method="init",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/components/Button$Builder;', 'method={"init","initButtons"},at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/components/Button$Builder;')
    if n=="PauseMenuWidgetOrigins":rep(',"addFeedbackSubscreenAndCustomDialogButtons"', '')
    if n in ("FilteredServerOrderMixin","ServerEntryPartsMixin","ListRowPaintMixin"):
        rep('"renderContent"','"render"')
        rep('GuiGraphics g,int x,int y,boolean hover,float delta,CallbackInfo ci)', 'GuiGraphics g,int index,int top,int left,int w,int h,int mx,int my,boolean hover,float delta,CallbackInfo ci)')
    if n=='ItemStatSortMixin':
        t=t[:t.index(' @Inject')]+''' @Redirect(method="sortByColumn",at=@At(value="INVOKE",target="Ljava/util/List;sort(Ljava/util/Comparator;)V"))
 @SuppressWarnings({"rawtypes","unchecked"})
 private void hudinfo$sort(java.util.List entries,java.util.Comparator comparator){
    var l=(AbstractSelectionList)(Object)this;
    var r=((ListAccess)this).hudinfo$rows();
    if(r==null||!r.active){entries.sort(comparator);return;}
    var all=new java.util.ArrayList<>(r.source());
    all.sort(comparator);
    r.source(all);
    ListScreens.afterReplace(l);
 }
}
'''
    if n in ("ListRowPaintMixin","FormLabelPaintMixin","ToastBackgroundMixin"):
        def convert(m):
            line=m[0].replace('III)V','III)I').replace('IIIZ)V','IIIZ)I')
            if n=="ToastBackgroundMixin":return line
            line=line.replace('private void','private int').replace('Operation<Void>','Operation<Integer>')
            if n=="FormLabelPaintMixin":
                return line.replace('original.call(g,f,t,x,y,color);return;','return original.call(g,f,t,x,y,color);').replace(';g.drawString(', ';return g.drawString(')
            line=line.replace('if(o==null)original.call(', 'if(o==null)return original.call(')
            line=line.rstrip()[:-1]+'return x+font.width(text);}'
            explicit=line.replace('III)I','IIIZ)I').replace('int color,Operation','int color,boolean shadow,Operation').replace(',y,color);',',y,color,shadow);').replace('hudinfo$', 'hudinfo$explicit')
            return line+'\n'+explicit
        t=re.sub(r'^.*?GuiGraphics;drawString\(.*$',convert,t,flags=re.M)
    return t


def studio_frame(n,t):
    if n not in ('StudioScreen','HudEditorScreen'):return t
    # Screen.render calls renderBackground before its widgets on this version.
    # The editor has already drawn its own scene at that point. A late blur would
    # destroy both the widget preview and the guides the player is editing.
    hook='''    @Override public void renderBackground(GuiGraphics g,int x,int y,float dt) {
        // This editor paints a full workspace in render, including the in-world backdrop.
    }

'''
    anchor='    @Override public void render(GuiGraphics g, int mx, int my, float '
    if t.count(anchor)!=1:raise ValueError(n+" scene entry point")
    return t.replace(anchor,hook+anchor)

def scissor(java,desc):
    desc['client'].append('StudioClipMixin')
    source(java,'StudioClipMixin','''import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.gui.GuiGraphics;
import dev.hudinfo.ui.StudioCoordinates;
import org.spongepowered.asm.mixin.Mixin;

/** GuiGraphics 1.21.1 expects screen coordinates for its scissor stack. */
@Mixin(GuiGraphics.class)
abstract class StudioClipMixin {
    @WrapMethod(method="enableScissor")
    private void hudinfo$clip(int x0,int y0,int x1,int y1,Operation<Void> original){
        if(!StudioCoordinates.shell()){original.call(x0,y0,x1,y1);return;}
        var m=((GuiGraphics)(Object)this).pose().last().pose();
        int left=(int)Math.floor(m.m00()*x0+m.m30());
        int top=(int)Math.floor(m.m11()*y0+m.m31());
        int right=x1==x0?left:(int)Math.ceil(m.m00()*x1+m.m30());
        int bottom=y1==y0?top:(int)Math.ceil(m.m11()*y1+m.m31());
        original.call(left,top,Math.max(left,right),Math.max(top,bottom));
    }
}''',True)
