package dev.hudinfo.crop;

/** Value-only development models. A segment counter is never a whole-plant percentage. */
public sealed interface CropDevelopment {
    default Integer age(){return null;}
    default Integer maximum(){return null;}
    default Integer percentage(){return age()!=null && maximum()!=null ? GrowthEstimator.percentage(age(),maximum()) : null;}
    default Boolean mature(){return null;}
    default Boolean harvestable(){return null;}
    default Boolean canGrow(){return null;}
    record Stages(int stage,int last,boolean ready) implements CropDevelopment {
        public Integer age(){return stage;} public Integer maximum(){return last;}
        public Boolean mature(){return stage==last;} public Boolean harvestable(){return ready;}
    }
    record Column(int height,Integer naturalLimit,boolean complete,Boolean space,Boolean canGrow,
                  String statusKey,Integer tipAge) implements CropDevelopment {}
    record Stem(int stage,Boolean fruitPresent,Boolean canGrow,boolean attached) implements CropDevelopment {
        public Integer age(){return stage;} public Integer maximum(){return 7;}
        public Boolean mature(){return stage==7;} public Boolean harvestable(){return fruitPresent;}
    }
    record Conditional(String statusKey,Integer phase,Boolean canGrow,Boolean harvestable,Boolean space) implements CropDevelopment {}
    record Unknown() implements CropDevelopment {}
}
