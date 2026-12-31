package dev.hudinfo.hud;

import dev.hudinfo.config.HudConfig;

public final class HudGeometry {
    private HudGeometry() {}
    /** Presentation density only: stable readable physical size across GUI scales; no persisted layout rewrite. */
    public static double contextScale(double guiScale,double moduleScale,int viewportWidth,int viewportHeight,double rawWidth,double rawHeight,boolean compact,double userScale){
        guiScale=Math.max(1,guiScale);moduleScale=Math.max(.05,moduleScale);double desired=(compact?1.5:2)/guiScale*userScale;
        double width=Math.min(viewportWidth*(compact?.48:.60),(compact?360:480)/guiScale),height=viewportHeight*(compact?.50:.60);
        return Math.max(.025,Math.min(desired,Math.min(width/Math.max(1,rawWidth)/moduleScale,height/Math.max(1,rawHeight)/moduleScale)));
    }
    public record Size(double width, double height) {
        public Size {
            if (!Double.isFinite(width) || !Double.isFinite(height) || width <= 0 || height <= 0)
                throw new IllegalArgumentException("HUD dimensions must be finite and positive");
        }
    }
    public record Bounds(double x, double y, double width, double height, double scale) {
        public boolean contains(double px, double py) {
            return px >= x && py >= y && px < x + width && py < y + height;
        }
    }
    public static Bounds resolve(HudConfig.Layout layout, Size natural, int width, int height) {
        return resolve(layout,layout,natural,width,height);
    }
    public static Bounds resolve(HudConfig.Layout layout,HudConfig.Layout position,Size natural,int width,int height){
        width = Math.max(width, 1);
        height = Math.max(height, 1);
        // Opt-in density adjustment for preset layouts. The persisted scale/position stay unchanged.
        double fit = layout.fitSmallScreens ? Math.min(1, Math.min(width / 480.0, height / 270.0)) : 1;
        double scale = Math.min(layout.scale * fit, Math.min(width / natural.width, height / natural.height));
        double w = natural.width * scale;
        double h = natural.height * scale;
        double x = Math.clamp(position.anchor.x * (width - w) + position.x * width, 0, Math.max(0, width - w));
        double y = Math.clamp(position.anchor.y * (height - h) + position.y * height, 0, Math.max(0, height - h));
        return new Bounds(x, y, w, h, scale);
    }
    /** View-only explanation of the existing fit/clamp contract; never writes requested layout. */
    public static boolean constrained(HudConfig.Layout layout,Bounds effective,int width,int height){
        return constrained(layout,layout,effective,width,height);
    }
    public static boolean constrained(HudConfig.Layout layout,HudConfig.Layout position,Bounds effective,int width,int height){
        if(effective==null||effective.scale()<=0)return false;
        double fit=layout.fitSmallScreens?Math.min(1,Math.min(width/480.0,height/270.0)):1;
        double scale=layout.scale*fit,w=effective.width()/effective.scale()*scale,h=effective.height()/effective.scale()*scale;
        double x=position.anchor.x*(width-w)+position.x*width,y=position.anchor.y*(height-h)+position.y*height;
        return Math.abs(x-effective.x())>.01||Math.abs(y-effective.y())>.01||Math.abs(w-effective.width())>.01||Math.abs(h-effective.height())>.01;
    }
    public static void move(HudConfig.Layout layout, Bounds bounds, double x, double y, int width, int height) {
        width = Math.max(width, 1);
        height = Math.max(height, 1);
        x = Math.clamp(x, 0, Math.max(0, width - bounds.width));
        y = Math.clamp(y, 0, Math.max(0, height - bounds.height));
        layout.x = (x - layout.anchor.x * (width - bounds.width)) / width;
        layout.y = (y - layout.anchor.y * (height - bounds.height)) / height;
    }
}
