package dev.hudinfo.interaction;

import com.mojang.blaze3d.platform.InputConstants;
import dev.hudinfo.inventory.preview.PreviewLayout.Rect;
import dev.hudinfo.mixin.InventoryScreenAccess;
import dev.hudinfo.mixin.MerchantScrollAccess;
import dev.hudinfo.theme.ThemeStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.client.screen.v1.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.MerchantMenu;

/** An optional find bar above long native lists. No replica, offer selection, or artificial click. */
public final class MenuCardBinding {
    private static final int VISIBLE_ROWS=7;
    private final MerchantScreen screen;
    private final MerchantMenu menu;
    private final MerchantScrollAccess viewport;
    private final EditBox search;
    private final Button open,next,close;
    private final List<AbstractWidget> rows;
    private final List<Integer> matches=new ArrayList<>();
    private boolean expanded,focus;
    private int hit=-1;
    private int lastCount;
    private Object lastOffers;
    private Language language;
    private Rect bar;
    private int swallowed;

    public MenuCardBinding(AbstractContainerScreen<?> host) {
        screen=(MerchantScreen)host;
        menu=screen.getMenu();
        viewport=(MerchantScrollAccess)screen;
        rows=screen.children().stream().filter(c->c instanceof AbstractWidget
            && c.getClass().getName().equals("net.minecraft.client.gui.screens.inventory.MerchantScreen$TradeOfferButton"))
            .map(c->(AbstractWidget)c).sorted(Comparator.comparingInt(AbstractWidget::getY)).toList();
        var label=StationInfo.line("search");
        search=new EditBox(dev.hudinfo.theme.NativeTypography.font(),0,0,123,18,label);
        search.setHint(label);
        search.setMaxLength(64);
        search.setResponder(value->find(true));
        open=Button.builder(StationInfo.line("find_offers"),b->{expanded=true;focus=true;}).bounds(0,0,92,18).build();
        next=Button.builder(StationInfo.line("next_offer"),b->advance()).bounds(0,0,57,18).build();
        next.setTooltip(Tooltip.create(StationInfo.line("next_offer")));
        close=Button.builder(Component.literal("×"),b->collapse()).bounds(0,0,18,18).build();
        close.setTooltip(Tooltip.create(StationInfo.line("close_find")));
        for(var w:List.<AbstractWidget>of(open,search,next,close)){
            w.visible=w.active=false;
            Screens.getWidgets(screen).add(w);
        }
        ScreenKeyboardEvents.allowKeyPress(screen).register((s,e)->{
            if(!expanded||!search.visible||!search.isFocused()||s.getFocused()!=search)return true;
            if(e.key()==InputConstants.KEY_ESCAPE){collapse();return false;}
            if(e.key()==InputConstants.KEY_RETURN||e.key()==InputConstants.KEY_NUMPADENTER){advance();return false;}
            if(e.key()==InputConstants.KEY_TAB)return true;
            search.keyPressed(e);
            return false;
        });
        // Never turn a click on a disabled find bar into an outside cursor drop.
        ScreenMouseEvents.allowMouseClick(screen).register((s,e)->{
            if(e.button()<0||e.button()>=Integer.SIZE)return true;
            if(swallowed!=0||bar!=null&&bar.contains(e.x(),e.y())
                    &&(!menu.getCarried().isEmpty()||e.button()!=InputConstants.MOUSE_BUTTON_LEFT||!overControl(e.x(),e.y()))){
                swallowed|=1<<e.button();return false;
            }
            return true;
        });
        ScreenMouseEvents.allowMouseRelease(screen).register((s,e)->{
            int bit=1<<e.button();
            if((swallowed&bit)==0)return true;
            swallowed&=~bit;return false;
        });
        ScreenMouseEvents.allowMouseDrag(screen).register((s,e,dx,dy)->swallowed==0);
    }
    private boolean overControl(double x,double y) {
        return open.isMouseOver(x,y)||search.isMouseOver(x,y)||next.isMouseOver(x,y)||close.isMouseOver(x,y);
    }
    private void collapse(){
        expanded=focus=false;
        if(!search.getValue().isEmpty())search.setValue("");
        if(screen.getFocused()==search||screen.getFocused()==close||screen.getFocused()==next)screen.setFocused(null);
        search.setFocused(false);
    }
    private void find(boolean reveal){
        matches.clear();hit=-1;
        var offers=menu.getOffers();
        String needle=search.getValue().strip().toLowerCase(Locale.ROOT);
        if(!needle.isEmpty()&&expanded&&MenuInteraction.received(Minecraft.getInstance(),menu)){
            for(int i=0;i<offers.size();i++)if(MenuInteraction.matches(offers.get(i),needle))matches.add(i);
            if(!matches.isEmpty())hit=0;
        }
        if(reveal)reveal();
        updateCounter();
    }
    private void advance(){
        if(!expanded||matches.isEmpty()||!menu.getCarried().isEmpty())return;
        hit=(hit+1)%matches.size();
        reveal();updateCounter();focus=true;
    }
    private void reveal(){
        if(hit<0||!expanded||!MenuInteraction.received(Minecraft.getInstance(),menu)
                ||!menu.getCarried().isEmpty())return;
        int index=matches.get(hit),max=menu.getOffers().size()-VISIBLE_ROWS;
        if(max>0&&index<menu.getOffers().size())viewport.hudinfo$merchantScroll(Math.min(index,max));
    }
    private void updateCounter(){
        String count=hit<0?"0":(hit+1)+"/"+matches.size();
        next.setMessage(Component.literal(count+" ›"));
        next.setTooltip(Tooltip.create(hit<0?StationInfo.line("no_offers"):StationInfo.line("next_offer")));
    }
    private void show(AbstractWidget w,int x,int y,boolean visible){
        if(visible)w.setPosition(x,y);
        w.visible=visible;
        w.active=visible&&menu.getCarried().isEmpty()&&(w!=next||hit>=0);
        if(!w.active&&screen.getFocused()==w){screen.setFocused(null);w.setFocused(false);}
    }
    private void hide(){
        if(expanded)collapse();
        bar=null;
        for(var w:List.<AbstractWidget>of(open,search,next,close))show(w,0,0,false);
    }
    private boolean free(Rect box,List<Rect> reserved) {
        if(box.x()<1||box.y()<1||box.x()+box.width()>=screen.width||box.y()+box.height()>=screen.height)return false;
        for(var r:reserved)if(r!=null&&r.intersects(box))return false;
        for(var r:dev.hudinfo.recipe.RecipeViewer.reservedAreas())if(r.intersects(box))return false;
        for(var c:screen.children()){
            if(c==open||c==next||c==close||c==search)continue;
            if(c instanceof AbstractWidget w&&w.visible&&box.intersects(new Rect(w.getX(),w.getY(),w.getWidth(),w.getHeight())))return false;
        }
        return true;
    }
    public void render(Minecraft client,GuiGraphicsExtractor g,ThemeStyle style,double opacity,boolean enabled,List<Rect> reserved){
        if(!enabled||opacity<=0||rows.size()!=VISIBLE_ROWS||!MenuInteraction.received(client,menu)
                ||menu.getOffers().size()<=VISIBLE_ROWS){
            if(bar!=null)hide();return;
        }
        var access=(InventoryScreenAccess)screen;
        int x=access.hudinfo$left()+3,y=access.hudinfo$top()-21;
        Rect area=new Rect(x,y,204,18);
        if(!free(area,reserved)){
            y=access.hudinfo$top()+access.hudinfo$height()+3;
            area=new Rect(x,y,204,18);
            if(!free(area,reserved)){if(bar!=null)hide();return;}
        }
        bar=expanded?area:new Rect(x,y,open.getWidth(),18);
        if(lastOffers!=menu.getOffers()||lastCount!=menu.getOffers().size()||language!=Language.getInstance()){
            lastOffers=menu.getOffers();lastCount=menu.getOffers().size();language=Language.getInstance();
            find(false);
        }
        show(open,x,y,!expanded);
        show(search,x,y,expanded);
        show(next,x+126,y,expanded);
        show(close,x+186,y,expanded);
        if(focus&&search.active){focus=false;screen.setFocused(search);search.setFocused(true);}
        if(!expanded||hit<0)return;
        int row=matches.get(hit)-viewport.hudinfo$merchantScroll();
        if(row>=0&&row<rows.size()){
            var w=rows.get(row);
            if(w.visible)g.outline(w.getX(),w.getY(),w.getWidth(),w.getHeight(),ThemeStyle.argb(style.accent,opacity));
        }
    }
}
