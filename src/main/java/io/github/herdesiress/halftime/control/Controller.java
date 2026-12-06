package io.github.herdesiress.halftime.control;

import io.github.herdesiress.halftime.capture.FrameWindow.Summary;
import java.util.EnumMap;
import java.util.EnumSet;
import io.github.herdesiress.halftime.control.Diagnosis.Cause;

public final class Controller {
    private static final Actuator[] OPTIONS = {Actuator.CAP, Actuator.PARTICLES, Actuator.ENTITIES};
    private static final long SECOND = 1_000_000_000L;
    private final Config config;
    private final OutcomeStats learning;
    private final EnumMap<Actuator, Long> blockedUntil = new EnumMap<>(Actuator.class);
    private final EnumSet<Actuator> manual = EnumSet.noneOf(Actuator.class);
    private Adjustments overrides = Adjustments.NONE;
    private Trial trial;
    private GameSample lastGame = GameSample.EMPTY;
    private int badWindows;
    private long stableSince;
    private long changedAt;

    public Controller(Config config, OutcomeStats learning) {
        this.config = config;
        this.learning = learning;
    }

    public Decision update(long now, GameSample game, Summary frames, Diagnosis diagnosis, boolean active) {
        if (!active || !game.scene().eligible() || !lastGame.scene().context().equals(game.scene().context())) {
            lastGame = game;
            return clear();
        }

        boolean manualChange = detectManual(game);
        lastGame = game;
        if (manualChange) return new Decision(overrides, "manual ceiling changed");
        if (frames.frames() < 18) return new Decision(overrides, "insufficient frames");
        boolean stable = diagnosis.state() == Diagnosis.State.STABLE;
        if (stable) {
            badWindows = 0;
            if (stableSince == 0) stableSince = now;
        } else {
            stableSince = 0;
            badWindows++;
        }
        if (trial != null) return finishTrial(now, frames);
        if (stable && stableSince != 0 && now - stableSince >= config.recoverySeconds() * SECOND
            && now - changedAt >= config.cooldownSeconds() * SECOND) {
            return recover(now, game, frames);
        }
        if (diagnosis.state() != Diagnosis.State.DEGRADED || badWindows < 3 || diagnosis.confidence() < .6
            || (changedAt != 0 && now - changedAt < config.cooldownSeconds() * SECOND)) {
            return new Decision(overrides, "hold");
        }
        Actuator candidate = choose(now, game, diagnosis.cause());
        if (candidate == Actuator.NONE) return new Decision(overrides, "no eligible adjustment");
        return startTrial(now, frames, candidate, key(game, diagnosis.cause(), candidate),
            overrides.apply(candidate, game.settings().targetFps()), false);
    }

    private boolean detectManual(GameSample game) {
        boolean changed = false;
        if (game.settings().userCap() != lastGame.settings().userCap()) changed |= yieldToUser(Actuator.CAP);
        if (game.settings().particles() != lastGame.settings().particles()) changed |= yieldToUser(Actuator.PARTICLES);
        if (Double.compare(game.settings().entityDistance(), lastGame.settings().entityDistance()) != 0) changed |= yieldToUser(Actuator.ENTITIES);
        return changed;
    }

    private boolean yieldToUser(Actuator action) {
        boolean overridden = overrides.contains(action) || (trial != null && trial.actuator == action);
        if (overridden) {
            trial = null;
            manual.add(action);
            overrides = overrides.remove(action);
        }
        return overridden;
    }

    private Actuator choose(long now, GameSample game, Cause cause) {
        Actuator best = Actuator.NONE;
        double score = 0;
        for (Actuator actuator : OPTIONS) {
            if (!config.permits(actuator) || manual.contains(actuator) || overrides.contains(actuator)
                || now < blockedUntil.getOrDefault(actuator, Long.MIN_VALUE) || !relevant(actuator, game, cause)) continue;
            double estimated = learning.score(key(game, cause, actuator)) / config.cost(actuator);
            if (estimated > score) {
                score = estimated;
                best = actuator;
            }
        }
        return best;
    }

    private static boolean relevant(Actuator actuator, GameSample game, Cause cause) {
        return switch (actuator) {
            case CAP -> game.settings().targetFps() >= 45 && switch (cause) {
                case THERMAL, GPU, RENDER_CPU, BACKGROUND -> true;
                default -> false;
            };
            case PARTICLES -> game.settings().particles() < 2 && game.workload().liveParticles() > 20 && switch (cause) {
                case GC, MEMORY, CLIENT_TICK, RENDER_CPU, GPU -> true;
                default -> false;
            };
            case ENTITIES -> game.settings().entityDistance() >= .75 && game.workload().entities() > 30 && switch (cause) {
                case RENDER_CPU, GPU, CLIENT_TICK -> true;
                default -> false;
            };
            case NONE -> false;
        };
    }

    private Decision recover(long now, GameSample game, Summary frames) {
        Actuator highest = Actuator.NONE;
        for (Actuator actuator : Actuator.values()) {
            if (overrides.contains(actuator) && config.cost(actuator) > config.cost(highest)) highest = actuator;
        }
        if (highest == Actuator.NONE) return new Decision(overrides, "hold");
        return startTrial(now, frames, highest, key(game, Cause.UNKNOWN, highest), overrides.remove(highest), true);
    }

    private Decision startTrial(long now, Summary frames, Actuator actuator, String key, Adjustments replacement, boolean recovery) {
        trial = new Trial(now, actuator, key, overrides, frames, recovery);
        overrides = replacement;
        changedAt = now;
        return new Decision(overrides, (recovery ? "recover " : "try ") + actuator);
    }

    private Decision finishTrial(long now, Summary frames) {
        long age = now - trial.started;
        if (age < 2 * SECOND) return new Decision(overrides, "measuring");
        double oldTail = trial.before.p99();
        double oldRate = trial.before.stutterRate();
        double effectiveP99 = frames.p99();
        boolean worse = effectiveP99 > oldTail * 1.15 && effectiveP99 - oldTail > 3
            || frames.stutterRate() > oldRate + .035;
        if (!worse && age < 5 * SECOND) {
            trial.p99 += frames.p99();
            trial.stutters += frames.stutterRate();
            trial.samples++;
            return new Decision(overrides, "measuring");
        }
        double meanTail = (trial.p99 + effectiveP99) / (trial.samples + 1);
        double meanRate = (trial.stutters + frames.stutterRate()) / (trial.samples + 1);
        double benefit = Math.max(-2, Math.min(2, (oldTail - meanTail) / Math.max(1, oldTail)
            + 3 * (oldRate - meanRate)));
        boolean keep = !worse && (trial.recovery
            ? meanTail <= oldTail * 1.12 + 1 && meanRate <= oldRate + .01
            : benefit >= .10 && meanTail <= oldTail * 1.05 && meanRate <= oldRate + .005);
        String decision = (keep ? "keep " : "revert ") + trial.actuator
            + " p99 " + Math.round(oldTail) + "→" + Math.round(meanTail) + "ms";
        if (!trial.recovery) learning.record(trial.key, keep ? benefit : Math.min(-.25, benefit));
        if (!keep) {
            overrides = trial.original;
            blockedUntil.put(trial.actuator, now + config.cooldownSeconds() * (trial.recovery ? 1 : 4) * SECOND);
        }
        trial = null;
        badWindows = 0;
        stableSince = 0;
        changedAt = now;
        return new Decision(overrides, decision);
    }

    public Decision clear() {
        boolean hadOverrides = !overrides.equals(Adjustments.NONE);
        overrides = Adjustments.NONE;
        trial = null;
        badWindows = 0;
        stableSince = 0;
        return new Decision(overrides, hadOverrides ? "restore defaults" : "observe");
    }

    private static String key(GameSample game, Cause cause, Actuator actuator) {
        return game.scene().context() + "/" + cause + "/" + actuator;
    }

    private static final class Trial {
        final long started;
        final Actuator actuator;
        final String key;
        final Adjustments original;
        final Summary before;
        final boolean recovery;
        double p99;
        double stutters;
        int samples;

        Trial(long started, Actuator actuator, String key, Adjustments original, Summary before, boolean recovery) {
            this.started = started;
            this.actuator = actuator;
            this.key = key;
            this.original = original;
            this.before = before;
            this.recovery = recovery;
        }
    }

    public record Decision(Adjustments overrides, String message) {}
}
