package dev.hudinfo.interaction;

import dev.hudinfo.hud.HudGeometry.Bounds;
import dev.hudinfo.studio.PanelPolicy;
import dev.hudinfo.mixin.InventoryScreenAccess;
import dev.hudinfo.module.InformationField;
import dev.hudinfo.theme.HudPainter;
import dev.hudinfo.theme.ThemeStyle;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.item.ItemStack;

public final class MenuInteraction {
    private static WeakReference<MerchantMenu> synchronizedMerchant = new WeakReference<>(null);
    private static WeakReference<net.minecraft.client.multiplayer.ClientLevel> synchronizedWorld = new WeakReference<>(null);

    // A foreign owner may retain a closed menu; its receipt must not keep an old world alive.
    private record MenuState(WeakReference<net.minecraft.client.multiplayer.ClientLevel> world, int received) {}
    private static final java.util.Map<net.minecraft.world.inventory.AbstractContainerMenu, MenuState> synchronizedState =
        new java.util.WeakHashMap<>();
    private static final int CONTENT = 1;
    private static final int FIRST_FOUR_PROPERTIES = 0b11110;

    private MenuInteraction() {}

    public static void receivedState(Minecraft client, int id, int property) {
        if (client.level == null || client.player == null || property < -1 || property >= 30
                || id == 0 || client.player.containerMenu.containerId != id) return;
        var menu = client.player.containerMenu;
        var prior = synchronizedState.get(menu);
        int old = prior != null && prior.world().get() == client.level ? prior.received() : 0;
        synchronizedState.put(menu, new MenuState(new WeakReference<>(client.level), old | 1 << (property + 1)));
    }

    public static void clear() {
        synchronizedState.clear();StationInfo.clear();
        synchronizedMerchant.clear();
        synchronizedWorld.clear();
        WorldTrade.clear();
    }

    public static boolean propertiesReady(Minecraft client,AbstractContainerScreen<?> screen,int count){
        if(!owns(client,screen)||count<0||count>28)return false;
        var state=synchronizedState.get(screen.getMenu());int need=(1<<(count+1))-1;
        return state!=null&&state.world().get()==client.level&&(state.received()&need)==need;
    }
    public static boolean ready(Minecraft client, AbstractContainerScreen<?> screen) {
        if (!owns(client, screen)) return false;
        var menu = screen.getMenu();
        if (menu instanceof MerchantMenu merchant) return received(client, merchant);
        var state = synchronizedState.get(menu);
        int need = CONTENT;
        if (menu instanceof net.minecraft.world.inventory.AbstractFurnaceMenu
                || menu instanceof net.minecraft.world.inventory.BrewingStandMenu) need |= FIRST_FOUR_PROPERTIES;
        return state != null && state.world().get() == client.level && (state.received() & need) == need;
    }

    public static void nativeInteraction(Minecraft client, Entity entity) {
        WorldTrade.interaction(client, entity);
    }

    public static void opened(Minecraft client, int id) {
        WorldTrade.opened(client, id);
        ContainerKnowledge.opened(id);
    }

    public static void receivedOffers(Minecraft client, int id, MerchantOffers offers) {
        if (client.level != null && client.player != null && client.player.containerMenu instanceof MerchantMenu menu
                && menu.containerId == id) {
            synchronizedMerchant = new WeakReference<>(menu);
            synchronizedWorld = new WeakReference<>(client.level);
            WorldTrade.received(client, menu, offers);
        }
    }

    public static boolean supports(AbstractContainerScreen<?> screen) {
        return StationInfo.matches(screen)||dev.hudinfo.inventory.container.ContainerScreenAdapterRegistry.find(screen).isPresent();
    }

    public static boolean owns(Minecraft client, AbstractContainerScreen<?> screen) {
        return client.level != null && client.player != null && client.gui.screen() == screen
            && client.player.containerMenu == screen.getMenu() && supports(screen);
    }

    public static boolean received(Minecraft client, MerchantMenu menu) {
        return client.level != null && client.player != null
            && client.gui.screen() instanceof AbstractContainerScreen<?> screen
            && screen.getMenu() == menu && owns(client, screen)
            && synchronizedMerchant.get() == menu && synchronizedWorld.get() == client.level;
    }

    public static List<Component> offers(Minecraft client, MerchantMenu menu, String query) {
        if (!received(client, menu)) return List.of();
        String needle = query.strip().toLowerCase(Locale.ROOT);
        var rows = new ArrayList<Component>();
        for (var offer : menu.getOffers()) {
            var costA = offer.getCostA();
            var costB = offer.getCostB();
            var result = offer.getResult();
            if (!needle.isEmpty() && !matches(offer, needle)) continue;
            Component costs = costB.isEmpty() ? stack(costA) : StationInfo.line("trade_and", stack(costA), stack(costB));
            rows.add(StationInfo.line(offer.isOutOfStock() ? "trade_out" : "trade_stock",
                costs, stack(result), Math.max(0, offer.getMaxUses() - offer.getUses())));
        }
        return List.copyOf(rows);
    }

    static boolean matches(net.minecraft.world.item.trading.MerchantOffer offer, String needle) {
        return matches(offer.getResult(),needle)||matches(offer.getCostA(),needle)||matches(offer.getCostB(),needle);
    }

    private static boolean matches(ItemStack stack, String needle) {
        return !stack.isEmpty() && stack.getHoverName().getString().toLowerCase(Locale.ROOT).contains(needle);
    }

    private static Component stack(ItemStack stack) {
        return StationInfo.line("stack", stack.getCount(), stack.getHoverName());
    }

    public static List<Component> rows(Minecraft client, AbstractContainerScreen<?> screen, String query) {
        if (!owns(client, screen)) return List.of();
        if (!(screen.getMenu() instanceof MerchantMenu merchant))
            return ready(client, screen) ? StationInfo.rows(screen.getMenu()) : List.of(StationInfo.line("menu_unavailable"));
        if (!received(client, merchant)) return List.of(StationInfo.line("offers_unavailable"));
        var rows = new ArrayList<Component>();
        if (merchant.showProgressBar()) rows.add(StationInfo.line("villager_level", merchant.getTraderLevel()));
        var offers = offers(client, merchant, query);
        if (offers.isEmpty()) rows.add(StationInfo.line("no_offers"));
        else rows.addAll(offers);
        return List.copyOf(rows);
    }

    public static List<InformationField> fields(Minecraft client, AbstractContainerScreen<?> screen, long epoch, long tick) {
        if (!owns(client, screen)) return List.of();
        var menu = screen.getMenu();
        var subject = new InformationField.Subject(client.level.dimension().identifier(), "menu", menu.getClass().getSimpleName());
        if (!ready(client, screen)) {
            return List.of(new InformationField(menu instanceof MerchantMenu ? "menu.offers" : "menu.state", subject, epoch, menu.containerId, tick, "",
                InformationField.Source.UNKNOWN, InformationField.Availability.UNAVAILABLE, null));
        }
        var fields = new ArrayList<InformationField>();
        var rows = rows(client, screen, "");
        for (int i = 0; i < rows.size(); i++) {
            fields.add(new InformationField("menu.row." + i, subject, epoch, menu.containerId, tick, "",
                InformationField.Source.CLIENT_OBSERVATION, InformationField.Availability.AVAILABLE, rows.get(i).getString()));
        }
        return List.copyOf(fields);
    }

    public static Bounds placement(Minecraft client, AbstractContainerScreen<?> screen, ThemeStyle theme,
                                   GuiGraphicsExtractor graphics, InteractionInfo.Card card, List<Bounds> additional, int above) {
        var size = card.size(client, theme, true);
        var access = (InventoryScreenAccess) screen;
        var nativePanel = new Bounds(access.hudinfo$left(), access.hudinfo$top(), access.hudinfo$width(), access.hudinfo$height(), 1);
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        int left = access.hudinfo$left();
        int top = Math.max(4 + above, access.hudinfo$top());
        var choices = new ArrayList<>(List.of(
            new Bounds(left + access.hudinfo$width() + 6, top, size.width(), size.height(), 1),
            new Bounds(left - size.width() - 6, top, size.width(), size.height(), 1),
            new Bounds(left, access.hudinfo$top() - size.height() - 6, size.width(), size.height(), 1)));
        // Custom presentation may reserve a larger surface than the original native artwork.
        // Keep existing choices first, then try outside that already-known union; never move Slots.
        double minX=nativePanel.x(),maxX=nativePanel.x()+nativePanel.width(),minY=nativePanel.y(),maxY=nativePanel.y()+nativePanel.height();
        for(var other:additional){minX=Math.min(minX,other.x());maxX=Math.max(maxX,other.x()+other.width());minY=Math.min(minY,other.y());maxY=Math.max(maxY,other.y()+other.height());}
        double safeTop=Math.max(4+above,minY);
        choices.add(new Bounds(maxX+6,safeTop,size.width(),size.height(),1));
        choices.add(new Bounds(minX-size.width()-6,safeTop,size.width(),size.height(),1));
        choices.add(new Bounds(Math.max(4,minX),minY-size.height()-6,size.width(),size.height(),1));
        choices.add(new Bounds(Math.max(4,minX),maxY+above+6,size.width(),size.height(),1));
        // If a switch or a pinned preview blocked the top of a rail, try below it.
        // Coordinates remain local to the card, with no changes to the container.
        for (var other : additional) {
            if (other.x() >= left && other.x() + other.width() <= left + access.hudinfo$width()) continue;
            double y = other.y() + other.height() + above + 4;
            if (y < top || y + size.height() > height - 4) continue;
            choices.add(new Bounds(left + access.hudinfo$width() + 6, y, size.width(), size.height(), 1));
            choices.add(new Bounds(left - size.width() - 6, y, size.width(), size.height(), 1));
        }
        for (var box : choices) {
            var occupied = new Bounds(box.x(), box.y() - above, box.width(), box.height() + above, 1);
            if (box.x() >= 4 && box.y() >= 4 + above && box.x() + box.width() <= width - 4
                    && box.y() + box.height() <= height - 4 && !PanelPolicy.overlaps(box, nativePanel)
                    && !PanelPolicy.overlaps(occupied, nativePanel)
                    && additional.stream().noneMatch(other -> PanelPolicy.overlaps(occupied, other))) return box;
        }
        return null;
    }

    public static void draw(Minecraft client, GuiGraphicsExtractor graphics, ThemeStyle style, double opacity,
                            InteractionInfo.Card card, Bounds box) {
        graphics.pose().pushMatrix();
        try {
            graphics.pose().translate((float) box.x(), (float) box.y());
            card.draw(new HudPainter(graphics, dev.hudinfo.theme.NativeTypography.font(), style, opacity), client, true);
        } finally {
            graphics.pose().popMatrix();
        }
    }
}
