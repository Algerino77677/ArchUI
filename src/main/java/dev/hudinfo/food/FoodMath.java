package dev.hudinfo.food;

/** Minecraft 26.3 FoodData.add: direct saturation units, capped by the NEW food level. */
public final class FoodMath {
    private FoodMath() {}
    public record Prediction(Integer hunger, Float saturation, Integer hungerGain, Float saturationGain) {}
    public static Prediction predict(Integer hunger,Float saturation,Integer nutrition,Float addedSaturation,boolean permitted) {
        if(!permitted || hunger==null || hunger<0 || hunger>20 || nutrition==null || nutrition<0 || (long)hunger+nutrition>Integer.MAX_VALUE) return new Prediction(null,null,null,null);
        int after=(int)Math.clamp((long)hunger+nutrition,0,20);
        Float sat=null, gain=null;
        if(saturation!=null && Float.isFinite(saturation) && saturation>=0 && saturation<=hunger
                && addedSaturation!=null && Float.isFinite(addedSaturation)) {
            sat=Math.clamp(saturation+addedSaturation,0,after);gain=sat-saturation;
        }
        return new Prediction(after,sat,after-hunger,gain);
    }
    public static String number(Number value) {
        if(value==null || !Double.isFinite(value.doubleValue())) return "?";
        if(value instanceof Integer || value instanceof Long)return value.toString();
        float f=value.floatValue();var raw=new java.math.BigDecimal(Float.toString(f));
        var rounded=raw.setScale(3,java.math.RoundingMode.HALF_UP).stripTrailingZeros();
        if(rounded.signum()==0 && f!=0)return raw.stripTrailingZeros().toPlainString();
        boolean noise=Math.abs(raw.doubleValue()-rounded.doubleValue())<=Math.ulp(f)*2;
        return (noise?"":"≈")+rounded.toPlainString();
    }
    public static String probability(Float value) { return value==null?"?":new java.math.BigDecimal(Float.toString(value)).movePointRight(2).stripTrailingZeros().toPlainString(); }
    public static String signed(Number value) {
        if(value==null)return "?";String number=number(value),sign=value.doubleValue()>=0?"+":"";
        return number.startsWith("≈")?"≈"+sign+number.substring(1):sign+number;
    }
}
