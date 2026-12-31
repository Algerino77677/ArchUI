package dev.hudinfo.interaction;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.screens.inventory.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;

import dev.hudinfo.hud.HudGeometry.Bounds;

public final class StationInfo {
        private InteractionInfo.Card card;
    private Bounds placement;
    /** Current foreground only. A hidden station has no reserved card. */
    public Bounds placement() { return placement; }
    private final ArrayList<Bounds> obstacles = new ArrayList<>();
    private int fingerprint;
    private dev.hudinfo.config.ContainerInfoOptions cachedOptions;
    private long lastRevision = Long.MIN_VALUE;
    private dev.hudinfo.config.ContainerInfoOptions lastOptions;
    private long lastSecond;
    private net.minecraft.locale.Language language;

    public static boolean station(AbstractContainerScreen<?> screen) {
        return !(screen.getMenu() instanceof MerchantMenu) && matches(screen);
    }

    /** Read-only foreground for this exact screen. Slots and the recipe book always take precedence. */
    public void render(net.minecraft.client.Minecraft client, AbstractContainerScreen<?> screen,
                       net.minecraft.client.gui.GuiGraphicsExtractor graphics, dev.hudinfo.config.HudConfig config) {
        placement = null;
        var block = config.module("block_info");
        if (!config.enabled || !block.enabled || dev.hudinfo.HudInfoClient.instance().inventoryInfo().preview().browser().ownsKnownInput(screen) || !config.module("interaction_info").enabled ||
                block.layout.opacity <= 0 || !MenuInteraction.owns(client, screen) ||
                dev.hudinfo.config.BlockInfoOptions.read(block.settings) == dev.hudinfo.config.BlockInfoOptions.HIDDEN ||
                !ContainerKnowledge.live()) return;
        int signature = dev.hudinfo.config.ContainerInfoOptions.fingerprint(block.settings);
        if (cachedOptions == null || signature != fingerprint) {
            cachedOptions = dev.hudinfo.config.ContainerInfoOptions.read(block.settings);
            fingerprint = signature;
        }
        var options = cachedOptions;
        if (!options.stations() || !options.live() || !options.process()) return;
        var snapshot = ContainerKnowledge.last();
        if (snapshot == null || snapshot.menuId() != screen.getMenu().containerId) return;
        var book = dev.hudinfo.inventory.recipe.RecipeBookAdapter.get(screen);
        for (var child : screen.children()) {
            if (child instanceof net.minecraft.client.gui.screens.recipebook.RecipeBookComponent<?> r && r.isVisible()
                    && (book == null || !book.active())) return;
        }
        var lang = net.minecraft.locale.Language.getInstance();
        boolean detail = options.mode().equals("DETAILED");
        long second = detail && options.source() ? System.nanoTime() / 1_000_000_000L : 0;
        if (lastRevision != ContainerKnowledge.revision() || !options.equals(lastOptions) || language != lang || lastSecond != second) {
            lastRevision = ContainerKnowledge.revision();
            lastOptions = options;
            lastSecond = second;
            language = lang;
            var view = detail ? ContainerKnowledge.present(ContainerKnowledge.current(), options) : null;
            var rows = view != null ? view.rows() : snapshot.processKnown() ? snapshot.process()
                : options.unavailable() ? List.of(line("menu_unavailable")) : List.<Component>of();
            card = rows.isEmpty() ? null : new InteractionInfo.Card(screen.getTitle(), rows, -1, view == null ? null : view.preview());
        }
        if (card == null) return;
        var avoid = obstacles;
        avoid.clear();
        var adapter = dev.hudinfo.inventory.container.ContainerScreenAdapter.get(screen);
        if (adapter != null) {
            for (var r : adapter.informationObstacles()) reserve(avoid, r);
            var surface = adapter.compositionBounds();
            if (surface != null) reserve(avoid, surface);
            else if (adapter.presentation().active()) for (var slot : adapter.cells().values())
                avoid.add(new Bounds(slot.x(),slot.y(),slot.size(),slot.size(),1));
        }
        if (book != null && book.active()) reserve(avoid, book.plan().reserve());
        for (var r : dev.hudinfo.recipe.RecipeViewer.reservedAreas()) reserve(avoid, r);
        var app = dev.hudinfo.HudInfoClient.instance();
        var preview = app.inventoryInfo().preview();
        if (preview.frame() != null) reserve(avoid, preview.frame().bounds());
        else if (preview.card() != null) reserve(avoid, preview.card().bounds());
        for (var w : screen.children()) {
            if (w instanceof net.minecraft.client.gui.components.AbstractWidget b && b.visible)
                avoid.add(new Bounds(b.getX(), b.getY(), b.getWidth(), b.getHeight(), 1));
        }
        for (var r : dev.hudinfo.notification.NativeNotifications.reservations(graphics.guiWidth()))
            avoid.add(new Bounds(r.x(), r.y(), r.width(), r.height(), 1));
        var style = app.themes().resolve(config, block);
        var box = MenuInteraction.placement(client, screen, style, graphics, card, avoid, 0);
        placement = box;
        if (box != null) MenuInteraction.draw(client, graphics, style, block.layout.opacity, card, box);
    }

    private static void reserve(List<Bounds> avoid, dev.hudinfo.inventory.preview.PreviewLayout.Rect r) {
        if (r != null && r.width() > 0 && r.height() > 0)
            avoid.add(new Bounds(r.x(), r.y(), r.width(), r.height(), 1));
    }
    private static java.lang.ref.WeakReference<AbstractFurnaceMenu> furnace = new java.lang.ref.WeakReference<>(null);
    private static int previousCook;
    private static long advancedAt = Long.MIN_VALUE;
    private static ItemStack ingredient = ItemStack.EMPTY;

    static void clear() {
        furnace.clear();
        ingredient = ItemStack.EMPTY;
        advancedAt = Long.MIN_VALUE;
        previousCook = 0;
    }

    private static List<Component> furnace(AbstractFurnaceMenu menu) {
        var data = ((dev.hudinfo.mixin.FurnaceMenuDataAccess) menu).hudinfo$furnaceData();
        if (data.getCount() < 4) return List.of(line("menu_unavailable"));
        int fuel = data.get(0), cook = data.get(2), total = data.get(3);
        var client = net.minecraft.client.Minecraft.getInstance();
        if (client.level == null) return List.of(line("menu_unavailable"));
        long tick = client.level.getGameTime();
        var input = menu.getSlot(AbstractFurnaceMenu.INGREDIENT_SLOT).getItem();
        if (furnace.get() != menu || !ItemStack.isSameItemSameComponents(input, ingredient)) {
            clear();
            furnace = new java.lang.ref.WeakReference<>(menu);
            ingredient = input.copy();
        } else if (cook > previousCook) {
            advancedAt = tick;
        } else if (cook < previousCook) {
            advancedAt = Long.MIN_VALUE;
        }
        previousCook = cook;
        var rows = new ArrayList<Component>();
        var result = menu.getSlot(AbstractFurnaceMenu.RESULT_SLOT).getItem();
        boolean blocked = !result.isEmpty() && result.getCount() >= result.getMaxStackSize();
        boolean frozen = client.level.tickRateManager().isFrozen();
        boolean candidate = fuel > 0 && !input.isEmpty() && !blocked;
        boolean valid = total > 0 && cook >= 0 && cook < total;
        boolean recent = advancedAt != Long.MIN_VALUE && tick >= advancedAt && tick - advancedAt <= 4;
        if (blocked) rows.add(line("cooking_output_full"));
        else if (!candidate) rows.add(line("cooking_idle"));
        else if (frozen) {
            rows.add(line("cooking_frozen"));
            if (valid && cook > 0) rows.add(line("cooking_left", total - cook, total));
        } else if (valid && recent) rows.add(line("cooking_remaining", seconds(total - cook, client)));
        else rows.add(line("cooking_waiting"));
        rows.add(fuel <= 0 ? line("fuel_idle") : frozen
            ? line("fuel_frozen", fuel) : line("fuel_remaining", seconds(fuel, client)));
        return List.copyOf(rows);
    }

    private static List<Component> brewing(BrewingStandMenu menu) {
        int left = menu.getBrewingTicks(), total = menu.getTotalBrewingTicks();
        var level = net.minecraft.client.Minecraft.getInstance().level;
        var rows = new ArrayList<Component>();
        if (left == 0) rows.add(line("brewing_idle"));
        else if (left < 0 || left > total) rows.add(line("menu_unavailable"));
        else if (level != null && level.tickRateManager().isFrozen()) {
            rows.add(line("brewing_frozen"));
            rows.add(line("brewing_left", left, total));
        } else rows.add(line("brewing_left", left, total));
        int fuel = menu.getFuel(), maximum = menu.getTotalFuel();
        if (fuel >= 0 && maximum > 0 && fuel <= maximum) rows.add(line("brewing_fuel", fuel, maximum));
        else if (left >= 0 && left <= total) rows.add(line("menu_unavailable"));
        return List.copyOf(rows);
    }
    private static String seconds(int ticks,net.minecraft.client.Minecraft mc){float rate=mc.level==null?20:mc.level.tickRateManager().tickrate();if(!Float.isFinite(rate)||rate<=0)rate=20;return Long.toString((long)Math.ceil(Math.max(0,ticks)/rate));}


    static boolean matches(AbstractContainerScreen<?> screen) {
        Class<?> cls = screen.getClass();
        Class<?> menu = screen.getMenu().getClass();
        return cls == FurnaceScreen.class && menu == FurnaceMenu.class
            || cls == BlastFurnaceScreen.class && menu == BlastFurnaceMenu.class
            || cls == SmokerScreen.class && menu == SmokerMenu.class
            || cls == BrewingStandScreen.class && menu == BrewingStandMenu.class
            || cls == CraftingScreen.class && menu == CraftingMenu.class
            || cls == AnvilScreen.class && menu == AnvilMenu.class
            || cls == SmithingScreen.class && menu == SmithingMenu.class
            || cls == GrindstoneScreen.class && menu == GrindstoneMenu.class
            || cls == StonecutterScreen.class && menu == StonecutterMenu.class
            || cls == EnchantmentScreen.class && menu == EnchantmentMenu.class
            || cls == LoomScreen.class && menu == LoomMenu.class
            || cls == CartographyTableScreen.class && menu == CartographyTableMenu.class
            || cls == MerchantScreen.class && menu == MerchantMenu.class;
    }

    static List<Component> rows(AbstractContainerMenu menu) {
        return switch (menu) {
            case AbstractFurnaceMenu f -> furnace(f);
            case BrewingStandMenu b -> brewing(b);
            case AnvilMenu a -> a.getCost() > 0 && a.getSlot(AnvilMenu.RESULT_SLOT).hasItem()
                ? List.of(result(a.getSlot(AnvilMenu.RESULT_SLOT).getItem()), line("anvil_cost", a.getCost()))
                : List.of(line("no_result"));
            case CraftingMenu c -> List.of(result(c.getSlot(0).getItem()));
            case SmithingMenu s -> List.of(result(s.getSlot(3).getItem()));
            case GrindstoneMenu g -> List.of(result(g.getSlot(2).getItem()));
            case StonecutterMenu s -> s.getSlot(StonecutterMenu.RESULT_SLOT).hasItem()
                ? List.of(result(s.getSlot(StonecutterMenu.RESULT_SLOT).getItem()),
                    line("selection", s.getSelectedRecipeIndex() + 1, s.getNumberOfVisibleRecipes()))
                : List.of(line("no_result"));
            case EnchantmentMenu e -> enchantments(e);
            case LoomMenu l -> List.of(result(l.getResultSlot().getItem()));
            case CartographyTableMenu c -> List.of(result(c.getSlot(CartographyTableMenu.RESULT_SLOT).getItem()));
            default -> List.of();
        };
    }

    private static List<Component> enchantments(EnchantmentMenu menu) {
        var rows = new ArrayList<Component>();
        var client = net.minecraft.client.Minecraft.getInstance();
        if (client.level == null) return List.of();
        var registry = client.level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT);
        for (int i = 0; i < menu.costs.length; i++) {
            if (menu.costs[i] <= 0) continue;
            var clue = registry.get(menu.enchantClue[i]);
            if (clue.isPresent() && menu.levelClue[i] > 0) {
                rows.add(line("enchant_hint", i + 1, Enchantment.getFullname(clue.get(), menu.levelClue[i]), menu.costs[i]));
            } else {
                rows.add(line("enchant_cost", i + 1, menu.costs[i]));
            }
        }
        return rows.isEmpty() ? List.of(line("no_enchantments")) : List.copyOf(rows);
    }

    static Component line(String key, Object... args) {
        return Component.translatable("hudinfo.interaction." + key, args);
    }

    private static Component result(ItemStack stack) {
        return stack.isEmpty() ? line("no_result") : line("result", stack.getCount(), stack.getHoverName());
    }

    private static int percent(float fraction) {
        return Math.round(Math.clamp(fraction, 0, 1) * 100);
    }
}
