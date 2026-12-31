package dev.hudinfo.tooltip;
import dev.hudinfo.*;import dev.hudinfo.config.*;import dev.hudinfo.equipment.*;import dev.hudinfo.mixin.*;import dev.hudinfo.theme.*;import dev.hudinfo.vanilla.StatusRenderTransaction;
import java.util.*;import net.fabricmc.loader.api.FabricLoader;import net.fabricmc.fabric.api.client.screen.v1.*;import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.*;import net.minecraft.client.gui.*;import net.minecraft.client.gui.screens.*;import net.minecraft.client.gui.screens.inventory.*;import net.minecraft.client.gui.screens.inventory.tooltip.*;import net.minecraft.client.renderer.state.gui.GuiRenderState;import net.minecraft.network.chat.*;import net.minecraft.network.chat.contents.TranslatableContents;import net.minecraft.resources.Identifier;import net.minecraft.core.component.DataComponents;import net.minecraft.core.registries.BuiltInRegistries;import net.minecraft.util.FormattedCharSequence;import net.minecraft.world.inventory.Slot;import net.minecraft.world.item.*;import net.minecraft.world.item.component.TooltipDisplay;
/** Presentation of original native tooltip components; no item actions, protocol or parallel readers. */
public final class TooltipPresentation {
 public record Request(ItemStack stack,Screen screen,Slot slot,Component first,long time,boolean foreignText,Frame anchor,List<Component> source){}
 public record Layout(List<ClientTooltipComponent> components,int width,int height,int viewport,int pad,int gap,double scale){public boolean overflow(){return height>viewport;}}
 public record Frame(Screen screen,int x,int y,int width,int height,int offset,int maximum,Slot source,long time,String owner){}
 private static HudConfig cachedConfig;private static TooltipOptions cachedOptions;private static long cachedRevision=-1;private static final LinkedHashMap<TextKey,TextCache> textCache=new LinkedHashMap<>();private static long cacheResource=-1;
 private record TextKey(int width,boolean override,int color,String font,int hash){}
 private record TextCache(List<Style> styles,List<Integer> points,List<ClientTooltipComponent> lines){}
 private static HudConfig buildingConfig;private static boolean building;
 private static Layout scrollLayout;
    private static Font scrollFont;
    private static Request captured;private static ItemStack actual=ItemStack.EMPTY;private static Object actualWorld;private static Screen actualScreen;private static Slot actualSlot;private static Frame frame;private static int offset;private static boolean holding;private static long draws,fallbacks;
 public static long draws(){return draws;}public static long fallbacks(){return fallbacks;}public static Frame frame(){return frame;}public static ItemStack actual(){return actual;}public static boolean hasActual(){return !actual.isEmpty()&&actualWorld==Minecraft.getInstance().level;}
 public static HudConfig effective(){if(buildingConfig!=null)return buildingConfig;var a=HudInfoClient.instance();return a.hudPreview().effective(a.configs()).config();}
 public static TooltipOptions options(){var c=effective();long revision=HudInfoClient.instance().hudPreview().effective(HudInfoClient.instance().configs()).previewRevision();if(buildingConfig!=null)return new TooltipOptions(c);if(cachedConfig!=c||cachedOptions==null||cachedRevision!=revision){cachedConfig=c;cachedRevision=revision;cachedOptions=new TooltipOptions(c);}return cachedOptions;}
 public static boolean enabled(){var c=effective();var m=c.modules.get(TooltipOptions.ID);return c.enabled&&(m==null||m.enabled)&&!options().text("informationMode").equals("DISABLED");}
 public static boolean nativeInformation(){return !enabled()||options().text("informationMode").equals("NATIVE");}
 public static void capture(ItemStack stack,List<Component> lines){var mc=Minecraft.getInstance();if(building||!enabled()||!mc.isSameThread()||lines.isEmpty()||stack.isEmpty())return;var screen=mc.gui.screen();Slot slot=screen instanceof AbstractContainerScreen<?> s?((InventoryScreenAccess)s).hudinfo$hoveredSlot():null;if(slot!=null&&!ItemStack.matches(slot.getItem(),stack))slot=null;if(holding)slot=actualSlot;
  if(actualWorld!=mc.level||actualScreen!=screen||actualSlot!=slot||!ItemStack.matches(actual,stack)){actual=stack.copy();actualWorld=mc.level;actualScreen=screen;actualSlot=slot;resetFrame();}
  captured=new Request(stack,screen,slot,lines.getFirst(),System.nanoTime(),false,holding?frame:null,null);
 }
 public static List<Component> prepare(List<Component> lines){return captured!=null&&!lines.isEmpty()&&captured.first==lines.getFirst()?structured(lines,options(),captured.stack):lines;}
 public static Request claim(List<Component> lines){var r=captured;captured=null;if(r==null||lines.isEmpty()||lines.getFirst()!=r.first||r.screen!=Minecraft.getInstance().gui.screen()||System.nanoTime()-r.time>=500_000_000L)return null;return new Request(r.stack,r.screen,r.slot,r.first,r.time,lines.stream().anyMatch(c->c.getClass()!=MutableComponent.class),r.anchor,r.stack.getItem() instanceof net.minecraft.world.item.BlockItem b && b.getBlock() instanceof net.minecraft.world.level.block.ShulkerBoxBlock ? List.copyOf(lines):null);}
    private static void resetFrame(){scrollLayout=null;scrollFont=null;frame=null;offset=0;}
    public static void clear(){captured=null;actual=ItemStack.EMPTY;actualWorld=null;actualScreen=null;actualSlot=null;resetFrame();holding=false;}
 public static void tick(){var m=Minecraft.getInstance();if(m.level!=actualWorld||!enabled()||m.gui.screen()!=actualScreen)clear();}
 private static final boolean FOREIGN_SCROLL = FabricLoader.getInstance().getAllMods().stream().anyMatch(m -> {
     String id = m.getMetadata().getId();
     return id.contains("tooltip") && (id.contains("scroll") || id.contains("fix"));
 });
 public static boolean foreignScroll(){return FOREIGN_SCROLL;}
 public static boolean alt(){return InputConstants.isKeyDown(InputConstants.KEY_LALT)||InputConstants.isKeyDown(InputConstants.KEY_RALT);}
 public static boolean pointerFree(Screen screen,double x,double y){if(!(screen instanceof AbstractContainerScreen<?> s)||screen instanceof CreativeModeInventoryScreen)return false;var a=(InventoryScreenAccess)s;if(a.hudinfo$slotAt(x,y)!=null)return false;for(var slot:s.getMenu().slots)if(slot.isActive()&&x>=a.hudinfo$left()+slot.x-1&&x<a.hudinfo$left()+slot.x+17&&y>=a.hudinfo$top()+slot.y-1&&y<a.hudinfo$top()+slot.y+17)return false;for(var child:screen.children())if(child.isMouseOver(x,y))return false;return !HudInfoClient.instance().inventoryInfo().preview().ownsPointer(x,y);}
 public static boolean canScroll(Screen screen,double x,double y,boolean modifier){var f=frame;return f!=null&&modifier&&!Minecraft.getInstance().mouseHandler.isLeftPressed()&&!Minecraft.getInstance().mouseHandler.isRightPressed()&&!Minecraft.getInstance().mouseHandler.isMiddlePressed()&&enabled()&&options().flag("scroll")&&options().number("opacity")>0&&!foreignScroll()&&f.maximum>0&&screen==f.screen&&System.nanoTime()-f.time<250_000_000L&&x>=f.x&&x<f.x+f.width&&y>=f.y&&y<f.y+f.height&&sourceValid()&&pointerFree(screen,x,y);}
 private static boolean sourceValid(){return actualSlot!=null&&actualWorld==Minecraft.getInstance().level&&actualScreen==Minecraft.getInstance().gui.screen()&&ItemStack.matches(actual,actualSlot.getItem());}
 public static boolean scroll(Screen screen,double x,double y,double vertical,boolean modifier){if(!canScroll(screen,x,y,modifier)||scrollLayout==null||!Double.isFinite(vertical)||vertical==0)return false;
        offset=scrollOffset(scrollLayout,scrollFont,offset,vertical<0);
        return true;
    }

/** Align to complete lines while allowing a tall native image to span several stops. */
static int scrollOffset(Layout plan,Font font,int from,boolean down) {
    int maximum=Math.max(0,plan.height-plan.viewport);
    int step=Math.min(24,plan.viewport);
    int target=Math.clamp(from+(down?step:-step),0,maximum);
    if(target==from)return from;
    int y=0,aligned=from;
    for(var row:plan.components){
        int height=row.getHeight(font),end=y+height;
        if(down){
            if(y>from&&y<=target)aligned=y;
            if(end>from+plan.viewport){
                // Even a stop at the very bottom must not skip a clipped penultimate line.
                if(y>from&&y<=from+step+plan.gap&&aligned==from)aligned=Math.min(maximum,y);
                break;
            }
        }else{
            if(y>=from)break;
            if(y>=target&&aligned==from)aligned=y;
            // At the bottom the previous stop need not have been a line start.
            // Leave enough space to read the row immediately above it.
            if(height<=plan.viewport&&end>(aligned==from?target:aligned)+plan.viewport)aligned=y;
            if(y<target&&from-y<=step+plan.gap)aligned=y;
        }
        y=end+plan.gap;
    }
    return aligned==from?target:aligned;
}
 public static void bind(Screen screen){if(!(screen instanceof AbstractContainerScreen<?>)||screen instanceof CreativeModeInventoryScreen||!HudInfoClient.instance().inventoryInfo().supports(screen))return;ScreenMouseEvents.allowMouseScroll(screen).register((s,x,y,h,v)->!scroll(s,x,y,v,alt()));ScreenEvents.afterForeground(screen).register((s,g,x,y,d)->{var f=frame;if(f==null||!alt()||!sourceValid()||!pointerFree(s,x,y)||x<f.x||x>=f.x+f.width||y<f.y||y>=f.y+f.height)return;holding=true;try{g.setTooltipForNextFrame(Minecraft.getInstance().font,Screen.getTooltipFromItem(Minecraft.getInstance(),actual),actual.getTooltipImage(),f.x-12,f.y+12);}finally{holding=false;}});}
 private static String number(double n,TooltipOptions o){return switch(o.text("numberFormat")){case "EXACT"->java.math.BigDecimal.valueOf(n).stripTrailingZeros().toPlainString();case "INTEGER"->Long.toString(Math.round(n));default->ComparisonMath.number(n);};}
 private static String signed(double n,TooltipOptions o){if(o.text("numberFormat").equals("STANDARD"))return ComparisonMath.signed(n);return n>0?"+"+number(n,o):number(n,o);}
    private static boolean durabilityRow(ItemComparison.Row row) {
        if (row.maximum()) return true;
        return row.label().getContents() instanceof TranslatableContents value
                && (value.getKey().equals("hudinfo.comparison.durability")
                || value.getKey().equals("hudinfo.comparison.percentage"));
    }

    public static List<Component> comparison(ItemComparison.Result result, TooltipOptions options) {
        return comparison(result, options, effective());
    }

    static List<Component> comparison(ItemComparison.Result result, TooltipOptions options, HudConfig config) {
        var module = config.modules.get("equipment_info");
        var equipment = module == null ? EquipmentOptions.defaults() : EquipmentOptions.read(module.settings);
        boolean compact = equipment.comparisonDetail() == EquipmentOptions.Mode.COMPACT;
        var rows = new ArrayList<>(result.rows());
        if (compact) rows.removeIf(ItemComparison.Row::maximum);
        if (rows.isEmpty() && result.unavailable().isEmpty()) return List.of();
        if ("DURABILITY_FIRST".equals(options.text("comparisonOrder")))
            rows.sort(Comparator.comparing(row -> !durabilityRow(row)));

        var out = new ArrayList<Component>();
        out.add(Component.translatable("hudinfo.comparison.header",
                Component.translatable("hudinfo.slot." + result.slot().getName()), result.equipped()));
        for (var row : rows) {
            var line = Component.literal(row.benefit() > 0 ? "↑ " : row.benefit() < 0 ? "↓ " : "= ")
                    .append(row.label()).append(" · " + number(row.before(), options) + " → " + number(row.after(), options));
            if (options.flag("absoluteDelta")) line.append(" (" + signed(row.delta(), options) + ")");
            if (options.flag("relativeDelta")) {
                line.append(" · ");
                if (row.before() == 0) line.append(Component.translatable("hudinfo.tooltip.relative_unavailable"));
                else line.append(signed(row.delta() / Math.abs(row.before()) * 100, options) + "%");
            }
            String color = options.text(row.benefit() > 0 ? "improvement" : row.benefit() < 0 ? "decline" : "neutral");
            out.add(Component.translatable("hudinfo.tooltip.comparison_row", line).withColor(Integer.parseInt(color, 16)));
        }
        for (var label : result.unavailable()) out.add(Component.translatable("hudinfo.tooltip.comparison_unavailable", label)
                .withColor(Integer.parseInt(options.text("neutral"), 16)));
        return out;
    }
 /** Classifies only recognised native semantic keys; all opaque Components remain intact in place. */
 public static List<Component> nativeLines(HudConfig c,ItemStack stack){building=true;buildingConfig=c;try{return structured(Screen.getTooltipFromItem(Minecraft.getInstance(),stack),new TooltipOptions(c),stack);}finally{building=false;buildingConfig=null;}}
 public static List<Component> structured(List<Component> original,TooltipOptions o){return structured(original,o,ItemStack.EMPTY);}
 public static List<Component> structured(List<Component> original, TooltipOptions o, ItemStack stack) {
     if (!(o.text("informationMode").equals("STRUCTURED") || o.text("informationMode").equals("DETAILED"))
             || original.size() < 2 || original.stream().anyMatch(c -> c.getClass() != MutableComponent.class)) return original;
     var groups = new LinkedHashMap<String,List<Component>>();
     var lore = stack.getOrDefault(DataComponents.LORE, net.minecraft.world.item.component.ItemLore.EMPTY).styledLines();
     var order = o.text("sectionOrder");
     var output = new ArrayList<Component>();
     output.add(original.getFirst());
     for (int i = 1; i < original.size(); i++) {
         var line = original.get(i);
         String kind = lore.contains(line) ? "description" : section(line);
         if (kind.equals("metadata")) {
             output.add(line);
             continue;
         }
         // Vanilla inserts a bare spacer before a modifier group. Structured mode owns
         // that gap, including when the whole group is hidden. Preserve lore and foreign text.
         if (kind.isEmpty() && i + 1 < original.size() && line.equals(Component.empty())
                 && original.get(i+1).getContents() instanceof TranslatableContents next
                 && next.getKey().startsWith("item.modifiers.")) continue;
         if (kind.isEmpty()) kind = order.equals("NATIVE") ? "other." + i : "other";
         groups.computeIfAbsent(kind, ignored -> new ArrayList<>()).add(line);
     }
     var keys = new ArrayList<>(groups.keySet());
     if (!order.equals("NATIVE")) {
         var priority = order.equals("EQUIPMENT_FIRST")
             ? List.of("attributes","durability","comparison","enchantments","description","food","other")
             : List.of("description","enchantments","attributes","durability","food","comparison","other");
         keys.sort(Comparator.comparingInt(priority::indexOf));
     }
     for (var kind : keys) {
         String visibility = switch (kind) {
             case "description" -> "showDescription";
             case "attributes" -> "showAttributes";
             case "enchantments" -> "showEnchantments";
             case "durability" -> "showDurability";
             case "food" -> "showFood";
             default -> null;
         };
         if (visibility != null && !o.flag(visibility)) continue;
         if (!kind.startsWith("other")) {
             if (o.flag("separators") && output.size() > 1 && !output.getLast().getString().isBlank())
                 output.add(Component.empty());
             if (o.flag("sectionHeadings")) output.add(Component.translatable("hudinfo.tooltip.section." + kind).withColor(0xA879FF));
         }
         output.addAll(groups.get(kind));
     }
     return output;
 }

 private static String section(Component c) {
     // Minecraft's positive base values are a space followed by one translated sibling.
     if (c.getContents() instanceof net.minecraft.network.chat.contents.PlainTextContents text
             && text.text().isBlank() && c.getSiblings().size() == 1
             && c.getSiblings().getFirst().getContents() instanceof TranslatableContents value
             && value.getKey().startsWith("attribute.modifier.")) return "attributes";
     if (c.getContents() instanceof TranslatableContents t) {
         String k = t.getKey();
         if (k.equals("hudinfo.item.rarity") || k.equals("hudinfo.tooltip.rarity") || k.equals("hudinfo.tooltip.origin")) return "metadata";
         if (k.startsWith("attribute.") || k.startsWith("item.modifiers")) return "attributes";
         if (k.startsWith("enchantment.")) return "enchantments";
         if (k.startsWith("hudinfo.equipment.") || k.equals("item.durability")) return "durability";
         if (k.startsWith("hudinfo.food.")) return "food";
         if (k.startsWith("hudinfo.comparison.") || k.equals("hudinfo.tooltip.comparison_row") || k.equals("hudinfo.tooltip.comparison_unavailable")) return "comparison";
     }
     return "";
 }

 public static void augment(ItemStack stack, List<Component> lines) {
     if (nativeInformation() || stack.isEmpty() || lines.isEmpty()
             || stack.getOrDefault(DataComponents.TOOLTIP_DISPLAY, TooltipDisplay.DEFAULT).hideTooltip()) return;
     var o = options();
     if (o.flag("showRarity")) dev.hudinfo.inventory.ItemDescription.showRarity(stack, lines, true);
     if (o.flag("showOrigin")) lines.add(Component.translatable("hudinfo.tooltip.origin", BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace()));
 }
 public static boolean supported(List<ClientTooltipComponent> c,ClientTooltipPositioner p,Identifier style){return style==null&&p.getClass()==DefaultTooltipPositioner.class&&c.stream().allMatch(v->v.getClass()==ClientTextTooltip.class||v.getClass()==ClientBundleTooltip.class);}
 /** The original formatted sequence retains every Style (including resource fonts and hover metadata). */
 private static List<ClientTooltipComponent> wrap(List<ClientTooltipComponent> source,Font font,int width,TooltipOptions o){var out=new ArrayList<ClientTooltipComponent>();int index=0;for(var v:source){if(v.getClass()!=ClientTextTooltip.class){out.add(v);continue;}var seq=((TooltipTextAccess)v).hudinfo$text();boolean override=index++==0?o.flag("titleOverride"):o.flag("bodyOverride");int color=Integer.parseInt(o.text(index==1?"titleColor":"bodyColor"),16);if(!override&&o.text("font").equals("NATIVE")&&font.width(seq)<=width){out.add(v);continue;}
 long resources=HudInfoClient.instance().themes().resourceRevision();if(resources!=cacheResource){textCache.clear();cacheResource=resources;}int[] hash={1};seq.accept((n,st,cp)->{hash[0]=31*(31*hash[0]+cp)+st.hashCode();return true;});var key=new TextKey(width,override,color,o.text("font"),hash[0]);var cached=textCache.get(key);if(cached!=null&&sameText(cached,seq)){out.addAll(cached.lines);continue;}
 var styles=new ArrayList<Style>();var points=new ArrayList<Integer>();var pieces=new ArrayList<FormattedText>();seq.accept((i,style,cp)->{styles.add(style);points.add(cp);pieces.add(FormattedText.of(new String(Character.toChars(cp)),o.text("font").equals("UNIFORM")&&style.getFont() instanceof FontDescription.Resource?(override?style.withColor(color):style).withFont(new FontDescription.Resource(Identifier.withDefaultNamespace("uniform"))):override?style.withColor(color):style));return true;});var wrapped=new ArrayList<ClientTooltipComponent>();for(var text:font.split(FormattedText.composite(pieces),width))wrapped.add(new ClientTextTooltip(text));textCache.put(key,new TextCache(List.copyOf(styles),List.copyOf(points),List.copyOf(wrapped)));if(textCache.size()>64)textCache.remove(textCache.keySet().iterator().next());out.addAll(wrapped);}return List.copyOf(out);}
 private static boolean sameText(TextCache a,FormattedCharSequence b){int[] i={0};boolean same=b.accept((n,s,cp)->{int index=i[0]++;return index<a.points.size()&&a.points.get(index)==cp&&a.styles.get(index).equals(s);});return same&&i[0]==a.points.size();}
 public static Layout layout(List<ClientTooltipComponent> components,Font font,TooltipOptions o,int sw,int sh){double scale=o.number("textScale");int maxW=Math.min(o.integer("maxWidth"),sw-16),maxH=Math.min(o.integer("maxHeight"),sh-16);int pad=Math.min(o.integer("padding"),Math.max(1,(int)Math.floor(Math.min(maxW/scale-24,maxH/scale-(dev.hudinfo.theme.NativeTypography.lineHeight(font)+1)-12)/2))),gap=o.text("tooltipStyle").equals("COMPACT")?0:o.integer("gap");int limit=Math.max(1,(int)(maxW/scale)-pad*2);var wrapped=wrap(components,font,limit,o);int width=1,height=0;for(var c:wrapped){width=Math.max(width,c.getWidth(font));height+=c.getHeight(font)+gap;}height=Math.max(1,height-gap);int viewport=Math.max(dev.hudinfo.theme.NativeTypography.lineHeight(font)+1,(int)(maxH/scale)-pad*2-12);return new Layout(wrapped,width,height,Math.min(height,viewport),pad,gap,scale);}
 /** Derive a local image from the bounded tick snapshot, preserving native slot order and title. */
 private record ShulkerGrid(dev.hudinfo.inventory.preview.PreviewSnapshot data,
        ContainerPreviewOptions options,int cell) implements ClientTooltipComponent {
     public int getWidth(Font f){return 9*cell;}
     public int getHeight(Font f){return 3*cell+3;}
     public void extractImage(Font f,int x,int y,int w,int h,GuiGraphicsExtractor g){
         int top=y+2;
         double alpha=options.opacity();
         int edge=ThemeStyle.argb("837198",.76*alpha);
         int well=ThemeStyle.argb("30273E",.94*alpha);
         if(options.emptySlots())for(int i=0;i<27;i++){
             int left=x+i%9*cell,row=top+i/9*cell;
             g.fill(left,row,left+cell-1,row+cell-1,edge);
             g.fill(left+1,row+1,left+cell-2,row+cell-2,well);
         }
         int seen=0;
         for(var entry:data.entries()){
             int left=x+entry.position()%9*cell,row=top+entry.position()/9*cell;
             if(++seen>options.maximumItems()){
                 g.text(f,Component.literal("…"),left+2,row+2,0xffdccfee,false);continue;
             }
             float ratio=(cell-2)/16f;
             g.pose().pushMatrix();
             try{
                 g.pose().translate(left+1,row+1).scale(ratio);
                 g.item(entry.icon(),0,0);
                 g.itemDecorations(f,entry.icon(),0,0,options.counts()?null:"");
             }finally{g.pose().popMatrix();}
         }
     }
 }
 private static boolean insertGrid(ArrayList<ClientTooltipComponent> visible,Request r,TooltipOptions o,int width,int height){
     if(r.source==null || r.slot==null || r.source.size()!=visible.size()
             || visible.stream().anyMatch(c->c.getClass()!=ClientTextTooltip.class))return false;
     var preview=HudInfoClient.instance().inventoryInfo().preview();
     var data=preview.hoverSnapshot(r.screen,r.slot,r.stack);
     if(data==null)return false;
     var settings=preview.hoverOptions();
     int cap=(int)(Math.min(width-16,o.integer("maxWidth"))/o.number("textScale"))-2*o.integer("padding");
     int rows=(int)(Math.min(height-16,o.integer("maxHeight"))/o.number("textScale"))-2*o.integer("padding")-32;
     int cell=Math.min(Math.min(cap/9,rows/3),(int)Math.round(18*settings.scale()));
     if(cell<9)return false;
     for(int i=visible.size()-1;i>0;i--){
         var line=r.source.get(i);
         if(line.getContents() instanceof TranslatableContents tr && switch(tr.getKey()){
             case "item.container.item_count","item.container.more_items","container.shulkerBox.itemCount","container.shulkerBox.more" -> true;
             default -> false;
         })visible.remove(i);
     }
     visible.add(1,new ShulkerGrid(data,settings,cell));
     return true;
 }
 public static boolean render(GuiGraphicsExtractor target,Font font,List<ClientTooltipComponent> components,int mx,int my,ClientTooltipPositioner positioner,Identifier style,Request request){if(request==null||!enabled()||request.screen!=Minecraft.getInstance().gui.screen()||components.isEmpty())return false;var o=options();if(request.foreignText||!supported(components,positioner,style)||foreignScroll()){fallbacks++;resetFrame();return false;}var visible=new ArrayList<>(components);boolean grid=insertGrid(visible,request,o,target.guiWidth(),target.guiHeight());var durability=Durability.of(request.stack);var display=request.stack.getOrDefault(DataComponents.TOOLTIP_DISPLAY,TooltipDisplay.DEFAULT);if(!nativeInformation()&&o.flag("showDurability")&&o.flag("durabilityBar")&&durability!=null&&display.shows(DataComponents.DAMAGE)&&display.shows(DataComponents.MAX_DAMAGE))visible.add(new DurabilityIndicator(durability,EquipmentOptions.read(effective().modules.getOrDefault("equipment_info",new HudConfig.Module()).settings).lowDurabilityThreshold()));var plan=layout(visible,font,o,target.guiWidth(),target.guiHeight());if(!grid&&o.text("tooltipStyle").equals("VANILLA")&&!plan.overflow()){resetFrame();return false;}if((plan.width+plan.pad*2)*plan.scale>Math.min(o.integer("maxWidth"),target.guiWidth()-8)||plan.overflow()&&!o.flag("scroll")){resetFrame();fallbacks++;return false;}
  int w=(int)Math.ceil((plan.width+plan.pad*2)*plan.scale),h=(int)Math.ceil((plan.viewport+plan.pad*2+(plan.overflow()?12:0))*plan.scale);int x=mx+12,y=my-12;switch(o.text("placement")){case "LEFT"->x=mx-w-12;case "ABOVE"->y=my-h-12;case "BELOW"->y=my+12;default->{if(x+w>target.guiWidth()-4)x=mx-w-12;}}if(request.anchor!=null){x=request.anchor.x;y=request.anchor.y;}x=Math.clamp(x,4,Math.max(4,target.guiWidth()-w-4));y=Math.clamp(y,4,Math.max(4,target.guiHeight()-h-4));if(request.anchor==null){
            var free=dev.hudinfo.notification.NativeNotifications.clearTooltip(target,x,y,w,h,mx,my,4);
            if(free!=null){x=free.x();y=free.y();}
        }
        offset=Math.clamp(offset,0,plan.height-plan.viewport);
  try{var state=new GuiRenderState();var g=new GuiGraphicsExtractor(Minecraft.getInstance(),state,0,0);g.pose().identity();var clip=target.scissorStack.peek();if(clip!=null)g.scissorStack.push(clip);g.pose().translate(x,y).scale((float)plan.scale);draw(g,font,plan,o,request.stack,offset);((StatusRenderTransaction)target.guiRenderState).hudinfo$appendItems(state);draws++;scrollLayout=plan.overflow()?plan:null;scrollFont=plan.overflow()?font:null;frame=new Frame(request.screen,x,y,w,h,offset,plan.height-plan.viewport,request.slot,System.nanoTime(),grid?"SHULKER_GRID":"NATIVE_COMPONENTS");return true;}catch(RuntimeException|LinkageError ex){fallbacks++;resetFrame();return false;}
 }
 public static void draw(GuiGraphicsExtractor g,Font font,Layout p,TooltipOptions o,ItemStack stack,int scroll){draw(g,font,p,o,stack,scroll,effective());}
 public static void draw(GuiGraphicsExtractor g,Font font,Layout p,TooltipOptions o,ItemStack stack,int scroll,HudConfig config){int w=p.width+p.pad*2,h=p.viewport+p.pad*2+(p.overflow()?12:0);String mode=o.text("tooltipStyle");var app=HudInfoClient.instance();var theme=app.themes().resolve(config,config.modules.getOrDefault(TooltipOptions.ID,new HudConfig.Module()));String bg=TooltipOptions.source(config,"background").equals("DEFAULT")?theme.background:o.text("background");var category=o.flag("rarityBorder")?dev.hudinfo.inventory.ItemDescription.visibleRarity(stack):null;String border=category!=null?o.text(category.getSerializedName()):o.text("border");if(mode.equals("VANILLA"))TooltipRenderUtil.extractTooltipBackground(g,p.pad,p.pad,w-p.pad*2,h-p.pad*2,null);else{if(!mode.equals("MINIMAL"))g.fill(0,0,w,h,ThemeStyle.argb(mode.equals("RPG")?"201629":bg,o.number("opacity")*o.number("backgroundOpacity")));for(int n=0;n<o.integer("borderWidth");n++)g.outline(n,n,w-2*n,h-2*n,ThemeStyle.argb(border,o.number("opacity")));}
  g.enableScissor(p.pad,p.pad,w-p.pad,p.pad+p.viewport);int y=p.pad-scroll;
        for(var c:p.components){
            if(y>=p.pad+p.viewport)break;
            int height=c.getHeight(font);
            if(c.getClass()==ClientTextTooltip.class){
                if(y>=p.pad&&y+height<=p.pad+p.viewport)
                    g.text(font,((TooltipTextAccess)c).hudinfo$text(),p.pad,y,ThemeStyle.argb("FFFFFF",o.number("opacity")),o.flag("shadow"));
            }else if(y+height>p.pad){
                c.extractText(g,font,p.pad,y);
                c.extractImage(font,p.pad,y,p.width,p.height,g);
            }
            y+=height+p.gap;
        }
        g.disableScissor();if(p.overflow()){int yy=h-10;g.text(font,net.minecraft.locale.Language.getInstance().getVisualOrder(font.substrByWidth(Component.translatable("hudinfo.tooltip.scroll_hint"),p.width)),p.pad,yy,0xffa879ff,false);int bar=Math.max(4,p.viewport*p.viewport/p.height);int by=p.pad+(int)((p.viewport-bar)*(scroll/(double)Math.max(1,p.height-p.viewport)));g.fill(w-2,by,w-1,by+bar,0xffa879ff);}
 }
 public record DurabilityIndicator(Durability value,int threshold) implements ClientTooltipComponent {public int getWidth(Font f){return 100;}public int getHeight(Font f){return 8;}public void extractImage(Font f,int x,int y,int w,int h,GuiGraphicsExtractor g){g.fill(x,y+1,x+100,y+5,0xff30384c);g.fill(x,y+1,x+(int)(100*value.fraction()),y+5,ThemeStyle.argb(value.color(threshold),1));}}
 private TooltipPresentation(){}
}
