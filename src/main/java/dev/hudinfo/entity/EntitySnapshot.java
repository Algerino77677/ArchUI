package dev.hudinfo.entity;

import java.util.UUID;
import net.minecraft.network.chat.Component;

/** Components are owned copies. No Entity, ItemStack, registry holder or Level reference. */
public record EntitySnapshot(int entityId, UUID uuid, Component name, Component type, EntityMetrics metrics,
        EntityAttributes attributes, TargetEffectAvailability effects, EntityContext context) {
    public EntitySnapshot(int id, UUID uuid, Component name, Component type, EntityMetrics metrics, EntityAttributes attributes, TargetEffectAvailability effects) {this(id,uuid,name,type,metrics,attributes,effects,EntityContext.EMPTY);}
    public EntitySnapshot { name = name.copy(); type = type.copy(); }
    public EntitySnapshot(int entityId, UUID uuid, Component name, Component type, EntityMetrics metrics) {
        this(entityId, uuid, name, type, metrics, EntityAttributes.EMPTY, TargetEffectAvailability.UNAVAILABLE);
    }
    /** A type row adds context only when a visible name does not already say the same thing. */
    public boolean typeAddsInformation(boolean nameShown) { return !nameShown || !name.getString().strip().equals(type.getString().strip()); }
    public static EntitySnapshot sample() {
        return new EntitySnapshot(-1, new UUID(0, 0), Component.translatable("hudinfo.entity.preview"),
            Component.translatable("entity.minecraft.zombie"), new EntityMetrics(14.0, 20.0, 2.0, 0.0, 4.0, 2.5),
            new EntityAttributes(.23, null, null, null), TargetEffectAvailability.UNAVAILABLE);
    }
}
