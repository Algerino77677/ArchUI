package dev.hudinfo.equipment;

import dev.hudinfo.config.EquipmentOptions;
import dev.hudinfo.config.HudConfig;
import dev.hudinfo.hud.HudGeometry.Size;
import dev.hudinfo.hud.HudText;
import dev.hudinfo.module.HudElement;
import dev.hudinfo.studio.IndicatorStyle;
import dev.hudinfo.studio.IndicatorPlan;
import dev.hudinfo.theme.HudPainter;
import dev.hudinfo.theme.ThemeStyle;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.EquipmentSlot;

public final class EquipmentHudElement implements HudElement {
    private boolean offhandOwned;public void offhandOwned(boolean value){if(offhandOwned!=value){offhandOwned=value;measuredRevision=-1;}}
    private IndicatorStyle indicatorStyle=IndicatorStyle.LEGACY;
    private int explicitColors;
    @Override public void configureIndicator(IndicatorStyle next,int colors){if(explicitColors!=colors){explicitColors=colors;measuredRevision=-1;}configureIndicator(next);}
    @Override public void configureIndicator(IndicatorStyle next){if(!next.equals(indicatorStyle)){indicatorStyle=next;measuredRevision=-1;}}
    public enum Part {
        MAIN_HAND("equipment_main_hand", new EquipmentSlot[]{EquipmentSlot.MAINHAND}),
        OFF_HAND("equipment_off_hand", new EquipmentSlot[]{EquipmentSlot.OFFHAND}),
        ARMOR("equipment_armor", new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET});
        public final String id;
        public final EquipmentSlot[] slots;
        Part(String id, EquipmentSlot[] slots) { this.id = id; this.slots = slots; }
    }
    private record Line(FormattedCharSequence text, boolean accent) {}
    private record Row(EquipmentSnapshot snapshot, List<Line> lines, int height, boolean bar,IndicatorPlan indicator) {}
    private final EquipmentInfo equipment;
    private final Part part;
    private EquipmentOptions options = EquipmentOptions.defaults();
    private EquipmentPanelOptions panel=EquipmentPanelOptions.read(null);
    private Object settingsIdentity;
    private long measuredRevision = -1;
    private boolean measuredPreview;
    private ThemeStyle measuredStyle;
    private double measuredTextScale;
    private int measuredPadding;
    private List<Row> rows = List.of();
    private Size size = new Size(1, 1);
    private int lineHeight;
    private int columns = 1;
    private int cellWidth;
    private int measuredScreenWidth;
    private int measuredScreenHeight;
    private int wrapWidth = 200;

    public EquipmentHudElement(EquipmentInfo equipment, Part part) { this.equipment = equipment; this.part = part; }
    @Override public String id() { return part.id; }
    @Override public boolean enabled(HudConfig config) { return disabledReason(config)==null; }
    /** The inspector follows the same ownership decision that gates the live hand card. */
    public String disabledReason(HudConfig config) {
        if (!HudElement.super.enabled(config)) return "disabled";
        if (!config.module("equipment_info").enabled) return "equipment_disabled";
        if (offhandOwned && part==Part.OFF_HAND) return "offhand_owned";
        if (part!=Part.ARMOR) {
            var owner=config.module("equipment_armor");
            if (owner.enabled && owner.layout.opacity>0) {
                var grouping=EquipmentPanelOptions.read(owner.settings);
                if (grouping.layout()!=EquipmentPanelOptions.Layout.LEGACY && grouping.allSlots() && !grouping.duplicates())
                    return "equipment_owned";
            }
        }
        return null;
    }
    @Override public void configure(HudConfig.Module settings, boolean preview) {
        if (settingsIdentity != settings.settings) {
            settingsIdentity = settings.settings;
            var grouping=part==Part.ARMOR?EquipmentPanelOptions.read(settings.settings):EquipmentPanelOptions.read(null);
            if(!grouping.equals(panel)){panel=grouping;measuredRevision=-1;}
            EquipmentOptions next = EquipmentOptions.read(settings.settings);
            if (!next.equals(options)) { options = next; measuredRevision = -1; }
        }
    }
    private EquipmentSlot[] slots(){var result=slotsWithOffhand();return offhandOwned?java.util.Arrays.stream(result).filter(s->s!=EquipmentSlot.OFFHAND).toArray(EquipmentSlot[]::new):result;}
    private EquipmentSlot[] slotsWithOffhand(){return part==Part.ARMOR&&panel.layout()!=EquipmentPanelOptions.Layout.LEGACY?panel.slots():part.slots;}
    private boolean useful(EquipmentSnapshot snapshot) {
        if(panel.layout()!=EquipmentPanelOptions.Layout.LEGACY)return panel.showEmpty()||snapshot!=null&&!snapshot.icon().isEmpty();
        if (snapshot == null || !snapshot.informative()) return false;
        boolean durability = snapshot.durability() != null && (options.showNumbers() || options.showPercentage() || options.showDurabilityBar());
        boolean attributes = options.showAttributes() && (!snapshot.attributes().isEmpty() || snapshot.mining() != null);
        return durability || attributes || options.showEnchantments() && !snapshot.enchantments().isEmpty();
    }
    @Override public boolean visible(Minecraft client) {
        return client.gui.screen()==null && visibleInInventory(client);
    }
    @Override public boolean visibleInStudio(Minecraft client) { return visibleInInventory(client); }
    @Override public boolean visibleInInventory(Minecraft client) {
        if(offhandOwned&&part==Part.OFF_HAND)return false;
        if (!HudElement.super.visible(client)) return false;
        for (EquipmentSlot slot : slots()) if (useful(equipment.snapshot(slot))) return true;
        return false;
    }
    @Override public Double durabilityPercent(){Double minimum=null;for(var slot:slots()){var s=equipment.snapshot(slot);if(s!=null&&s.durability()!=null){double p=s.durability().fraction()*100;minimum=minimum==null?p:Math.min(minimum,p);}}return minimum;}
    @Override public Size measure(Minecraft client, ThemeStyle style, boolean preview) {
        int screenWidth = client.getWindow().getGuiScaledWidth();
        int screenHeight = client.getWindow().getGuiScaledHeight();
        if (measuredRevision == equipment.revision() && measuredPreview == preview && measuredStyle == style
                && measuredPadding == style.padding && measuredTextScale == style.textScale
                && measuredScreenWidth == screenWidth && measuredScreenHeight == screenHeight) return size;
        lineHeight = (int) Math.ceil((dev.hudinfo.theme.NativeTypography.lineHeight(dev.hudinfo.theme.NativeTypography.font()) + 2) * style.textScale);
        List<Row> built = new ArrayList<>();
        int contentWidth = 0;
        int height = style.padding;
        int iconWidth = options.showItemIcon() ? 22 : 0;
        int count = 0;
        for (EquipmentSlot slot : slots()) if (preview || useful(equipment.snapshot(slot))) count++;
        columns=switch(panel.layout()){
            case LEGACY -> part==Part.ARMOR&&count>1?2:1;
            case COLUMN -> 1;
            case ROW -> Math.max(1,count);
            case GRID -> Math.min(Math.max(1,count),panel.columns());
        };
        int bands = Math.max(1, (count + columns - 1) / columns);
        int availableWidth = (int) (screenWidth * (part == Part.ARMOR ? .94 : .46));
        int contentLimit = (availableWidth - style.padding * 2 - (columns - 1) * 8) / columns;
        wrapWidth = Math.clamp((int) ((contentLimit - iconWidth) / style.textScale), 24, 200);
        var otherSlots = part == Part.ARMOR ? new EquipmentSlot[]{EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND} : Part.ARMOR.slots;
        boolean sharedHeight = preview;
        for (var slot : otherSlots) if (equipment.snapshot(slot) != null && equipment.snapshot(slot).informative()) sharedHeight = true;
        int availableHeight = (int) (screenHeight * (!sharedHeight ? .70 : part == Part.ARMOR ? .42 : .33));
        int rowLimit = (availableHeight - style.padding * 2 - bands * 4) / bands;
        for (EquipmentSlot slot : slots()) {
            EquipmentSnapshot snapshot = preview ? equipment.sample(slot) : equipment.snapshot(slot);
            if(!preview&&!useful(snapshot))continue;
            if(snapshot==null) {
                if(!panel.showEmpty())continue;
                snapshot=new EquipmentSnapshot(net.minecraft.world.item.ItemStack.EMPTY,Component.translatable("hudinfo.slot."+slot.getName()),null,List.of(),List.of(),null,List.of());
            }
            List<Line> lines = new ArrayList<>();
            if (preview && snapshot.icon().isEmpty() && options.mode() == EquipmentOptions.Mode.COMPACT)
                add(lines, Component.translatable("hudinfo.equipment.preview"), true, client);
            if (options.mode() == EquipmentOptions.Mode.DETAILED) {
                var name = part == Part.ARMOR ? snapshot.name() : Component.translatable("hudinfo.equipment.named_slot", Component.translatable("hudinfo.slot." + slot.getName()), snapshot.name());
                for (var line : HudText.wrap(dev.hudinfo.theme.NativeTypography.font(), name, wrapWidth, part == Part.ARMOR ? 1 : 2)) lines.add(new Line(line, true));
            }
            Durability durability = snapshot.durability();
            if(panel.layout()!=EquipmentPanelOptions.Layout.LEGACY) {
                if(snapshot.icon().isEmpty())add(lines,Component.translatable("hudinfo.vital.empty"),false,client);
                else if(snapshot.icon().has(net.minecraft.core.component.DataComponents.UNBREAKABLE))
                    add(lines,Component.translatable("hudinfo.vital.unbreakable"),false,client);
                else if(durability==null)add(lines,snapshot.name(),false,client);
                if(snapshot.icon().getCount()>1)add(lines,Component.literal("×"+snapshot.icon().getCount()),false,client);
            }
            if (durability != null && panel.layout()!=EquipmentPanelOptions.Layout.LEGACY) {
                if(panel.format()!=EquipmentPanelOptions.Format.BAR)add(lines,Component.literal(switch(panel.format()){
                    case PERCENT -> durability.displayPercent()+"%";
                    case CURRENT -> Integer.toString(durability.remaining());
                    default -> durability.remaining()+" / "+durability.maximum();}),false,client);
            } else if (durability != null && !indicatorStyle.active()) {
                if (options.showNumbers() && options.showPercentage()) add(lines, Component.translatable("hudinfo.equipment.values", durability.remaining(), durability.maximum(), durability.displayPercent()), false, client);
                else if (options.showNumbers()) add(lines, Component.translatable("hudinfo.equipment.numbers", durability.remaining(), durability.maximum()), false, client);
                else if (options.showPercentage()) add(lines, Component.translatable("hudinfo.equipment.percent", durability.displayPercent()), false, client);
            }
            int essential = lines.size(); // Never cut durability numbers or a wrapped numeric value in half.
            List<Integer> boundaries = new ArrayList<>();
            boundaries.add(essential);
            if (options.showAttributes()) {
                for (Component attribute : part == Part.ARMOR ? snapshot.armorAttributes() : snapshot.attributes()) {
                    add(lines, attribute, false, client); boundaries.add(lines.size());
                }
                if (snapshot.mining() != null) { add(lines, snapshot.mining(), false, client); boundaries.add(lines.size()); }
            }
            if (options.showEnchantments()) for (Component enchantment : EnchantmentInfo.lines(snapshot.enchantments(), options.enchantmentMode() == EquipmentOptions.Mode.DETAILED)) {
                add(lines, enchantment, false, client); boundaries.add(lines.size());
            }
            if (preview && lines.isEmpty()) add(lines, Component.translatable(nameKey()), true, client);
            boolean bar=durability!=null&&(panel.layout()!=EquipmentPanelOptions.Layout.LEGACY
                ?panel.format()==EquipmentPanelOptions.Format.BAR||panel.format()==EquipmentPanelOptions.Format.COMBINED
                :options.showDurabilityBar()&&!indicatorStyle.active());
            IndicatorPlan indicator=panel.layout()==EquipmentPanelOptions.Layout.LEGACY&&durability!=null&&indicatorStyle.active()&&(options.showDurabilityBar()||options.showNumbers()||options.showPercentage())
                ? IndicatorPlan.prepare(indicatorStyle,dev.hudinfo.theme.NativeTypography.font(),Component.translatable("hudinfo.equipment.values",durability.remaining(),durability.maximum(),durability.displayPercent()),Math.max(24,contentLimit-(indicatorStyle.mode()==IndicatorStyle.Mode.ICON_NUMERIC?0:iconWidth)),Math.max(24,rowLimit),options.showItemIcon()):null;
            int lineLimit = Math.max(1, (rowLimit - (bar ? 6 : 0)-(indicator==null?0:indicator.height)) / lineHeight);
            if (lines.size() > lineLimit) {
                int keep = essential;
                for (int boundary : boundaries) if (boundary <= lineLimit - 1) keep = Math.max(keep, boundary);
                if (keep < lines.size()) {
                    lines.subList(keep, lines.size()).clear();
                    lines.add(new Line(HudText.fit(dev.hudinfo.theme.NativeTypography.font(), Component.translatable("hudinfo.equipment.more"), wrapWidth).getVisualOrderText(), false));
                }
            }
            int rowHeight = Math.max(options.showItemIcon() ? 18 : 0, lines.size() * lineHeight + (bar ? 6 : 0)+(indicator==null?0:indicator.height));
            int textWidth = 0;
            for (Line line : lines) textWidth = Math.max(textWidth, (int) Math.ceil(dev.hudinfo.theme.NativeTypography.font().width(line.text) * style.textScale));
            if(indicator!=null)textWidth=Math.max(textWidth,indicator.width);
            int rowIconWidth=indicator!=null&&indicatorStyle.mode()==IndicatorStyle.Mode.ICON_NUMERIC?0:iconWidth;
            contentWidth = Math.max(contentWidth, rowIconWidth + Math.max(bar ? Math.min(80, (int) (wrapWidth * style.textScale)) : 1, textWidth));
            built.add(new Row(snapshot, List.copyOf(lines), rowHeight, bar,indicator));
        }
        rows = List.copyOf(built);
        cellWidth = contentWidth;
        for (int i = 0; i < rows.size(); i += columns) {
            int bandHeight = rows.get(i).height;
            for(int offset=1;offset<columns&&i+offset<rows.size();offset++)bandHeight=Math.max(bandHeight,rows.get(i+offset).height);
            height += bandHeight + 4;
        }
        size = new Size(Math.max(1, contentWidth * columns + (columns - 1) * 8 + style.padding * 2), Math.max(1, height + style.padding));
        measuredRevision = equipment.revision();
        measuredPreview = preview;
        measuredStyle = style;
        measuredPadding = style.padding;
        measuredTextScale = style.textScale;
        measuredScreenWidth = screenWidth;
        measuredScreenHeight = screenHeight;
        return size;
    }
    private void add(List<Line> lines, Component text, boolean accent, Minecraft client) {
        if(!accent&&!indicatorStyle.textColor().equals("AUTO"))
            text=text.copy().withStyle(style->style.withColor(Integer.parseInt(indicatorStyle.textColor(),16)));
        // Wrap using the active resource-pack font. Numbers are not silently truncated or squeezed.
        for (FormattedCharSequence line : dev.hudinfo.theme.NativeTypography.font().split(text, wrapWidth)) {
            var rendered=!accent&&!indicatorStyle.textColor().equals("AUTO")
                ? HudText.withColor(line,Integer.parseInt(indicatorStyle.textColor(),16)) : line;
            lines.add(new Line(rendered,accent));
        }
    }
    /** Only the measured legacy hand row has an unambiguous source and numeric format. */
    public record HandFields(boolean numbers,boolean percent,boolean bar) {
        public static final HandFields NONE=new HandFields(false,false,false);
    }
    public HandFields handFields(boolean textVisible) {
        if(part!=Part.MAIN_HAND||rows.size()!=1||panel.layout()!=EquipmentPanelOptions.Layout.LEGACY)
            return HandFields.NONE;
        var row=rows.getFirst();
        var held=Minecraft.getInstance().player.getMainHandItem();
        var d=row.snapshot().durability();
        if(d==null||!held.isDamageableItem()||d.maximum()!=held.getMaxDamage()
                ||d.remaining()!=held.getMaxDamage()-held.getDamageValue())return HandFields.NONE;
        boolean numeric=textVisible&&!indicatorStyle.active()&&!row.lines().isEmpty();
        return new HandFields(numeric&&options.showNumbers(),numeric&&options.showPercentage(),row.bar());
    }
    @Override public void render(HudPainter painter, boolean preview) {
        measure(Minecraft.getInstance(), painter.style(), preview);
        if (rows.isEmpty()) return;
        painter.card((int) size.width(), (int) size.height(),false);
        int pad = painter.style().padding;
        int y = pad;
        int bandHeight = 0;
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            int cellX = pad + (i % columns) * (cellWidth + 8);
            int x = cellX + (options.showItemIcon() && !(row.indicator!=null&&indicatorStyle.mode()==IndicatorStyle.Mode.ICON_NUMERIC) ? 22 : 0);
            if(i%columns==0){bandHeight=row.height;for(int offset=1;offset<columns&&i+offset<rows.size();offset++)bandHeight=Math.max(bandHeight,rows.get(i+offset).height);}
            if (options.showItemIcon() && !(row.indicator!=null&&indicatorStyle.mode()==IndicatorStyle.Mode.ICON_NUMERIC)) painter.item(row.snapshot.icon(), cellX, y);
            int textY = y;
            for (Line line : row.lines) { painter.text(line.text, x, textY, line.accent); textY += lineHeight; }
            if(row.indicator!=null){var d=row.snapshot.durability();row.indicator.draw(painter,x,textY,d.fraction(),d.severity(options.lowDurabilityThreshold(),options.criticalDurabilityThreshold()),(p,ix,iy)->p.item(row.snapshot.icon(),ix,iy));}
            if (row.bar) {
                var durability = row.snapshot.durability();
                painter.progress(x, y + row.height - 4, cellWidth - (x - cellX), durability.fraction(),panel.layout()==EquipmentPanelOptions.Layout.LEGACY?indicatorStyle.legacyColor(durability.severity(options.lowDurabilityThreshold(),options.criticalDurabilityThreshold()),explicitColors,durability.color(options.lowDurabilityThreshold(),options.criticalDurabilityThreshold()))
                    :durability.severity(options.lowDurabilityThreshold(),options.criticalDurabilityThreshold())==2?indicatorStyle.critical()
                    :durability.severity(options.lowDurabilityThreshold(),options.criticalDurabilityThreshold())==1?indicatorStyle.warning():indicatorStyle.color());
            }
            if (i % columns == columns - 1) y += bandHeight + 4;
        }
    }
    private void clearRows() {
        // Layout rows own snapshots too: release their item components when the world or panel ends.
        rows = List.of();
        size = new Size(1, 1);
        measuredRevision = -1;
    }
    @Override public void onWorldLeave() { clearRows(); }
    @Override public void onDisable(Minecraft client) { clearRows(); }
    @Override public void onResourcesReloaded() { clearRows(); }
}
