package dev.hudinfo.interaction;

import dev.hudinfo.config.HudConfig;
import dev.hudinfo.hud.HudGeometry.Size;
import dev.hudinfo.hud.HudText;
import dev.hudinfo.mixin.DestroyTargetAccess;
import dev.hudinfo.module.HudElement;
import dev.hudinfo.module.InformationField;
import dev.hudinfo.module.InformationField.Availability;
import dev.hudinfo.module.InformationField.Source;
import dev.hudinfo.theme.HudPainter;
import dev.hudinfo.theme.ThemeStyle;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

public final class InteractionInfo implements HudElement {
    public record Card(Component title, List<Component> rows, int destroyStage,dev.hudinfo.inventory.preview.PreviewSnapshot preview) {
        public Card(Component title,List<Component> rows,int destroyStage){this(title,rows,destroyStage,null);}
        public static int iconHeight(dev.hudinfo.inventory.preview.PreviewSnapshot p){return p==null?0:((Math.min(16,p.entries().size())+7)/8)*18;}
        public static void icons(HudPainter painter,dev.hudinfo.inventory.preview.PreviewSnapshot p,int x,int y){if(p!=null)for(int i=0;i<Math.min(16,p.entries().size());i++)painter.item(p.entries().get(i).icon(),x+i%8*18,y+i/8*18);}
        public Size size(Minecraft client, ThemeStyle style, boolean titleVisible) {
            int widest = titleVisible ? dev.hudinfo.theme.NativeTypography.font().width(title) : 0;
            for (var row : rows) widest = Math.max(widest, dev.hudinfo.theme.NativeTypography.font().width(row));
            if(preview!=null)widest=Math.max(widest,(int)Math.ceil(Math.min(8,preview.entries().size())*18/style.textScale));
            return new Size(Math.ceil(widest * style.textScale) + style.padding * 2 + 2,
                (rows.size() + (titleVisible ? 1 : 0)) * lineHeight(client, style)
                    + (destroyStage < 0 ? 0 : 6) + style.padding * 2+iconHeight(preview));
        }

        public void draw(HudPainter painter, Minecraft client, boolean titleVisible) {
            var size = size(client, painter.style(), titleVisible);
            painter.card((int) size.width(), (int) size.height(),false);
            drawContents(painter, client, titleVisible);
        }

        public void drawContents(HudPainter painter, Minecraft client, boolean titleVisible) {
            var style = painter.style();
            int y = style.padding;
            int line = lineHeight(client, style);
            if (titleVisible) {
                painter.text(title, style.padding, y, true);
                y += line;
            }
            for (var row : rows) {
                painter.text(row, style.padding, y, false);
                y += line;
            }
            icons(painter,preview,style.padding,y);
            if (destroyStage >= 0) {
                int width = (int) size(client, style, titleVisible).width();
                int step = Math.max(3, (width - style.padding * 2) / 10);
                for (int i = 0; i < 10; i++) painter.indicator(style.padding + step * i, y + 2,
                    step - 1, 3, i <= destroyStage ? style.accent : style.border);
            }
        }

        private static int lineHeight(Minecraft client, ThemeStyle style) {
            return (int) Math.ceil((dev.hudinfo.theme.NativeTypography.lineHeight(dev.hudinfo.theme.NativeTypography.font()) + 2) * style.textScale);
        }
    }

    private static final Component DEMO_TITLE = StationInfo.line("world_offers_demo");
    private static final List<Component> DEMO_VILLAGER = List.of(
        StationInfo.line("villager_profession", Component.translatable("entity.minecraft.villager.farmer")),
        StationInfo.line("villager_level", 2));
    private static final Card DEMO_BASIC = new Card(DEMO_TITLE, DEMO_VILLAGER, -1);
    private static final Card DEMO_TRADES = new Card(DEMO_TITLE, List.of(
        DEMO_VILLAGER.getFirst(), DEMO_VILLAGER.getLast(),
        StationInfo.line("trade_stock",
            StationInfo.line("stack", 3, Component.translatable("item.minecraft.emerald")),
            StationInfo.line("stack", 2, Component.translatable("item.minecraft.apple")), 2)), -1);
    private record VillagerState(Object data, Component customName, WorldTrade.Snapshot offers, int width) {}
    private boolean worldOffers;
    private Card demo = DEMO_TRADES;
 
    public static boolean showWorldOffers(HudConfig.Module settings) {
        var value = settings == null ? null : settings.settings.get("showWorldOffers");
        return !(value instanceof com.google.gson.JsonPrimitive primitive && primitive.isBoolean()) || value.getAsBoolean();
    }

    @Override public void configure(HudConfig.Module settings, boolean preview) {
        if (preview) demo = showWorldOffers(settings) ? DEMO_TRADES : DEMO_BASIC;
    }
    private long epoch;
    private long tick;
    private List<InformationField> fields = List.of();
    private Card live;
    private Object targetKey;
    private Object targetState;
    private Object targetLevel;

    @Override public String id() { return "interaction_info"; }

    @Override public void observe(Minecraft client, dev.hudinfo.config.HudConfig.Module settings, long worldEpoch, long observedTick) {
        epoch = worldEpoch;
        tick = observedTick;
        worldOffers = showWorldOffers(settings);
        WorldTrade.enabled(worldOffers && settings.layout.opacity > 0);
        if (settings.layout.opacity <= 0) clearTarget();
        else readTarget(client);
    }

    public List<InformationField> fields() { return fields; }
    public InformationField field() { return fields.isEmpty() ? null : fields.getFirst(); }

    /** Render only projects the latest tick. A changed target or stopped action invalidates the projection immediately. */
    public Card target(Minecraft client) {
        if (live == null || !usable(client) || client.level != targetLevel) return null;
        if (client.hitResult instanceof BlockHitResult hit && live.destroyStage() >= 0
                && hit.getBlockPos().equals(targetKey) && destroying(client, hit)
            && client.level.getBlockState(hit.getBlockPos()) == targetState) return live;
        if (client.hitResult instanceof EntityHitResult hit && live.destroyStage() < 0
                && hit.getEntity().isAlive() && hit.getEntity().getType() == EntityTypes.VILLAGER
                && hit.getEntity().getUUID().equals(targetKey)) return live;
        return null;
    }

    private static boolean usable(Minecraft client) {
        return client != null && client.level != null && client.player != null && client.player.isAlive()
            && client.gui.screen() == null && !client.gui.hud.isHidden();
    }

    private static boolean destroying(Minecraft client, BlockHitResult hit) {
        if (hit.getType()!=HitResult.Type.BLOCK || client.gameMode==null || !client.gameMode.isDestroying()
            || !(client.gameMode instanceof DestroyTargetAccess access) || !access.hudinfo$sameDestroyTarget(hit.getBlockPos()))
            return false;
        // A server mode change can arrive while the native controller still has a held click.
        // Ask the game about this position and held item, including legal Adventure tools.
        var mode=client.gameMode.getPlayerMode();
        return mode!=GameType.CREATIVE && mode!=GameType.SPECTATOR
            && !client.player.blockActionRestricted(client.level,hit.getBlockPos(),mode);
    }

    private Card readTarget(Minecraft client) {
        if (!usable(client)) return clearTarget();
        if (client.hitResult instanceof BlockHitResult block && destroying(client, block)) {
            int stage = client.gameMode.getDestroyStage();
            if (stage < 0 || stage >= 10) return clearTarget();
            var position = block.getBlockPos().immutable();
            var state = client.level.getBlockState(position);
            if (state.isAir()) return clearTarget();
            if (live != null && live.destroyStage() == stage && matches(client, position, state)) return live;
            remember(client, position, state);
            fields = List.of(field(client, "block.break_stage", "block", Long.toString(position.asLong()),
                Source.LOCAL_PREDICTION, "crack_stage", Integer.toString(stage)));
            return live = new Card(state.getBlock().getName(),
                List.of(StationInfo.line("breaking", stage + 1, 10)), stage);
        }
        if (client.hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof Villager villager
                && villager.getType() == EntityTypes.VILLAGER && villager.isAlive()) {
            var data = villager.getVillagerData();
            var offers = worldOffers ? WorldTrade.lookup(client, villager) : null;
            int width = Math.min(206, client.getWindow().getGuiScaledWidth() * 2 / 3);
            var state = new VillagerState(data, villager.getCustomName(), offers, width);
            if (live != null && matches(client, villager.getUUID(), state)) return live;
            var profession = data.profession().unwrapKey().map(key -> key.identifier()).orElse(null);
            var type = data.type().unwrapKey().map(key -> key.identifier()).orElse(null);
            if (profession == null || type == null) return clearTarget();
            remember(client, villager.getUUID(), state);
            var professionName = Component.translatableWithFallback(
                "entity.minecraft.villager." + profession.getPath(), profession.toString());
            var typeName = Component.translatableWithFallback(
                "hudinfo.interaction.villager_type." + type.getPath(), type.toString());
            String key = villager.getUUID().toString();
            var observed = new ArrayList<>(List.of(
                field(client, "villager.profession", "entity", key, Source.CLIENT_OBSERVATION, "registry_id", profession.toString()),
                field(client, "villager.type", "entity", key, Source.CLIENT_OBSERVATION, "registry_id", type.toString()),
                field(client, "villager.level", "entity", key, Source.CLIENT_OBSERVATION, "level", Integer.toString(data.level()))));
            var rows = new ArrayList<>(List.of(StationInfo.line("villager_profession", professionName),
                StationInfo.line("villager_type", typeName), StationInfo.line("villager_level", data.level())));
            if (offers != null) {
                boolean received = offers.received();
                observed.add(new InformationField("villager.offers",
                    new InformationField.Subject(client.level.dimension().identifier(), "entity", key),
                    epoch, offers.menuId(), tick, "offers", received ? Source.CLIENT_OBSERVATION : Source.UNKNOWN,
                    received ? Availability.STALE : Availability.UNAVAILABLE, received ? Integer.toString(offers.total()) : null));
                rows.addAll(WorldTrade.rows(client, offers, width));
            }
            fields = List.copyOf(observed);
            var fitted = rows.stream().map(row -> HudText.fit(dev.hudinfo.theme.NativeTypography.font(), row, width)).toList();
            return live = new Card(HudText.fit(dev.hudinfo.theme.NativeTypography.font(), villager.getDisplayName(), width), fitted, -1);
        }
        return clearTarget();
    }

    private boolean matches(Minecraft client, Object key, Object state) {
        return targetLevel == client.level && key.equals(targetKey) && state.equals(targetState);
    }

    private void remember(Minecraft client, Object key, Object state) {
        targetLevel = client.level;
        targetKey = key;
        targetState = state;
    }

    private InformationField field(Minecraft client, String id, String kind, String key, Source source, String units, String value) {
        return new InformationField(id, new InformationField.Subject(client.level.dimension().identifier(), kind, key),
            epoch, -1, tick, units, source, Availability.AVAILABLE, value);
    }

    @Override public void onWorldLeave() { clearTarget(); WorldTrade.clear(); }
    @Override public void onResourcesReloaded() { clearTarget(); }
    @Override public void onDisable(Minecraft client) {
        clearTarget();
        WorldTrade.enabled(false);
        WorldTrade.clear();
    }

    private Card clearTarget() {
        fields = List.of();
        targetKey = null;
        targetState = null;
        targetLevel = null;
        return live = null;
    }
    @Override public boolean visible(Minecraft client) { return target(client) != null; }
    @Override public Size measure(Minecraft client, ThemeStyle style, boolean preview) {
        Card card = preview ? demo : live;
        return card == null ? new Size(1, 1) : card.size(client, style, true);
    }
    @Override public void render(HudPainter painter, boolean preview) {
        Card card = preview ? demo : live;
        if (card != null) card.draw(painter, Minecraft.getInstance(), true);
    }
}
