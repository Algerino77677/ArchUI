package dev.hudinfo.theme;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;

/** Shared renderer: alpha is composed per primitive; no persistent atlas or texture references. */
public record HudPainter(GuiGraphicsExtractor graphics, Font font, ThemeStyle style, double opacity) {
    public void panel(int width,int height){if(style.borderWidth==0){graphics.fill(0,0,width,height,ThemeStyle.argb(style.background,opacity*style.backgroundOpacity));return;}card(width,height,false);}
    /** Shared material; respects explicit user opacity, colors and border-free preference. */
    public void card(int width,int height,boolean nested){int bg=ThemeStyle.argb(style.background,opacity*style.backgroundOpacity);int edge=ThemeStyle.argb(style.border,opacity*style.indicatorOpacity*.35);NativeSurface.panel(graphics,0,0,width,height,bg,style.borderWidth>0?edge:0,style.borderWidth>0?ThemeStyle.argb(style.accent,opacity*.55):0,!nested);for(int i=1;i<style.borderWidth;i++)graphics.outline(i,i,Math.max(0,width-2*i),Math.max(0,height-2*i),edge);}
    public void text(Component text, int x, int y, boolean accent) {
        double alpha = opacity * style.textOpacity;
        if (Math.round(alpha * 255) == 0) return;
        graphics.pose().pushMatrix();
        try {
            graphics.pose().translate(x, y).scale((float) style.textScale);
            graphics.text(font, text, 0, 0, ThemeStyle.argb(accent ? style.accent : style.text, alpha), style.textShadow);
        } finally { graphics.pose().popMatrix(); }
    }
    public void sprite(Identifier id, int x, int y, int width, int height) {
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, id, x, y, width, height,
            ThemeStyle.argb("FFFFFF", opacity * style.indicatorOpacity));
    }
    public void text(FormattedCharSequence text, int x, int y, boolean accent) {
        double alpha = opacity * style.textOpacity;
        if (Math.round(alpha * 255) == 0) return;
        graphics.pose().pushMatrix();
        try {
            graphics.pose().translate(x, y).scale((float) style.textScale);
            graphics.text(font, text, 0, 0, ThemeStyle.argb(accent ? style.accent : style.text, alpha), style.textShadow);
        } finally { graphics.pose().popMatrix(); }
    }
    public void item(ItemStack stack, int x, int y) {
        // The standard 26.3 item renderer has no alpha parameter. Keep icons legible;
        // hide them at zero opacity, without replacing resource-pack models with static textures.
        if (opacity * style.indicatorOpacity <= 0) return;
        if (stack.isEmpty()) graphics.outline(x, y, 16, 16, ThemeStyle.argb(style.border, opacity * style.indicatorOpacity));
        else graphics.item(stack, x, y);
    }
    /** Adds decoration within the icon's existing footprint, below the native model and decorators. */
    public void presentedItem(ItemStack stack, int x, int y, boolean focused, boolean matched) {
        itemWell(stack, x, y, focused, matched);
        item(stack, x, y);
    }

    /** Shared visual layer used before both projected and original native item-model extraction. */
    public void itemWell(ItemStack stack, int x, int y, boolean focused, boolean matched) {
        double alpha = opacity * style.indicatorOpacity;
        if (alpha <= 0 || stack.isEmpty()) return;
        if (style.borderWidth == 0) {
            if (matched) outline(graphics, x, y, 16, 16, ThemeStyle.argb(style.accent, alpha));
            return;
        }
        String color = itemFrame(dev.hudinfo.inventory.ItemDescription.visibleRarity(stack),
            stack.isDamageableItem() && stack.nextDamageWillBreak(), focused, matched, style);
        frame(graphics,x,y,16,16,ThemeStyle.argb(style.background,opacity*style.backgroundOpacity),
            ThemeStyle.argb(color,alpha),style.borderWidth,true);

    }

    /** One contiguous decoration, one native ordering query; no live item or theme is retained. */
    public static void outline(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        if (w <= 1 || h <= 1) { g.outline(x,y,w,h,color); return; }
        frame(g,x,y,w,h,0,color,1,false);
    }
    static void frame(GuiGraphicsExtractor g,int x,int y,int w,int h,int bg,int border,int thickness,boolean fill) {
        var pose=g.pose();
        var scissor=g.scissorStack.peek();
        var bounds=new net.minecraft.client.gui.navigation.ScreenRectangle(x,y,w,h).transformMaxBounds(pose);
        if(scissor!=null)bounds=scissor.intersection(bounds);
        g.guiRenderState.addGuiElement(new Frame(pose,x,y,w,h,bg,border,thickness,fill,scissor,bounds));
    }
    private record Frame(org.joml.Matrix3x2fc pose,int x,int y,int width,int height,int background,int border,
                         int thickness,boolean fill,net.minecraft.client.gui.navigation.ScreenRectangle scissorArea,
                         net.minecraft.client.gui.navigation.ScreenRectangle bounds)
            implements net.minecraft.client.renderer.state.gui.GuiElementRenderState {
        Frame { pose=new org.joml.Matrix3x2f(pose); }
        public com.mojang.renderpearl.api.pipeline.RenderPipeline pipeline(){return RenderPipelines.GUI;}
        public net.minecraft.client.gui.render.TextureSetup textureSetup(){return net.minecraft.client.gui.render.TextureSetup.noTexture();}
        public void buildVertices(com.mojang.blaze3d.vertex.VertexConsumer v){
            if(fill)quad(v,x,y,x+width,y+height,background);
            for(int i=0;i<thickness;i++){
                int l=x+i,t=y+i,r=x+width-i,b=y+height-i;
                quad(v,l,t,r,t+1,border);quad(v,l,b-1,r,b,border);
                quad(v,l,t+1,l+1,b-1,border);quad(v,r-1,t+1,r,b-1,border);
            }
        }
        private void quad(com.mojang.blaze3d.vertex.VertexConsumer v,int l,int t,int r,int b,int color){
            v.addVertexWith2DPose(pose,l,t).setColor(color);
            v.addVertexWith2DPose(pose,l,b).setColor(color);
            v.addVertexWith2DPose(pose,r,b).setColor(color);
            v.addVertexWith2DPose(pose,r,t).setColor(color);
        }
    }

    public static String itemFrame(Rarity rarity, boolean warning, boolean focused, boolean matched, ThemeStyle style) {
        if (focused) return style.text;
        if (warning) return style.deltaColor(-1);
        if (matched) return style.accent;
        if (rarity == null) return style.border;
        return switch (rarity) {
            case UNCOMMON -> "FFE66D";
            case RARE -> "70E8FF";
            case EPIC -> "EC9CFF";
            default -> style.border;
        };
    }
    public void progress(int x, int y, int width, double value) {
        progress(x, y, width, value, style.accent);
    }
    public void indicator(int x, int y, int width, int height, String color) {
        graphics.fill(x,y,x+width,y+height,ThemeStyle.argb(color,opacity*style.indicatorOpacity));
    }
    public void progress(int x, int y, int width, double value, String color) {
        graphics.fill(x, y, x + width, y + 3, ThemeStyle.argb(style.border, opacity * style.indicatorOpacity));
        graphics.fill(x, y, x + (int) (width * Math.clamp(value, 0, 1)), y + 3,
            ThemeStyle.argb(color, opacity * style.indicatorOpacity));
    }
}
