package dev.hudinfo.chat;
import java.util.*;import dev.hudinfo.menu.MenuOptions;import dev.hudinfo.notification.NativeNotifications;import dev.hudinfo.theme.ThemeStyle;import net.minecraft.client.Minecraft;import net.minecraft.client.gui.GuiGraphicsExtractor;import net.minecraft.client.gui.components.*;import net.minecraft.client.gui.screens.*;import net.minecraft.client.input.*;import net.minecraft.network.chat.Component;import net.minecraft.resources.Identifier;import net.fabricmc.fabric.api.client.screen.v1.Screens;
/** Native widgets in the composer band; no chat engine, send route or global event capture. */
public final class ChatControls {
 private final Screen screen;private final EditBox input;private final int originalX,originalY,originalW,originalH;private final List<AbstractWidget> widgets=new ArrayList<>();private final Map<String,Icon> actions=new LinkedHashMap<>();private final Icon more,back,choice,forward;public final EditBox search;private boolean blocked,searchVisible,expanded,collapsed,legacy;private int selected,countX,countY;private MenuOptions laidOut;private long resources=-1;private int lastCount=-1,lastSelected=-1;private final Map<String,Identifier> sprites=new HashMap<>();
 public ChatControls(Screen screen,EditBox input){this.screen=screen;this.input=input;originalX=input.getX();originalY=input.getY();originalW=input.getWidth();originalH=input.getHeight();search=new EditBox(dev.hudinfo.theme.NativeTypography.input(Minecraft.getInstance().font),0,0,100,12,Component.translatable("hudinfo.chat.search"));search.setMaxLength(128);search.setHint(Component.translatable("hudinfo.chat.search"));searchVisible=!ChatPresentation.query().isEmpty();search.setValue(ChatPresentation.query());search.setResponder(ChatPresentation::search);add(search);for(String key:List.of("all","players","system","mentions","search","previous","next","copy","clear")){var icon=new Icon(key,()->run(key));actions.put(key,icon);add(icon);}more=new Icon("more",()->{expanded=!expanded;layout();});back=new Icon("previous",()->cycle(-1));choice=new Icon("all",()->run(enabledActions().get(selected)));forward=new Icon("next",()->cycle(1));for(var b:List.of(more,back,choice,forward))add(b);back.setMessage(Component.translatable("hudinfo.toolbar.previous_action"));back.setTooltip(Tooltip.create(back.getMessage()));forward.setMessage(Component.translatable("hudinfo.toolbar.next_action"));forward.setTooltip(Tooltip.create(forward.getMessage()));layout();}
 private void add(AbstractWidget w){widgets.add(w);Screens.getWidgets(screen).add(w);}public List<AbstractWidget> widgets(){return List.copyOf(widgets);}public AbstractWidget action(String id){return actions.get(id);}public boolean searchVisible(){return search.visible;}public boolean collapsed(){return collapsed;}public boolean legacy(){return legacy;}
 private List<String> enabledActions(){var o=ChatPresentation.options();if(o==null)return List.of();var keys=new ArrayList<String>();if(o.flag("chatTabs"))keys.addAll(List.of("all","players","system","mentions"));if(o.flag("chatTools"))keys.addAll(List.of("search","previous","next","copy","clear"));return keys;}
 private void closeSearch(){
     searchVisible=false;
     if(!search.getValue().isEmpty())search.setValue("");
     layout();
     focusInput();
 }
 private void run(String key){switch(key){case "all"->{search.setValue("");ChatPresentation.all();}case "players","system","mentions"->ChatPresentation.selectView(key.toUpperCase(Locale.ROOT));case "search"->{
     if(searchVisible){closeSearch();return;}
     searchVisible=true;
     layout();
     if(search.visible){screen.setFocused(search);input.setFocused(false);}else focusInput();
 }case "previous"->ChatPresentation.navigate(-1);case "next"->ChatPresentation.navigate(1);case "copy"->ChatPresentation.copySelected();case "clear"->{search.setValue("");ChatPresentation.all();}default->{}}}
 private void cycle(int delta){var keys=enabledActions();if(keys.isEmpty())return;selected=Math.floorMod(selected+delta,keys.size());choice.key(keys.get(selected));}
 private void restore(){input.setX(originalX);input.setY(originalY);input.setWidth(originalW);input.setHeight(originalH);}
 private void hide(){for(var w:widgets){w.visible=false;w.active=false;}}
 private static void place(AbstractWidget w,int x,int y,int width,int height){w.setX(x);w.setY(y);w.setWidth(width);w.setHeight(height);w.visible=true;w.active=true;}
 public void layout(){restore();hide();laidOut=ChatPresentation.options();var o=laidOut;if(blocked||o==null||!o.flag("toolbarVisible")||screen.getClass()!=ChatScreen.class){if(widgets.contains(screen.getFocused()))focusInput();input.setCanLoseFocus(false);return;}var keys=enabledActions();if(keys.isEmpty())return;input.setCanLoseFocus(true);legacy=o.text("toolbarMode").equals("TEXT");if(legacy){textLayout(o);return;}int size=(int)o.number("toolbarSize"),gap=(int)o.number("toolbarGap"),buttonW=o.text("toolbarMode").equals("ICONS_LABELS")?Math.max(size,70):size,needed=keys.size()*buttonW+(keys.size()-1)*gap;int searchW=searchVisible?Math.min(180,Math.max(100,screen.width/4)):0;collapsed=o.text("toolbarMode").equals("COLLAPSED")||needed+searchW+88>screen.width;int toolbarW=collapsed?(expanded?size*3+gap*2:size):needed;int y=screen.height-Math.max(size,14)-1;int x=screen.width-toolbarW-4;boolean reserve=true;
  if(o.text("toolbarPosition").equals("ABOVE")||o.text("toolbarPosition").equals("CUSTOM")){int wantedX=screen.width-toolbarW-4+(o.text("toolbarPosition").equals("CUSTOM")?(int)o.number("toolbarX"):0),wantedY=originalY-size-12+(o.text("toolbarPosition").equals("CUSTOM")?(int)o.number("toolbarY"):0);var box=new NativeNotifications.Box(wantedX,wantedY,toolbarW,size);var p=ChatPresentation.plan();boolean chat=p!=null&&box.intersects(new NativeNotifications.Box(p.x(),p.bottom()-p.height(),p.width(),p.height()));if(wantedX>=4&&wantedY>=4&&wantedX+toolbarW<=screen.width-4&&wantedY+size<originalY-2&&!chat&&!NativeNotifications.hudCollision(box)){x=wantedX;y=wantedY;reserve=false;}}
  int available=originalW-(reserve?toolbarW+4:0)-searchW-(searchW>0?4:0);if(available<60){hide();restore();return;}input.setWidth(available);boolean left=reserve&&o.text("toolbarPosition").equals("LEFT");if(left){x=4;input.setX(originalX+toolbarW+4+searchW+(searchW>0?4:0));}if(searchVisible&&o.flag("chatTools")){int sx=left?originalX+toolbarW+4:input.getX()+input.getWidth()+4;int sh=Math.max(originalH,dev.hudinfo.theme.NativeTypography.lineHeight(dev.hudinfo.theme.NativeTypography.input(Minecraft.getInstance().font))+2),sy=Math.min(originalY,screen.height-sh-1);place(search,sx,sy,searchW-28,sh);countX=sx+searchW-26;countY=dev.hudinfo.theme.NativeTypography.centeredY(dev.hudinfo.theme.NativeTypography.normalize(Minecraft.getInstance().font),sy,sh);}
  if(collapsed){if(!expanded)place(more,x,y,size,size);else{selected=Math.min(selected,keys.size()-1);choice.key(keys.get(selected));place(back,x,y,size,size);place(choice,x+size+gap,y,size,size);place(forward,x+(size+gap)*2,y,size,size);}}else for(int i=0;i<keys.size();i++){var icon=actions.get(keys.get(i));icon.labels=o.text("toolbarMode").equals("ICONS_LABELS");place(icon,x+i*(buttonW+gap),y,buttonW,size);}}
private int effectInset;
private int effectRoom() {
    var player = Minecraft.getInstance().player;
    if (player == null || Minecraft.getInstance().gui.hud.isHidden()) return 0;
    int good=0, bad=0;
    for (var effect : player.getActiveEffects()) {
        if (!effect.showIcon()) continue;
        if (effect.getEffect().value().isBeneficial()) ++good;
        else ++bad;
    }
    // Keep the input usable even when many native effect icons are visible.
    return Math.min(Math.max(good,bad)*25, Math.max(0,screen.width-286));
}
private void textLayout(MenuOptions o) {
    effectInset = effectRoom();
    int usable = screen.width - effectInset;
    searchVisible = o.flag("chatTools");
    if (o.flag("chatTabs")) {
        String[] tabs = {"all", "players", "system", "mentions"};
        for (int i = 0; i < tabs.length; ++i) {
            var tab = actions.get(tabs[i]);
            tab.labels = true;
            place(tab, 4+i*(usable-8)/4, searchVisible ? 26 : 4, (usable-8)/4-2, 18);
        }
    }
    if (!searchVisible) return;
    var font = dev.hudinfo.theme.NativeTypography.normalize(Minecraft.getInstance().font);
    String[] tools = {"clear", "previous", "next", "copy"};
    int total = 0;
    for (var key : tools) total += actions.get(key).labelWidth(font) + 22;
    int x = usable - 4 - Math.min(total, usable - 80);
    place(search, 4, 4, x - 8, 18);
    for (int i = 0; i < tools.length; i++) {
        var b = actions.get(tools[i]);
        b.labels = true;
        int width = total <= usable - 80 ? b.labelWidth(font) + 20 : (usable - x - 4) / (tools.length-i) - 2;
        place(b, x, 4, width, 18);
        x += width + 2;
    }
    countX = 4;
    countY = screen.height - 32;
}
/** Only the text toolbar uses the top edge. Composer controls stay at the bottom. */
public int toolbarBottom() {
    if (!legacy || blocked) return 0;
    int y = 0;
    for (var widget : widgets) if (widget.visible) y = Math.max(y, widget.getBottom());
    return y;
}
 public boolean safe(){boolean safe=ChatPresentation.options()!=null&&screen.getClass()==ChatScreen.class&&screen.children().stream().allMatch(c->c==input||widgets.contains(c));if(!safe){if(!blocked)ChatPresentation.controlsChanged();blocked=true;hide();restore();if(widgets.contains(screen.getFocused()))focusInput();input.setCanLoseFocus(false);}return safe&&!blocked;}
 public boolean mouse(MouseButtonEvent event,boolean twice){if(!safe())return false;for(var w:widgets)if(w.visible&&w.active&&w.isMouseOver(event.x(),event.y())){screen.setFocused(w);input.setFocused(false);return w.mouseClicked(event,twice);}if(input.isMouseOver(event.x(),event.y()))focusInput();return false;}
 public boolean ownsKey(){return safe()&&screen.getFocused()!=null&&widgets.contains(screen.getFocused());}
 public boolean key(KeyEvent e){if(e.isEscape()){if(collapsed&&expanded){expanded=false;layout();}if(screen.getFocused()==search&&!legacy)closeSearch();else focusInput();return true;}if(e.isConfirmation()){if(screen.getFocused()==search)ChatPresentation.navigate(1);else screen.getFocused().keyPressed(e);return true;}screen.getFocused().keyPressed(e);return true;}
 public void focusInput(){screen.setFocused(input);input.setFocused(true);}
 public void paint(GuiGraphicsExtractor g){if(!safe())return;if(laidOut!=ChatPresentation.options() || (legacy && effectInset!=effectRoom()))layout();if(search.visible){int count=ChatPresentation.matchCount(),selected=ChatPresentation.selected();if(lastCount!=count||lastSelected!=selected){lastCount=count;lastSelected=selected;var status = Component.translatable("hudinfo.chat.search_status",selected+"/"+count);
    if (!legacy) search.setTooltip(Tooltip.create(status));
    for (var name : List.of("previous","next")) {
        var action=actions.get(name);
        action.setTooltip(Tooltip.create(action.getMessage().copy().append("\n").append(status)));
    }}g.text(dev.hudinfo.theme.NativeTypography.normalize(Minecraft.getInstance().font),Integer.toString(count),countX,countY,0xFFB9C3D5,false);}}
 private Identifier sprite(String key){long revision=dev.hudinfo.HudInfoClient.instance().themes().resourceRevision();if(resources!=revision){resources=revision;sprites.clear();}return sprites.computeIfAbsent(key,k->{var id=Identifier.fromNamespaceAndPath("hudinfo","textures/gui/sprites/chat/"+k+".png");return Minecraft.getInstance().getResourceManager().getResource(id).isPresent()?Identifier.fromNamespaceAndPath("hudinfo","chat/"+k):Identifier.withDefaultNamespace("widget/checkbox_selected");});}
 public static void sample(GuiGraphicsExtractor g,MenuOptions o,int width,int height){if(!o.flag("toolbarVisible")||!o.flag("chatTools")&&!o.flag("chatTabs"))return;int size=10,gap=1;String[] keys={"all","players","system","mentions","search","previous","next","copy","clear"};int x=Math.max(4,width-keys.length*(size+gap)-4),y=height-15;g.fill(x-2,y-1,width-3,y+12,ThemeStyle.argb(o.text("toolbarBackground"),o.number("toolbarOpacity")));for(String key:keys){g.blitSprite(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED,Identifier.fromNamespaceAndPath("hudinfo","chat/"+key),x,y,size,size);x+=size+gap;}}
 private final class Icon extends Button {private String key;private Component caption;boolean labels;Icon(String key,Runnable action){super(0,0,14,14,Component.translatable("hudinfo.toolbar."+key),b->action.run(),DEFAULT_NARRATION);key(key);}void key(String value){key=value;caption=Component.translatable("hudinfo.toolbar.caption."+key);setMessage(Component.translatable("hudinfo.toolbar."+key));setTooltip(Tooltip.create(getMessage()));}
  int labelWidth(net.minecraft.client.gui.Font font){return font.width(caption);}
@Override protected void extractContents(GuiGraphicsExtractor g,int mx,int my,float delta){var o=ChatPresentation.options();if(o==null)return;boolean selected=key.equals(ChatPresentation.view().toLowerCase(Locale.ROOT));int bg=ThemeStyle.argb(o.text(selected?"toolbarActive":isHoveredOrFocused()?"toolbarHover":"toolbarBackground"),o.number("toolbarOpacity"));
    g.fill(getX(),getY(),getX()+getWidth(),getY()+getHeight(),bg);g.outline(getX(),getY(),getWidth(),getHeight(),ThemeStyle.argb(isFocused()?"FFFFFF":o.text(selected?"toolbarActive":"border"),1));int icon=Math.min(12,getHeight()-2);g.blitSprite(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED,sprite(key),getX()+2,getY()+(getHeight()-icon)/2,icon,icon);if(labels)g.text(dev.hudinfo.theme.NativeTypography.normalize(Minecraft.getInstance().font),dev.hudinfo.theme.NativeTypography.normalize(Minecraft.getInstance().font).plainSubstrByWidth(caption.getString(),Math.max(1,getWidth()-icon-6)),getX()+icon+5,dev.hudinfo.theme.NativeTypography.centeredY(dev.hudinfo.theme.NativeTypography.normalize(Minecraft.getInstance().font),getY(),getHeight()),dev.hudinfo.theme.NativeSurface.contrastingInk(bg),false);}
 }
}
