package dev.hudinfo.food;

import dev.hudinfo.effect.EffectValue;
import java.util.ArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Hud;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.AtlasIds;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.component.*;
import net.minecraft.world.item.consume_effects.*;

public final class FoodReader {
    private FoodReader() {}
    public static FoodValue read(ItemStack stack,Minecraft client) {
        if(stack.isEmpty())return null;
        var food=stack.get(DataComponents.FOOD);
        var display=stack.getOrDefault(DataComponents.TOOLTIP_DISPLAY,TooltipDisplay.DEFAULT);
        if(food==null || display.hideTooltip() || !display.shows(DataComponents.FOOD))return null;
        var consumable=stack.get(DataComponents.CONSUMABLE);
        boolean standard=consumable!=null && stack.getItem().getClass()==Item.class;
        boolean hidden=false;
        var effects=new ArrayList<FoodValue.Effect>();var actions=new ArrayList<String>();
        if(consumable!=null) {
            for(var listener:stack.getAllOfType(ConsumableListener.class).toList()) {
                if(listener instanceof FoodProperties)continue;
                if(listener instanceof SuspiciousStewEffects stew) {
                    if(display.shows(DataComponents.SUSPICIOUS_STEW_EFFECTS)) for(var entry:stew.effects()) effects.add(effect(entry.createEffectInstance(),1f,true,client));
                    else hidden=true;
                } else if(listener instanceof PotionContents potion) {
                    if(display.shows(DataComponents.POTION_CONTENTS)) potion.forEachEffect(e->effects.add(effect(e,1f,true,client)),stack.getOrDefault(DataComponents.POTION_DURATION_SCALE,1f));
                    else hidden=true;
                } else standard=false;
            }
            for(var action:consumable.onConsumeEffects()) {
                if(action instanceof ApplyStatusEffectsConsumeEffect apply) {
                    if(display.shows(DataComponents.CONSUMABLE)) for(var instance:apply.effects())effects.add(effect(instance,apply.probability(),false,client));
                    else hidden=true;
                } else if(action instanceof RemoveStatusEffectsConsumeEffect remove) {
                    if(display.shows(DataComponents.CONSUMABLE)) for(var effect:remove.effects())actions.add(Component.translatable("hudinfo.food.removes",effect.value().getDisplayName()).getString());
                } else if(action instanceof ClearAllStatusEffectsConsumeEffect) {
                    if(display.shows(DataComponents.CONSUMABLE))actions.add(Component.translatable("hudinfo.food.clears").getString());
                } else if(action instanceof TeleportRandomlyConsumeEffect) {
                    if(display.shows(DataComponents.CONSUMABLE))actions.add(Component.translatable("hudinfo.food.teleport").getString());
                } else if(!(action instanceof PlaySoundConsumeEffect))standard=false;
            }
        }
        // Registered custom effects may alter nutrition in ways their public declaration does not describe.
        if(effects.stream().anyMatch(e->!e.value().id().startsWith("minecraft:")))standard=false;
        return new FoodValue(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(),stack.getHoverName().getString(),
            food.nutrition()<0?null:food.nutrition(),Float.isFinite(food.saturation())?food.saturation():null,
            consumable!=null,standard,food.canAlwaysEat(),effects,actions,hidden);
    }
    private static FoodValue.Effect effect(MobEffectInstance instance,Float probability,boolean vanillaTooltip,Minecraft client) {
        var holder=instance.getEffect();var effect=holder.value();var id=BuiltInRegistries.MOB_EFFECT.getKey(effect);
        var sprite=Hud.getMobEffectSprite(holder);var atlas=client.getAtlasManager().getAtlasOrThrow(AtlasIds.GUI);
        String icon=atlas.getSprite(sprite)==atlas.missingSprite()?null:sprite.toString();
        Integer level=instance.getAmplifier()<0 || instance.getAmplifier()==Integer.MAX_VALUE?null:instance.getAmplifier()+1;
        var value=new EffectValue(id.toString(),effect.getDisplayName().getString(),EffectValue.Category.valueOf(effect.getCategory().name()),
            level,instance.getDuration(),instance.isInfiniteDuration(),icon,client.level==null?Double.NaN:client.level.tickRateManager().tickrate());
        if(probability==null || !Float.isFinite(probability) || probability<0 || probability>1)probability=null;
        return new FoodValue.Effect(value,probability,effect.isInstantaneous(),vanillaTooltip);
    }
}
