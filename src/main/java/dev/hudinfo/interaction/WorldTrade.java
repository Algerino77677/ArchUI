package dev.hudinfo.interaction;

import dev.hudinfo.hud.HudText;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.phys.EntityHitResult;

/** Read-only correlation of native vanilla trade openings. The offers packet has a Menu ID, but no entity ID. */
final class WorldTrade {
    private static final long OPEN_TIMEOUT = TimeUnit.SECONDS.toNanos(5);
    static final long RETENTION = TimeUnit.MINUTES.toNanos(2);
    private static final int MAX_VILLAGERS = 16;
    private static final int MAX_ROWS = 3;
    private static final Snapshot UNAVAILABLE = new Snapshot(-1, 0, List.of(), 0);
    private static final Snapshot EXPIRED = new Snapshot(-1, 0, List.of(), 0);
    private static final Snapshot UNLINKED = new Snapshot(-1, 0, List.of(), 0);
    private static final LinkedHashMap<Identity, Snapshot> snapshots = new LinkedHashMap<>();
    private static WeakReference<ClientLevel> world = new WeakReference<>(null);
    private static WeakReference<ClientPacketListener> connection = new WeakReference<>(null);
    private static WeakReference<MerchantMenu> merchantMenu = new WeakReference<>(null);
    private static Identity merchant;
    private static Intent pending;
    private static boolean initialReceipt;
    private static boolean enabled;

    private WorldTrade() {}

    private record Identity(int entityId, UUID uuid) {
        static Identity of(Entity entity) { return new Identity(entity.getId(), entity.getUUID()); }

        Villager resolve(ClientLevel level) {
            if (level != null && level.getEntity(entityId) instanceof Villager villager
                    && villager.getUUID().equals(uuid) && villager.getType() == EntityTypes.VILLAGER && villager.isAlive())
                return villager;
            return null;
        }
    }

    private record Intent(Identity subject, long started) {}
    record Snapshot(int menuId, long receivedAt, List<Offer> offers, int total) {
        boolean received() { return menuId >= 0; }
        boolean expired() { return this == EXPIRED; }
    }

    private record StackName(int count, Component title) {
        static StackName of(ItemStack stack) { return new StackName(stack.getCount(), stack.getHoverName().copy()); }
        Component label(Minecraft client, int budget) {
            return StationInfo.line("stack", count, HudText.fit(client.font, title, budget));
        }
    }

    private record Offer(StackName price, StackName otherPrice, StackName result, boolean unavailable, int remaining) {
        Component label(Minecraft client, int budget) {
            int itemWidth = Math.max(20, budget / (otherPrice == null ? 3 : 5));
            Component payment = price.label(client, itemWidth);
            if (otherPrice != null) payment = StationInfo.line("trade_and", payment, otherPrice.label(client, itemWidth));
            return StationInfo.line(unavailable ? "trade_out" : "trade_stock", payment, result.label(client, itemWidth), remaining);
        }
    }

    static void enabled(boolean enabled) {
        if (WorldTrade.enabled == enabled) return;
        WorldTrade.enabled = enabled;
        if (!enabled) {
            pending = null;
            clearBinding();
        }
    }

    static void clear() {
        snapshots.clear();
        world.clear();
        connection.clear();
        clearBinding();
        pending = null;
    }

    private static void clearBinding() {
        merchantMenu.clear();
        merchant = null;
        initialReceipt = false;
    }

    private static boolean align(Minecraft client) {
        var listener = client.getConnection();
        if (world.get() != client.level || connection.get() != listener) {
            clear();
            world = new WeakReference<>(client.level);
            connection = new WeakReference<>(listener);
        }
        return client.level != null && client.player != null && listener != null;
    }

    private static boolean vanillaContract(Minecraft client) {
        // Remote servers with an unfamiliar protocol owner can reroute an interaction.
        // Their menu offers remain available in the original GUI.
        return client.isLocalServer() || client.getConnection() != null && "vanilla".equals(client.getConnection().serverBrand());
    }

    static void interaction(Minecraft client, Entity entity) {
        if (!enabled || !align(client)) return;
        long now = System.nanoTime();
        if (pending != null && now - pending.started() >= OPEN_TIMEOUT) pending = null;
        if (client.gui.screen() != null || client.player.containerMenu != client.player.inventoryMenu) {
            pending = null;
            return;
        }
        Identity subject = null;
        if (vanillaContract(client) && entity instanceof Villager villager
                && villager.getType() == EntityTypes.VILLAGER && villager.isAlive() && !villager.isBaby()
                && !villager.isSleeping() && !client.player.isSpectator()
                && !client.player.getMainHandItem().is(Items.VILLAGER_SPAWN_EGG)
                && client.hitResult instanceof EntityHitResult hit && hit.getEntity() == villager
                && client.player.isWithinEntityInteractionRange(villager, 0))
            subject = Identity.of(villager);
        if (pending == null) {
            if (subject != null) pending = new Intent(subject, now);
        } else if (!java.util.Objects.equals(subject, pending.subject())) {
            // A different action may be answered first. Do not transfer either response to the newer target.
            pending = new Intent(null, now);
        }
    }

    static void opened(Minecraft client, int id) {
        if (!enabled || !align(client)) return;
        var intent = pending;
        pending = null;
        clearBinding();
        if (intent == null || intent.subject() == null || System.nanoTime() - intent.started() >= OPEN_TIMEOUT
                || !(client.gui.screen() instanceof MerchantScreen screen) || screen.getClass() != MerchantScreen.class
                || !(client.player.containerMenu instanceof MerchantMenu menu) || menu != screen.getMenu()
                || menu.containerId != id) return;
        var villager = intent.subject().resolve(client.level);
        if (villager == null || !villager.getDisplayName().getString().equals(screen.getTitle().getString())) return;
        merchantMenu = new WeakReference<>(menu);
        merchant = intent.subject();
    }

    static void received(Minecraft client, MerchantMenu menu, MerchantOffers offers) {
        if (!enabled || !align(client) || merchant == null || merchantMenu.get() != menu
                || !(client.gui.screen() instanceof MerchantScreen screen) || screen.getMenu() != menu) return;
        var villager = merchant.resolve(client.level);
        if (villager == null || !initialReceipt && (!menu.showProgressBar() || menu.getTraderLevel() != villager.getVillagerData().level())) {
            clearBinding();
            return;
        }
        initialReceipt = true;
        var rows = new ArrayList<Offer>(Math.min(MAX_ROWS, offers.size()));
        for (int i = 0; i < Math.min(MAX_ROWS, offers.size()); i++) {
            var offer = offers.get(i);
            var second = offer.getCostB();
            rows.add(new Offer(StackName.of(offer.getCostA()), second.isEmpty() ? null : StackName.of(second),
                StackName.of(offer.getResult()), offer.isOutOfStock(), Math.max(0, offer.getMaxUses() - offer.getUses())));
        }
        snapshots.remove(merchant);
        snapshots.put(merchant, new Snapshot(menu.containerId, System.nanoTime(), List.copyOf(rows), offers.size()));
        if (snapshots.size() > MAX_VILLAGERS) snapshots.pollFirstEntry();
    }

    static Snapshot lookup(Minecraft client, Villager villager) {
        return lookup(client, villager, System.nanoTime());
    }

    static Snapshot lookup(Minecraft client, Villager villager, long now) {
        if (!enabled || !align(client)) return UNAVAILABLE;
        if (!vanillaContract(client)) return UNLINKED;
        var id = Identity.of(villager);
        if (id.resolve(client.level) != villager) return UNAVAILABLE;
        var snapshot = snapshots.get(id);
        if (snapshot == null) return UNAVAILABLE;
        return now - snapshot.receivedAt() < RETENTION ? snapshot : EXPIRED;
    }

    static List<Component> rows(Minecraft client, Snapshot snapshot, int budget) {
        if (snapshot == EXPIRED) return List.of(StationInfo.line("world_offers_expired"));
        if (snapshot == UNLINKED) return List.of(StationInfo.line("world_offers_unlinked"));
        if (snapshot == UNAVAILABLE) return List.of(StationInfo.line("world_offers_hint"));
        if (snapshot.total() == 0) return List.of(StationInfo.line("world_offers_last"), StationInfo.line("world_offers_empty"));
        var rows = new ArrayList<Component>();
        rows.add(StationInfo.line("world_offers_last"));
        for (var offer : snapshot.offers()) rows.add(offer.label(client, budget));
        if (snapshot.total() > snapshot.offers().size())
            rows.add(StationInfo.line("world_offers_more", snapshot.total() - snapshot.offers().size()));
        return List.copyOf(rows);
    }
}
