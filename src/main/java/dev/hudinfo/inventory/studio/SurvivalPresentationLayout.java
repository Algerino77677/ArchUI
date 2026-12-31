package dev.hudinfo.inventory.studio;

import com.google.gson.JsonObject;
import dev.hudinfo.config.*;
import dev.hudinfo.config.NativeSlotOptions.Part;
import dev.hudinfo.inventory.preview.PreviewLayout.Rect;
import java.util.*;

/** Complete Survival composition. All rectangles are screen coordinates, shared by native rendering and hit testing. */
public record SurvivalPresentationLayout(Rect bounds,NativeSlotLayout nativeLayout,double scale,boolean valid,String error) {
    public static final int WIDTH=248, HEIGHT=230;
    public static SurvivalPresentationLayout solve(JsonObject settings,int width,int height){
        var presentation=ContainerBrowserOptions.object(settings,ContainerPresentationOptions.KEY);
        var surface=ContainerBrowserOptions.object(NativeWidgetOptions.section(presentation),"surface");
        var p=NativeWidgetOptions.read(presentation,"surface");
        // Snap the entire composition to the same integer well pitch; adjacent rounded wells must never overlap.
        // Position, scale and individual resets are independent sparse overrides.
        boolean autoScale=surface==null||!surface.has("scale");
        boolean autoX=surface==null||(!surface.has("x")&&!surface.has("anchor"));
        double scale=Math.round(18*(autoScale&&width>=800&&height>=276?Math.max(p.scale(),7./6):p.scale()))/18.;int w=(int)Math.round(WIDTH*scale),h=(int)Math.round(HEIGHT*scale);
        int x=(int)Math.round(4+(width-8-w)*p.anchor().x+p.x()*(width-8));
        int y=(int)Math.round(4+(height-8-h)*p.anchor().y+p.y()*(height-8));
        if(autoX&&width<500)x=Math.max(4,Math.min(x,width-120-w));
        var bounds=new Rect(x,y,w,h);
        String error=NativeWidgetOptions.valid(presentation==null?null:presentation.get("nativeWidgets"))&&ContainerPresentationOptions.valid(settings)?"":"invalid";
        if(x<4||y<4||x+w>width-4||y+h>height-4)error="safe_area";
        var slots=new LinkedHashMap<Integer,NativeSlotLayout.Box>();
        for(int id=0;id<46;id++){
            int sx,sy;
            if(id==0){sx=214;sy=50;}
            else if(id<=4){sx=154+(id-1)%2*20;sy=40+(id-1)/2*20;}
            else if(id<=8){sx=18;sy=32+(id-5)*18;}
            else if(id<=35){sx=16+(id-9)%9*24;sy=118+(id-9)/9*24;}
            else if(id<=44){sx=16+(id-36)*24;sy=206;}
            else{sx=108;sy=86;}
            slots.put(id,new NativeSlotLayout.Box(id,project(bounds,scale,sx,sy,id>=9&&id<=44?22:18,id>=9&&id<=44?22:18)));
        }
        var groups=new EnumMap<Part,Rect>(Part.class);
        groups.put(Part.ARMOR,project(bounds,scale,18,32,18,72));
        groups.put(Part.OFFHAND,slots.get(45).rect());groups.put(Part.CRAFTING,project(bounds,scale,154,40,38,38));
        groups.put(Part.RESULT,slots.get(0).rect());groups.put(Part.MODEL,project(bounds,scale,48,30,50,74));
        groups.put(Part.RECIPE_BUTTON,project(bounds,scale,154,84,20,18));
        if(slots.values().stream().map(NativeSlotLayout.Box::rect).distinct().count()!=46)error="slot_coverage";
        return new SurvivalPresentationLayout(bounds,new NativeSlotLayout(slots,groups,error.isEmpty(),error),scale,error.isEmpty(),error);
    }
    public SurvivalPresentationLayout beside(Rect book,int width,int height){
        if(!valid||!bounds.intersects(book))return this;int dx=book.x()+book.width()+8-bounds.x();
        var moved=new Rect(bounds.x()+dx,bounds.y(),bounds.width(),bounds.height());String failure=moved.x()<4||moved.x()+moved.width()>width-4?"safe_area":"";
        var slots=new LinkedHashMap<Integer,NativeSlotLayout.Box>();for(var b:nativeLayout.slots().values()){var r=b.rect();slots.put(b.id(),new NativeSlotLayout.Box(b.id(),new Rect(r.x()+dx,r.y(),r.width(),r.height())));}
        var groups=new EnumMap<Part,Rect>(Part.class);for(var e:nativeLayout.groups().entrySet()){var r=e.getValue();groups.put(e.getKey(),new Rect(r.x()+dx,r.y(),r.width(),r.height()));}
        return new SurvivalPresentationLayout(moved,new NativeSlotLayout(slots,groups,failure.isEmpty(),failure),scale,failure.isEmpty(),failure);
    }
    private static Rect project(Rect b,double s,int x,int y,int w,int h){
        int sx=(int)Math.round(x*s),sy=(int)Math.round(y*s);
        return new Rect(b.x()+sx,b.y()+sy,(int)Math.round(w*s),(int)Math.round(h*s));
    }
}
