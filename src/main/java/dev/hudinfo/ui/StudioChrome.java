package dev.hudinfo.ui;

import dev.hudinfo.config.HudConfig;
import dev.hudinfo.theme.NativeSurface;
import dev.hudinfo.theme.ThemeId;
import dev.hudinfo.theme.ThemeManager;
import dev.hudinfo.theme.ThemeStyle;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

/** Studio presentation tokens. Minecraft widgets retain their native input and narration. */
final class StudioChrome {
    enum Icon { HUD, INVENTORY, CONTAINERS, INFORMATION, THEMES, PROFILES, SETTINGS, COMPONENT, ACTIVE, RESET, INHERIT, HEART, ARMOR, FOOD, AIR, XP, EFFECT, EYE, HIDDEN, ZOOM_IN, ZOOM_OUT, FIT, FOCUS, ALL, BACKDROP, MOTION, CROP, BLOCK, ENTITY, CHAT, POINTER, MENU, CLOCK, SHIELD, EXPAND, COLLAPSE }
    enum Role { ACTION, TAB, ROW, SELECT, TOGGLE, PRIMARY, WARNING, SWATCH, STATUS }

    int background, surface, canvas, line, accent, accentLight, text, muted, warning,primaryInk;
    private final Font font;private boolean nativeControls;
    private int controlLine;
    boolean reducedMotion;

    StudioChrome(Font font, HudConfig draft, ThemeManager themes) {
        this.font = font;
        refresh(draft);
    }
    void refresh(HudConfig draft){
        nativeControls=draft.theme==ThemeId.VANILLA&&!dev.hudinfo.theme.InterfacePalette.configured(draft);var p=StudioAppearance.read(draft);background=argb(p.background());surface=argb(p.surface());canvas=blend(background,argb(p.surface()),1,3);line=argb(p.line());accent=argb(p.accent());accentLight=blend(accent,dev.hudinfo.theme.NativeSurface.contrastingInk(background)==0xFF10131D?argb(p.text()):0xFFEAEAFF,2,7);primaryInk=dev.hudinfo.theme.NativeSurface.contrastingInk(accent);text=argb(p.text());muted=argb(p.muted());warning=(background>>16&255)>180?0xFF805300:0xFFFFCA80;
        controlLine = NativeSurface.opaqueInk(line, surface, 3);
    }
    private static int argb(String color){return 0xff000000|Integer.parseInt(color,16);}

    Button button(int x, int y, int width, Component caption, Button.OnPress press) {
        if(!nativeControls)return new StyledButton(x,y,width,caption,press);
        if (caption.getContents() instanceof TranslatableContents key
                && key.getKey().equals("hudinfo.studio.setting_state"))
            return Button.builder(caption,press).bounds(x,y,width,20)
                .createNarration(ignored->Component.translatable("gui.narrate.button",caption)).build();
        if(width<=24&&caption.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents label){
            String glyph=switch(label.getKey()){
                case "hudinfo.studio.leaf_reset" -> "↺";
                case "hudinfo.studio.leaf_inherit" -> "↑";
                default -> null;
            };
            if(glyph!=null)return Button.builder(Component.literal(glyph),press).bounds(x,y,width,20)
                    .createNarration(ignored->Component.translatable("gui.narrate.button",caption)).build();
        }
        if(width>24 && font.width(caption)>width-8)return new WrappedRow(x,y,width,caption,press);
        return Button.builder(caption,press).bounds(x,y,width,20).build();
    }

    /** Keep Minecraft's sprite, narration and click handling. Use the height already measured for a tree row. */
    private final class WrappedRow extends Button.Plain {
        private final Component label;
        private final int widthAtLayout;
        private final int lineHeight;
        private java.util.List<net.minecraft.util.FormattedCharSequence> lines = java.util.List.of();
        WrappedRow(int x,int y,int width,Component label,Button.OnPress onPress) {
            super(x,y,width,20,label,onPress,DEFAULT_NARRATION);
            this.label=label;
            widthAtLayout=width;
            lineHeight=dev.hudinfo.theme.NativeTypography.lineHeight(font);
        }
        void prepare(Role role) {
            if(role!=Role.ROW || getHeight()<2*lineHeight+2)return;
            int available=widthAtLayout-8;
            var wrapped=font.split(label,available);
            if(wrapped.size()>1 && wrapped.size()*lineHeight+2<=getHeight() &&
                wrapped.stream().noneMatch(line->font.width(line)>available))lines=wrapped;
        }
        @Override protected void extractContents(GuiGraphicsExtractor g,int mx,int my,float delta) {
            if(lines.isEmpty()||label!=getMessage()||getWidth()!=widthAtLayout||lines.size()*lineHeight+2>getHeight()
                    ||!isActive()||getAlpha()!=1) {
                super.extractContents(g,mx,my,delta);
                return;
            }
            extractDefaultSprite(g);
            int y=getY()+(getHeight()-lines.size()*lineHeight)/2;
            for(var line:lines){
                g.text(font,line,getX()+(getWidth()-font.width(line))/2,y,0xFFFFFFFF,true);
                y+=lineHeight;
            }
        }
    }

    Button treeAction(int x,int y,int side,int height,Icon icon,String glyph,Component label,Button.OnPress press) {
        Button action;
        if (nativeControls) {
            action=Button.builder(Component.literal(glyph),press).bounds(x,y,side,height)
                .createNarration(unused->Component.translatable("gui.narrate.button",label)).build();
        } else {
            action=new StyledButton(x,y,side,Component.empty(),press);
            action.setHeight(height);
            iconOnly(action,icon,label);
            mark(action,Role.ROW,false);
        }
        action.setTooltip(net.minecraft.client.gui.components.Tooltip.create(label));
        return action;
    }

    static void mark(Button button, Role role, boolean selected) {
        if(button instanceof StudioChrome.WrappedRow row)row.prepare(role);
        if (button instanceof StudioChrome.StyledButton styled) {
            styled.role = role;
            styled.selected = selected;
        }
    }

    static void iconOnly(Button button,Icon icon,Component narration){if(button instanceof StudioChrome.StyledButton styled){styled.icon=icon;styled.narrationLabel=narration;button.setMessage(Component.empty());}}
    static void value(Button button,String value){value(button,value,button.getMessage());}
    static void value(Button button,String value,Component fullLabel){if(button instanceof StudioChrome.StyledButton styled)styled.narrationLabel=fullLabel;button.setMessage(Component.literal(value));}
    static void indicatorSample(Button button,String mode,HudConfig draft){
        if(button instanceof StudioChrome.StyledButton b){
            var theme=new com.google.gson.JsonObject();theme.addProperty("mode",mode);theme.addProperty("showText",true);theme.addProperty("padding",2);theme.addProperty("textScale",.8);
            var layout=new com.google.gson.JsonObject();layout.addProperty("width",mode.equals("VERTICAL")?16:mode.equals("CIRCULAR")?34:100);layout.addProperty("height",mode.equals("VERTICAL")||mode.equals("CIRCULAR")?34:10);
            b.sampleIcon=new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.APPLE);b.sampleMode=mode;b.sampleStyle=draft.theme==ThemeId.VANILLA?ThemeStyle.vanilla():draft.theme==ThemeId.MODERN?ThemeStyle.modern():draft.customStyle;
            b.samplePlan=dev.hudinfo.studio.IndicatorPlan.prepare(dev.hudinfo.studio.IndicatorStyle.read(theme,null,layout,null),b.sampleFont(),Component.literal("18 / 20"),Math.max(24,button.getWidth()-12),72,true);
            b.setTooltip(net.minecraft.client.gui.components.Tooltip.create(mode.equals("LEGACY")?Component.translatable("hudinfo.studio.style_original_help"):Component.translatable("hudinfo.studio.style_sample_help")));
        }
    }
    Button catalogButton(int x,int y,int w,Component label,Button.OnPress press){
        return new StyledButton(x,y,w,label,press);
    }
    static void catalog(Button button,Component origin,dev.hudinfo.theme.InterfacePalette palette){
        if(button instanceof StudioChrome.StyledButton b){
            b.catalogSource=origin;b.palette=palette;
            b.narrationLabel=b.getMessage().copy().append(" · ").append(origin);
        }
    }
    static void palette(Button button,dev.hudinfo.theme.InterfacePalette palette){if(button instanceof StudioChrome.StyledButton b)b.palette=palette;}
    static void item(Button button,net.minecraft.world.item.Item item){if(net.minecraft.client.Minecraft.getInstance().level==null)return;if(button instanceof StudioChrome.StyledButton b){b.itemIcon=new net.minecraft.world.item.ItemStack(item);b.icon=null;}}
    static void icon(Button button, Icon icon) {
        if (button instanceof StudioChrome.StyledButton styled) styled.icon = icon;
    }

    EditBox input(int x, int y, int width, Component label) {
        return input(x, y, width, label, null);
    }

    EditBox input(int x, int y, int width, Component label, java.util.function.Consumer<EditBox> finish) {
        return new StudioInput(x, y, width, label, finish);
    }

    /** Keep focus, cursor, selection and editing in the native EditBox. */
    private final class StudioInput extends EditBox {
        private final java.util.function.Consumer<EditBox> finish;
        private final boolean styled;
        private net.minecraft.client.gui.components.Tooltip help;
        private Component problem;

        StudioInput(int x, int y, int width, Component label, java.util.function.Consumer<EditBox> finish) {
            super(StudioChrome.this.font, x, y, width, 20, label);
            this.finish = finish;
            styled = !nativeControls || finish != null;
            if (styled) {
                setBordered(false);
                setTextColor(text);
                setTextShadow(false);
            }
        }

        @Override public void setHint(Component hint) {
            super.setHint(styled && hint != null ? hint.copy().withStyle(style -> style.withColor(muted).withoutShadow()) : hint);
        }
        @Override public void setTooltip(net.minecraft.client.gui.components.Tooltip tooltip) {
            help = tooltip;
            if (problem == null) super.setTooltip(tooltip);
        }
        void feedback(Component issue) {
            if (issue == null && problem == null) return;
            problem = issue;
            super.setTooltip(issue == null ? help : net.minecraft.client.gui.components.Tooltip.create(issue));
            if (!styled) setTextColor(issue == null ? 0xFFE0E0E0 : 0xFFFF9191);
        }
        @Override public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
            if (finish != null && event.key() == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE) {
                setFocused(false);
                return true;
            }
            if (finish != null && (event.key() == com.mojang.blaze3d.platform.InputConstants.KEY_RETURN
                || event.key() == com.mojang.blaze3d.platform.InputConstants.KEY_NUMPADENTER)) {
                finish.accept(this);
                return true;
            }
            return super.keyPressed(event);
        }
        @Override public void setFocused(boolean focused) {
            boolean finishEdit = !focused && isFocused();
            super.setFocused(focused);
            if (finishEdit && finish != null) finish.accept(this);
        }
        @Override public void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mx, int my, float dt) {
            if (!styled) {
                super.extractWidgetRenderState(graphics, mx, my, dt);
                return;
            }
            int left = getX(), top = getY(), span = getWidth();
            int base = isHovered() ? surface : canvas;
            int ink = NativeSurface.opaqueInk(problem != null ? 0xFFFF7777 : text, base, 4.5);
            setTextColor(ink);
            fill(graphics, left, top, span, 20, base);
            int stroke = NativeSurface.opaqueInk(isFocused() ? accentLight : controlLine, base, 3);
            if (problem != null) {
                // Visible shape as well as colour. The native tooltip carries the reason and narration.
                graphics.outline(left, top, span, 20, ink);
                graphics.fill(left + 2, top + 17, left + span - 2, top + 18, ink);
            } else {
                graphics.fill(left, top + 19, left + span, top + 20, stroke);
                if (isFocused()) graphics.fill(left, top + 18, left + span, top + 19, stroke);
            }
            graphics.pose().pushMatrix();
            try {
                graphics.pose().translate(0, dev.hudinfo.theme.NativeTypography.centeredY(StudioChrome.this.font,0,getHeight()));
                super.extractWidgetRenderState(graphics, mx, my, dt);
            } finally {
                graphics.pose().popMatrix();
            }
        }
    }

    static void feedback(EditBox input, Component issue) {
        if (input instanceof StudioChrome.StudioInput field) field.feedback(issue);
    }

    void slider(GuiGraphicsExtractor graphics, ValueSlider slider, double fraction) {
        int x = slider.getX(), y = slider.getY(), w = slider.getWidth();
        int base = slider.isHovered() && slider.active ? blend(surface, accent, 1, 8) : surface;
        int stroke = NativeSurface.opaqueInk(controlLine, base, 3);
        int focus = NativeSurface.opaqueInk(accentLight, base, 3);
        fill(graphics, x, y, w, 20, base);
        int end = x + 6 + (int) ((w - 12) * fraction);
        int trackY = y + (slider.isCompact() ? 9 : 15);
        // A one-pixel gap separates the handle from either side even when their colours match.
        if (end + 3 < x + w - 6) graphics.fill(end + 3, trackY, x + w - 6, trackY + 2, stroke);
        if (end - 3 > x + 6) graphics.fill(x + 6, trackY, end - 3, trackY + 2,
            slider.active ? NativeSurface.opaqueInk(accent, base, 3) : stroke);
        fill(graphics, end - 2, trackY - 2, 4, 6, slider.active ? focus : muted);
        if (slider.isFocused()) graphics.outline(x, y, w, 20, focus);
        if (!slider.isCompact()) {
            String label = font.plainSubstrByWidth(slider.getMessage().getString(), w - 12);
            graphics.text(font, label, x + 6, y + 3, NativeSurface.opaqueInk(slider.active ? text : muted, base, 4.5), false);
        }
    }

    private static int blend(int first, int second, int amount, int total) {
        int r = ((first >> 16 & 255) * (total - amount) + (second >> 16 & 255) * amount) / total;
        int g = ((first >> 8 & 255) * (total - amount) + (second >> 8 & 255) * amount) / total;
        int b = ((first & 255) * (total - amount) + (second & 255) * amount) / total;
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    int headerBottom(int width){return 44;}
    void workspace(GuiGraphicsExtractor g,int width,int height,int x,int y,int w,int h) {
        g.fill(0,0,width,y,background);g.fill(0,y+h,width,height,background);
        g.fill(0,y,x,y+h,background);g.fill(x+w,y,width,y+h,background);
        g.fill(0,headerBottom(width),width,headerBottom(width)+1,line);
        fill(g,4,height-30,width-8,27,surface);
    }
    void workspace(GuiGraphicsExtractor g, int width, int height) {
        g.fill(0, 0, width, height, background);
        // Bounded accent wash; no blur, extra graphics runtime or moving hit regions.
        for (int band = 0; band < 6; band++)
            g.fill(0, band * 8, width, band * 8 + 8, blend(surface, background, band, 6));
        g.fill(0, headerBottom(width), width, headerBottom(width)+1, line);
        fill(g, 4, height - 30, width - 8, 27, surface);
        g.fill(12, height - 30, width - 12, height - 29, line);
    }

    /** Interruptible tonal transition only: controls and hit geometry never move independently. */
    void transition(GuiGraphicsExtractor g,int x,int y,int w,int h,long started){
        if(reducedMotion)return;double remaining=1-(System.nanoTime()-started)/160_000_000.;
        if(remaining<=0||remaining>1)return;int alpha=(int)(26*remaining*remaining);if(alpha==0)return;
        g.fill(x,y,x+w,y+h,(alpha<<24)|(accent&0xFFFFFF));
    }
    void panel(GuiGraphicsExtractor g,int x,int y,int w,int h){dev.hudinfo.theme.NativeSurface.panel(g,x,y,w,h,surface,blend(surface,line,1,3),0,true);}
    private static void fill(GuiGraphicsExtractor g,int x,int y,int w,int h,int color){dev.hudinfo.theme.NativeSurface.rounded(g,x,y,w,h,color);}
    private static void drawIcon(GuiGraphicsExtractor g, Icon icon, int x, int y, int color) {
        switch (icon) {
            case EXPAND,COLLAPSE -> {g.fill(x+1,y+4,x+9,y+6,color);if(icon==Icon.EXPAND)g.fill(x+4,y+1,x+6,y+9,color);}
            case ZOOM_IN,ZOOM_OUT -> {g.outline(x,y,7,7,color);g.fill(x+2,y+3,x+5,y+4,color);if(icon==Icon.ZOOM_IN)g.fill(x+3,y+2,x+4,y+5,color);g.fill(x+6,y+6,x+8,y+8,color);g.fill(x+8,y+8,x+10,y+10,color);}
            case FIT -> {for(int dx:new int[]{0,7})for(int dy:new int[]{0,7}){g.fill(x+dx,y+dy,x+dx+3,y+dy+1,color);g.fill(x+dx+(dx==0?0:2),y+dy,x+dx+(dx==0?1:3),y+dy+3,color);}}
            case FOCUS -> {g.outline(x+2,y+2,6,6,color);g.fill(x+4,y,x+6,y+3,color);g.fill(x+4,y+7,x+6,y+10,color);g.fill(x,y+4,x+3,y+6,color);g.fill(x+7,y+4,x+10,y+6,color);}
            case ALL -> {g.outline(x,y,8,6,color);g.fill(x+2,y+7,x+10,y+8,color);g.fill(x+9,y+2,x+10,y+8,color);}
            case BACKDROP -> {g.outline(x,y+1,10,8,color);g.fill(x+2,y+3,x+4,y+5,color);for(int i=0;i<4;i++)g.fill(x+3+i,y+7-i,x+4+i,y+8-i,color);}
            case MOTION -> {for(int row=0;row<9;row++)g.fill(x+2,y+row,x+3+4-Math.abs(4-row),y+row+1,color);}

            case EYE,HIDDEN -> {g.outline(x,y+2,10,6,color);if(icon==Icon.EYE)g.fill(x+4,y+3,x+6,y+7,color);else for(int i=0;i<10;i++)g.fill(x+i,y+9-i,x+i+1,y+10-i,color);}

            case HEART -> {g.fill(x+1,y+1,x+4,y+4,color);g.fill(x+6,y+1,x+9,y+4,color);g.fill(x,y+3,x+10,y+6,color);g.fill(x+2,y+6,x+8,y+8,color);g.fill(x+4,y+8,x+6,y+10,color);}
            case ARMOR -> {g.outline(x,y+1,10,6,color);g.fill(x+3,y,x+7,y+10,color);}
            case FOOD -> {g.fill(x+4,y,x+10,y+5,color);g.fill(x+1,y+5,x+6,y+8,color);g.fill(x,y+8,x+3,y+10,color);}
            case AIR -> {g.outline(x+1,y+1,8,8,color);g.fill(x+3,y+3,x+5,y+5,color);}
            case XP -> {g.fill(x+4,y,x+6,y+10,color);g.fill(x,y+4,x+10,y+6,color);}
            case EFFECT -> {g.outline(x+3,y,4,4,color);g.outline(x,y+4,10,6,color);}

            case HUD -> {
                g.outline(x + 1, y + 1, 8, 8, color);
                g.fill(x + 4, y, x + 6, y + 10, color);
                g.fill(x, y + 4, x + 10, y + 6, color);
            }
            case INVENTORY -> {
                g.outline(x, y, 10, 10, color);
                g.fill(x + 4, y + 1, x + 5, y + 9, color);
                g.fill(x + 1, y + 4, x + 9, y + 5, color);
            }
            case CONTAINERS -> {
                g.outline(x, y + 1, 10, 8, color);
                g.fill(x + 1, y + 4, x + 9, y + 5, color);
                g.fill(x + 4, y + 5, x + 6, y + 7, color);
            }
            case INFORMATION -> {
                g.outline(x, y, 10, 10, color);
                g.fill(x + 4, y + 2, x + 6, y + 3, color);
                g.fill(x + 4, y + 4, x + 6, y + 8, color);
            }
            case THEMES -> {
                g.outline(x + 1, y + 1, 8, 8, color);
                g.fill(x + 2, y + 2, x + 5, y + 8, color);
            }
            case PROFILES -> {
                g.outline(x + 3, y, 4, 4, color);
                g.outline(x + 1, y + 5, 8, 5, color);
            }
            case SETTINGS -> {
                g.outline(x + 2, y + 2, 6, 6, color);
                g.fill(x + 4, y, x + 6, y + 2, color);
                g.fill(x + 4, y + 8, x + 6, y + 10, color);
                g.fill(x, y + 4, x + 2, y + 6, color);
                g.fill(x + 8, y + 4, x + 10, y + 6, color);
            }
            case CROP -> {g.fill(x+4,y+1,x+5,y+10,color);for(int i=0;i<3;i++){g.fill(x+1,y+i*3,x+4,y+i*3+2,color);g.fill(x+5,y+i*3+1,x+8,y+i*3+3,color);}}
            case BLOCK -> {g.outline(x+1,y+1,8,8,color);g.fill(x+4,y+2,x+5,y+9,color);g.fill(x+2,y+3,x+9,y+4,color);}
            case ENTITY -> {g.outline(x+3,y,4,4,color);g.fill(x+2,y+5,x+8,y+8,color);g.fill(x+1,y+8,x+4,y+10,color);g.fill(x+6,y+8,x+9,y+10,color);}
            case CHAT -> {g.outline(x,y,10,7,color);g.fill(x+1,y+7,x+3,y+9,color);g.fill(x+2,y+2,x+8,y+3,color);g.fill(x+2,y+4,x+6,y+5,color);}
            case POINTER -> {for(int i=0;i<7;i++)g.fill(x+2,y+i,x+3+i/2,y+i+1,color);g.fill(x+5,y+6,x+7,y+10,color);}
            case MENU -> {g.outline(x,y,10,10,color);for(int i=0;i<3;i++)g.fill(x+2,y+2+i*3,x+8,y+3+i*3,color);}
            case CLOCK -> {g.outline(x+1,y+1,8,8,color);g.fill(x+4,y+2,x+5,y+6,color);g.fill(x+5,y+5,x+8,y+6,color);}
            case SHIELD -> {g.outline(x+1,y,8,7,color);g.fill(x+2,y+7,x+8,y+8,color);g.fill(x+4,y+8,x+6,y+10,color);}
            case COMPONENT -> g.outline(x + 2, y + 2, 6, 6, color);
            case ACTIVE -> g.fill(x + 2, y + 2, x + 8, y + 8, color);
            case RESET -> {
                g.outline(x+1, y+1, 8, 8, color);
                g.fill(x+1, y, x+4, y+3, color);
            }
            case INHERIT -> {
                g.fill(x+4, y+3, x+6, y+9, color);
                g.fill(x+2, y+3, x+8, y+5, color);
                g.fill(x+4, y+1, x+6, y+3, color);
            }
        }
    }

    private final class StyledButton extends Button {
        private Component narrationLabel;
        @Override protected net.minecraft.network.chat.MutableComponent createNarrationMessage(){
            if(role==Role.STATUS)return (narrationLabel==null?getMessage():narrationLabel).copy();
            return narrationLabel==null?super.createNarrationMessage():Component.translatable("gui.narrate.button",narrationLabel);
        }
        @Override public void updateWidgetNarration(net.minecraft.client.gui.narration.NarrationElementOutput output){
            if(role==Role.STATUS){output.add(net.minecraft.client.gui.narration.NarratedElementType.TITLE,createNarrationMessage());return;}
            super.updateWidgetNarration(output);
        }
        private Role role;
        private boolean selected;
        private Icon icon;
        private dev.hudinfo.theme.InterfacePalette palette;
        private Component catalogSource;
        private String sampleMode;
        private dev.hudinfo.studio.IndicatorPlan samplePlan;
        private ThemeStyle sampleStyle;
        private net.minecraft.world.item.ItemStack sampleIcon;
        private Font sampleFont(){return font;}
        private net.minecraft.world.item.ItemStack itemIcon;
        private long hoverTime;
        private float hoverAmount;

        private Component measuredLabel;
        private int measuredWidth;
        private java.util.List<net.minecraft.util.FormattedCharSequence> wrappedLabel;

        private java.util.List<net.minecraft.util.FormattedCharSequence> wrappedLabel(int width) {
            if (measuredLabel != getMessage() || measuredWidth != width) {
                measuredLabel = getMessage();
                measuredWidth = width;
                wrappedLabel = font.split(measuredLabel, width);
            }
            return wrappedLabel;
        }

        StyledButton(int x, int y, int width, Component caption, OnPress press) {
            super(x, y, width, 20, caption, press, DEFAULT_NARRATION);
            String key = caption.getContents() instanceof TranslatableContents label ? label.getKey() : "";
            role = switch (key) {
                case "hudinfo.save", "hudinfo.draft.apply" -> Role.PRIMARY;
                case "hudinfo.draft.discard", "hudinfo.draft.open_current" -> Role.WARNING;
                default -> caption.getStyle().getColor() != null ? Role.SWATCH : Role.ACTION;
            };
        }

        @Override protected void extractContents(GuiGraphicsExtractor graphics, int mx, int my, float delta) {
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            boolean hover = active && isHovered();
            boolean row = role == Role.ROW;
            boolean emphasized = active && role == Role.PRIMARY;
            int base = emphasized ? accent : selected ? blend(surface, accent, 2, 7)
                : role == Role.WARNING ? blend(surface, warning, 1, 7) : surface;
            long now = System.nanoTime();
            float target = hover || isFocused() ? 1 : 0;
            float step = reducedMotion || hoverTime == 0 ? 1 : Math.min(1, (now - hoverTime) / 120_000_000f);
            hoverTime = now;
            hoverAmount += (target - hoverAmount) * step;
            base = blend(base, accentLight, Math.round(hoverAmount * 20), emphasized ? 100 : 160);
            if (!active) base = blend(background, surface, 1, 2);
            if(role==Role.STATUS){graphics.fill(x,y,x+2,y+h,line);}
            if (role!=Role.STATUS && (!row || hover || selected || isFocused())) {
                int border = !active ? blend(base,line,1,3) : emphasized ? accent
                    : NativeSurface.opaqueInk(selected ? accent : controlLine, base, 3);
                // Navigation reads as a tonal strip; primary actions keep the raised material.
                if(role==Role.TAB||row){
                    if(selected||hover||isFocused())graphics.fill(x+1,y+1,x+w-1,y+h-1,base);
                }else if(role==Role.SELECT||role==Role.TOGGLE){
                    graphics.fill(x+1,y+1,x+w-1,y+h-1,base);
                    graphics.fill(x+3,y+h-1,x+w-3,y+h,border);
                }else NativeSurface.textButton(graphics,x,y,w,h,base,border,emphasized);
            }
            if (selected && (row || role == Role.TAB)) {
                int marker = NativeSurface.opaqueInk(accent, base, 3);
                if (row) graphics.fill(x, y + 3, x + 2, y + h - 3, marker);
                else graphics.fill(x + 3, y + h - 2, x + w - 3, y + h - 1, marker);
            }
            if (isFocused()) {
                int focus = NativeSurface.opaqueInk(emphasized ? primaryInk : accentLight, base, 3);
                if (emphasized && w > 6 && h > 6) {
                    graphics.outline(x, y, w, h, NativeSurface.opaqueInk(accent, surface, 3));
                    graphics.outline(x + 1, y + 1, w - 2, h - 2, focus);
                } else {
                    graphics.outline(x, y, w, h, focus);
                    graphics.fill(x + 5, y + h - 2, x + w - 5, y + h - 1, focus);
                }
            }
            int color = NativeSurface.opaqueInk(!active ? muted : emphasized ? primaryInk
                : role == Role.WARNING ? warning : text, base, 4.5);

            if(catalogSource!=null){
                int start=x+7;
                if(palette!=null){
                    fill(graphics,start,y+4,17,h-8,argb(palette.background()));
                    fill(graphics,start+2,y+6,13,h-12,argb(palette.surface()));
                    fill(graphics,start+4,y+9,9,2,argb(palette.text()));
                    fill(graphics,start+4,y+h-11,7,3,argb(palette.accent()));
                    start+=22;
                }else if(icon!=null){drawIcon(graphics,icon,start,y+(h-10)/2,accentLight);start+=16;}
                int available=Math.max(1,x+w-start-5);
                int lh=dev.hudinfo.theme.NativeTypography.lineHeight(font);
                int lineY=y+Math.max(1,(h-lh*2)/2);
                String title=getMessage().getString();
                String source=catalogSource.getString();
                if(font.width(title)>available)title=font.plainSubstrByWidth(title,Math.max(0,available-font.width("…")))+"…";
                if(font.width(source)>available)source=font.plainSubstrByWidth(source,Math.max(0,available-font.width("…")))+"…";
                graphics.text(font,title,start,lineY,color,false);
                if(lineY+lh*2<=y+h)graphics.text(font,source,start,lineY+lh,NativeSurface.opaqueInk(selected?accentLight:muted,base,4.5),false);
                return;
            }
            if(samplePlan!=null){
                var lines=wrappedLabel(Math.max(1,w-10));int lh=dev.hudinfo.theme.NativeTypography.lineHeight(font);
                for(int i=0;i<Math.min(2,lines.size());i++)graphics.text(font,lines.get(i),x+(w-font.width(lines.get(i)))/2,y+5+i*lh,color,false);
                if(!sampleMode.equals("LEGACY")){float fit=Math.min(1,44f/Math.max(1,samplePlan.height));graphics.pose().pushMatrix();try{graphics.pose().translate(x+(w-samplePlan.width*fit)/2,y+25).scale(fit);samplePlan.draw(new dev.hudinfo.theme.HudPainter(graphics,font,sampleStyle,1),0,0,.9,0,(p,ix,iy)->p.item(sampleIcon,ix,iy));}finally{graphics.pose().popMatrix();}}
                else graphics.text(font,Component.translatable("hudinfo.studio.style_original"),x+7,y+39,NativeSurface.opaqueInk(muted,base,4.5),false);
                return;
            }
            if(palette!=null){
                int bx=x+6,by=y+5,bw=w-12,bh=24;
                fill(graphics,bx,by,bw,bh,argb(palette.background()));
                fill(graphics,bx+3,by+3,Math.max(1,bw-6),bh-6,argb(palette.surface()));
                graphics.fill(bx+6,by+6,bx+Math.max(8,bw/2),by+8,argb(palette.text()));
                graphics.fill(bx+6,by+11,bx+Math.max(9,bw-8),by+12,argb(palette.muted()));
                graphics.fill(bx+6,by+16,bx+Math.max(9,(bw-8)*2/3),by+19,argb(palette.accent()));
                var lines=wrappedLabel(Math.max(1,w-8));int lh=dev.hudinfo.theme.NativeTypography.lineHeight(font);
                if(lines.size()*lh<=h-30)for(int i=0;i<lines.size();i++)graphics.text(font,lines.get(i),x+(w-font.width(lines.get(i)))/2,y+30+i*lh,color,false);
                return;
            }
            if (role == Role.SWATCH && getMessage().getStyle().getColor() != null) {
                fill(graphics, x + w / 2 - 5, y + 5, 10, 10, getMessage().getStyle().getColor().getValue() | 0xFF000000);
                return;
            }
            int suffix = role == Role.TOGGLE ? 25 : role == Role.SELECT ? 12 : role == Role.STATUS ? 8 : 0;
            String full = getMessage().getString();
            int iconSpace = icon == null && itemIcon == null ? 0 : 16;
            int available = Math.max(1, w - (role == Role.TAB ? 4 : 12) - suffix - iconSpace);
            if(full.isEmpty()&&icon!=null){drawIcon(graphics,icon,x+(w-10)/2,y+(h-10)/2,color);return;}
            if (icon == Icon.RESET || icon == Icon.INHERIT || icon==Icon.EYE || icon==Icon.HIDDEN) {
                drawIcon(graphics, icon, x + (w-10)/2, y + (h-10)/2, color);
                return;
            }
            if(itemIcon!=null){graphics.pose().pushMatrix();try{graphics.pose().translate(x+5,y+(h-12)/2).scale(.75f);graphics.item(itemIcon,0,0);}finally{graphics.pose().popMatrix();}}
            if (icon != null) drawIcon(graphics, icon, x + 6, y + (h - 10) / 2, color);
            if (font.width(full) <= available) {
                int labelX = row || suffix != 0 || iconSpace != 0 ? x + 7 + iconSpace : x + (w - font.width(full)) / 2;
                graphics.text(font, full, labelX, dev.hudinfo.theme.NativeTypography.centeredY(font,y,h), color, false);
            } else {
                var lines = wrappedLabel(available);
                int labelX = x + (role == Role.TAB ? 2 : 6) + iconSpace;
                if (lines.size() >= 2 && h >= dev.hudinfo.theme.NativeTypography.lineHeight(font)*lines.size()+2 && lines.stream().noneMatch(line -> font.width(line)>available)) {
                    for(int i=0;i<lines.size();i++)graphics.text(font,lines.get(i),labelX,y+(h-dev.hudinfo.theme.NativeTypography.lineHeight(font)*lines.size())/2+i*dev.hudinfo.theme.NativeTypography.lineHeight(font),color,false);
                } else {
                    String label = font.plainSubstrByWidth(full, Math.max(0, available - font.width("…"))) + "…";
                    graphics.text(font, label, labelX, dev.hudinfo.theme.NativeTypography.centeredY(font,y,h), color, false);
                }
            }
            if (role == Role.TOGGLE) {
                int track = x + w - 23;
                int rail = NativeSurface.opaqueInk(selected ? accent : controlLine, base, 3);
                fill(graphics, track, y + 6, 17, 8, rail);
                fill(graphics, track + (selected ? 10 : 2), y + 7, 5, 6,
                    NativeSurface.opaqueInk(selected ? primaryInk : text, rail, 3));
            } else if (role == Role.SELECT) {
                graphics.text(font, "⌄", x + w - 11, y + 5, NativeSurface.opaqueInk(accentLight,base,3), false);
            }
        }
    }
}
