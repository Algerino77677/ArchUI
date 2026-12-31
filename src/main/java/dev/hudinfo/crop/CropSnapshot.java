package dev.hudinfo.crop;

/** Detached values only: no Level, BlockEntity, ItemStack, registry holder or render resource. */
public record CropSnapshot(long position,String blockId,String name,CropDevelopment development,Conditions conditions,
        GrowthEstimator.Estimate estimate,CropObservation.Goal goal) {
    public CropSnapshot(long position,String blockId,String name,int age,int maximum,Conditions conditions,GrowthEstimator.Estimate estimate){
        this(position,blockId,name,new CropDevelopment.Stages(age,maximum,age==maximum),conditions,estimate,CropObservation.Goal.MATURITY);
    }
    public int age(){return development.age()==null?-1:development.age();}
    public int maximum(){return development.maximum()==null?0:development.maximum();}
    public record Conditions(Integer light,boolean needsLight,String soil,Boolean validSoil,Integer moisture,
            Boolean crowded,Double chance,boolean complete) {
        public Boolean localGrowthAllowed() {
            if (Boolean.FALSE.equals(validSoil) || needsLight && light != null && light < 9) return false;
            return complete && Boolean.TRUE.equals(validSoil) && (!needsLight || light != null) ? true : null;
        }
    }
    public boolean mature() { return Boolean.TRUE.equals(development.mature()); }
    public int percentage() { return development.percentage()==null?-1:development.percentage(); }
}
