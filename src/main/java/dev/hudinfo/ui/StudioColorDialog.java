package dev.hudinfo.ui;

import java.util.*;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.*;
import net.minecraft.network.chat.Component;
import net.minecraft.client.gui.narration.*;

/** Nested draft transaction. Live changes use the existing Registry callback and history/session. */
final class StudioColorDialog extends Screen implements StudioScaleOwner {
 private final StudioScreen parent;private final Consumer<String> accept;private final boolean auto;private final String original,reset;private final Runnable inherit;
 private final ConfigScreen.ModalCheckpoint checkpoint;
 private String staged;private EditBox hex;private final EditBox[] channels=new EditBox[3];private final boolean[] valid={true,true,true,true};
 private final java.util.List<AbstractWidget> body=new ArrayList<>(),footer=new ArrayList<>();private final Map<AbstractWidget,Integer> originY=new IdentityHashMap<>();
 private int originalRgb,stageRgb,originalInk,stageInk;
    private float selectedHue=-1;private int fieldDelta;private ValueSlider hue;private ColorField field;private Button apply;private boolean syncing,committed,closed;private int left,top,span,panelHeight,bodyTop,bodyBottom,scroll,maxScroll;
 private static final List<String> COLORS=List.of("FFFFFF","B8C8DF","616B82","10111F","C0A0FF","9870E8","7560D6","526DCC","80BBFF","63DCE8","7EE787","48C88A","FFD166","FFAB66","FF6868","F273B5","C991EA","8A637E");
 StudioColorDialog(StudioScreen parent,String current,Consumer<String> accept,boolean auto,String reset,Runnable inherit){super(Component.translatable("hudinfo.studio.palette"));this.parent=parent;this.accept=accept;this.auto=auto;
        this.reset=normalize(reset,auto,"FFFFFF");
        original=staged=normalize(current,auto,this.reset);
        originalRgb=rgbValue(original);
        originalInk=swatchInk(originalRgb);
        this.inherit=inherit;checkpoint=parent.beginModalEdit();}
 private <T extends AbstractWidget>T body(T widget){addRenderableWidget(widget);body.add(widget);originY.put(widget,widget.getY());return widget;}
 private <T extends AbstractWidget>T footer(T widget){addRenderableWidget(widget);footer.add(widget);return widget;}
 @Override protected void init(){
  body.clear();footer.clear();originY.clear();var c=parent.chrome();span=Math.max(130,Math.min(380,width-12));panelHeight=Math.min(390,height-8);left=width>=720?width-span-8:(width-span)/2;top=Math.max(4,(height-panelHeight)/2);bodyTop=top+22;bodyBottom=top+panelHeight-30;
  hex=body(c.input(left+26,bodyTop+26,span-142,Component.literal("HEX")));hex.setMaxLength(7);hex.setValue(staged);hex.setTooltip(Tooltip.create(Component.literal("HEX · RRGGBB")));
  hex.setResponder(v->{if(syncing)return;valid[0]=validHex(v,auto);StudioChrome.feedback(hex,valid[0]?null:Component.translatable(auto?"hudinfo.studio.input_auto":"hudinfo.studio.input_hex"));if(valid[0]){Arrays.fill(valid,true);staged=v.replace("#","").toUpperCase(Locale.ROOT);syncInputs(false);preview();}validateApply();});
  body(c.button(left+span-108,bodyTop+26,auto?48:98,Component.translatable("controls.reset"),x->setColor(reset)));
  if(auto)body(c.button(left+span-56,bodyTop+26,46,Component.literal("AUTO"),x->setColor("AUTO")));
  int fieldHeight=Math.min(108,Math.max(32,bodyBottom-bodyTop-4));fieldDelta=fieldHeight-108;
  field=body(new ColorField(left+10,bodyTop+52,span-20,fieldHeight));
  hue=body(new ValueSlider(left+10,bodyTop+164+fieldDelta,span-20,"hudinfo.studio.color.hue",0,360,1,0,v->{if(syncing)return;float[] hsv=hsv();selectedHue=(float)(v/360);staged=rgb(selectedHue,hsv[1],hsv[2]);Arrays.fill(valid,true);syncInputs(true);preview();}).studioChrome(c).compact());
  for(int i=0;i<3;i++){final int channel=i;int y=bodyTop+190+fieldDelta+i*24;channels[i]=body(c.input(left+28,y,span-38,Component.literal("RGB")));channels[i].setMaxLength(3);channels[i].setResponder(v->{if(syncing)return;try{int value=Integer.parseInt(v);valid[channel+1]=value>=0&&value<=255;if(valid[channel+1]){staged=channel(staged,channel,value);Arrays.fill(valid,true);syncInputs(true,channel);preview();}}catch(NumberFormatException e){valid[channel+1]=false;}StudioChrome.feedback(channels[channel],valid[channel+1]?null:Component.translatable("hudinfo.studio.input_range","0","255"));validateApply();});}
  int cell=(span-20)/9;for(int i=0;i<COLORS.size();i++){String color=COLORS.get(i);var chip=body(c.button(left+10+i%9*cell,bodyTop+266+fieldDelta+i/9*22,cell-2,Component.literal("■").withColor(Integer.parseInt(color,16)),x->setColor(color)));StudioChrome.mark(chip,StudioChrome.Role.SWATCH,color.equals(staged));chip.setTooltip(Tooltip.create(Component.literal("#"+color)));}
  var stored=new LinkedHashSet<String>();stored.addAll(palette("savedColors"));stored.addAll(palette("recentColors"));int index=0;for(String color:stored){if(index>=18)break;var chip=body(c.button(left+10+index%9*cell,bodyTop+326+fieldDelta+index/9*22,cell-2,Component.literal("■").withColor(Integer.parseInt(color,16)),x->setColor(color)));StudioChrome.mark(chip,StudioChrome.Role.SWATCH,false);chip.setTooltip(Tooltip.create(Component.literal("#"+color)));index++;}
  body(c.button(left+10,bodyTop+376+fieldDelta,span-20,Component.translatable("hudinfo.studio.color.saved"),x->{remember("savedColors",staged);parent.previewModalEdit();rebuildWidgets();}));
  int count=inherit==null?2:3,w=(span-20-(count-1)*4)/count,y=top+panelHeight-25;
  apply=footer(c.button(left+10,y,w,Component.translatable("gui.done"),x->done()));StudioChrome.mark(apply,StudioChrome.Role.PRIMARY,false);
  footer(c.button(left+14+w,y,w,Component.translatable("gui.cancel"),x->onClose()));
  if(inherit!=null)footer(c.button(left+18+w*2,y,w,Component.translatable("hudinfo.studio.leaf_inherit"),x->{inherit.run();committed=true;onClose();}));
  maxScroll=Math.max(0,bodyTop+400+fieldDelta-bodyBottom);syncInputs(true);placeBody();setInitialFocus(hex);
 }
 private List<String> palette(String key){var j=parent.draft().uiStudio;var out=new ArrayList<String>();if(j instanceof com.google.gson.JsonObject object&&object.get(key) instanceof com.google.gson.JsonArray a)for(var value:a)if(value.isJsonPrimitive()&&value.getAsString().matches("[0-9A-Fa-f]{6}"))out.add(value.getAsString().toUpperCase(Locale.ROOT));return List.copyOf(out.subList(0,Math.min(out.size(),18)));}
 private void remember(String key,String value){if(!value.matches("[0-9A-Fa-f]{6}"))return;parent.edit(dev.hudinfo.config.PreviewSession.Intent.EDIT,()->{var d=parent.draft();if(d.uiStudio==null||d.uiStudio.isJsonNull()){var o=new com.google.gson.JsonObject();o.addProperty("schemaVersion",1);o.add("profiles",new com.google.gson.JsonObject());d.uiStudio=o;}if(!(d.uiStudio instanceof com.google.gson.JsonObject j))return;var colors=new LinkedHashSet<String>();colors.add(value);colors.addAll(palette(key));var a=new com.google.gson.JsonArray();colors.stream().limit(18).forEach(a::add);j.add(key,a);});}
 private void done(){if(!allValid())return;accept.accept(staged);remember("recentColors",staged);committed=true;onClose();}
 static boolean validHex(String value,boolean auto){return value.matches("#?[0-9a-fA-F]{6}")||auto&&value.equalsIgnoreCase("AUTO");}
 static String channel(String hex,int channel,int value){if(channel<0||channel>2||value<0||value>255)throw new IllegalArgumentException();int color=hex.equals("AUTO")?0xffffff:Integer.parseInt(hex,16),shift=(2-channel)*8;return String.format(Locale.ROOT,"%06X",(color&~(255<<shift))|(value<<shift));}
 private float[] hsv(){int c=staged.equals("AUTO")?0xffffff:Integer.parseInt(staged,16);var value=java.awt.Color.RGBtoHSB(c>>16&255,c>>8&255,c&255,null);if(value[1]>0)selectedHue=value[0];else if(selectedHue>=0)value[0]=selectedHue;return value;}
 private static String rgb(float h,float s,float v){return String.format(Locale.ROOT,"%06X",java.awt.Color.HSBtoRGB(h,s,v)&0xffffff);}
 private void setColor(String value){staged=value;Arrays.fill(valid,true);syncInputs(true);preview();}
 private void preview(){accept.accept(staged);parent.previewModalEdit();}
 private boolean allValid(){for(boolean value:valid)if(!value)return false;return true;}
 private void validateApply(){if(apply!=null)apply.active=allValid();}
    private static String normalize(String value,boolean auto,String fallback) {
        return value!=null&&validHex(value,auto) ? value.replace("#","").toUpperCase(Locale.ROOT) : fallback;
    }
    private static int rgbValue(String value) {
        return value.equals("AUTO") ? 0xFFFFFF : Integer.parseInt(value,16);
    }
    private static int swatchInk(int color) {
        return dev.hudinfo.theme.NativeSurface.contrastingInk(color) == 0xFFFFFFFF ? 0xFFFFFFFF : 0xFF000000;
    }
    private void syncInputs(boolean updateHex) { syncInputs(updateHex,-1); }
    private void syncInputs(boolean updateHex,int editing) {
        syncing = true;
        try {
            if (updateHex) {
                if (!staged.equals(hex.getValue())) hex.setValue(staged);
                StudioChrome.feedback(hex,null);
            }
            stageRgb=rgbValue(staged);
            stageInk=swatchInk(stageRgb);
            for (int i=0;i<3;i++) {
                if (channels[i]==null || i==editing) continue;
                String value = Integer.toString(stageRgb >> (2-i)*8 & 255);
                if (!channels[i].getValue().equals(value)) channels[i].setValue(value);
                StudioChrome.feedback(channels[i],null);
            }
            if (hue!=null) hue.setMaximum(360,hsv()[0]*360);
        } finally { syncing=false; }
        validateApply();
    }
 private void placeBody(){scroll=Math.clamp(scroll,0,maxScroll);for(var w:body){w.setY(originY.get(w)-scroll);w.visible=w.getY()>=bodyTop&&w.getY()+w.getHeight()<=bodyBottom;}}
 @Override public boolean mouseClicked(MouseButtonEvent e,boolean twice){super.mouseClicked(StudioCoordinates.event(e),twice);return true;}
 @Override public boolean mouseReleased(MouseButtonEvent e){return super.mouseReleased(StudioCoordinates.event(e));}
 @Override public boolean mouseDragged(MouseButtonEvent e,double dx,double dy){return super.mouseDragged(StudioCoordinates.event(e),StudioCoordinates.logical(dx),StudioCoordinates.logical(dy));}
 @Override public boolean mouseScrolled(double x,double y,double h,double v){if(v!=0){scroll+=v>0?-24:24;placeBody();return true;}return false;}
 @Override public boolean keyPressed(KeyEvent e){if(e.key()==com.mojang.blaze3d.platform.InputConstants.KEY_PAGEUP||e.key()==com.mojang.blaze3d.platform.InputConstants.KEY_PAGEDOWN){scroll+=(e.key()==com.mojang.blaze3d.platform.InputConstants.KEY_PAGEUP?-1:1)*Math.max(24,bodyBottom-bodyTop-20);placeBody();body.stream().filter(w->w.visible&&w.active).findFirst().ifPresent(this::setInitialFocus);return true;}if((e.key()==com.mojang.blaze3d.platform.InputConstants.KEY_RETURN||e.key()==com.mojang.blaze3d.platform.InputConstants.KEY_NUMPADENTER)&&getFocused() instanceof EditBox&&allValid()){done();return true;}return super.keyPressed(e);}
 @Override public void onClose(){if(closed)return;closed=true;parent.endModalEdit(checkpoint,committed);minecraft.gui.setScreen(parent);}
 @Override public dev.hudinfo.config.HudConfig studioDraft(){return parent.draft();}
 @Override public boolean isPauseScreen(){return false;}
 @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float dt){
  parent.extractRenderState(g,-100,-100,dt);g.fill(0,0,width,height,0x50000000);var c=parent.chrome();c.panel(g,left,top,span,panelHeight);g.text(font,title,left+10,top+7,c.text,false);
  g.enableScissor(left+4,bodyTop,left+span-4,bodyBottom);
        for (int i=0;i<2;i++) {
            int x=left+10+i*(span-20)/2,y=bodyTop+3-scroll;
            g.fill(x,y,x+(span-24)/2,y+16,(i==0?originalRgb:stageRgb)|0xFF000000);
            g.text(font,Component.translatable(i==0?"hudinfo.studio.color.current":"hudinfo.studio.color.new"),
                x+3,y+4,i==0?originalInk:stageInk,false);
        }
  g.text(font,"#",left+12,bodyTop+32-scroll,c.muted,false);for(int i=0;i<3;i++)g.text(font,"RGB".substring(i,i+1),left+12,bodyTop+196+fieldDelta+i*24-scroll,c.text,false);
  g.text(font,Component.translatable("hudinfo.studio.color.recent"),left+10,bodyTop+313+fieldDelta-scroll,c.muted,false);
  for(var w:body)if(w.visible)w.extractRenderState(g,mx,my,dt);g.disableScissor();for(var w:footer)w.extractRenderState(g,mx,my,dt);
  if(maxScroll>0){int h=Math.max(12,(bodyBottom-bodyTop)/3),y=bodyTop+(bodyBottom-bodyTop-h)*scroll/maxScroll;g.fill(left+span-4,bodyTop,left+span-2,bodyBottom,c.line);g.fill(left+span-4,y,left+span-2,y+h,c.accent);}
 }
 private final class ColorField extends AbstractWidget {
  private boolean dragging;private float cachedHue=-1;private final int[] colors=new int[128];
  ColorField(int x,int y,int w,int h){super(x,y,w,h,Component.translatable("hudinfo.studio.color.field"));setTooltip(Tooltip.create(getMessage()));}
  private void choose(double x,double y){var hsv=hsv();float sat=(float)Math.clamp((x-getX())/getWidth(),0,1),value=(float)(1-Math.clamp((y-getY())/getHeight(),0,1));staged=rgb(hsv[0],sat,value);Arrays.fill(valid,true);syncInputs(true);preview();}
  @Override public boolean mouseClicked(MouseButtonEvent e,boolean twice){if(!active||!visible||!isMouseOver(e.x(),e.y())||e.button()!=com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT)return false;dragging=true;choose(e.x(),e.y());return true;}
  @Override public boolean mouseDragged(MouseButtonEvent e,double dx,double dy){if(!dragging)return false;choose(e.x(),e.y());return true;}
  @Override public boolean mouseReleased(MouseButtonEvent e){boolean used=dragging;dragging=false;return used;}
  @Override public boolean keyPressed(KeyEvent e){if(!isFocused())return false;var hsv=hsv();int key=e.key();if(key==com.mojang.blaze3d.platform.InputConstants.KEY_LEFT)hsv[1]-=.01f;else if(key==com.mojang.blaze3d.platform.InputConstants.KEY_RIGHT)hsv[1]+=.01f;else if(key==com.mojang.blaze3d.platform.InputConstants.KEY_UP)hsv[2]+=.01f;else if(key==com.mojang.blaze3d.platform.InputConstants.KEY_DOWN)hsv[2]-=.01f;else return false;staged=rgb(hsv[0],Math.clamp(hsv[1],0,1),Math.clamp(hsv[2],0,1));Arrays.fill(valid,true);syncInputs(true);preview();return true;}
  @Override protected void updateWidgetNarration(NarrationElementOutput out){out.add(NarratedElementType.TITLE,getMessage());}
  @Override protected void extractWidgetRenderState(GuiGraphicsExtractor g,int mx,int my,float dt){var hsv=hsv();if(cachedHue!=hsv[0]){cachedHue=hsv[0];for(int x=0;x<128;x++)colors[x]=java.awt.Color.HSBtoRGB(cachedHue,x/127f,1);}
   for(int x=0;x<128;x++){int x0=getX()+getWidth()*x/128,x1=getX()+getWidth()*(x+1)/128;g.fill(x0,getY(),x1,getY()+getHeight(),colors[x]);}g.fillGradient(getX(),getY(),getX()+getWidth(),getY()+getHeight(),0x00000000,0xff000000);
   int x=getX()+Math.round(hsv[1]*(getWidth()-1)),y=getY()+Math.round((1-hsv[2])*(getHeight()-1));g.outline(x-3,y-3,7,7,0xff000000);g.outline(x-2,y-2,5,5,0xffffffff);if(isFocused())g.outline(getX()-1,getY()-1,getWidth()+2,getHeight()+2,parent.chrome().accentLight);
  }
 }
}
