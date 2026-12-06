package io.github.herdesiress.halftime.control;

public enum Actuator {
    NONE(0, 0), CAP(1, 0), PARTICLES(2, 0), ENTITIES(3, 0);

    private final int visualCost;
    private final int gameplayCost;

    Actuator(int visualCost, int gameplayCost) {
        this.visualCost = visualCost;
        this.gameplayCost = gameplayCost;
    }

    public int visualCost() { return visualCost; }
    public int gameplayCost() { return gameplayCost; }
}
