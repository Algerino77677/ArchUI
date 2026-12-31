package dev.hudinfo.vanilla;

import dev.hudinfo.food.FoodMath;
import dev.hudinfo.theme.HudPainter;
import dev.hudinfo.theme.ThemeStyle;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** Tick-prepared icon rows, shared by live native replacements and Studio. */
public record VitalPlan(VitalOptions options, int icons, int rows, int width, int height,
                        double units, double current, Component label, String sprite, String color, java.util.List<Cell> cells) {
    public record Cell(int x,int y,Identifier normal,Identifier blinking){}
    public static VitalPlan prepare(VitalOptions options,double current,double maximum,String sprite,String color) {
        double capacity=Double.isFinite(maximum)&&maximum>0?maximum:current;
        int natural=(int)Math.min(16384,Math.ceil(Math.max(0,capacity)/2));
        int naturalRows=Math.max(1,(natural+options.columns()-1)/options.columns());
        double units=2;
        int icons=natural;
        if(options.mode()==VitalOptions.Mode.COMPRESSED && naturalRows>options.threshold()) {
            units=2*Math.ceil(natural/(double)(options.columns()*options.rows()));
            icons=(int)Math.ceil(capacity/units);
        } else if(options.mode()==VitalOptions.Mode.HYBRID) icons=Math.min(natural,options.columns()*options.rows());
        int rows=Math.max(1,(icons+options.columns()-1)/options.columns());
        int pixels=(int)Math.round(9*options.iconScale());
        int width=options.columns()*(pixels+options.iconGap())-options.iconGap();
        int height=Math.max(13,rows*(pixels+options.rowGap())-options.rowGap())+(options.vertical()==VitalOptions.Align.CENTER?0:13);
        String number=FoodMath.number(current);
        if(Double.isFinite(maximum)&&maximum>0) {
            number=switch(options.format()) {
                case CURRENT -> number;
                case CURRENT_MAX -> number+" / "+FoodMath.number(maximum);
                case PERCENT -> FoodMath.number(current/maximum*100)+"%";
            };
        }
        var cells=new java.util.ArrayList<Cell>(icons);
        String empty=sprite.startsWith("hud/heart/")?"hud/heart/container"+(sprite.contains("hardcore")?"_hardcore":""):sprite.equals("hud/heart/vehicle_full")?"hud/heart/vehicle_container":sprite.replace("full","empty");
        var full=Identifier.withDefaultNamespace(sprite);
        var half=Identifier.withDefaultNamespace(sprite.replace("full","half"));
        var blank=Identifier.withDefaultNamespace(empty);
        var fullBlink=Identifier.withDefaultNamespace(sprite.startsWith("hud/heart/")?sprite+"_blinking":sprite);
        var halfBlink=Identifier.withDefaultNamespace(sprite.startsWith("hud/heart/")?sprite.replace("full","half")+"_blinking":sprite.replace("full","half"));
        var blankBlink=Identifier.withDefaultNamespace(sprite.startsWith("hud/heart/")?empty+"_blinking":empty);
        for(int index=0;index<icons;index++){
            int column=index%options.columns(),row=index/options.columns();
            int inRow=Math.min(options.columns(),icons-row*options.columns());
            int offset=options.horizontal()==VitalOptions.Align.START?0:(options.columns()-inRow)*(pixels+options.iconGap())/(options.horizontal()==VitalOptions.Align.CENTER?2:1);
            double amount=Math.clamp((current-index*units)/units,0,1);
            cells.add(new Cell(column*(pixels+options.iconGap())+offset,
                (options.vertical()==VitalOptions.Align.START?13:0)+(options.upward()?rows-1-row:row)*(pixels+options.rowGap()),
                amount>=1?full:amount>0?half:blank,amount>=1?fullBlink:amount>0?halfBlink:blankBlink));
        }
        return new VitalPlan(options,icons,rows,width,height,units,current,Component.literal(number),sprite,color,java.util.List.copyOf(cells));
    }
    public void draw(HudPainter painter,int x,int y){draw(painter,x,y,sprite);}
    public void draw(HudPainter painter,int x,int y,String source) {
        var g=painter.graphics();
        int pixels=(int)Math.round(9*options.iconScale());
        boolean blinking=source.endsWith("_blinking");
        int tint=ThemeStyle.argb(color,painter.opacity());
        for(var cell:cells)g.blitSprite(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED,
            blinking?cell.blinking():cell.normal(),x+cell.x(),y+cell.y(),pixels,pixels,tint);
        int labelX=options.vertical()==VitalOptions.Align.CENTER?x+width+4:x;
        int labelY=y+(options.vertical()==VitalOptions.Align.CENTER?(height-9)/2:options.vertical()==VitalOptions.Align.START?0:height-12);
        g.text(painter.font(),label,labelX,labelY,ThemeStyle.argb(painter.style().text,painter.opacity()*painter.style().textOpacity),painter.style().textShadow);
    }
    private static final java.util.Map<String,Identifier[]> LIVE_SPRITES=new java.util.HashMap<>();
    /** Reuses the prepared cells and native sprite family; changing fill never rebuilds rows. */
    public void drawValue(HudPainter painter,int x,int y,double value){var sprites=LIVE_SPRITES.computeIfAbsent(sprite,k->new Identifier[]{Identifier.withDefaultNamespace(k),Identifier.withDefaultNamespace(k.replace("full","half")),Identifier.withDefaultNamespace(k.equals("hud/heart/vehicle_full")?"hud/heart/vehicle_container":k.startsWith("hud/heart/")?"hud/heart/container":k.replace("full","empty"))});int pixels=(int)Math.round(9*options.iconScale()),i=0;for(var cell:cells){double amount=Math.clamp((value-i++*units)/units,0,1);painter.graphics().blitSprite(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED,sprites[amount>=1?0:amount>0?1:2],x+cell.x(),y+cell.y(),pixels,pixels,ThemeStyle.argb(color,painter.opacity()));}}
}
