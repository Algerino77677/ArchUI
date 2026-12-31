package dev.hudinfo.crop;

/** Conditional statistical model, never a clock. The policy keeps explicit assumptions separate from confirmed data. */
public final class GrowthEstimator {
    private GrowthEstimator() {}
    public enum State { MATURE, BLOCKED, UNKNOWN, ESTIMATE }
    public enum Stop { NONE, LOCAL_CONDITIONS, ASSUMED_ZERO_SPEED, INACTIVE_TICKS }
    public record Estimate(State state, Double expectedSeconds,boolean conditional,Integer assumedSpeed,Stop stop) {
        public Estimate(State state,Double expectedSeconds){this(state,expectedSeconds,false,null,Stop.NONE);}
    }
    public static Estimate predict(CropObservation.Forecast forecast,dev.hudinfo.config.CropOptions options,double tickRate) {
        return predict(forecast,options,tickRate,false);
    }
    public static Estimate predict(CropObservation.Forecast forecast,dev.hudinfo.config.CropOptions options,double tickRate,boolean frozen) {
        if(forecast==null)return new Estimate(State.UNKNOWN,null);
        if(forecast.steps()==0)return new Estimate(State.MATURE,0.0);
        Integer speed=options.effectiveRandomTickSpeed();
        Boolean ticking=frozen?Boolean.FALSE:speed!=null?Boolean.TRUE:null;
        var result=estimate(0,forecast.steps(),forecast.chance(),speed,tickRate,forecast.allowed(),ticking);
        return new Estimate(result.state(),result.expectedSeconds(),speed!=null,speed,result.stop());
    }
    /** Game-time seconds are always20 game ticks; tickrate changes wall-clock duration,not game minutes. */
    public static Estimate predict(CropObservation.Forecast forecast,dev.hudinfo.config.CropOptions options,
            Integer confirmedSpeed,Boolean confirmedTicking,boolean frozen) {
        if(forecast==null)return new Estimate(State.UNKNOWN,null);
        if(forecast.steps()==0)return new Estimate(State.MATURE,0.0);
        boolean confirmed=confirmedSpeed!=null&&options.estimateMode()!=dev.hudinfo.config.CropOptions.EstimateMode.CUSTOM;
        Integer speed=confirmed?confirmedSpeed:options.effectiveRandomTickSpeed();
        Boolean ticking=frozen||Boolean.FALSE.equals(confirmedTicking)?Boolean.FALSE:confirmed?confirmedTicking:speed==null?null:Boolean.TRUE;
        var result=estimate(0,forecast.steps(),forecast.chance(),speed,20.0,forecast.allowed(),ticking);
        return new Estimate(result.state(),result.expectedSeconds(),!confirmed&&speed!=null,speed,result.stop());
    }
    public static int percentage(int age,int maximum) {
        return maximum > 0 && age >= 0 && age <= maximum ? (int)Math.round(100.0 * age / maximum) : -1;
    }
    /** Native float division and floor are significant: CropBlock uses nextInt((int)(25 / speed) + 1). */
    public static double farmlandChance(float speed,boolean beetroot) {
        if (!Float.isFinite(speed) || speed < .5f || speed > 10) return Double.NaN;
        double chance = 1.0 / ((int)(25.0f / speed) + 1L);
        return beetroot ? chance * (2.0 / 3.0) : chance;
    }
    public static Estimate estimate(int age,int maximum,Double chance,Integer randomTickSpeed,
            Double ticksPerSecond,Boolean conditions,Boolean activelyTicking) {
        if (maximum <= 0 || age < 0 || age > maximum) return new Estimate(State.UNKNOWN,null);
        if (age == maximum) return new Estimate(State.MATURE,0.0);
        if (Boolean.FALSE.equals(activelyTicking)) return new Estimate(State.BLOCKED,null,false,null,Stop.INACTIVE_TICKS);
        if (Boolean.FALSE.equals(conditions)) return new Estimate(State.BLOCKED,null,false,null,Stop.LOCAL_CONDITIONS);
        if (Integer.valueOf(0).equals(randomTickSpeed)) return new Estimate(State.BLOCKED,null,false,null,Stop.ASSUMED_ZERO_SPEED);
        if (!Boolean.TRUE.equals(conditions) || !Boolean.TRUE.equals(activelyTicking) || chance == null
                || !Double.isFinite(chance) || chance <= 0 || chance > 1 || randomTickSpeed == null || randomTickSpeed < 0
                || ticksPerSecond == null || !Double.isFinite(ticksPerSecond) || ticksPerSecond <= 0)
            return new Estimate(State.UNKNOWN,null);
        // r draws with replacement per 4096-block section per game tick. Remaining successes are negative binomial.
        // Grouping draws into ticks changes this mean by less than one tick; HUD precision is whole minutes.
        double seconds = (maximum - age) * 4096.0 / (randomTickSpeed * chance * ticksPerSecond);
        return Double.isFinite(seconds) ? new Estimate(State.ESTIMATE,seconds) : new Estimate(State.UNKNOWN,null);
    }
}
