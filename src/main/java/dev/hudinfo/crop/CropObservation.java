package dev.hudinfo.crop;

/** Adapter output and the explicitly scoped event for which a mathematical model exists. */
public record CropObservation(CropDevelopment development,CropSnapshot.Conditions conditions,Forecast forecast) {
    public enum Goal { MATURITY, STEM_MATURITY, NEXT_SEGMENT }
    public record Forecast(int steps,Double chance,Boolean allowed,Goal goal) {}
}
