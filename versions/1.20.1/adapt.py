"""1.20.1 uses Java 17, NBT items and the texture-based GUI."""
import re,json

def source(java,name,body,mixin=False):
    group="dev.hudinfo.mixin"if mixin else "dev.hudinfo.compat.earlier"
    java[group.replace(".","/")+"/"+name+".java"]=("package "+group+";\n"+body.strip()+"\n").encode()

def adapt(java,resources):
    desc=json.loads(resources['hudinfo.mixins.json'])
    for path,code in java.items():
        n=path.split('/')[-1][:-5]
        t=syntax(n,code.decode())
        t=common(n,t)
        t=tags(n,t)
        t=conversions(n,t)
        t=legacy_data(n,t)
        t=widgets(n,t)
        t=sprites(n,t)
        t=layers(n,t)
        t=screens(n,t)
        t=furnace(n,t)
        java[path]=t.encode()
    source(java,"Bounds",'''public final class Bounds {
    public static int clamp(long v,int min,int max){if(min>max)throw new IllegalArgumentException();return (int)Math.min(max,Math.max(v,min));}
    public static long clamp(long v,long min,long max){if(min>max)throw new IllegalArgumentException();return Math.min(max,Math.max(v,min));}
    public static float clamp(float v,float min,float max){if(Float.compare(min,max)>0)throw new IllegalArgumentException();return Math.min(max,Math.max(v,min));}
    public static double clamp(double v,double min,double max){if(Double.compare(min,max)>0)throw new IllegalArgumentException();return Math.min(max,Math.max(v,min));}
    public static <T> java.util.List<T> reverse(java.util.List<T> src){var out=new java.util.ArrayList<>(src);java.util.Collections.reverse(out);return out;}
    public static <T>T last(java.util.List<T> values){return values.get(values.size()-1);}
}''')
    common_types(java,desc)
    field_types(java,desc)
    convert_types(java,desc)
    legacy_data_types(java,desc)
    widgets_types(java,desc)
    sprites_types(java,desc)
    layers_types(java,desc)
    screens_types(java,desc)
    furnace_types(java,desc)
    resources['hudinfo.mixins.json']=(json.dumps(desc,indent=2)+'\n').encode()
    key='hudinfo.accesswidener'
    resources[key]=b'\n'.join(x for x in resources[key].splitlines() if b'ArmorSlot' not in x)+b'\n'

def syntax(n,t):
    if n=='StationInfo':
        i=t.index('return switch (menu) {')
        j=t.index('};',i)+2
        t=t[:i]+re.sub(r'case (\w+) (\w+) -> ',r'if(menu instanceof \1 \2)return ',t[i:j].replace('return switch (menu) {','').replace('default ->','return').replace('};',''))+t[j:]
    if n=='MenuOptions':
        t=re.sub(r'JsonPrimitive primitive=switch\(value\).*?\};','''JsonPrimitive primitive;
     if(value instanceof Boolean v)primitive=new JsonPrimitive(v);
     else if(value instanceof Number v)primitive=new JsonPrimitive(v);
     else if(value instanceof String v)primitive=new JsonPrimitive(v);
     else throw new IllegalArgumentException(key);''',t,flags=re.S)
    t=t.replace("Math.clamp(","dev.hudinfo.compat.earlier.Bounds.clamp(")
    t=t.replace(".getFirst()",".get(0)")
    t=re.sub(r'(NearbyStations\.history\(\)|\w+)\.getLast\(\)',r'dev.hudinfo.compat.earlier.Bounds.last(\1)',t)
    t=re.sub(r'\b(armorOther|content|adapters|profiles|bindings)\.addFirst\(',r'\1.add(0,',t)
    t=re.sub(r'\b(path|fields)\.removeLast\(\)',r'\1.remove(\1.size()-1)',t)
    t=re.sub(r'(?:net\.minecraft\.resources\.)?ResourceLocation\.(?:parse|fromNamespaceAndPath|withDefaultNamespace)\(', 'new net.minecraft.resources.ResourceLocation(',t)
    return t

P='dev.hudinfo.compat.earlier.'
def common(n,t):
    def rep(a,b):
        nonlocal t
        t=t.replace(a,b)
    json_names={
        "StudioInspector":"browser resetSection local p","VanillaOptions":"target current future","StatusOptions":"target",
        "ContainerProfiles":"local groups","PreviewSession":"capsule creative previewCopy destination to","ConfigDocument":"b cb mb target gb vanilla newButtons",
        "ProfileState":"cb tt capsule creative panel ct containers tl geometry vanilla position","ProfileManager":"value sources",
        "StatusProfiles":"entry behaviors themes vital s colors","ContentLibrary":"deps r","ContainerLayout":"saved",
        "InventoryLayoutEditor":"local","ContainerScreenOptions":"nested before own","ScreenProfileSections":"visual p values groups flags",
        "StudioSettings":"local","PointerProfiles":"settings pointers extracted"
    }
    for key in json_names.get(n,'').split():
        t=re.sub(r'(?<![\w.])'+key+r'\.isEmpty\(\)','('+key+'.size()==0)',t)
    rep('import net.minecraft.client.DeltaTracker;','')
    rep('Lnet/minecraft/client/DeltaTracker;', 'F')
    rep('net.minecraft.client.DeltaTracker','float')
    rep('DeltaTracker','float')
    rep('.getTimer()', '.getFrameTime()')
    rep('.getGameTimeDeltaPartialTick(false)','')
    t=re.sub(r'[\w.]+\.tickRateManager\(\)\.tickrate\(\)', '20.0f',t)
    t=re.sub(r'[\w.]+\.tickRateManager\(\)\.isFrozen\(\)', 'false',t)
    rep('net.minecraft.world.level.chunk.status.ChunkStatus','net.minecraft.world.level.chunk.ChunkStatus')
    rep('net.minecraft.client.gui.screens.options.controls.KeyBindsScreen','net.minecraft.client.gui.screens.controls.KeyBindsScreen')
    rep('ItemStack.isSameItemSameComponents(', 'ItemStack.isSameItemSameTags(')
    rep('Item.TooltipContext context','net.minecraft.world.entity.player.Player context')
    rep('ItemTooltipCallback.EVENT.register((stack, context, flags, lines) -> {', 'ItemTooltipCallback.EVENT.register((stack, flags, lines) -> {\n            var context=Minecraft.getInstance().player;')
    rep('client.getConnection().getAdvancements(),new PauseScreen(true)','client.getConnection().getAdvancements()')
    rep('.hasInfiniteMaterials()', '.getAbilities().instabuild')
    t=re.sub(r'[\w.]+\.blockInteractionRange\(\)','net.minecraft.client.Minecraft.getInstance().gameMode.getPickRange()',t)
    t=re.sub(r'[\w.]+\.entityInteractionRange\(\)','(net.minecraft.client.Minecraft.getInstance().gameMode.hasFarPickRange()?6.0:3.0)',t)
    rep('plan.order().reversed()', P+'Bounds.reverse(plan.order())')
    rep('bucket.removeFirst()','bucket.remove(0)')
    rep('history.removeFirst()','history.remove(0)')
    rep('.moveCursorToEnd(false)','.moveCursorToEnd()')
    rep('b.setSize(target.width(),target.height());', 'b.setWidth(target.width());b.setHeight(target.height());')
    rep('setSize(box.width(), box.height());', 'setWidth(box.width());setHeight(box.height());')
    rep('setHeight(box.height());','((dev.hudinfo.mixin.WidgetHeight)this).hudinfo$height(box.height());')
    t=re.sub(r'\b(\w+)\.setHeight\(',r'((dev.hudinfo.mixin.WidgetHeight)(Object)\1).hudinfo$height(',t)
    t=re.sub(r'\b(\w+)\.getBottom\(\)',r'(\1.getY()+\1.getHeight())',t)
    if n in ('StudioScreen','HudEditorScreen'):rep('void renderBackground(GuiGraphics g,int x,int y,float dt)','void renderBackground(GuiGraphics g)')
    # Native screens take one vertical wheel delta. Fabric listeners retain their two-axis signature.
    def wheel(m):
        return '@Override public boolean mouseScrolled(double x,double y,double delta){return mouseScrolled(x,y,0,delta);}\n    public boolean mouseScrolled('+m[1]+')'
    t=re.sub(r'@Override\s+public boolean mouseScrolled\((double \w+,\s*double \w+,\s*double \w+,\s*double \w+)\)',wheel,t)
    t=re.sub(r'super\.mouseScrolled\((\w+),\s*(\w+),\s*\w+,\s*(\w+)\)',r'super.mouseScrolled(\1,\2,\3)',t)
    if n in ("CreativeNativeInputMixin","NativeWidgetSelectorScrollMixin"):
        rep('double x,double y,double h,double v,Operation<Boolean> original){','double x,double y,double v,Operation<Boolean> original){double h=0;')
        rep('original.call(x,y,h,v)','original.call(x,y,v)')
    # 1.20.1 clears focus during rebuildWidgets but never calls the newer
    # no-argument initial focus hook. Restore it only in ArchUI's own screens.
    if 'extends ConfigScreen' in t or n=='StudioChoiceScreen':
        t,count=re.subn(r'@Override\s+protected void init\(\)\s*\{','''@Override protected void init() {
        hudinfo$buildControls();
        if(minecraft.screen==this)setInitialFocus();
    }
    private void hudinfo$buildControls() {''',t)
        if count!=1:raise ValueError("Expected one screen initializer in "+n)
    if n=="ConfigScreen":
        rep('externalObserved instanceof JsonObject previous','externalObserved!=null')
        rep('detachEdited(previous,draft);','detachEdited((JsonObject)externalObserved,draft);')
        rep('@Override protected void setInitialFocus()','protected void setInitialFocus()')
        rep('super.setInitialFocus();','')
        rep('keepEditing) {\n            protected void setInitialFocus()', 'keepEditing) {\n            @Override protected void init(){super.init();setInitialFocus();}\n            protected void setInitialFocus()')
    if n=='RecipeBookAdapter':rep('return menu instanceof AbstractContainerScreen<?> screen && shape(screen,book,type)','var screen=menu;return screen!=null && shape(screen,book,type)')
    rep('import net.fabricmc.fabric.api.client.itemgroup.v1.FabricCreativeInventoryScreen;', 'import '+P+'Tabs;')
    rep('net.fabricmc.fabric.api.client.itemgroup.v1.FabricCreativeInventoryScreen',P+'Tabs')
    rep('FabricCreativeInventoryScreen','Tabs')
    if n=='CreativeNativeAdapter':
        rep('.getBackgroundTexture().getNamespace().equals("minecraft")','.getBackgroundSuffix().matches("[a-z0-9_.-]+")')
    if n=='CreativeScreenMixin':
        rep('public abstract class CreativeScreenMixin implements CreativeBridge {','public abstract class CreativeScreenMixin implements CreativeBridge, '+P+'Tabs {')
        pos=t.index('{',t.index('class CreativeScreenMixin'))
        if P+'Tabs' not in t[t.index('class CreativeScreenMixin'):pos]:
            t=t[:pos].rstrip()+', '+P+'Tabs '+t[pos:]
            pos=t.index('{',t.index('class CreativeScreenMixin'))
        t=t[:pos+1]+'''
    @Shadow private static net.minecraft.world.item.CreativeModeTab selectedTab;
    @Shadow private void selectTab(net.minecraft.world.item.CreativeModeTab tab){throw new AssertionError();}
    public net.minecraft.world.item.CreativeModeTab getSelectedItemGroup(){return selectedTab;}
    public void setSelectedItemGroup(net.minecraft.world.item.CreativeModeTab tab){selectTab(tab);}
'''+t[pos+1:]
    if n=='NativeSlotAdapter':rep('slot instanceof net.minecraft.world.inventory.ArmorSlot','slot.getClass().getName().equals("net.minecraft.world.inventory.InventoryMenu$1")')
    if n=='SurvivalPresentation':
        rep('id<=8?ArmorSlot.class.getName():id==45?"net.minecraft.world.inventory.InventoryMenu$1"', 'id<=8?"net.minecraft.world.inventory.InventoryMenu$1":id==45?"net.minecraft.world.inventory.InventoryMenu$2"')
    if n in ('EquipmentInfo','EntityInfo','FoodInfo','CropInfo','ItemComparison','EquipmentAlerts','ToolRequirements','TooltipPresentation','TooltipPreview','StudioInspector','StudioColorDialog'):
        def span(m):
            v=m[0]
            return v if v[0].isalpha() and v.split('.')[0] in ('s','st','style','original','Style','HudText','EMPTY','base','textStyle','o','previous') else v.replace('.withColor(','.withStyle(hudColor->hudColor.withColor(')+')'
        t=re.sub(r'(?:[A-Za-z_$]\w*)?\.withColor\((?:[^()]|\((?:[^()]|\([^()]*\))*\))*\)',span,t)
    if n in ('HudInfoClient','EffectInfo','EquipmentAlerts'):
        rep('SystemToast.SystemToastId',P+'Notice.Id')
        rep('SystemToast.forceHide(', P+'Notice.hide(')
        rep('SystemToast.addOrUpdate(',P+'Notice.show(')
        rep('client.getToasts().getToast(SystemToast.class,toast)', P+'Notice.find(toast)')
        rep('client.getToasts().getToast(SystemToast.class,retiring)', P+'Notice.find(retiring)')
    return t

def common_types(java,desc):
    desc['client'].append("WidgetHeight")
    source(java,'WidgetHeight','''import net.minecraft.client.gui.components.AbstractWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
@Mixin(AbstractWidget.class)
public interface WidgetHeight {@Accessor("height")void hudinfo$height(int h);}''',True)
    source(java,'Tabs','''import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import java.util.List;
import net.fabricmc.fabric.impl.client.itemgroup.CreativeGuiExtensions;
import net.fabricmc.fabric.impl.client.itemgroup.FabricCreativeGuiComponents;
import net.fabricmc.fabric.impl.itemgroup.FabricItemGroup;
public interface Tabs {
    CreativeModeTab getSelectedItemGroup();
    void setSelectedItemGroup(CreativeModeTab tab);
    default List<CreativeModeTab> getItemGroupsOnPage(int page){
        return CreativeModeTabs.tabs().stream().filter(CreativeModeTab::shouldDisplay)
            .filter(t->FabricCreativeGuiComponents.COMMON_GROUPS.contains(t)||((FabricItemGroup)(Object)t).getPage()==page).toList();
    }
    default int getCurrentPage(){return ((CreativeGuiExtensions)this).fabric_currentPage();}
    default int getPageCount(){
        return 1+CreativeModeTabs.tabs().stream().filter(CreativeModeTab::shouldDisplay)
            .filter(t->!FabricCreativeGuiComponents.COMMON_GROUPS.contains(t))
            .mapToInt(t->((FabricItemGroup)(Object)t).getPage()).max().orElse(0);
    }
    default void switchToPreviousPage(){((CreativeGuiExtensions)this).fabric_previousPage();}
    default void switchToNextPage(){((CreativeGuiExtensions)this).fabric_nextPage();}
}''')
    source(java,'Notice','''import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.toasts.*;
import net.minecraft.network.chat.Component;
public final class Notice extends SystemToast {
    public static final class Id {
        final long duration;
        Notice visible;
        public Id(long duration){this.duration=duration;}
    }
    private final Id owner;
    private long start=-1;
    private boolean hidden;
    private Notice(Id id,Component title,Component message){
        super(SystemToastIds.PERIODIC_NOTIFICATION,title,message);owner=id;
    }
    public static void show(ToastComponent manager,Id id,Component title,Component message){
        if(id.visible==null||id.visible.hidden){id.visible=new Notice(id,title,message);manager.addToast(id.visible);}
        else{id.visible.reset(title,message);id.visible.start=-1;}
    }
    public static Notice find(Id id){return id.visible;}
    public static void hide(ToastComponent manager,Id id){if(id!=null&&id.visible!=null){id.visible.hidden=true;id.visible=null;}}
    public Toast.Visibility render(GuiGraphics g,ToastComponent manager,long time){
        if(start<0)start=time;
        if(hidden||time-start>=owner.duration){if(owner.visible==this)owner.visible=null;return Toast.Visibility.HIDE;}
        super.render(g,manager,time);
        return Toast.Visibility.SHOW;
    }
}''')


def field_types(java,desc):
    java.pop('dev/hudinfo/mixin/ModifierLines.java')
    desc['client'].remove("ModifierLines")
    source(java,'DataComponents','''import java.util.*;
import net.minecraft.nbt.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.enchantment.*;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.ShulkerBoxBlock;

/** Read a bounded view of the original NBT. Only local display copies receive synthetic tags. */
public enum DataComponents {
    ATTRIBUTE_MODIFIERS, ENCHANTMENTS, STORED_ENCHANTMENTS, BUNDLE_CONTENTS, FOOD, CUSTOM_NAME, HIDE_TOOLTIP,
    DAMAGE, MAX_DAMAGE, POTION_CONTENTS, CONTAINER, TOOL, ITEM_NAME, ENCHANTMENT_GLINT_OVERRIDE, CONTAINER_LOOT,
    LORE, HIDE_ADDITIONAL_TOOLTIP, SUSPICIOUS_STEW_EFFECTS, RARITY, CUSTOM_DATA, BANNER_PATTERNS, UNBREAKABLE,
    DYED_COLOR, TRIM, BASE_COLOR, CUSTOM_MODEL_DATA;
    public static CompoundTag snapshot(ItemStack s){
        return s.hasTag()?s.getTag().copy():new CompoundTag();
    }
    public static int hash(ItemStack s){return Objects.hash(s.getItem(),s.getTag());}
    public static boolean visible(ItemStack s,DataComponents key){
        int hide=s.hasTag()?s.getTag().getInt("HideFlags"):0;
        int flag=switch(key){
            case ENCHANTMENTS->1;
            case ATTRIBUTE_MODIFIERS->2;
            case UNBREAKABLE->4;
            case CONTAINER,BUNDLE_CONTENTS,POTION_CONTENTS,STORED_ENCHANTMENTS,SUSPICIOUS_STEW_EFFECTS->32;
            case DYED_COLOR->64;
            case TRIM->128;
            default->0;
        };
        return (hide&flag)==0;
    }
    public static boolean has(ItemStack s,DataComponents type){
        var t=s.getTag();var block=s.getTagElement("BlockEntityTag");
        return switch(type){
            case UNBREAKABLE->t!=null&&t.getBoolean("Unbreakable");
            case FOOD->s.isEdible();
            case CUSTOM_NAME->s.hasCustomHoverName();
            case BUNDLE_CONTENTS->s.getItem() instanceof BundleItem;
            case CONTAINER->block!=null&&block.contains("Items",Tag.TAG_LIST);
            case CONTAINER_LOOT->block!=null&&block.contains("LootTable");
            case POTION_CONTENTS->s.getItem() instanceof PotionItem||s.is(Items.TIPPED_ARROW)||t!=null&&t.contains("Potion");
            case TOOL->s.getItem() instanceof DiggerItem||s.getItem() instanceof SwordItem||s.getItem() instanceof ShearsItem;
            case ENCHANTMENTS->s.isEnchanted()&&!s.is(Items.ENCHANTED_BOOK);
            case STORED_ENCHANTMENTS->s.is(Items.ENCHANTED_BOOK)&&!EnchantedBookItem.getEnchantments(s).isEmpty();
            case ATTRIBUTE_MODIFIERS->t!=null&&t.contains("AttributeModifiers")||!attributes(s).isEmpty();
            case HIDE_ADDITIONAL_TOOLTIP->!visible(s,CONTAINER);
            default->false;
        };
    }
    public static Map<Enchantment,Integer> enchants(ItemStack s,DataComponents type){
        return s.is(Items.ENCHANTED_BOOK)==(type==STORED_ENCHANTMENTS)?EnchantmentHelper.getEnchantments(s):Map.of();
    }
    public static Set<Attribute> attributes(ItemStack s){
        var result=new LinkedHashSet<Attribute>();
        for(var slot:EquipmentSlot.values())result.addAll(s.getAttributeModifiers(slot).keySet());
        return result;
    }
    public static void line(java.util.function.Consumer<Component> sink,net.minecraft.world.entity.player.Player player,Attribute key,AttributeModifier modifier){
        double amount=modifier.getAmount();
        int index=modifier.getOperation().toValue();
        if(!Double.isFinite(amount)||amount==0)return;
        double quantity=index>0?amount*100:key==Attributes.KNOCKBACK_RESISTANCE?amount*10:amount;
        sink.accept(Component.translatable("attribute.modifier."+(quantity<0?"take.":"plus.")+index,
            ItemStack.ATTRIBUTE_MODIFIER_FORMAT.format(Math.abs(quantity)),Component.translatable(key.getDescriptionId())));
    }
    public static Tag name(ItemStack s){
        CompoundTag d=s.getTagElement("display");
        return d==null?null:d.get("Name");
    }
    public static List<Component> lore(ItemStack s){
        var list=new ArrayList<Component>();var d=s.getTagElement("display");
        if(d!=null)for(Tag t:d.getList("Lore",Tag.TAG_STRING)){
            if(list.size()>=256)break;
            try{var line=Component.Serializer.fromJson(t.getAsString());if(line!=null)list.add(line);}catch(RuntimeException ignored){}
        }
        return list;
    }
    public static void lore(ItemStack s,List<? extends Component> lines){
        var list=new ListTag();
        for(var line:lines)list.add(StringTag.valueOf(Component.Serializer.toJson(line)));
        s.getOrCreateTagElement("display").put("Lore",list);
    }
    public static void glint(ItemStack s,boolean on){
        if(!on)return;
        var list=new ListTag();list.add(new CompoundTag());
        s.getOrCreateTag().put("Enchantments",list);
    }
    public static ItemStack icon(ItemStack from){
        var copy=new ItemStack(from.getItem(),from.getCount());
        if(!from.hasTag())return copy;
        var tag=from.getTag();
        for(String key:List.of("Damage","CustomModelData","Potion","CustomPotionColor","Trim","HideFlags"))
            if(tag.contains(key))copy.getOrCreateTag().put(key,tag.get(key).copy());
        var d=from.getTagElement("display");
        if(d!=null&&d.contains("color",Tag.TAG_INT))copy.getOrCreateTagElement("display").putInt("color",d.getInt("color"));
        var block=from.getTagElement("BlockEntityTag");
        if(block!=null){
            var layers=block.getList("Patterns",Tag.TAG_COMPOUND);
            if(!layers.isEmpty()&&layers.size()<=32)copy.getOrCreateTagElement("BlockEntityTag").put("Patterns",layers.copy());
        }
        glint(copy,from.hasFoil());
        return copy;
    }
    public static ListTag contents(ItemStack s,boolean bag){
        CompoundTag root=bag?s.getTag():s.getTagElement("BlockEntityTag");
        if(root==null||!(root.get("Items") instanceof ListTag list))return null;
        return list;
    }
    public static List<ItemStack> items(ListTag list,boolean bag,boolean box){
        if(list==null)return List.of();
        if(list.size()>256)throw new IllegalArgumentException("Too many container entries");
        List<ItemStack> result=new ArrayList<>();
        for(int i=0;i<list.size();i++){
            if(!(list.get(i) instanceof CompoundTag row))throw new IllegalArgumentException("Invalid item");
            int index=bag?i:row.getByte("Slot")&255;
            if(!bag&&(!row.contains("Slot")||box&&index>=27))throw new IllegalArgumentException("Invalid slot");
            while(result.size()<=index)result.add(ItemStack.EMPTY);
            if(!result.get(index).isEmpty())throw new IllegalArgumentException("Duplicate slot");
            ItemStack stack=ItemStack.of(row);
            if(stack.isEmpty())throw new IllegalArgumentException("Missing item");
            result.set(index,stack);
        }
        return result;
    }
    public static int color(DyeColor dye){
        var rgb=dye.getTextureDiffuseColors();
        return Math.round(255*rgb[0])<<16|Math.round(255*rgb[1])<<8|Math.round(255*rgb[2]);
    }
}''')

def tags(n,t):
    def rep(a,b):
        nonlocal t
        t=t.replace(a,b)
    rep('import net.minecraft.core.component.*;','import '+P+'*;')
    rep('import net.minecraft.world.item.component.*;', 'import '+P+'*;')
    rep('import net.minecraft.core.component.DataComponentPatch;', '')
    rep('import net.minecraft.core.component.DataComponentType;', 'import '+P+'DataComponents;')
    rep('net.minecraft.core.component.DataComponents',P+'DataComponents')
    t=re.sub(r'import net\.minecraft\.world\.item\.(?:enchantment.ItemEnchantments|component.\w+|alchemy.PotionContents);','',t)
    rep('DataComponentPatch','net.minecraft.nbt.CompoundTag')
    rep('DataComponentType<?>','DataComponents')
    rep('ItemStack.hashItemAndComponents(',P+'DataComponents.hash(')
    t=re.sub(r'(\b\w+|row.stack\(\))\.getComponentsPatch\(\)',P+r'DataComponents.snapshot(\1)',t)
    if n in ('FoodInfo','FoodReader'):
        rep('stack.get(DataComponents.FOOD)','stack.getItem().getFoodProperties()')
        offset=0 if n=='FoodReader'else t.index('private static boolean coveredByAppleSkin')
        t=t[:offset]+t[offset:].replace('food.nutrition()','food.getNutrition()').replace('food.saturation()','(food.getSaturationModifier()*food.getNutrition()*2f)')
        rep('food.effects())effects.add(effect(possible.effect(),possible.probability(),','food.getEffects())effects.add(effect(possible.getFirst(),possible.getSecond(),')
        rep('var stew=stack.get(DataComponents.SUSPICIOUS_STEW_EFFECTS);','var stew=stack.is(net.minecraft.world.item.Items.SUSPICIOUS_STEW)?stack.getTag():null;')
        rep('for(var entry:stew.effects())effects.add(effect(entry.createEffectInstance(),1f,true,client));',
            'net.minecraft.world.item.SuspiciousStewItem.listPotionEffects(stack,entry->effects.add(effect(entry,1f,true,client)));')
        rep('var effect=holder.value();','var effect=holder;')
    if n=='TooltipDisplay':
        t=t[:t.index('public boolean hideTooltip()')]+'''public boolean hideTooltip(){return false;}
    public boolean shows(DataComponents type){return type!=null&&DataComponents.visible(item,type);}
}
'''
    if n=="PreviewReader":
        rep('new ItemStack(child.item(),child.count(),child.components())','child.create()')
        rep('visual.set(DataComponents.CUSTOM_NAME,name);visual.remove(DataComponents.ATTRIBUTE_MODIFIERS);visual.remove(DataComponents.ENCHANTMENTS);visual.remove(DataComponents.STORED_ENCHANTMENTS);','visual.setHoverName(name);visual.removeTagKey("AttributeModifiers");visual.removeTagKey("Enchantments");visual.removeTagKey("StoredEnchantments");')
        t=t[:t.index('    private static <T> void copy(ItemStack')]+'''    public static ItemStack icon(ItemStack from){return DataComponents.icon(from);}
}
'''
    if n=='StandardContainerAdapter':
        rep('var container=s.get(DataComponents.CONTAINER);var bundle=s.get(DataComponents.BUNDLE_CONTENTS);',
            'var data=DataComponents.contents(s,bag);')
        rep('return bag?bundle:container;', 'return data;')
        rep('return identity()==null?0:bag?bundle.size():Math.toIntExact(container.stream().count());','return data==null?0:data.size();')
        rep('(bag?bundle.itemCopyStream():container.nonEmptyStream())','DataComponents.items(data,bag,box).stream().filter(x->!x.isEmpty())')
        rep('return bag?bundle.weight().doubleValue():null;', 'return bag&&data!=null?(double)BundleItem.getFullnessDisplay(s):null;')
        t=re.sub(r'if\(bag\)\{for\(int i=0;i<bundle\.size\(\).*?\n\s*else \{int i=0;.*?\n', 'int i=0;for(var item:DataComponents.items(data,bag,box))result.add(new SlotData(i++,item));\n',t)
        rep('((ShulkerBoxBlock)((BlockItem)s.getItem()).getBlock()).getColor().getTextureDiffuseColor()&0xFFFFFF','DataComponents.color(((ShulkerBoxBlock)((BlockItem)s.getItem()).getBlock()).getColor())')
    if n in ('ContainerBrowser','ContainerPreview'):
        for expr in ['located.stack()','stack']:
            rep(expr+'.get(DataComponents.CUSTOM_NAME)','DataComponents.name('+expr+')')
            rep(expr+'.get(DataComponents.ITEM_NAME)',expr+'.getItem()')
            rep(expr+'.get(DataComponents.HIDE_TOOLTIP)',expr+'.getTagElement("display")')
    if n=='PinnedContainerSession':rep('live().get('+P+'DataComponents.BUNDLE_CONTENTS)',P+'DataComponents.contents(live(),true)')
    if n=='KnownStorageBrowser':
        rep('a.set(DataComponents.CUSTOM_NAME,','a.setHoverName(')
        rep('a.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE,true)','DataComponents.glint(a,true)')
        rep('b.set(DataComponents.CUSTOM_DATA,net.minecraft.world.item.component.CustomData.of(tag))','b.getOrCreateTag().merge(tag)')
        rep('b.set('+P+'DataComponents.ENCHANTMENT_GLINT_OVERRIDE,true)',P+'DataComponents.glint(b,true)')
    if n=='InventoryLayoutEditor':
        rep('item.set('+P+'DataComponents.POTION_CONTENTS,new net.minecraft.world.item.alchemy.PotionContents(net.minecraft.world.item.alchemy.Potions.WATER))','net.minecraft.world.item.alchemy.PotionUtils.setPotion(item,net.minecraft.world.item.alchemy.Potions.WATER)')
    if n=='TooltipPresentation':
        rep('stack.getOrDefault(DataComponents.LORE, net.minecraft.world.item.component.ItemLore.EMPTY).styledLines()',P+'DataComponents.lore(stack)')
    if n=='TooltipPreview':
        rep('s.set(DataComponents.LORE,new ItemLore(lines))',P+'DataComponents.lore(s,lines)')
        rep('s.set(DataComponents.CUSTOM_DATA,net.minecraft.world.item.component.CustomData.of(tag))','s.getOrCreateTag().merge(tag)')
        rep('s.set(DataComponents.CUSTOM_NAME,','s.setHoverName(')
        rep('s.set(DataComponents.LORE,new ItemLore(List.of(Component.translatable("hudinfo.tooltip.unavailable"))))',P+'DataComponents.lore(s,List.of(Component.translatable("hudinfo.tooltip.unavailable")))')
    t=re.sub(r'(\w+)\.getOrDefault\((type|key|DataComponents\.\w+),\s*(?:net\.minecraft\.world\.item\.enchantment\.)?ItemEnchantments\.EMPTY\)',P+r'DataComponents.enchants(\1,\2)',t)
    rep('stack.get(type).entrySet()',P+'DataComponents.enchants(stack,type).entrySet()')
    t=re.sub(r'(\w+\.getMainHandItem\(\)|client.player.getMainHandItem\(\)|snapshot\.icon\(\)|\w+)\.has\(((?:dev\.hudinfo\.compat\.earlier\.)?DataComponents\.\w+|type|component)\)',P+r'DataComponents.has(\1,\2)',t)
    if n in ('EnchantmentInfo','ItemDescription','PreviewReader'):
        t=re.sub(r'(?:net.minecraft.world.item.enchantment.)?Enchantment.getFullname\((\w+).getKey\(\),\s*\1.getIntValue\(\)\)',r'\1.getKey().getFullname(\1.getValue())',t)
        rep('entry.getIntValue()','entry.getValue()')
        rep('entry.getKey().value().getMaxLevel()', 'entry.getKey().getMaxLevel()')
        rep('entry.getKey().getRegisteredName()', 'String.valueOf(net.minecraft.core.registries.BuiltInRegistries.ENCHANTMENT.getKey(entry.getKey()))')
        rep('entry.getKey().unwrapKey()', 'net.minecraft.core.registries.BuiltInRegistries.ENCHANTMENT.getResourceKey(entry.getKey())')
        rep('s.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS,ItemAttributeModifiers.EMPTY).modifiers()',P+'DataComponents.attributes(s)')
        rep('entry.attribute().value().getDescriptionId()', 'entry.getDescriptionId()')
        rep('entry.attribute().unwrapKey()', 'net.minecraft.core.registries.BuiltInRegistries.ATTRIBUTE.getResourceKey(entry)')
    if n in ('EquipmentInfo','ItemComparison'):
        t=re.sub(r'var component = (\w+).getOrDefault\(DataComponents\.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY\);',r'boolean showModifiers=DataComponents.visible(\1,DataComponents.ATTRIBUTE_MODIFIERS);',t)
        rep('component.showInTooltip()', 'showModifiers')
        rep('((dev.hudinfo.mixin.ModifierLines)(Object)copy).hudinfo$modifier(',P+'DataComponents.line(')
        rep('.forEachModifier(slot, (attribute, modifier) -> {','.getAttributeModifiers(slot).forEach((attribute, modifier) -> {')
        rep('Holder<Attribute>','Attribute')
        rep('Map<ResourceLocation, AttributeModifier>','Map<java.util.UUID, AttributeModifier>')
        rep('modifier.amount()','modifier.getAmount()')
        rep('modifier.id()','modifier.getId()')
        rep('attribute.value().','attribute.')
        rep('return switch (attribute.getStyle(delta > 0)) { case BLUE -> 1; case RED -> -1; default -> 0; };','return delta==0?0:delta>0?1:-1;')
        t=re.sub(r'attribute\.is\((Attributes\.\w+)\)',r'(attribute==\1)',t)
        rep('ItemTags.SWORDS, ItemTags.BOW_ENCHANTABLE, ItemTags.CROSSBOW_ENCHANTABLE, ItemTags.TRIDENT_ENCHANTABLE, ItemTags.MACE_ENCHANTABLE','ItemTags.SWORDS')
        t=re.sub(r'return stack\.getOrDefault\(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY\)\.modifiers\(\)\.stream\(\).*?;', 'return stack.getAttributeModifiers(slot).get(Attributes.ARMOR).stream().anyMatch(m->m.getAmount()>0);',t,flags=re.S)
    return t


def conversions(n,t):
    def rep(a,b):
        nonlocal t
        t=t.replace(a,b)
    rep("net.minecraft.core.component.net.minecraft.nbt.CompoundTag","net.minecraft.nbt.CompoundTag")
    rep("((dev.hudinfo.mixin.WidgetHeight)this)","((dev.hudinfo.mixin.WidgetHeight)(Object)this)")
    rep(".getAsJsonObject().isEmpty()",".getAsJsonObject().entrySet().isEmpty()")
    rep("String shown=(local.size()==0)","String shown=local.isEmpty()")
    rep("trail.removeFirst()","trail.remove(0)")
    rep("icon.get(0)","icon.getFirst()")
    rep("line.copy().withColor(Integer.parseInt(durability.color(options.lowDurabilityThreshold(), options.criticalDurabilityThreshold()), 16))","line.copy().withStyle(hudColor->hudColor.withColor(Integer.parseInt(durability.color(options.lowDurabilityThreshold(), options.criticalDurabilityThreshold()), 16)))")
    rep('a.set('+P+'DataComponents.CUSTOM_NAME,','a.setHoverName(')
    t=re.sub(r'new (?:net\.minecraft\.world\.item\.)?ItemStack\(([\w.()]+?)\.item\(\),\s*(?:\1\.count\(\)|1),\s*\1\.components\(\)\)',lambda m:m[1]+('.create(1)' if re.search(r',\s*1,',m[0])else'.create()'),t)
    if n=='StoragePersistence':rep('.getOrThrow();','.getOrThrow(false,msg->{throw new IllegalArgumentException(msg);});')
    if n=='EffectInfo':
        rep('effect.getRegisteredName()','net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.getKey(effect).toString()')
        rep('effect.value()', 'effect')
    if n=='EffectReader':rep('holder.value()', 'holder')
    rep('.getEffect().value()', '.getEffect()')
    rep('getRarity().color()', 'getRarity().color')
    rep('rarity.color()', 'rarity.color')
    rep('visibleRarity(stack).color()', 'visibleRarity(stack).color')
    rep('rarity.getSerializedName()', 'rarity.name().toLowerCase(java.util.Locale.ROOT)')
    rep('category.getSerializedName()', 'category.name().toLowerCase(java.util.Locale.ROOT)')
    rep('contents.PlainTextContents text','contents.LiteralContents text')
    rep('hsvToArgb((nativeHud().hudinfo$actionTime()-partial)/50f,.7f,.6f,255)', 'hsvToRgb((nativeHud().hudinfo$actionTime()-partial)/50f,.7f,.6f)')
    rep('r.player.getSkin().texture()', 'r.player.getSkinLocation()')
    rep('player.getSkin().texture()', 'player.getSkinTextureLocation()')
    rep('client.player.getSkin(),', 'client.player.getSkinTextureLocation(),')
    if n in ('NativeSlotAdapter','ProtectionControls','CharacterPanel'):
        t=re.sub(r'(?:net.minecraft.client.gui.screens.inventory.)?InventoryScreen.renderEntityInInventoryFollowsMouse\(',P+'Models.entity(',t)
    if n=='FoodReader':rep('net.minecraft.world.item.SuspiciousStewItem.listPotionEffects(', 'dev.hudinfo.mixin.StewAccess.hudinfo$effects(')
    if n=='StationInfo':rep('Enchantment.getFullname(clue.get(), menu.levelClue[i])','clue.get().value().getFullname(menu.levelClue[i])')
    if n=='TooltipPreview':
        t=re.sub(r'var registry=Minecraft.getInstance\(\).level.registryAccess\(\).*?;s.enchant\(registry.getOrThrow\((.+?)\),3\);',r's.enchant(\1,3);',t)
    if n=='Tooltips':
        rep('s.setTooltipForNextRenderPass(text)', 's.setTooltipForNextRenderPass(Minecraft.getInstance().font.split(text,Math.max(20,s.width-20)))')
    if n=='LegacyDraw':
        rep('BuiltInRegistries.MOB_EFFECT.getHolder(id)','BuiltInRegistries.MOB_EFFECT.getOptional(id)')
    if n=='StudioChoiceScreen':rep('@Override protected void setInitialFocus()', 'protected void setInitialFocus()')
    if n=='JadeContextPlugin':
        t=re.sub(r' // Actual 26.*\n','\n',t)
        rep('(root,animation,g,a)->valid', '(root,animation,g,a,colors)->valid')
        rep('var b=animation.rect;', 'var b=animation;')
    if n=='WorldTrade':
        rep('client.getConnection().serverBrand()', 'client.player==null?null:client.player.getServerBrand()')
        rep('client.player.canInteractWithEntity(villager, 0)', 'client.player.distanceToSqr(villager)<=9.0&&client.player.hasLineOfSight(villager)')
        rep('snapshots.pollFirstEntry()', 'snapshots.remove(snapshots.keySet().iterator().next())')
    if n=='ContainerSyncObserver':
        rep('p.pos().x,p.pos().z','p.getX(),p.getZ()')
    if n in ('EntityContext','ReceivedEntityAttributes','EntityTargetReader'):
        rep('Holder<Attribute>', 'Attribute')
        rep('v.attribute().value()', 'v.getAttribute()')
        rep('ATTRIBUTE.getKey(a.value())','ATTRIBUTE.getKey(a)')
        rep('var body=e.getItemBySlot(EquipmentSlot.BODY);','var body=h instanceof Horse horseBody?horseBody.getArmor():net.minecraft.world.item.ItemStack.EMPTY;')
        rep('h.isWearingBodyArmor()||h.canUseSlot(EquipmentSlot.BODY)','h.isWearingArmor()||h.canWearArmor()')
    rep('.getBackgroundTexture(),','.getBackgroundSuffix(),')
    t=re.sub(r'(\(\([a-zA-Z0-9_.]+\)(?:screen|this)\).getSelectedItemGroup\(\)|screen.getSelectedItemGroup\(\))\.getBackgroundSuffix\(\),',P+r'Models.creative(\1),',t)
    return t

def convert_types(java,desc):
    source(java,"Models",'''import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.resources.ResourceLocation;
public final class Models {
    public static void entity(GuiGraphics g,int x0,int y0,int x1,int y1,int size,float offset,float x,float y,LivingEntity entity){
        int cx=(x0+x1)/2,cy=(y0+y1)/2;
        int foot=cy+Math.round((entity.getBbHeight()/2f-offset)*size);
        g.enableScissor(x0,y0,x1,y1);
        try{InventoryScreen.renderEntityInInventoryFollowsMouse(g,cx,foot,size,cx-x,cy-y,entity);}
        finally{g.disableScissor();}
    }
    public static ResourceLocation creative(net.minecraft.world.item.CreativeModeTab tab){
        return new ResourceLocation("textures/gui/container/creative_inventory/tab_"+tab.getBackgroundSuffix());
    }
}''')
    desc["client"].append("StewAccess")
    source(java,'StewAccess','''import net.minecraft.world.item.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;
@Mixin(SuspiciousStewItem.class)
public interface StewAccess {
    @Invoker("listPotionEffects")
    static void hudinfo$effects(ItemStack stack,java.util.function.Consumer<net.minecraft.world.effect.MobEffectInstance> consumer){throw new AssertionError();}
}''',True)


def legacy_data(n,t):
    def rep(a,b):
        nonlocal t
        t=t.replace(a,b)
    if n=='ContainerOpenPacketObserver':rep('ClientCommonPacketListenerImpl','ClientPacketListener')
    if n=='EntityTargetReader':rep('attribute.value().isClientSyncable','attribute.isClientSyncable')
    if n=='StoragePersistence':rep('.getOrThrow()', '.getOrThrow(false,msg->{throw new IllegalArgumentException(msg);})')
    if n=='ToastNativeAccess':
        t=re.sub(r'@Mixin\(net\.minecraft\.world\.item\.crafting\.RecipeHolder\.class\).*?\}', '',t)
        rep('AdvancementHolder hudinfo$','net.minecraft.advancements.Advancement hudinfo$')
    if n in ('NativeNotifications','InventoryToastSpace'):
        rep('ToastNativeAccess.Entry','net.minecraft.world.item.crafting.Recipe<?>')
        rep('.hudinfo$value()', '')
        for a in ('a','((ToastNativeAccess.Advancement)toast)'):
            rep(a+'.hudinfo$advancement().value().display()','java.util.Optional.ofNullable('+a+'.hudinfo$advancement().getDisplay())')
        rep('display.get().getType()', 'display.get().getFrame()')
    rep('AdvancementHolder','Advancement')
    if n=='AdvancementNodeAccess':
        rep('advancementNode','advancement')
    t=re.sub(r'\bAdvancementNode\b','Advancement',t)
    if n=='AdvancementData':
        rep('source.get(h.id())','source.getAdvancements().get(h.id())')
        rep('s.get(pin)','s.getAdvancements().get(pin)')
        rep('h.value().display().orElse(null)','h.getDisplay()')
        rep('h.value().requirements().size()','h.getRequirements().length')
        rep('h.id()','h.getId()')
        rep('known?p.getProgressText():null','known&&p.getProgressText()!=null?Component.literal(p.getProgressText()):null')
        rep('s.getTree().nodes()','s.getAdvancements().getAllAdvancements()')
        rep('view(n.holder())','view(n)')
        rep('Optional.empty(),AdvancementType.TASK','null,FrameType.TASK')
    if n=='AdvancementPresentation':
        rep('hudinfo$node().holder()','hudinfo$node()')
        rep('a.hudinfo$data().getTree().get(selected)','selected')
        rep('data.getTree().get(holder)','holder')
        rep('getRootNode().holder()','getAdvancement()')
        rep('source.getTree().get(values.get(0).holder())','values.get(0).holder()')
        rep('source.getTree().get(v.holder())','v.holder()')
        rep('.root().holder()', '.getRoot()')
        rep('a.node().parent()','a.node().getParent()')
        rep('parent.holder()', 'parent')
        rep('selected.id()','selected.getId()')
        rep('.display().getType()', '.display().getFrame()')
        rep('AdvancementType','FrameType')
    rep('import net.minecraft.network.chat.numbers.StyledFormat;','')
    if n=='NativePanels':
        rep('var slot=DisplaySlot.teamColorToSlot(team.getColor());if(slot!=null)objective=board.getDisplayObjective(slot);','int color=team.getColor().getId();if(color>=0)objective=board.getDisplayObjective(3+color);')
        rep('DisplaySlot.SIDEBAR','1')
        rep('var format=objective.numberFormatOrDefault(StyledFormat.SIDEBAR_DEFAULT);','')
        rep('board.listPlayerScores(objective).stream().filter(e->!e.isHidden()).sorted(SidebarOrderAccess.hudinfo$order())','board.getPlayerScores(objective).stream().filter(e->e.getOwner()!=null&&!e.getOwner().startsWith("#")).sorted(net.minecraft.world.scores.Score.SCORE_COMPARATOR.reversed())')
        rep('e.ownerName()','Component.literal(e.getOwner())')
        rep('e.owner()','e.getOwner()')
        rep('e.formatValue(format),e.value()','Component.literal(Integer.toString(e.getScore())).withStyle(net.minecraft.ChatFormatting.RED),e.getScore()')
    if n=='NativeTabList':
        rep('DisplaySlot.LIST','0')
        rep('getPlayerScoreInfo(ScoreHolder.fromGameProfile(player.getProfile()),objective)','getPlayerScores(player.getProfile().getName()).get(objective)')
        rep('score.formatValue(objective.numberFormatOrDefault(StyledFormat.PLAYER_LIST_DEFAULT))','Component.literal(Integer.toString(score.getScore())).withStyle(net.minecraft.ChatFormatting.YELLOW)')
        rep('score.value()','score.getScore()')
    return t

def legacy_data_types(java,desc):
    drop(java,desc,'SidebarOrderAccess','ToastNativeAccess$Entry')

def drop(java,desc,*keys):
    for key in keys:
        if '$' not in key:java.pop('dev/hudinfo/mixin/'+key+'.java')
        desc['client'].remove(key)

def widgets(n,t):
    def rep(a,b):
        nonlocal t
        t=t.replace(a,b)
    if n=='ListAccess':
        rep('public interface ListAccess {','public interface ListAccess {int hudinfo$x();int hudinfo$y();int hudinfo$w();int hudinfo$h();void hudinfo$layout(int x,int y,int w,int h);')
    if n=='ListLayoutMixin':
        rep('implements ListAccess {','''implements ListAccess {
    @Shadow protected int x0;
    @Shadow protected int y0;
    @Shadow protected int y1;
    @Shadow protected int width;
    @Shadow protected int height;
    public int hudinfo$x(){return x0;}public int hudinfo$y(){return y0;}
    public int hudinfo$w(){return width;}public int hudinfo$h(){return y1-y0;}
    public void hudinfo$layout(int x,int y,int w,int h){
        var list=(AbstractSelectionList<?>)(Object)this;
        list.updateSize(w,height,y,y+h);
        list.setLeftPos(x);
    }
''')
    if n=='ListScreens':
        rep('static Rect of(AbstractWidget w)', '''static Rect of(AbstractSelectionList<?> list){var v=(ListAccess)list;return new Rect(v.hudinfo$x(),v.hudinfo$y(),v.hudinfo$w(),v.hudinfo$h());}
        void set(AbstractSelectionList<?> list){((ListAccess)list).hudinfo$layout(x,y,w,h);}
        static Rect of(AbstractWidget w)''')
        rep('if(s.getClass()==JoinMultiplayerScreen.class)return w==','return false;}boolean allowedList(AbstractSelectionList<?> w,Screen s){if(s.getClass()==JoinMultiplayerScreen.class)return w==')
        rep('(!(child instanceof AbstractWidget w)||!allowed(w,s))','(child instanceof AbstractSelectionList<?> l?!allowedList(l,s):!(child instanceof AbstractWidget w)||!allowed(w,s))')
        rep('!list.visible||','')
        rep('widget.updateSizeAndPosition(width,height,y);widget.setX(x);','((ListAccess)widget).hudinfo$layout(x,y,width,height);')
        rep('.state()==net.minecraft.client.multiplayer.ServerData.State.INCOMPATIBLE','.protocol!=net.minecraft.SharedConstants.getCurrentVersion().getProtocolVersion()')
        pos=t.index('boolean layout(State owner')
        for key,f in [('X','x'),('Y','y'),('Height','h'),('Width','w')]:
            rep('list.get'+key+'()','((ListAccess)list).hudinfo$'+f+'()')
            t=t[:pos]+t[pos:].replace('widget.get'+key+'()','((ListAccess)widget).hudinfo$'+f+'()')
    if n=='ListFramePaintMixin':
        rep('"renderWidget"', '"render"')
        for key,f in [('X','x'),('Y','y'),('Height','h'),('Width','w')]:
            rep('l.get'+key+'()','((ListAccess)this).hudinfo$'+f+'()')
    if n=='NativeListWidthMixin':rep('((AbstractSelectionList)(Object)this).getWidth()', '((ListAccess)this).hudinfo$w()')
    if n=='TitleMenuWidgetOrigins':
        for idx,key in enumerate(('language','accessibility')):
            t=re.sub(r'@WrapOperation\(method="init".*?hudinfo\$'+key+r'\(.*?\}',f'''@ModifyExpressionValue(method="init",at=@At(value="NEW",target="net/minecraft/client/gui/components/ImageButton",ordinal={idx}))
    private ImageButton hudinfo${key}(ImageButton b){{return NativeMenus.named(hudinfo$origin(b),"native.{key}");}}''',t)
    if n=='NativeMenus':
        rep('((PauseScreen)s).showsPauseMenu()','((dev.hudinfo.mixin.PauseVisible)(Object)s).hudinfo$shown()')
        rep('SpriteIconButton','ImageButton')
    if n=='TransitionPresentationMixin':
        rep('GenericMessageScreen','GenericDirtMessageScreen')
        rep('method="renderBackground",at=@At("TAIL")','method="render",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/screens/GenericDirtMessageScreen;renderDirtBackground(Lnet/minecraft/client/gui/GuiGraphics;)V",shift=At.Shift.AFTER)')
        rep('s.children().size()!=1||s.children().get(0).getClass()!=net.minecraft.client.gui.components.FocusableTextWidget.class','!s.children().isEmpty()')
    if n in ('RecipeBookTooltipMixin','StudioTooltipMixin','ScopedTooltipMixin'):
        rep('WidgetTooltipHolder','AbstractWidget')
    if n=='StudioTooltipMixin':
        rep('ScreenRectangle bounds,boolean focus,boolean hover,','')
        rep('cir){if(', 'cir){var bounds=((AbstractWidget)(Object)this).getRectangle();if(')
    if n=='ScopedTooltipMixin':
        rep('refreshTooltipForNextRenderPass(ZZLnet/minecraft/client/gui/navigation/ScreenRectangle;)V','updateTooltip()V')
        rep('boolean hovered, boolean focused, ScreenRectangle rect, ','')
        rep('holder, hovered, focused, rect','holder')
    if n=='RecipeBookTooltipMixin':
        rep('refreshTooltipForNextRenderPass','updateTooltip')
        rep('createTooltipPositioner(Lnet/minecraft/client/gui/navigation/ScreenRectangle;ZZ)','createTooltipPositioner()')
        rep('ScreenRectangle rectangle,boolean hovered,boolean focused,','')
        rep('original.call(holder,rectangle,hovered,focused);','original.call(holder);var rectangle=holder.getRectangle();')
        rep('original.call(holder,new ScreenRectangle(r.x(),r.y(),r.width(),r.height()),hovered,focused)','new dev.hudinfo.ui.StudioTooltipPositioner(new ScreenRectangle(r.x(),r.y(),r.width(),r.height()))')
    return t

def widgets_types(java,desc):
    source(java,'PauseVisible','''import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
@Mixin(net.minecraft.client.gui.screens.PauseScreen.class)
public interface PauseVisible {@Accessor("showPauseMenu")boolean hudinfo$shown();}''',True)
    desc['client'].append('PauseVisible')

def sprites(n,t):
    def rep(a,b):
        nonlocal t
        t=t.replace(a,b)
    if n=='ToastBackgroundMixin':
        rep('blitSprite(Lnet/minecraft/resources/ResourceLocation;IIII)V','blit(Lnet/minecraft/resources/ResourceLocation;IIIIII)V')
        rep('int x,int y,int w,int h){if(!NativeNotifications.painting())g.blitSprite(id,x,y,w,h);','int x,int y,int u,int v,int w,int h){if(!NativeNotifications.painting())g.blit(id,x,y,u,v,w,h);')
    if n=='MenuButtonPresentationMixin':
        t=t[:t.index('@org.spongepowered.asm.mixin.injection.Redirect')]+'}\n'
    if n=='VitalPlan':
        rep('sprite.startsWith("hud/heart/")?', 'sprite.startsWith("hud/heart/")&&!sprite.contains("vehicle")?')
    for obj in ('painter.graphics()','graphics','g'):
        rep(obj+'.blitSprite(',P+'Sprites.draw('+obj+',')

    return t

def sprites_types(java,desc):
    source(java,'Sprites','''import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import java.util.List;
import java.util.HashMap;
public final class Sprites {
    private static final ResourceLocation ICONS=texture("icons"), WIDGETS=texture("widgets"), BARS=texture("bars"),
        RECIPE=texture("recipe_button"), CHECK=texture("checkbox"), FURNACE=texture("container/furnace"),
        BREW=texture("container/brewing_stand");
    private static final List<String> BAR=List.of("pink","blue","red","green","yellow","purple","white","notched_6","notched_10","notched_12","notched_20");
    private static final HashMap<String,ResourceLocation> OWN=new HashMap<>();
    private static ResourceLocation texture(String p){return new ResourceLocation("textures/gui/"+p+".png");}
    public static void draw(GuiGraphics g,ResourceLocation id,int x,int y,int w,int h,int tint){
        g.setColor((tint>>16&255)/255f,(tint>>8&255)/255f,(tint&255)/255f,(tint>>>24)/255f);
        try{draw(g,id,x,y,w,h);}finally{g.setColor(1,1,1,1);}
    }
    public static void draw(GuiGraphics g,ResourceLocation id,int x,int y,int w,int h){draw(g,id,w,h,0,0,x,y,w,h);}
    public static void draw(GuiGraphics g,ResourceLocation id,int aw,int ah,int dx,int dy,int x,int y,int w,int h){
        if(w<=0||h<=0)return;
        String p=id.getPath();
        if(id.getNamespace().equals("hudinfo")){
            var path=OWN.computeIfAbsent(p,k->new ResourceLocation("hudinfo","textures/gui/sprites/"+k+".png"));
            g.blit(path,x,y,w,h,0f,0f,w,h,w,h);return;
        }
        ResourceLocation tex=ICONS;
        int u=0,v=0,sw=9,sh=9,size=256;
        if(p.startsWith("hud/heart/")){
            if(p.contains("vehicle")){u=p.endsWith("_full")?88:p.endsWith("_half")?97:52;v=9;}
            else{
                boolean blank=p.contains("container");
                int i=blank?0:p.contains("poisoned")?4:p.contains("withered")?6:p.contains("absorbing")?8:p.contains("frozen")?9:2;
                int blink=p.contains("blinking")?(blank?1:i<8?2:0):0;
                u=16+9*(i+blink+(p.contains("half")?1:0));v=p.contains("hardcore")?45:0;
            }
        }else if(p.startsWith("hud/food_")){
            boolean hunger=p.endsWith("hunger");
            u=p.contains("empty")?(hunger?133:16):(hunger?88:52)+(p.contains("half")?9:0);v=27;
        }else if(p.startsWith("hud/armor_")){
            u=p.contains("empty")?16:p.contains("half")?25:34;v=9;
        }else if(p.startsWith("boss_bar/")){
            int i=BAR.indexOf(p.substring(9,p.lastIndexOf('_')));if(i<0)return;
            tex=BARS;sw=w;sh=h;v=i*10+(p.endsWith("_progress")?5:0);
        }else if(p.startsWith("icon/ping_")){
            int i=p.charAt(10)-'0';v=176+8*(i>=1&&i<=5?5-i:5);sw=10;sh=8;
        }else switch(p){
            case "hud/air","hud/air_bursting"->{u=p.equals("hud/air")?16:25;v=18;}
            case "hud/crosshair"->{sw=sh=15;}
            case "hud/crosshair_attack_indicator_full"->{u=68;v=94;sw=sh=16;}
            case "hud/crosshair_attack_indicator_background","hud/crosshair_attack_indicator_progress"->{u=p.endsWith("progress")?52:36;v=94;sw=w;sh=h;}
            case "hud/hotbar"->{tex=WIDGETS;sw=182;sh=22;}
            case "hud/hotbar_selection"->{tex=WIDGETS;sw=24;sh=22;v=22;}
            case "hud/hotbar_offhand_left","hud/hotbar_offhand_right"->{tex=WIDGETS;sw=29;sh=24;u=p.endsWith("left")?24:53;v=22;}
            case "hud/experience_bar_background","hud/experience_bar_progress"->{v=p.endsWith("progress")?69:64;sw=w;sh=h;}
            case "recipe_book/button"->{tex=RECIPE;sw=20;sh=18;}
            case "container/furnace/lit_progress","container/furnace/burn_progress"->{tex=FURNACE;u=176;v=p.contains("lit")?0:14;sw=w;sh=h;}
            case "container/brewing_stand/fuel_length","container/brewing_stand/brew_progress"->{tex=BREW;u=176;v=p.contains("fuel")?29:0;sw=w;sh=h;}
            case "widget/checkbox_selected"->{tex=CHECK;size=64;sw=sh=20;v=20;}
            case "widget/button","widget/button_highlighted","widget/button_disabled"->{
                int row=p.endsWith("disabled")?46:p.endsWith("highlighted")?86:66;
                g.blitNineSliced(WIDGETS,x,y,w,h,20,4,200,20,0,row);return;
            }
            default->{return;}
        }
        g.blit(tex,x,y,w,h,(float)(u+dx),(float)(v+dy),sw,sh,size,size);
    }
}''')

def layers(n,t):
    def rep(a,b):
        nonlocal t
        t=t.replace(a,b)
    rep('hudinfo$node().holder()', 'hudinfo$node()')
    if n=='ImmediateHudMixin':
        for name in ['renderTabList','renderOverlayMessage','renderTitle','renderScoreboardSidebar','renderItemHotbar','renderArmor','renderFood','renderExperienceLevel']:
            t=re.sub(r'\s*@WrapMethod\(method="'+name+r'"\).*?\n    }','',t,flags=re.S)
        rep('GuiGraphics p0,float p1,Operation<Void>', 'GuiGraphics p0,Operation<Void>')
        rep('p0,p1,(canvas,timer)->vanilla.call(canvas,timer)', 'p0,Minecraft.getInstance().getFrameTime(),(canvas,timer)->vanilla.call(canvas)')
        t=t[:t.rindex('}')]+'''
    @WrapMethod(method="renderHotbar")
    private void hudinfo$hotbar(float delta,GuiGraphics g,Operation<Void> vanilla){
        HudElementRegistry.draw(VanillaHudElements.HOTBAR,g,delta,(canvas,timer)->vanilla.call(timer,canvas));
    }
    @WrapMethod(method="displayScoreboardSidebar")
    private void hudinfo$sidebar(GuiGraphics g,net.minecraft.world.scores.Objective obj,Operation<Void> vanilla){
        HudElementRegistry.draw(VanillaHudElements.SCOREBOARD,g,Minecraft.getInstance().getFrameTime(),(canvas,timer)->vanilla.call(canvas,obj));
    }
    @com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method="render",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/components/PlayerTabOverlay;render(Lnet/minecraft/client/gui/GuiGraphics;ILnet/minecraft/world/scores/Scoreboard;Lnet/minecraft/world/scores/Objective;)V"))
    private void hudinfo$list(net.minecraft.client.gui.components.PlayerTabOverlay tab,GuiGraphics g,int width,net.minecraft.world.scores.Scoreboard board,net.minecraft.world.scores.Objective obj,Operation<Void> vanilla){
        HudElementRegistry.draw(VanillaHudElements.PLAYER_LIST,g,Minecraft.getInstance().getFrameTime(),(canvas,timer)->vanilla.call(tab,canvas,width,board,obj));
    }
}
'''
    if n=='CrosshairLayerMixin':
        rep('blitSprite(Lnet/minecraft/resources/ResourceLocation;IIII)V','blit(Lnet/minecraft/resources/ResourceLocation;IIIIII)V')
        rep('int x, int y, int width','int x, int y, int u,int v,int width')
        rep('sprite, x, y, width, height','sprite, x, y, u,v,width, height')
    if n=='ContextHudMixin':
        t=t[:t.index(' @Inject(method=')]+'''
    @Inject(method={"renderCrosshair","renderHotbar"},at=@At("HEAD"))
    private void hudinfo$begin(CallbackInfo ci){hudinfo$attackReplaced=false;hudinfo$offhandReplaced=false;}
    @WrapOperation(method={"renderCrosshair","renderHotbar"},at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/GuiGraphics;blit(Lnet/minecraft/resources/ResourceLocation;IIIIII)V"))
    private void hudinfo$icons(GuiGraphics g,ResourceLocation id,int x,int y,int u,int v,int w,int h,Operation<Void> original){
        var app=HudInfoClient.instance();
        if(app!=null){
            var ctx=app.vanillaHud().panels().context();
            if(v==94||u==18&&v>94&&v<112){
                if(!hudinfo$attackReplaced)hudinfo$attackReplaced=ctx.render(g,VanillaPart.ATTACK);
                if(hudinfo$attackReplaced)return;
                if(u>=36)y=ctx.nativeAttackTop(g.guiHeight(),y);
            }else if(v==22&&(u==24||u==53)){
                hudinfo$offhandReplaced=ctx.render(g,VanillaPart.OFFHAND);
                if(hudinfo$offhandReplaced)return;
            }
        }
        original.call(g,id,x,y,u,v,w,h);
    }
'''+t[t.index(' @WrapOperation(method="renderItemHotbar"'):]
        rep('renderItemHotbar','renderHotbar')
    if n=='StatusHudMixin':
        t=t[:t.index('    @WrapOperation')]+'''
    @Unique private final dev.hudinfo.compat.earlier.Cells hudinfo$cells=new dev.hudinfo.compat.earlier.Cells();
    @com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod(method="renderPlayerHealth")
    private void hudinfo$meters(GuiGraphics g,Operation<Void> original){
        if(!hudinfo$cells.begin()){try{original.call(g);}finally{hudinfo$cells.leave();}return;}
        try{
            original.call(g);
            hudinfo$cells.flush(g);
        }finally{hudinfo$cells.clear();}
    }
    @WrapOperation(method="renderPlayerHealth",at=@At(value="INVOKE",
        target="Lnet/minecraft/client/gui/GuiGraphics;blit(Lnet/minecraft/resources/ResourceLocation;IIIIII)V"))
    private void hudinfo$icon(GuiGraphics g,ResourceLocation icon,int x,int y,int u,int v,int w,int h,Operation<Void> original){
        if(!hudinfo$cells.queue(icon,x,y,u,v,w,h,original))original.call(g,icon,x,y,u,v,w,h);
    }
'''+t[t.index('    public boolean hudinfo$healthBlink'):]
        rep('boolean previous=hudinfo$hideAirIcons;', 'boolean previous=hudinfo$cells.suppressAir;')
        rep('hudinfo$hideAirIcons=true;','hudinfo$cells.suppressAir=true;')
        rep('hudinfo$hideAirIcons=previous;', 'hudinfo$cells.suppressAir=previous;')
        rep('@Unique private boolean hudinfo$hideAirIcons;','')
    return t

def layers_types(java,desc):
    drop(java,desc,'FoodMeterMixin')
    source(java,'Cells','''import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.hudinfo.HudInfoClient;
import dev.hudinfo.compat.layers.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/** 1.20 combines three meters into one method. Keep the actual positions for just this call. */
public final class Cells {
    public boolean suppressAir;
    private int depth;
    private static final ResourceLocation PLAIN=new ResourceLocation("hud/food_empty"),HUNGER=new ResourceLocation("hud/food_empty_hunger");
    private final Row armor=new Row(VanillaHudElements.ARMOR_BAR,9),food=new Row(VanillaHudElements.FOOD_BAR,27),air=new Row(VanillaHudElements.AIR_BAR,18);
    private final class Row implements HudElement.Native {
        final ResourceLocation key;
        final int v;
        final int[] x=new int[32], y=new int[32], u=new int[32];
        final Operation<?>[] orig=new Operation<?>[32];
        ResourceLocation sheet;
        int count;
        Row(ResourceLocation key,int v){this.key=key;this.v=v;}
        void flush(GuiGraphics g){if(count>0)HudElementRegistry.draw(key,g,Minecraft.getInstance().getFrameTime(),this);}
        void clear(){java.util.Arrays.fill(orig,0,count,null);sheet=null;count=0;}
        public void render(GuiGraphics g,float timer){
            if(v==18&&suppressAir)return;
            var mc=Minecraft.getInstance();var app=HudInfoClient.instance();
            boolean meter=v==27&&app!=null&&mc.player!=null;
            if(meter)app.foodMeter().prepare(mc,mc.player);
            int cell=0;
            for(int i=0;i<count;i++){
                orig[i].call(g,sheet,x[i],y[i],u[i],v,9,9);
                if(meter&&(u[i]==16||u[i]==133))app.foodMeter().cell(g,u[i]==133?HUNGER:PLAIN,x[i],y[i],cell++);
            }
        }
    }
    public boolean begin(){return ++depth==1;}
    public void leave(){depth--;}
    public boolean queue(ResourceLocation icon,int x,int y,int u,int v,int w,int h,Operation<Void> op){
        if(depth!=1||w!=9||h!=9||!icon.getPath().equals("textures/gui/icons.png"))return false;
        Row r=v==9?armor:v==18?air:v==27?food:null;
        if(r==null||r.count==r.x.length)return false;
        int i=r.count++;r.sheet=icon;r.x[i]=x;r.y[i]=y;r.u[i]=u;r.orig[i]=op;return true;
    }
    public void flush(GuiGraphics g){armor.flush(g);food.flush(g);air.flush(g);}
    public void clear(){armor.clear();food.clear();air.clear();leave();}
}''')

def screens(n,t):
    def rep(a,b):
        nonlocal t
        t=t.replace(a,b)
    if n=='MenuTitlePresentationMixin':
        rep('@Shadow private boolean fading;', '@Shadow @Final @Mutable private boolean fading;')
        a=t.index('@WrapOperation(method="render"')
        b=t.index('@Inject(method="render"',a)
        t=t[:a]+'''@WrapOperation(method="render",at=@At(value="INVOKE",target="Lnet/minecraft/client/renderer/PanoramaRenderer;render(FF)V"))
    private void hudinfo$backgroundSource(net.minecraft.client.renderer.PanoramaRenderer p,float delta,float alpha,Operation<Void> original){
        var binding=NativeMenus.binding((TitleScreen)(Object)this);
        if(binding==null||!binding.replacesBackground())original.call(p,delta,alpha);
    }
    @WrapOperation(method="render",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/GuiGraphics;blit(Lnet/minecraft/resources/ResourceLocation;IIIIFFIIII)V"))
    private void hudinfo$shade(GuiGraphics g,net.minecraft.resources.ResourceLocation id,int x,int y,int w,int h,float u,float v,int uWidth,int vHeight,int tw,int th,Operation<Void> original){
        var binding=NativeMenus.binding((TitleScreen)(Object)this);
        if(binding==null||!binding.replacesBackground())original.call(g,id,x,y,w,h,u,v,uWidth,vHeight,tw,th);
        if(binding!=null)binding.background(g);
    }
    '''+t[b:]
    if n=='MenuScreenPresentationMixin':
        t=re.sub(r'@Inject\(method="renderBackground".*?\n', '\n',t)
    if n=='DeathMenuPresentationMixin':
        t=re.sub(r'@Inject\(method="renderBackground".*?\n','''@WrapOperation(method="render",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/GuiGraphics;fillGradient(IIIIII)V"))
    private void hudinfo$background(net.minecraft.client.gui.GuiGraphics g,int x,int y,int right,int bottom,int start,int end,Operation<Void> original){
        var b=NativeMenus.binding((DeathScreen)(Object)this);
        if(b!=null){b.refresh();if(b.active()){b.background(g);return;}}
        original.call(g,x,y,right,bottom,start,end);
    }
''',t)
    if n=='PauseResourceBackgroundMixin':
        t=t[:t.index('@com.llamalad7')]+'''@WrapOperation(method="render",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/screens/PauseScreen;renderBackground(Lnet/minecraft/client/gui/GuiGraphics;)V"))
    private void hudinfo$background(PauseScreen screen,GuiGraphics g,Operation<Void> original){
        var b=NativeMenus.binding(screen);
        if(b==null||!b.replacesBackground())original.call(screen,g);
        if(b!=null)b.background(g);
    }
}
'''
    if n=='ListScreenRenderMixin':
        rep('hudinfo$background(GuiGraphics g,int x,int y,float delta,CallbackInfo ci)','hudinfo$background(GuiGraphics g,CallbackInfo ci)')
    if n=='NativeListWidthMixin':
        rep('"net.minecraft.client.gui.screens.achievement.StatsScreen$GeneralStatisticsList",','')
        rep(',"net.minecraft.client.gui.screens.achievement.StatsScreen$MobsStatisticsList"',',"net.minecraft.client.gui.components.AbstractSelectionList"')
    if n=='ServerEntryPartsMixin':
        rep('@Shadow private ResourceLocation statusIcon;','')
        rep('blitSprite(Lnet/minecraft/resources/ResourceLocation;IIII)V"', 'blit(Lnet/minecraft/resources/ResourceLocation;IIFFIIII)V",ordinal=0')
        rep('ResourceLocation sprite,int x,int y,int w,int h,Operation', 'ResourceLocation sprite,int x,int y,float u,float v,int w,int h,int tw,int th,Operation')
        rep('sprite==statusIcon','w==10&&h==8')
        rep('original.call(g,sprite,x,y,w,h);','original.call(g,sprite,x,y,u,v,w,h,tw,th);')
    if n=='ChatNativeAccess':rep('refreshTrimmedMessages','refreshTrimmedMessage')
    if n=='ChatPresentationMixin':
        sig='addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;ILnet/minecraft/client/GuiMessageTag;Z)V'
        t=t[:t.index('@Inject(method="addMessageToDisplayQueue"')]+'''@com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method="refreshTrimmedMessage",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/components/ChatComponent;ADD_MESSAGE"))
    private void hudinfo$reflow(ChatComponent self,net.minecraft.network.chat.Component text,net.minecraft.network.chat.MessageSignature signature,int tick,net.minecraft.client.GuiMessageTag tag,boolean refresh,com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> original,@com.llamalad7.mixinextras.sugar.Local GuiMessage m){
        if(!ChatPresentation.visible(m))return;
        original.call(self,text,signature,tick,tag,refresh);
        hudinfo$associate(m);
    }
    @Inject(method="ADD_MESSAGE",at=@At("TAIL"))
    private void hudinfo$received(net.minecraft.network.chat.Component text,net.minecraft.network.chat.MessageSignature signature,int tick,net.minecraft.client.GuiMessageTag tag,boolean refresh,CallbackInfo ci){
        if(refresh)return;
        var messages=((ChatNativeAccess)this).hudinfo$messages();
        if(!messages.isEmpty()){
            var m=messages.get(0);
            hudinfo$associate(m);
            ChatPresentation.received(m);
        }
    }
    @Inject(method="refreshTrimmedMessage",at=@At("TAIL"))private void hudinfo$refresh(CallbackInfo ci){ChatPresentation.linesChanged();}
    @org.spongepowered.asm.mixin.Unique private void hudinfo$associate(GuiMessage m){
'''.replace('ADD_MESSAGE',sig)+t[t.index('for(var line:((ChatNativeAccess)this)'):]
        rep('int y,boolean focused,CallbackInfo ci)','int y,CallbackInfo ci)')
    if n=='DragHandlerMixin':rep('lambda$handleAccumulatedMovement$11','lambda$onMove$11')
    if n in ('CreativeNativeInputMixin','NativeWidgetSelectorScrollMixin'):
        rep('original.call(nx,ny,nh,nv)','original.call(nx,ny,nv)')
    if n=='AdvancementScreenMixin':
        t=re.sub(r'@WrapMethod\(method="mouseScrolled"\).*?\n','\n',t)
    if n in ('InventoryScreenBookMixin','CraftingScreenBookMixin'):
        t=t[:t.index('@WrapOperation(method="keyPressed"')]+'}\n'
    if n=='NativeSlotBackgroundMixin':
        rep('IIIIIFFFLnet/minecraft/world/entity/LivingEntity;', 'IIIFFLnet/minecraft/world/entity/LivingEntity;')
        rep('int x1,int y1,int x2,int y2,int size,float offset,float mx,float my,LivingEntity', 'int x1,int y1,int size,float mx,float my,LivingEntity')
        rep('original.call(g,x1,y1,x2,y2,size,offset,mx,my,player)','original.call(g,x1,y1,size,mx,my,player)')
        rep('original.call(g,r.x(),r.y(),r.x()+r.width(),r.y()+r.height(),(int)Math.round(30*a.modelScale()),offset,mx,my,player);','int foot=r.y()+r.height()-2,center=r.x()+r.width()/2;original.call(g,center,foot,(int)Math.round(30*a.modelScale()),mx+center-x1,my+foot-y1,player);')
    if n=='NativeWidgetScreenMixin':
        start=t.index('    @WrapOperation(method="render",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/screens/Screen;renderBackground')
        t=t[:start]+t[t.index('    @WrapOperation(method="renderWithTooltip"',start):]
        t=t[:t.index('    @WrapMethod(method="renderBackground")')]+'''    @WrapMethod(method="renderBackground")
    private void backdrop(GuiGraphics g,Operation<Void> original){
        var creative=CreativeNativeAdapter.get(this);
        if(creative==null||!creative.rendering()){original.call(g);return;}
        g.pose().pushPose();
        try{creative.inverse(g);original.call(g);}finally{g.pose().popPose();}
    }
}
'''
    if n=='ContainerScreenMixin':
        t=t[:t.rindex('}')]+'''
    @WrapOperation(method="render",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;renderBg(Lnet/minecraft/client/gui/GuiGraphics;FII)V"))
    private void hudinfo$panel(AbstractContainerScreen<?> screen,GuiGraphics g,float delta,int x,int y,Operation<Void> original){
        var a=ContainerScreenAdapter.get(screen);
        if(a==null||!a.widgets().active()){original.call(screen,g,delta,x,y);return;}
        var w=a.widgets();
        w.beginRender(x,y,true);g.pose().pushPose();
        try{w.transform(g,false);original.call(screen,g,delta,w.nativeX(x),w.nativeY(y));}
        finally{g.pose().popPose();w.endRender();}
        if(a.presentation().active())a.backgroundsRoot(g);
    }
}
'''
    return t

def screens_types(java,desc):
    source(java,'BookKeys','''import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import dev.hudinfo.inventory.recipe.RecipeBookAdapter;
import dev.hudinfo.inventory.recipe.RecipeBookAccess;
import dev.hudinfo.compat.classic.Events;
@Mixin(RecipeBookComponent.class)
public abstract class BookKeys {
    @Inject(method="keyPressed",at=@At("HEAD"),cancellable=true)
    private void hudinfo$key(int key,int scan,int mods,CallbackInfoReturnable<Boolean> ci){
        var a=RecipeBookAdapter.get(Minecraft.getInstance().screen);
        if(a==null||!a.active())return;
        if(key==292||Events.debug()&&key==84){((RecipeBookAccess)this).hudinfo$bookIgnoreText(true);ci.setReturnValue(false);}
        else if(a.ownSearchFocused())ci.setReturnValue(false);
    }
    @Inject(method="charTyped",at=@At("HEAD"),cancellable=true)
    private void hudinfo$character(char c,int mods,CallbackInfoReturnable<Boolean> ci){
        var a=RecipeBookAdapter.get(Minecraft.getInstance().screen);
        if(a!=null&&a.active()&&(Events.debug()||a.ownSearchFocused()))ci.setReturnValue(Events.debug());
    }
}''',True)
    desc['client'].append('BookKeys')

def furnace(n,t):
    def rep(a,b):
        nonlocal t
        t=t.replace(a,b)
    if n=='ContainerScreenAdapter':
        rep('return f.getBurnProgress();','return f.getBurnProgress()/24.0;')
    if n in ('FurnacePresentationProgressMixin','BrewingPresentationProgressMixin'):
        rep('blitSprite(Lnet/minecraft/resources/ResourceLocation;IIIIIIII)V','blit(Lnet/minecraft/resources/ResourceLocation;IIIIII)V')
        rep('ResourceLocation sprite,int tw,int th,int u,int v,int x,int y,int width,int height,Operation<Void> original){','ResourceLocation sprite,int x,int y,int u,int v,int width,int height,Operation<Void> original){if(u!=176){original.call(g,sprite,x,y,u,v,width,height);return;}')
        rep('original.call(g,sprite,tw,th,u,v,x,y,width,height)','original.call(g,sprite,x,y,u,v,width,height)')
        rep('boolean fuel=tw==14&&th==14;', 'boolean fuel=v<14;')
        rep('fuel?menu.getLitProgress():menu.getBurnProgress()','fuel?menu.getLitProgress()/13.0:menu.getBurnProgress()/24.0')
    if n=='CreativeNativeCatalogMixin':
        rep('blitSprite(Lnet/minecraft/resources/ResourceLocation;IIII)V','blit(Lnet/minecraft/resources/ResourceLocation;IIIIII)V')
        rep('ResourceLocation sprite,int x,int y,int w,int h,Operation<Void>','ResourceLocation sprite,int x,int y,int u,int v,int w,int h,Operation<Void>')
        rep('sprite.getPath().contains("selected")&&!sprite.getPath().contains("unselected")','(v&32)!=0')
        rep('original.call(g,sprite,x,y,w,h)','original.call(g,sprite,x,y,u,v,w,h)')
        tag='@WrapOperation(method="renderBg",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/GuiGraphics;blit(Lnet/minecraft/resources/ResourceLocation;IIIIII)V"))'
        a=t.index(tag)
        b=t.index(tag,a+len(tag))
        t=t[:a]+tag.replace('at=@At(','at=@At(ordinal=0,')+t[a+len(tag):b]+tag.replace('at=@At(','at=@At(ordinal=1,')+t[b+len(tag):]
    if n=='NativeSelectorMaterialMixin':
        t=t[:t.index('@Mixin(GuiGraphics.class)')]+'''import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.injection.At;
import net.minecraft.client.gui.screens.inventory.*;
@Mixin({LoomScreen.class,StonecutterScreen.class,EnchantmentScreen.class})
public abstract class NativeSelectorMaterialMixin {
    @WrapOperation(method={"renderBg","renderButtons"},at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/GuiGraphics;blit(Lnet/minecraft/resources/ResourceLocation;IIIIII)V"))
    private void hudinfo$selector(GuiGraphics g,ResourceLocation texture,int x,int y,int u,int v,int w,int h,Operation<Void> original){
        var a=ContainerScreenAdapter.get(this);
        var screen=(Object)this;
        boolean scroller=w==12&&h==15,loom=screen instanceof LoomScreen&&w==14&&h==14,
            stone=screen instanceof StonecutterScreen&&w==16&&h==18,enchant=screen instanceof EnchantmentScreen&&w==108&&h==19;
        if(a==null||!a.presentation().active()||!a.widgets().background()||!(scroller||loom||stone||enchant)){
            original.call(g,texture,x,y,u,v,w,h);return;
        }
        var style=a.presentationStyle();
        int active=166;
        boolean hover=loom&&v==active+28||stone&&v==active+36||enchant&&v==204;
        boolean selected=loom&&v==active+14||stone&&v==active+18;
        NativeSurface.button(g,x,y,w,h,style,a.presentationOpacity(),hover,selected,!((enchant&&v==185)||(scroller&&u>176)));
        if(scroller)g.fill(x+w/2-1,y+3,x+w/2+1,y+h-3,ThemeStyle.argb(style.accent,.8));
    }
}
'''
    return t

def furnace_types(java,desc):
    source(java,'RecipeSurface','''import com.llamalad7.mixinextras.injector.wrapoperation.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.gui.screens.recipebook.*;
import dev.hudinfo.theme.*;
import dev.hudinfo.inventory.container.ContainerScreenAdapter;

@Mixin({RecipeButton.class,RecipeBookTabButton.class})
public abstract class RecipeSurface {
    @WrapOperation(method="renderWidget",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/GuiGraphics;blit(Lnet/minecraft/resources/ResourceLocation;IIIIII)V"))
    private void hudinfo$recipe(GuiGraphics g,ResourceLocation texture,int x,int y,int u,int v,int w,int h,Operation<Void> original){
        var screen=Minecraft.getInstance().screen;
        var survival=dev.hudinfo.inventory.studio.SurvivalPresentation.get(screen);
        var book=dev.hudinfo.inventory.recipe.RecipeBookAdapter.get(screen);
        var a=ContainerScreenAdapter.get(screen);
        boolean own=survival!=null&&survival.active();
        if(!own&&(a==null||book==null||!book.rendering())){original.call(g,texture,x,y,u,v,w,h);return;}
        var style=own?dev.hudinfo.HudInfoClient.instance().inventoryInfo().style(dev.hudinfo.inventory.studio.InventoryPart.GRID):a.presentationStyle();
        boolean recipe=(Object)this instanceof RecipeButton;
        var widget=(net.minecraft.client.gui.components.AbstractWidget)(Object)this;
        NativeSurface.button(g,x,y,w,h,style,1,widget.isHoveredOrFocused(),recipe?u==29:((RecipeBookTabButton)(Object)this).isStateTriggered(),!recipe||u==29);
    }
}''',True)
    desc['client'].append("RecipeSurface")
