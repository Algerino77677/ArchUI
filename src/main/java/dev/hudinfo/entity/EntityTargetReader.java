package dev.hudinfo.entity;

import dev.hudinfo.config.EntityOptions;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

/** Reads only the vanilla crosshair result and client-synchronized state. No raycast expansion. */
public final class EntityTargetReader {
    private EntityTargetReader() {}
    public static LivingEntity target(Minecraft client, EntityOptions options) {
        if (!(client.hitResult instanceof EntityHitResult hit) || !(hit.getEntity() instanceof LivingEntity living)
                || !valid(client, living, options)) return null;
        double distance = client.getCameraEntity().getEyePosition().distanceTo(hit.getLocation());
        double range = Math.min(options.maximumDistance(), client.player.entityInteractionRange());
        return Double.isFinite(distance) && distance <= range + 1.0e-6 ? living : null;
    }
    public static boolean valid(Minecraft client, LivingEntity living, EntityOptions options) {
        return client.player != null && client.level != null && client.getCameraEntity() != null
            && living != client.player && living != client.getCameraEntity() && living.level() == client.level
            && !living.isRemoved() && living.isAlive()
            && options.accepts(living instanceof Player, !(living instanceof NeutralMob)
                && (living instanceof Enemy || living.getType().getCategory() == MobCategory.MONSTER));
    }
    public static Double attribute(LivingEntity entity, Holder<Attribute> attribute) {
        if (!attribute.value().isClientSyncable()) return null;
        var instance = entity.getAttribute(attribute);
        return instance == null ? null : EntityAttributes.finite(instance.getValue());
    }
    public static EntitySnapshot read(Minecraft client, LivingEntity living, EntitySnapshot previous, boolean refreshDetails) {
        return read(client, living, previous, refreshDetails, false);
    }
    public static EntitySnapshot read(Minecraft client, LivingEntity living, EntitySnapshot previous, boolean refreshDetails, boolean extended) {
        refreshDetails |= previous == null;
        // LivingEntity.absorptionAmount is an unsynchronized field in 26.3. Player overrides it with synced data.
        Double absorption = living instanceof Player ? (double) living.getAbsorptionAmount() : null;
        double distance = refreshDetails
            ? client.getCameraEntity().getEyePosition().distanceTo(client.hitResult.getLocation()) : previous.metrics().distance();
        boolean contextual=living instanceof net.minecraft.world.entity.animal.equine.AbstractHorse||living instanceof net.minecraft.world.entity.animal.bee.Bee;
        var values = new EntityMetrics((double) living.getHealth(), contextual?ReceivedEntityAttributes.read(living,Attributes.MAX_HEALTH):attribute(living, Attributes.MAX_HEALTH),
            contextual?ReceivedEntityAttributes.read(living,Attributes.ARMOR):attribute(living, Attributes.ARMOR), contextual?ReceivedEntityAttributes.read(living,Attributes.ARMOR_TOUGHNESS):attribute(living, Attributes.ARMOR_TOUGHNESS), absorption, distance);
        var name = refreshDetails ? living.getName() : previous.name();
        var type = refreshDetails ? living.getType().getDescription() : previous.type();
        EntityAttributes attributes = !extended ? EntityAttributes.EMPTY : !refreshDetails ? previous.attributes()
            : new EntityAttributes(attribute(living, Attributes.MOVEMENT_SPEED), attribute(living, Attributes.ATTACK_DAMAGE),
                attribute(living, Attributes.ATTACK_SPEED), attribute(living, Attributes.KNOCKBACK_RESISTANCE));
        var context=refreshDetails?EntityContext.read(living):previous.context();
        if (previous != null && previous.attributes().equals(attributes)) attributes = previous.attributes();
        if (previous != null && previous.entityId() == living.getId() && previous.uuid().equals(living.getUUID()) && previous.metrics().equals(values)
                && previous.name().equals(name) && previous.type().equals(type) && previous.attributes().equals(attributes) && previous.context().equals(context)) return previous;
        return new EntitySnapshot(living.getId(), living.getUUID(), name, type, values, attributes, TargetEffectAvailability.UNAVAILABLE,context);
    }
    public static boolean hasEntityHit(Minecraft client) { return client.hitResult != null && client.hitResult.getType() == HitResult.Type.ENTITY; }
}
