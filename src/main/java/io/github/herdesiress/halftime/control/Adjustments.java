package io.github.herdesiress.halftime.control;

public record Adjustments(int cap, boolean particles, double entityScale) {
    public static final Adjustments NONE = new Adjustments(Integer.MAX_VALUE, false, 1);

    public Adjustments apply(Actuator actuator, int targetFps) {
        return switch (actuator) {
            case CAP -> new Adjustments(Math.max(30, targetFps * 5 / 6 / 5 * 5), particles, entityScale);
            case PARTICLES -> new Adjustments(cap, true, entityScale);
            case ENTITIES -> new Adjustments(cap, particles, .8);
            case NONE -> this;
        };
    }

    public Adjustments remove(Actuator actuator) {
        return switch (actuator) {
            case CAP -> new Adjustments(Integer.MAX_VALUE, particles, entityScale);
            case PARTICLES -> new Adjustments(cap, false, entityScale);
            case ENTITIES -> new Adjustments(cap, particles, 1);
            case NONE -> this;
        };
    }

    public boolean contains(Actuator actuator) {
        return !equals(remove(actuator));
    }
}
