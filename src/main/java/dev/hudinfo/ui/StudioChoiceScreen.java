package dev.hudinfo.ui;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Native modal: selection is pending until Done; Escape returns without touching the draft. */
final class StudioChoiceScreen extends Screen {
    private final StudioScreen owner;
    private final List<String> choices;
    private final Function<String,Component> label;
    private final Consumer<String> commit;
    private String pending;
    private int page;
    private int capacity=6;
    private boolean firstPage=true;
    private boolean committed;
    private final boolean indicatorSamples;
    private final Component anchorHelp;
    StudioChoiceScreen(StudioScreen owner,Component title,List<String> choices,String current,Function<String,Component> label,Consumer<String> commit){
        super(net.minecraft.client.Minecraft.getInstance(),dev.hudinfo.theme.NativeTypography.font(),title);
        this.owner=owner;this.indicatorSamples=title.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t&&t.getKey().equals("hudinfo.indicator.mode");this.choices=List.copyOf(choices);this.pending=current;this.label=label;this.commit=commit;
        String key=title.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents contents ? contents.getKey() : "";
        boolean menu=key.equals("hudinfo.anchor") && ("main_menu".equals(owner.menuSelection()) || "pause_menu".equals(owner.menuSelection()));
        this.anchorHelp=key.equals("hudinfo.anchor") || key.endsWith("_studioAnchor") ?
            Component.translatable(menu?"hudinfo.anchor.menu_help":"hudinfo.anchor.help"):null;
        page=Math.max(0,choices.indexOf(current))/6;
    }
    @Override protected void init(){
        int w=Math.min(indicatorSamples?420:340,width-24),x=(width-w)/2;
        int columns=indicatorSamples&&w>=330?2:1,rowHeight=indicatorSamples?78:27;
        capacity=Math.max(1,Math.min(6,Math.max(1,(height-92)/rowHeight)*columns));
        int y=Math.max(26,(height-((capacity+columns-1)/columns)*rowHeight-66)/2);if(firstPage){page=Math.max(0,choices.indexOf(pending))/capacity;firstPage=false;}page=Math.min(page,Math.max(0,(choices.size()-1)/capacity));
        for(int i=page*capacity;i<Math.min(choices.size(),page*capacity+capacity);i++){
            String value=choices.get(i);
            var b=addRenderableWidget(owner.chrome().button(x+(i-page*capacity)%columns*((w-4*(columns-1))/columns+4),y+(i-page*capacity)/columns*rowHeight,(w-4*(columns-1))/columns,label.apply(value),button->{pending=value;rebuildWidgets();}));
            StudioChrome.mark(b,StudioChrome.Role.ROW,value.equals(pending));
            if (anchorHelp != null) b.setTooltip(net.minecraft.client.gui.components.Tooltip.create(anchorHelp));
            if(indicatorSamples){b.setHeight(74);StudioChrome.indicatorSample(b,value,owner.draft());}
        }
        int bottom=Math.min(height-48,y+((capacity+columns-1)/columns)*rowHeight+4);
        if(choices.size()>capacity){
            var prev=addRenderableWidget(owner.chrome().button(x,bottom,w/2-2,Component.literal(columns==1?"↑":"←"),b->{page--;rebuildWidgets();}));
            prev.active=page>0;
            prev.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("hudinfo.studio.page_up")));
            var next=addRenderableWidget(owner.chrome().button(x+w/2+2,bottom,w/2-2,Component.literal(columns==1?"↓":"→"),b->{page++;rebuildWidgets();}));
            next.active=(page+1)*capacity<choices.size();
            next.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("hudinfo.studio.page_down")));
        }else bottom-=26;
        addRenderableWidget(owner.chrome().button(x,bottom+26,w/2-2,Component.translatable("gui.cancel"),b->onClose()));
        var done=addRenderableWidget(owner.chrome().button(x+w/2+2,bottom+26,w/2-2,Component.translatable("gui.done"),b->{
            if(committed)return;committed=true;minecraft.gui.setScreen(owner);commit.accept(pending);
        }));done.active=choices.contains(pending);StudioChrome.mark(done,StudioChrome.Role.PRIMARY,false);
    }
    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical){
        if(vertical==0 || choices.size()<=capacity)return super.mouseScrolled(x,y,horizontal,vertical);
        int next=Math.clamp(page+(vertical>0?-1:1),0,(choices.size()-1)/capacity);
        if(page!=next){page=next;rebuildWidgets();}
        return true;
    }
    @Override public boolean keyPressed(net.minecraft.client.input.KeyEvent event){
        int key=event.key();
        if(!choices.isEmpty() && (key==com.mojang.blaze3d.platform.InputConstants.KEY_UP ||
                key==com.mojang.blaze3d.platform.InputConstants.KEY_DOWN)){
            int start=choices.indexOf(pending);
            if(start<0 || start/capacity!=page)start=page*capacity;
            else start+=key==com.mojang.blaze3d.platform.InputConstants.KEY_UP?-1:1;
            int index=Math.clamp(start,0,choices.size()-1);
            pending=choices.get(index);page=index/capacity;
            rebuildWidgets();setInitialFocus();return true;
        }
        return super.keyPressed(event);
    }
    @Override protected void setInitialFocus(){
        var buttons=children().stream().filter(net.minecraft.client.gui.components.Button.class::isInstance).map(net.minecraft.client.gui.components.Button.class::cast).filter(b->b.active&&b.visible).toList();
        buttons.stream().filter(b->b.getMessage().equals(label.apply(pending))).findFirst().or(()->buttons.stream().findFirst()).ifPresent(this::setInitialFocus);
    }
    @Override public void extractRenderState(net.minecraft.client.gui.GuiGraphicsExtractor g,int mouseX,int mouseY,float delta){
        g.fill(0,0,width,height,0xF0101020);
        super.extractRenderState(g,mouseX,mouseY,delta);
        var titleFont=dev.hudinfo.theme.NativeTypography.font();
        String label=title.getString().strip();
        if(label.endsWith(":"))label=label.substring(0,label.length()-1).stripTrailing();
        label=titleFont.plainSubstrByWidth(label,Math.max(1,width-12));
        g.text(titleFont,label,(width-titleFont.width(label))/2,9,0xFFF0E9FF,false);
    }
    @Override public void onClose(){minecraft.gui.setScreen(owner);}
}
