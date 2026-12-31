package dev.hudinfo.effect;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Hud;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.AtlasIds;

/** Local-player adapter. Metadata retains strings, never holders, sprites or MobEffectInstance. */
public final class EffectReader {
    private record Metadata(String name, EffectValue.Category category, String sprite) {}
    private final Map<String, Metadata> metadata = new HashMap<>();
    public List<EffectValue> read(Minecraft client) {
        if (client.player == null) { clear(); return List.of(); }
        var effects = client.player.getActiveEffects();
        if (effects.isEmpty()) { clear(); return List.of(); }
        var values = new ArrayList<EffectValue>(effects.size());
        var active = new java.util.HashSet<String>();
        for (var instance : effects) {
            var holder = instance.getEffect(); var effect = holder.value();
            var registryId = BuiltInRegistries.MOB_EFFECT.getKey(effect);
            if (registryId == null) continue; // Invalid, unregistered effects cannot arrive through the vanilla registry protocol.
            String id = registryId.toString();
            active.add(id);
            Metadata data = metadata.computeIfAbsent(id, key -> {
                var sprite = Hud.getMobEffectSprite(holder);
                var atlas = client.getAtlasManager().getAtlasOrThrow(AtlasIds.GUI);
                boolean available = atlas.getSprite(sprite) != atlas.missingSprite();
                return new Metadata(effect.getDisplayName().getString(), EffectValue.Category.valueOf(effect.getCategory().name()), available ? sprite.toString() : null);
            });
            Integer level = instance.getAmplifier() < 0 || instance.getAmplifier() == Integer.MAX_VALUE ? null : instance.getAmplifier() + 1;
            values.add(new EffectValue(id, data.name, data.category, level, instance.getDuration(), instance.isInfiniteDuration(), instance.showIcon() ? data.sprite : null,
                client.level==null ? Double.NaN : client.level.tickRateManager().tickrate()));
        }
        metadata.keySet().retainAll(active);
        return values;
    }
    public int cachedCount() { return metadata.size(); }
    public void clear() { metadata.clear(); }
}
