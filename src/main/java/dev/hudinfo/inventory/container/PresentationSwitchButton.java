package dev.hudinfo.inventory.container;
import dev.hudinfo.theme.*;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.client.gui.components.Tooltip;
import dev.hudinfo.inventory.preview.PreviewLayout.Rect;
import dev.hudinfo.inventory.container.ContainerPresentationController.Mode;

/** Native focus/tooltip/callback lifecycle, painted by the existing HUDInfo theme renderer. */
public final class PresentationSwitchButton extends Button {
    private final Supplier<ThemeStyle> style;
    private Mode shown, target, requested;
    private boolean compactFallback;
    private dev.hudinfo.ui.StudioTooltipPositioner tip;private int tipWidth=-1,tipHeight=-1;
    public static net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner tooltipPositioner(net.minecraft.client.gui.screens.Screen s,net.minecraft.client.gui.navigation.ScreenRectangle bounds){for(var child:s.children())if(child instanceof PresentationSwitchButton b&&b.visible&&bounds.left()==b.getX()&&bounds.top()==b.getY())return b.positioner(s,bounds);return null;}
    private dev.hudinfo.ui.StudioTooltipPositioner positioner(net.minecraft.client.gui.screens.Screen s,net.minecraft.client.gui.navigation.ScreenRectangle bounds){if(tip==null||tipWidth!=s.width||tipHeight!=s.height){var obstacles=new java.util.ArrayList<net.minecraft.client.gui.navigation.ScreenRectangle>();if(s instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> c){var a=(dev.hudinfo.mixin.InventoryScreenAccess)c;var container=ContainerScreenAdapter.get(s);for(var slot:c.getMenu().slots){var cell=container==null?null:container.cell(slot);obstacles.add(cell==null?new net.minecraft.client.gui.navigation.ScreenRectangle(a.hudinfo$left()+slot.x-1,a.hudinfo$top()+slot.y-1,18,18):new net.minecraft.client.gui.navigation.ScreenRectangle(cell.x(),cell.y(),cell.size(),cell.size()));}}for(var child:s.children())if(child instanceof net.minecraft.client.gui.components.AbstractWidget w&&w.visible)obstacles.add(new net.minecraft.client.gui.navigation.ScreenRectangle(w.getX(),w.getY(),w.getWidth(),w.getHeight()));for(var r:dev.hudinfo.recipe.RecipeViewer.reservedAreas())obstacles.add(new net.minecraft.client.gui.navigation.ScreenRectangle(r.x(),r.y(),r.width(),r.height()));tip=new dev.hudinfo.ui.StudioTooltipPositioner(bounds,java.util.List.copyOf(obstacles));tipWidth=s.width;tipHeight=s.height;}return tip;}
    private String unavailable, extendedProblem, customProblem;
    private boolean alternate,temporary;private long resourceEpoch=Long.MIN_VALUE;

    // UI thread only. A single set of widths, independent of the current screen and menu.
    // Language switches replace the dictionary. Font reloads may update providers in place.
    private static Labels measured;
    private static final class Labels {
        final java.lang.ref.WeakReference<net.minecraft.client.gui.Font> font;
        final java.lang.ref.WeakReference<net.minecraft.locale.Language> language;
        final long revision;
        final int[] widths;
        final int maximum;
        Labels(net.minecraft.client.gui.Font font, net.minecraft.locale.Language language, long revision) {
            this.font = new java.lang.ref.WeakReference<>(font);
            this.language = new java.lang.ref.WeakReference<>(language);
            this.revision = revision;
            var modes = Mode.values();
            widths = new int[modes.length];
            int max = 0;
            for (Mode mode : modes) {
                var key = "hudinfo.presentation.mode." + mode.name().toLowerCase(java.util.Locale.ROOT);
                int width = font.width(Component.translatable(key)) + 28;
                widths[mode.ordinal()] = width;
                max = Math.max(max, width);
            }
            maximum = max;
        }
    }
    private static Labels labels() {
        var font = NativeTypography.font();
        var language = net.minecraft.locale.Language.getInstance();
        var client = dev.hudinfo.HudInfoClient.instance();
        long revision = client == null ? -1 : client.themes().resourceRevision();
        var entry = measured;
        if (entry == null || entry.revision != revision || entry.font.get() != font || entry.language.get() != language) {
            measured = entry = new Labels(font,language,revision);
        }
        return entry;
    }
    public static int labelWidth() { return labels().maximum; }
    static int labelWidth(Mode mode) { return labels().widths[mode.ordinal()]; }

    public void place(Rect box, boolean enabled) {
        visible = box != null;
        active = visible && enabled;
        if (visible) {
            if(getX()!=box.x()||getY()!=box.y()||getWidth()!=box.width()||getHeight()!=box.height())tip=null;
            setPosition(box.x(), box.y());
            setSize(box.width(), box.height());
        }
    }

    public void requested(Mode mode,double scale,Rect bounds){
        int width=bounds==null?0:labelWidth();
        boolean compact=bounds!=null&&(bounds.width()<Math.max(width,(int)Math.round(width*scale))||bounds.height()<Math.max(16,(int)Math.round(20*scale)));
        if(requested!=mode||compactFallback!=compact){requested=mode;compactFallback=compact;resourceEpoch=Long.MIN_VALUE;}
    }
    public void describe(Mode current, Mode next, String failure) {
        describe(current, next, failure, false, "", "");
    }

    public void describe(Mode current, Mode next, String failure, boolean alternateExtended,
                         String extendedFailure, String trueCustomFailure) {describe(current,next,failure,alternateExtended,extendedFailure,trueCustomFailure,false);}
    public void describe(Mode current,Mode next,String failure,boolean alternateExtended,String extendedFailure,String trueCustomFailure,boolean temporary) {
        long nextEpoch=dev.hudinfo.HudInfoClient.instance().inventoryInfo().resourceRevision();
        if (resourceEpoch==nextEpoch&&current == shown && next == target && java.util.Objects.equals(failure, unavailable)
                && alternate == alternateExtended && this.temporary==temporary && java.util.Objects.equals(extendedProblem, extendedFailure)
                && java.util.Objects.equals(customProblem, trueCustomFailure)) return;
        tip=null;resourceEpoch=nextEpoch;shown = current;
        this.temporary=temporary;
        target = next;
        unavailable = failure;
        alternate = alternateExtended;
        extendedProblem = extendedFailure;
        customProblem = trueCustomFailure;
        var currentName = Component.translatable("hudinfo.presentation.mode." + current.name().toLowerCase(java.util.Locale.ROOT));
        var nextName = Component.translatable("hudinfo.presentation.mode." + next.name().toLowerCase(java.util.Locale.ROOT));
        // Keep the familiar V/C action glyph while the tooltip and narration expose both modes.
        setMessage(currentName);
        var hint = failure.isEmpty()
            ? Component.translatable("hudinfo.presentation.mode_change", currentName, nextName)
            : Component.translatable("hudinfo.presentation.mode_unavailable", currentName, nextName,
                Component.translatable("hudinfo.presentation.reason." + failure));
        var explained=new java.util.HashSet<String>();if(!failure.isEmpty())explained.add(failure);
        if (alternateExtended && extendedFailure.isEmpty()) {
            hint.append("\n").append(Component.translatable("hudinfo.presentation.shift_extended"));
        } else if (alternateExtended && !extendedFailure.equals(failure)) {
            hint.append("\n").append(Component.translatable("hudinfo.presentation.alternate_unavailable",
                Component.translatable("hudinfo.presentation.mode.extended"), Component.translatable("hudinfo.presentation.reason." + extendedFailure)));
        }
        if (failure.isEmpty() && next==Mode.TRUE_CUSTOM && !trueCustomFailure.isEmpty() && !(next==Mode.TRUE_CUSTOM && trueCustomFailure.equals(failure))) {
            hint.append("\n").append(explained.contains(trueCustomFailure)||alternateExtended&&extendedFailure.equals(trueCustomFailure)
                ? Component.translatable("hudinfo.presentation.alternate_unavailable_short",Component.translatable("hudinfo.presentation.mode.true_custom"))
                : Component.translatable("hudinfo.presentation.alternate_unavailable",Component.translatable("hudinfo.presentation.mode.true_custom"),Component.translatable("hudinfo.presentation.reason."+trueCustomFailure)));
        }
        if(requested!=null&&requested!=current)hint.append("\n").append(Component.translatable("hudinfo.presentation.requested_effective",Component.translatable("hudinfo.presentation.mode."+requested.name().toLowerCase(java.util.Locale.ROOT)),currentName));
        if(compactFallback)hint.append("\n").append(Component.translatable("hudinfo.presentation.compact_fallback"));
        if(NativeGuiResources.hasRules())hint.append("\n").append(Component.translatable("hudinfo.presentation.resource_scope"));
        if(temporary&&requested!=current)hint.append("\n").append(Component.translatable("hudinfo.gui2.temporary"));
        setTooltip(Tooltip.create(hint));
    }
    public PresentationSwitchButton(Supplier<ThemeStyle> style,OnPress action){super(0,0,24,20,Component.literal("C"),action,DEFAULT_NARRATION);this.style=style;}
    public float contentScale(){return Math.max(1,Math.min(getHeight()/20f,getWidth()/(float)Math.max(1,labelWidth())));}
    @Override public void extractContents(GuiGraphicsExtractor g,int mx,int my,float delta){
        var theme=style.get();
        NativeSurface.button(g,getX(),getY(),getWidth(),getHeight(),theme,1,isHoveredOrFocused(),false,active);
        if(isFocused())g.outline(getX()-1,getY()-1,getWidth()+2,getHeight()+2,0xFFFFFFFF);
        float scale=contentScale();
        var font=dev.hudinfo.theme.NativeTypography.font();
        g.pose().pushMatrix();try{
            g.pose().translate(getX(),getY()+getHeight()/2f).scale(scale);
            NativeGlyph.layers(g,5,-4,ThemeStyle.argb(theme.accent,active?1:.45));
            g.text(font,getMessage(),22,dev.hudinfo.theme.NativeTypography.centeredY(font,-getHeight()/2,getHeight()),ThemeStyle.argb(theme.text,active?1:.75),false);
        }finally{g.pose().popMatrix();}
    }
}
