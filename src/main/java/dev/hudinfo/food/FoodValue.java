package dev.hudinfo.food;

import dev.hudinfo.effect.EffectValue;
import java.util.List;

/** Detached component declarations. No item stack, registry holder or live effect instances. */
public record FoodValue(String id,String name,Integer nutrition,Float saturation,boolean consumable,boolean standard,
        boolean alwaysEat,List<Effect> effects,List<String> actions,boolean hiddenEffects) {
    public record Effect(EffectValue value,Float probability,boolean instant,boolean vanillaTooltip) {}
    public FoodValue { effects=List.copyOf(effects);actions=List.copyOf(actions); }
}
