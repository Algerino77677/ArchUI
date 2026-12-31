package dev.hudinfo.environment;

import dev.hudinfo.config.EnvironmentOptions;
import dev.hudinfo.config.EnvironmentOptions.Mode;
import dev.hudinfo.config.HudConfig;
import dev.hudinfo.hud.HudGeometry.Size;
import dev.hudinfo.module.HudElement;
import dev.hudinfo.theme.HudPainter;
import dev.hudinfo.theme.ThemeStyle;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.clock.WorldClocks;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.chunk.status.ChunkStatus;

public final class EnvironmentInfo implements HudElement {
    public static final String ID = "environment_info";
    private static final int SAMPLE_INTERVAL = 10;
    private static final int CONTEXT_DURATION = 60;
    private static final int CONTEXT_COOLDOWN = 100;
    private static final Size EMPTY = new Size(1, 1);

    private record Snapshot(Identifier dimension, Identifier biome, int block, int sky,
                            int minute, boolean day, String moon, String weather) {
        boolean samePlace(Snapshot other) {
            return other != null && dimension.equals(other.dimension) && java.util.Objects.equals(biome, other.biome);
        }
    }

    private record Card(Font font, Language language, ThemeStyle style, EnvironmentOptions options,
                        Snapshot snapshot, int width, double scale, List<FormattedCharSequence> lines,
                        int titleLines, int lineHeight, Size size) {}

    private static final Snapshot EXAMPLE = new Snapshot(Level.OVERWORLD.identifier(),
        Identifier.withDefaultNamespace("plains"), 5, 15, 720, true, "full_moon", "clear");

    private WeakReference<ClientLevel> world = new WeakReference<>(null);
    private BiomeManager biomes;
    private Snapshot snapshot;
    private Snapshot previousPlace;
    private Snapshot announcedPlace;
    private long position;
    private long tick, nextSample, visibleUntil, nextAnnouncement;
    private EnvironmentOptions options = EnvironmentOptions.read(null);
    private Object settingsIdentity;
    private double scale;
    private Card liveCard, previewCard;

    @Override public String id() { return ID; }

    @Override public void configure(HudConfig.Module settings, boolean preview) {
        scale = settings.layout.scale;
        if (settingsIdentity != settings.settings) {
            settingsIdentity = settings.settings;
            var next = EnvironmentOptions.read(settings.settings);
            if (!preview && !options.equals(next)) nextSample = 0;
            options = next;
        }
    }

    private dev.hudinfo.module.InformationField observedBiome;

    public dev.hudinfo.module.InformationField observedBiome(long epoch) {
        return observedBiome == null || observedBiome.worldEpoch() != epoch ? null : observedBiome;
    }

    @Override public void tick(Minecraft client, HudConfig.Module settings) {
        observe(client, settings, -1, 0);
    }

    @Override public void observe(Minecraft client, HudConfig.Module settings, long epoch, long observedTick) {
        configure(settings, false);
        if (options.mode() == Mode.HIDDEN || client.level == null || client.player == null) {
            if (biomes != null) onWorldLeave();
            return;
        }
        var level = client.level;
        var pos = client.player.blockPosition();
        if (world.get() != level) {
            onWorldLeave();
            world = new WeakReference<>(level);
            biomes = level.getBiomeManager().withDifferentSource((x, y, z) -> {
                var current = world.get();
                if (current == null) return null;
                // The vanilla zoom chooses exactly one quart cell. Read that cell only if received.
                var biomeChunk = current.getChunkSource().getChunk(x >> 2, z >> 2, ChunkStatus.FULL, false);
                return biomeChunk == null ? null : biomeChunk.getNoiseBiome(x, y, z);
            });
        }
        tick++;
        if (position == pos.asLong() && tick < nextSample) return;
        position = pos.asLong();
        nextSample = tick + SAMPLE_INTERVAL;
        Snapshot next = sample(level, pos);
        if (!next.equals(snapshot)) snapshot = next;
        observedBiome = new dev.hudinfo.module.InformationField("environment.biome",
            new dev.hudinfo.module.InformationField.Subject(next.dimension(), "position", Long.toString(position)),
            epoch, -1, observedTick, "", next.biome() == null ? dev.hudinfo.module.InformationField.Source.UNKNOWN
                : dev.hudinfo.module.InformationField.Source.CLIENT_OBSERVATION,
            next.biome() == null ? dev.hudinfo.module.InformationField.Availability.UNAVAILABLE
                : dev.hudinfo.module.InformationField.Availability.AVAILABLE,
            next.biome() == null ? null : next.biome().toString());
        // Two observations and a cooldown keep repeated boundary crossings from spamming the HUD.
        if (!next.samePlace(announcedPlace)) {
            visibleUntil = 0;
            if (next.biome() != null && next.samePlace(previousPlace) && tick >= nextAnnouncement) {
                announcedPlace = next;
                visibleUntil = tick + CONTEXT_DURATION;
                nextAnnouncement = tick + CONTEXT_COOLDOWN;
            }
        }
        previousPlace = next;
    }

    private Snapshot sample(ClientLevel level, BlockPos pos) {
        int x = pos.getX(), y = pos.getY(), z = pos.getZ();
        var chunk = level.getChunkSource().getChunk(x >> 4, z >> 4, ChunkStatus.FULL, false);
        var type = level.dimensionType();
        Identifier biome = null;
        int block = -1, sky = -1;
        if (chunk != null && !level.isOutsideBuildHeight(pos)) {
            var holder = biomes.getBiome(pos);
            if (holder != null) biome = holder.unwrapKey().map(key -> key.identifier()).orElse(null);
            long column = SectionPos.getZeroNode(x >> 4, z >> 4);
            if (options.mode() == Mode.DETAILED && (options.blockLight() || options.skyLight())
                    && level.getLightEngine().lightOnInColumn(column)) {
                if (options.blockLight()) block = level.getBrightness(LightLayer.BLOCK, pos);
                if (options.skyLight() && type.hasSkyLight()) sky = level.getBrightness(LightLayer.SKY, pos);
            }
        }
        int minute = -1;
        boolean day = false;
        String moon = null;
        if (options.mode() == Mode.DETAILED && !type.hasFixedTime() && type.hasSkyLight()
                && type.defaultClock().filter(clock -> clock.is(WorldClocks.OVERWORLD)).isPresent()) {
            int time = Math.floorMod(level.getDefaultClockTime(), 24000);
            minute = ((time + 6000) % 24000) * 1440 / 24000;
            day = time < 12000 || time >= 23000;
            moon = level.environmentAttributes().getDimensionValue(EnvironmentAttributes.MOON_PHASE).getSerializedName();
        }
        String weather = options.mode() == Mode.DETAILED && level.canHaveWeather() ? level.isThundering() ? "thunder"
            : level.isRaining() ? "rain" : "clear" : null;
        return new Snapshot(level.dimension().identifier(), biome, block, sky, minute, day, moon, weather);
    }

    @Override public boolean visible(Minecraft client) {
        return client.level == world.get() && client.player != null && client.player.isAlive() && snapshot != null
            && options.mode() != Mode.HIDDEN && (options.mode() != Mode.CONTEXTUAL || tick < visibleUntil);
    }

    @Override public Size measure(Minecraft client, ThemeStyle style, boolean preview) {
        Snapshot shown = preview ? EXAMPLE : snapshot;
        if (shown == null) return EMPTY;
        var font = dev.hudinfo.theme.NativeTypography.font();
        var language = Language.getInstance();
        int width = client.getWindow().getGuiScaledWidth();
        Card card = preview ? previewCard : liveCard;
        if (card != null && card.font() == font && card.language() == language && card.style() == style
                && card.options().equals(options) && card.snapshot() == shown && card.width() == width && card.scale() == scale) {
            return card.size();
        }

        int padding = style.padding;
        int textWidth = Math.max(24, (int) ((Math.min(210, width * .65) / Math.max(1, scale)
            - padding * 2) / style.textScale));
        var dimension = localized(shown.dimension(), "dimension");
        var title = shown.biome() == null ? dimension : localized(shown.biome(), "biome");
        var lines = new ArrayList<>(font.split(title, textWidth));
        int titleLines = lines.size();
        if (options.mode() == Mode.DETAILED || preview && options.mode() == Mode.HIDDEN) {
            if (shown.biome() != null) lines.addAll(font.split(row("dimension", dimension), textWidth));
            if (options.blockLight() && shown.block() >= 0) lines.addAll(font.split(row("blockLight", shown.block()), textWidth));
            if (options.skyLight() && shown.sky() >= 0) lines.addAll(font.split(row("skyLight", shown.sky()), textWidth));
            if (shown.minute() >= 0) lines.addAll(font.split(row("time", clock(shown.minute()),
                row(shown.day() ? "day" : "night")), textWidth));
            if (shown.moon() != null) lines.addAll(font.split(row("moon", row("moon." + shown.moon())), textWidth));
            if (shown.weather() != null) lines.addAll(font.split(row("weather", row("weather." + shown.weather())), textWidth));
        }
        int widest = lines.stream().mapToInt(font::width).max().orElse(1);
        int lineHeight = (int) Math.ceil((dev.hudinfo.theme.NativeTypography.lineHeight(font) + 2) * style.textScale);
        var size = new Size((int) Math.ceil(widest * style.textScale) + 2 * padding, lines.size() * lineHeight + 2 * padding);
        card = new Card(font, language, style, options, shown, width, scale, List.copyOf(lines), titleLines, lineHeight, size);
        if (preview) previewCard = card;
        else liveCard = card;
        return size;
    }

    private static Component localized(Identifier id, String kind) {
        String key = id.toLanguageKey(kind);
        if (kind.equals("dimension") && id.getNamespace().equals("minecraft")
                && (id.equals(Level.OVERWORLD.identifier()) || id.equals(Level.NETHER.identifier()) || id.equals(Level.END.identifier()))) {
            key = "hudinfo.environment.dimension." + id.getPath();
        }
        return Component.translatableWithFallback(key, id.toString());
    }

    private static Component row(String key, Object... args) {
        return Component.translatable("hudinfo.environment." + key, args);
    }

    private static String clock(int minute) {
        return String.format(java.util.Locale.ROOT, "%02d:%02d", minute / 60, minute % 60);
    }

    @Override public void render(HudPainter painter, boolean preview) {
        Card card = preview ? previewCard : liveCard;
        if (card == null) return;
        painter.card((int) card.size().width(), (int) card.size().height(),false);
        int pad = painter.style().padding;
        for (int i = 0; i < card.lines().size(); i++) {
            painter.text(card.lines().get(i), pad, pad + i * card.lineHeight(), i < card.titleLines());
        }
    }

    @Override public void onWorldLeave() {
        world.clear();
        biomes = null;
        snapshot = previousPlace = announcedPlace = null;
        observedBiome = null;
        liveCard = null;
        tick = nextSample = visibleUntil = nextAnnouncement = 0;
    }

    @Override public void onDisable(Minecraft client) { onWorldLeave(); }
    @Override public void onResourcesReloaded() { liveCard = previewCard = null; }
}
