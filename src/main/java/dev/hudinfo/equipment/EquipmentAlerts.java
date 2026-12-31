package dev.hudinfo.equipment;

import dev.hudinfo.config.EquipmentOptions;
import dev.hudinfo.config.HudConfig;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

/** Local, transient native toasts; no chat/network messages and no extra HUD element. */
public final class EquipmentAlerts {
    private SystemToast.SystemToastId toast = new SystemToast.SystemToastId(3500);
    private SystemToast.SystemToastId retiring;private int duration=3500;private long suppressed;
    public long suppressed(){return suppressed;}public int pendingCount(){return pending.size();}public SystemToast.SystemToastId toastId(){return toast;}
    private record Key(EquipmentSlot slot, ItemStack normalized) {
        @Override public boolean equals(Object other) {
            return other instanceof Key key && slot == key.slot && ItemStack.isSameItemSameComponents(normalized, key.normalized);
        }
        @Override public int hashCode() { return slot.hashCode() * 31 + ItemStack.hashItemAndComponents(normalized); }
    }
    private record Observed(EquipmentSnapshot snapshot, Key key) {}
    private record Notice(Key key, int severity) {}
    private final DurabilityAlertTracker<Key> tracker = new DurabilityAlertTracker<>();
    private final Map<EquipmentSlot, Observed> observed = new EnumMap<>(EquipmentSlot.class);
    private final Map<EquipmentSlot, Notice> pending = new EnumMap<>(EquipmentSlot.class);
    private int cooldown;
    private long notifications;
    private Component lastNotification;
    private Notice shown;
    public long notifications() { return notifications; }
    public Component lastNotification() { return lastNotification; }
    public void clear() { tracker.clear(); observed.clear(); pending.clear(); cooldown = 0; shown = null; }
    public void tick(Minecraft client, HudConfig config, EquipmentInfo equipment) {
        var notice=dev.hudinfo.HudInfoClient.instance().themes().menu(config,"notifications");
        int nextDuration=(int)notice.number("ownDuration");if(nextDuration!=duration){if(retiring==null&&client.gui.toastManager().getToast(SystemToast.class,toast)!=null)retiring=toast;SystemToast.forceHide(client.gui.toastManager(),toast);duration=nextDuration;toast=new SystemToast.SystemToastId(duration);shown=null;}
        if (cooldown > 0) cooldown--;
        var guard=dev.hudinfo.HudInfoClient.instance().themes().menu(config,"inventory_guard");
        boolean guarding=guard.flag("guardEnabled")&&guard.flag("guardAlerts");
        boolean enabled = EquipmentOptions.read(config.module("equipment_info").settings).enableDurabilityAlerts()||guarding;
        if (!enabled) pending.clear();
        for (EquipmentSlot slot : EquipmentInfo.SLOTS) {
            EquipmentSnapshot snapshot = equipment.snapshot(slot);
            if (snapshot == null || snapshot.durability() == null) { observed.remove(slot); pending.remove(slot); continue; }
            Observed old = observed.get(slot);
            Key key;
            if (old == null || !ItemStack.matches(old.snapshot.icon(), snapshot.icon())) {
                ItemStack normalized = snapshot.icon().copy();
                normalized.setCount(1);
                normalized.setDamageValue(0);
                key = new Key(slot, normalized);
            } else key = old.key;
            observed.put(slot, new Observed(snapshot, key));
            String id = slot == EquipmentSlot.MAINHAND ? "equipment_main_hand" : slot == EquipmentSlot.OFFHAND ? "equipment_off_hand" : "equipment_armor";
            EquipmentOptions options = EquipmentOptions.read(config.module(id).settings);
            int low=guarding?(int)Math.min(guard.number("guardWarning"),guard.text("guardUnit").equals("ABSOLUTE")?10000:100):options.lowDurabilityThreshold(),critical=guarding?(int)Math.min(low,guard.number("guardCritical")):options.criticalDurabilityThreshold();
            int severity=guarding?dev.hudinfo.protection.InventoryProtection.severity(snapshot.icon(),guard):snapshot.durability().severity(low,critical);
            // A repair or more permissive threshold can invalidate a displayed warning
            // while preserving the normalized item key. Let the native toast retire.
            if (shown != null && shown.key().equals(key) && severity < shown.severity()) {
                SystemToast.forceHide(client.gui.toastManager(), toast);
                shown = null;
            }
            Notice waiting = pending.get(slot);
            if (waiting != null && (!waiting.key.equals(key) || severity < waiting.severity)) pending.remove(slot);
            int event = guarding&&guard.text("guardUnit").equals("ABSOLUTE")?tracker.observeAbsolute(key,snapshot.durability(),low,critical,enabled):tracker.observe(key,snapshot.durability(),low,critical,enabled);
            if (event > 0) pending.put(slot, new Notice(key, event));
        }
        if (!enabled || shown != null && observed.values().stream().noneMatch(value -> value.key.equals(shown.key()))) {
            SystemToast.forceHide(client.gui.toastManager(), toast);
            shown = null;
        }
        if(retiring!=null&&client.gui.toastManager().getToast(SystemToast.class,retiring)==null)retiring=null;
        if (enabled && retiring==null && cooldown == 0 && !pending.isEmpty() && client.gui.screen() == null && !client.gui.hud.isHidden()) {
            String policy=notice.text("ownPresenter");if(policy.equals("HUD_ONLY")||policy.equals("HUD_FIRST")){int count=pending.size();pending.entrySet().removeIf(e->policy.equals("HUD_ONLY")||hudShows(config,e.getKey()));suppressed+=count-pending.size();if(pending.isEmpty())return;}
            var next = pending.entrySet().stream().max(java.util.Comparator.comparingInt(e -> e.getValue().severity)).orElseThrow();
            var snapshot = equipment.snapshot(next.getKey());
            var title = Component.translatable(next.getValue().severity == 2 ? "hudinfo.alert.title.critical" : "hudinfo.alert.title.low")
                .withColor(next.getValue().severity == 2 ? 0xFF4040 : 0xFFD166);
            var life = snapshot.durability();
            boolean absolute = guarding && guard.text("guardUnit").equals("ABSOLUTE");
            var message = absolute
                ? Component.translatable("hudinfo.alert.absolute", life.remaining(), life.maximum(), snapshot.name())
                : Component.translatable("hudinfo.alert.item", snapshot.name(), life.displayPercent());
            if (pending.size() > 1) message.append(Component.translatable("hudinfo.alert.more", pending.size() - 1));
            var description = Component.literal(client.font.plainSubstrByWidth(message.getString(), Math.max(40, Math.min(220, client.getWindow().getGuiScaledWidth() - 40))));
            lastNotification = title.copy().append(": ").append(description);
            SystemToast.addOrUpdate(client.gui.toastManager(), toast, title, description);
            shown = next.getValue();
            notifications++;
            pending.clear();
            cooldown = (int)notice.number("ownCooldown"); // At most one aggregate notice per four seconds, independent of render FPS.
        }
    }
    private boolean hudShows(HudConfig config,EquipmentSlot slot){String id=slot==EquipmentSlot.MAINHAND?"equipment_main_hand":slot==EquipmentSlot.OFFHAND?"equipment_off_hand":"equipment_armor";var drawn=dev.hudinfo.HudInfoClient.instance().hud().lastDrawn();return drawn.contains(id)&&config.module(id).layout.opacity>.05||drawn.contains("equipment_armor")&&config.module("equipment_armor").layout.opacity>.05&&EquipmentPanelOptions.read(config.module("equipment_armor").settings).allSlots();}
    public void hide(Minecraft client) { SystemToast.forceHide(client.gui.toastManager(), toast);if(retiring!=null)SystemToast.forceHide(client.gui.toastManager(),retiring);retiring=null; }
}
