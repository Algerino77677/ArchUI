package dev.hudinfo.food;

import dev.hudinfo.config.ConfigStore;
import dev.hudinfo.config.FoodOptions;
import dev.hudinfo.config.HudConfig;
import dev.hudinfo.effect.EffectTime;
import dev.hudinfo.equipment.EquipmentInfo;
import dev.hudinfo.module.TooltipModule;
import dev.hudinfo.theme.ThemeStyle;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;

/** Two held declarations and one hovered request. No retained mutable ItemStack or server access. */
public final class FoodInfo implements TooltipModule {
    private final ConfigStore configs;
    private final ItemStackTemplate[] keys=new ItemStackTemplate[2];
    private final FoodValue[] values=new FoodValue[2];
    private ItemStackTemplate hoverKey,pending;
    private FoodValue hover;
    private int hoverAge;
    private WeakReference<ClientLevel> world=new WeakReference<>(null);
    private WeakReference<LocalPlayer> player=new WeakReference<>(null);
    private Integer hunger;
    private boolean canEatOrdinary;
    private double tickRate;
    private long revision,reads;
    private boolean dirty=true;
    private Object optionsIdentity;
    private FoodOptions cachedOptions=FoodOptions.defaults();
    private com.google.gson.JsonObject previewSettings;
    private FoodOptions previewOptions=FoodOptions.defaults();
    private final java.util.Map<FoodValue,FoodMath.Prediction> predictions=new java.util.IdentityHashMap<>();
    private final java.util.Map<FoodValue,List<Component>> textCache=new java.util.IdentityHashMap<>();
    private final java.util.Map<FoodValue,List<Component>> worldTextCache=new java.util.IdentityHashMap<>();
    private final java.util.IdentityHashMap<Component,Integer> tooltipRowCosts=new java.util.IdentityHashMap<>();
    private int tooltipCostWidth;
    private long predictionCalculations;
    public FoodInfo(ConfigStore configs) { this.configs=configs; }
    @Override public String id() { return "food_info"; }
    public FoodOptions options() {
        var settings=configs.current().module(id()).settings;
        if(settings!=optionsIdentity){optionsIdentity=settings;cachedOptions=FoodOptions.read(settings);textCache.clear();worldTextCache.clear();tooltipRowCosts.clear();}
        return cachedOptions;
    }

    public FoodOptions options(HudConfig view) {
        if (view == configs.current()) return options();
        var settings = view.module(id()).settings;
        if (!java.util.Objects.equals(settings, previewSettings)) {
            previewSettings = settings == null ? null : settings.deepCopy();
            previewOptions = FoodOptions.read(settings);
        }
        return previewOptions;
    }
    public long revision() { return revision; }
    public long reads() { return reads; }
    public long predictionCalculations() { return predictionCalculations; }
    public Integer hunger() { return hunger; }
    /** Vanilla sends saturation only on health/food/zero-boundary changes, so its float is not reliable current state. */
    public Float saturation() { return null; }
    public FoodValue value(int hand) { return values[hand]; }
    public int cachedCount() { return (keys[0]==null?0:1)+(keys[1]==null?0:1)+(hoverKey==null?0:1)+(pending==null?0:1); }
    public boolean permitted(FoodValue food) { return food!=null && food.standard() && (canEatOrdinary || food.alwaysEat()); }
    public FoodMath.Prediction prediction(FoodValue food) {
        var cached=predictions.get(food);if(cached!=null)return cached;
        var result=FoodMath.predict(hunger,saturation(),food==null?null:food.nutrition(),food==null?null:food.saturation(),permitted(food));
        if(predictions.size()>=4)predictions.clear();predictions.put(food,result);predictionCalculations++;return result;
    }
    public int previewHand(Minecraft client) {
        if(client.player==null)return -1;
        if(client.player.isUsingItem())return client.player.getUsedItemHand()==InteractionHand.MAIN_HAND?0:1;
        if(permitted(values[0]))return 0;
        // A non-food consumable in the main hand takes precedence; do not promise an offhand meal.
        if(client.player.getMainHandItem().has(DataComponents.CONSUMABLE))return -1;
        return permitted(values[1])?1:-1;
    }

    /** A pinned forecast describes one explicitly chosen meal. Automatic respects the active use hand. */
    public int forecastHand(Minecraft client, FoodOptions options) {
        if (client.player == null) return -1;
        int selected = switch (options.forecastHand()) {
            case AUTO -> previewHand(client);
            case MAIN_HAND -> 0;
            case OFF_HAND -> 1;
        };
        return selected >= 0 && permitted(values[selected]) ? selected : -1;
    }
    @Override public void tick(Minecraft client,HudConfig.Module settings) {
        long before=revision;
        if(client.player==null || client.level==null || !client.player.isAlive()) { clear();return; }
        if(world.get()!=client.level || player.get()!=client.player) { clear();world=new WeakReference<>(client.level);player=new WeakReference<>(client.player); }
        int next=client.player.getFoodData().getFoodLevel();Integer valid=next>=0 && next<=20?next:null;
        boolean eat=client.player.canEat(false);double rate=client.level.tickRateManager().tickrate();
        if(!java.util.Objects.equals(hunger,valid) || eat!=canEatOrdinary) { hunger=valid;canEatOrdinary=eat;revision++; }
        if(rate!=tickRate) { tickRate=rate;dirty=true; }
        for(int hand=0;hand<2;hand++) {
            var live=hand==0?client.player.getMainHandItem():client.player.getOffhandItem();
            var key=matches(keys[hand],live)?keys[hand]:key(live);
            if(dirty || !java.util.Objects.equals(key,keys[hand])) { keys[hand]=key;values[hand]=key==null?null:inspect(live,client);revision++; }
        }
        if(dirty) { hoverKey=null;hover=null;revision++; }
        if(pending!=null) { hoverKey=pending;pending=null;hover=inspect(hoverKey.create(),client);hoverAge=0;predictions.clear();textCache.clear();worldTextCache.clear();tooltipRowCosts.clear(); }
        else if(++hoverAge>20 && hoverKey!=null) { hoverKey=null;hover=null;predictions.clear();textCache.clear();worldTextCache.clear();tooltipRowCosts.clear(); }
        if(revision!=before){predictions.clear();textCache.clear();worldTextCache.clear();tooltipRowCosts.clear();}
        dirty=false;
    }
    private FoodValue inspect(ItemStack stack,Minecraft client) { reads++;return FoodReader.read(stack,client); }
    private static ItemStackTemplate key(ItemStack stack) { return stack.isEmpty() || !stack.has(DataComponents.FOOD)?null:ItemStackTemplate.fromNonEmptyStack(stack,1); }
    private static boolean matches(ItemStackTemplate template, ItemStack stack){
        return template!=null && !stack.isEmpty() && template.item().value()==stack.getItem()
            && template.components().equals(stack.getComponentsPatch());
    }
    public FoodValue request(ItemStack stack) {
        if(stack.isEmpty() || !stack.has(DataComponents.FOOD))return null;
        for(int hand=0;hand<2;hand++)if(matches(keys[hand],stack))return values[hand];
        if(matches(hoverKey,stack)){hoverAge=0;return hover;}
        if(!matches(pending,stack))pending=key(stack);
        return null;
    }
    private int tooltipRowCost(Component row,Minecraft client,int width){
        if(tooltipCostWidth!=width || tooltipRowCosts.size()>=32){tooltipCostWidth=width;tooltipRowCosts.clear();}
        var cached=tooltipRowCosts.get(row);
        if(cached!=null)return cached;
        int cost=client.font.split(row,width).size();
        tooltipRowCosts.put(row,cost);
        return cost;
    }

    public List<Component> lines(FoodValue food, FoodOptions options, boolean tooltip) {
        if(food==null)return List.of();
        var cache=tooltip?textCache:worldTextCache;
        boolean liveOptions=options.equals(options());
        if(liveOptions){
            var cached=cache.get(food);
            if(cached!=null)return cached;
        }
        var lines=new ArrayList<Component>();
        boolean detailed=tooltip?options.mode()==FoodOptions.Mode.DETAILED:options.worldMode()==FoodOptions.WorldMode.DETAILED;
        boolean hungerRow=options.showHunger() && food.nutrition()!=null;
        boolean saturationRow=options.showSaturation() && food.saturation()!=null;
        // Keep separate keys if an optional provider can supply just one of the two values.
        if(tooltip && options.mode()==FoodOptions.Mode.MINIMAL && hungerRow && saturationRow
            && (!APPLE_SKIN_TOOLTIP || food.nutrition()>0 && food.saturation()>0 && Float.isFinite(food.saturation()))) {
            lines.add(Component.translatable("hudinfo.food.pair",FoodMath.signed(food.nutrition()),FoodMath.signed(food.saturation())));
        } else {
            if(hungerRow)lines.add(Component.translatable(
                detailed?"hudinfo.food.nutrition_detail":"hudinfo.food.nutrition",FoodMath.signed(food.nutrition()),FoodMath.number(food.nutrition())));
            if(saturationRow)lines.add(Component.translatable("hudinfo.food.saturation",FoodMath.signed(food.saturation())));
        }
        if(tooltip && options.mode()==FoodOptions.Mode.CONTEXTUAL && options.showHunger() && options.showPredicted() && permitted(food)){
            var prediction=prediction(food);
            if(prediction.hungerGain()!=null && prediction.hungerGain()>0)lines.add(Component.translatable(
                "hudinfo.food.predicted_hunger",prediction.hunger(),FoodMath.signed(prediction.hungerGain())));
        }
        if(detailed && options.showEffects()) {
            for(String action:food.actions())lines.add(Component.literal(action));
            if(food.hiddenEffects() || !food.standard())lines.add(Component.translatable("hudinfo.food.declarations"));
        }
        var result=List.copyOf(lines);
        if(liveOptions){if(cache.size()>=4)cache.clear();cache.put(food,result);}
        return result;
    }

    public static Component chance(FoodValue.Effect effect,boolean showProbability) {
        String key=effect.probability()==null?"unknown_chance":effect.probability()==1f?"guaranteed":"possible";
        var label=Component.translatable("hudinfo.food."+key);
        if(showProbability && effect.probability()!=null && effect.probability()!=1f) label.append(" ("+FoodMath.probability(effect.probability())+"%)");
        if(effect.instant())label.append(Component.translatable("hudinfo.food.instant"));
        return label;
    }
    @Override public void appendTooltip(ItemStack stack,Item.TooltipContext context,TooltipFlag flags,ThemeStyle style,List<Component> existing,List<Component> additions) {
        var options=options();
        if(!options.showTooltip() || EquipmentInfo.hasKey(existing,"hudinfo.food.header"))return;
        var food=request(stack);if(food==null)return;
        var base=lines(food,options,true);
        var rows=new ArrayList<>(base);
        if(options.mode()==FoodOptions.Mode.DETAILED && options.showEffects())for(var effect:food.effects()) {
            // Potion/stew descriptions already supplied by vanilla stay in place once.
            if(effect.vanillaTooltip() && (stack.has(DataComponents.POTION_CONTENTS) || flags.isCreative()))continue;
            var value=effect.value();
            if(existing.stream().anyMatch(line->line.getString().contains(value.name())))continue;
            var line=Component.empty();
            if(value.sprite()!=null)line.append(Component.object(new net.minecraft.network.chat.contents.objects.AtlasSprite(
                net.minecraft.data.AtlasIds.GUI,net.minecraft.resources.Identifier.parse(value.sprite())),Component.empty()).withColor(0xFFFFFF)).append(" ");
            line.append(value.name()+" "+(value.level()==null?"?":value.level()));
            if(!effect.instant())line.append(" · "+EffectTime.format(value.ticks(),value.infinite(),value.ticksPerSecond(),Component.translatable("hudinfo.effect.seconds_suffix").getString(),"?"));
            rows.add(line.append(" · ").append(chance(effect,options.showProbability())));
        }
        if (APPLE_SKIN_TOOLTIP && hasAppleSkinOverlay(existing)) {
            var properties = stack.get(DataComponents.FOOD);
            if (properties != null) rows.removeIf(row -> coveredByAppleSkin(row, properties));
        }
        if(rows.isEmpty())return;
        var client=Minecraft.getInstance();int budget=Math.max(0,(client.getWindow().getGuiScaledHeight()-32)/(dev.hudinfo.theme.NativeTypography.lineHeight(client.font)+1)-existing.size()-2);
        if(budget==0)return;
        additions.add(Component.translatable("hudinfo.food.header").withColor(Integer.parseInt(style.accent,16)));
        // Preserve numerical strings; native tooltip wrapping handles screen width.
        for(int i=0;i<rows.size();i++) {
            var row=rows.get(i);
            int cost=tooltipRowCost(row,client,Math.max(60,Math.min(160,client.getWindow().getGuiScaledWidth()-24)));
            if(cost>budget || cost==budget && i<rows.size()-1){additions.add(Component.translatable("hudinfo.food.more",rows.size()-i));break;}
            if(existing.stream().noneMatch(line->line.getString().equals(row.getString()))) { additions.add(row.copy().withColor(Integer.parseInt(style.text,16)));budget-=cost; }
        }
    }
    /**
     * AppleSkin's verified 3.0.10 tooltip component supplies the positive nominal food values.
     * Other ArchUI rows, including effects and a supported forecast, stay in the tooltip.
     */
    public static void preferAppleSkinFoodValues(ItemStack stack, List<Component> lines) {
        if (!APPLE_SKIN_TOOLTIP || lines == null || !hasAppleSkinOverlay(lines)) return;
        var food = stack.get(DataComponents.FOOD);
        if (food == null) return;

        int header = -1;
        for (int i = 0; i < lines.size(); i++) {
            if (isKey(lines.get(i), "hudinfo.food.header")) {
                header = i;
                break;
            }
        }
        if (header < 0) return;

        var ownRows = lines.subList(header + 1, lines.size());
        boolean removed = ownRows.removeIf(row -> coveredByAppleSkin(row, food));
        if (removed && (ownRows.isEmpty() || isAppleSkinOverlay(ownRows.getFirst()))) lines.remove(header);
    }

    private static final boolean APPLE_SKIN_TOOLTIP = FabricLoader.getInstance().getModContainer("appleskin")
        .map(mod -> mod.getMetadata().getVersion().getFriendlyString().equals("3.0.10+mc26.3")).orElse(false);

    // Read the verified optional integration's live settings; the original HUD owns rendering.
    private static final java.lang.reflect.Field[] APPLE_SKIN_HUD = appleSkinHudFields();

    private static java.lang.reflect.Field[] appleSkinHudFields(){
        if(!APPLE_SKIN_TOOLTIP)return null;
        try{
            var type=Class.forName("squeek.appleskin.ModConfig");
            return new java.lang.reflect.Field[]{type.getField("INSTANCE"),type.getField("showFoodValuesHudOverlay"),
                type.getField("showFoodValuesHudOverlayWhenOffhand")};
        }catch(ReflectiveOperationException | LinkageError ignored){return null;}
    }

    /** The inspected Fabric version owns the native forecast and exposes its master toggle. */
    public static boolean appleSkinForecastEnabled() {
        if (APPLE_SKIN_HUD == null) return false;
        try {
            var config = APPLE_SKIN_HUD[0].get(null);
            return config != null && APPLE_SKIN_HUD[1].getBoolean(config);
        } catch (IllegalAccessException ignored) { return false; }
    }

    public boolean appleSkinCovers(Minecraft client,int hand){
        if(APPLE_SKIN_HUD==null || hand!=previewHand(client) || !permitted(values[hand]))return false;
        var prediction=prediction(values[hand]);
        if(prediction.hungerGain()==null || prediction.hungerGain()<=0)return false;
        try{
            var config=APPLE_SKIN_HUD[0].get(null);
            return config!=null && APPLE_SKIN_HUD[1].getBoolean(config)
                && (hand==0 || APPLE_SKIN_HUD[2].getBoolean(config));
        }catch(IllegalAccessException ignored){return false;}
    }

    private static boolean isAppleSkinOverlay(Component line) {
        return line.getClass().getName().equals("squeek.appleskin.client.TooltipOverlayHandler$FoodOverlayTextComponent");
    }

    private static boolean hasAppleSkinOverlay(List<Component> lines) {
        return lines.stream().anyMatch(FoodInfo::isAppleSkinOverlay);
    }

    private static boolean coveredByAppleSkin(Component line, FoodProperties food) {
        return food.nutrition() > 0 && Float.isFinite(food.saturation()) && food.saturation() > 0 && isKey(line, "hudinfo.food.pair")
            || food.nutrition() > 0 && (isKey(line, "hudinfo.food.nutrition") || isKey(line, "hudinfo.food.nutrition_detail"))
            || Float.isFinite(food.saturation()) && food.saturation() > 0 && isKey(line, "hudinfo.food.saturation");
    }

    private static boolean isKey(Component line, String key) {
        return line.getContents() instanceof TranslatableContents contents && contents.getKey().equals(key);
    }

    private void clear() {
        if(cachedCount()>0 || hunger!=null)revision++;
        for(int i=0;i<2;i++){keys[i]=null;values[i]=null;} hoverKey=null;pending=null;hover=null;hunger=null;hoverAge=0;dirty=true;
        world.clear();player.clear();
        predictions.clear();textCache.clear();worldTextCache.clear();tooltipRowCosts.clear();
    }
    @Override public void onWorldLeave(){clear();}
    @Override public void onDisable(Minecraft client){clear();}
    @Override public void onResourcesReloaded(){dirty=true;hoverKey=null;hover=null;pending=null;predictions.clear();textCache.clear();worldTextCache.clear();tooltipRowCosts.clear();revision++;}
}
