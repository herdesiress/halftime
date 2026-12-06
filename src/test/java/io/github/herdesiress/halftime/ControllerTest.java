package io.github.herdesiress.halftime;

import io.github.herdesiress.halftime.capture.FrameWindow.Summary;
import io.github.herdesiress.halftime.control.Config;
import io.github.herdesiress.halftime.control.Controller;
import io.github.herdesiress.halftime.control.Diagnosis;
import io.github.herdesiress.halftime.control.GameSample;
import io.github.herdesiress.halftime.control.OutcomeStats;
import io.github.herdesiress.halftime.control.Adjustments;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;

final class ControllerTest {
    private static final long SECOND = 1_000_000_000L;
    private static final Summary BAD = new Summary(60, 15, 39, 54, 54, 18, 18, 10);
    private static final Summary STABLE = new Summary(60, 15, 19, 21, 21, 48, 48, 0);
    private static final Diagnosis GPU = new Diagnosis(Diagnosis.Cause.GPU, .75, 23);
    private static final Diagnosis GOOD = new Diagnosis(null, .9, 23, Diagnosis.State.STABLE);

    @TempDir
    Path directory;

    @Test
    void revertsRegression() throws Exception { checkController(directory, false); }

    @Test
    void recoversQuality() throws Exception { checkController(directory, true); }

    @Test
    void respectsManualChangeAndContext() throws Exception { checkManualAndContext(directory); }

    private static Controller controller(Path directory) throws Exception {
        return new Controller(new Config(Config.Mode.ACTIVE, 33.3, 25, 5, true, true, true, false, 1, 2, 3),
            new OutcomeStats(directory.resolve("profiles.properties")));
    }

    private static void checkController(Path directory, boolean improve) throws Exception {
        Controller controller = controller(directory);
        GameSample game = world("base", 120);
        for (int s = 10; s < 14; s++) {
            var decision = controller.update(s * SECOND, game, BAD, GPU, s > 10);
            if (s < 13) assertEquals(Adjustments.NONE, decision.overrides(), "must wait for a trend in active mode");
            else assertEquals(50, decision.overrides().cap(), "first trial should use the cheap cap");
        }

        Summary outcome = improve ? STABLE : new Summary(60, 16, 38, 78, 78, 12, 12, 16);
        for (int s = 14; s <= 18; s++) {
            var decision = controller.update(s * SECOND, game, outcome, improve ? GOOD : GPU, true);
            if (!improve && s == 15) {
                assertTrue(decision.overrides().equals(Adjustments.NONE) && decision.message().contains("revert"),
                    "watchdog must revert a regression after two seconds");
            }
        }
        if (!improve) {
            var decision = controller.update(19 * SECOND, game, BAD, GPU, false);
            assertEquals(Adjustments.NONE, decision.overrides(), "monitor mode must restore the normal cap");
            return;
        }
        var holding = controller.update(20 * SECOND, game, STABLE, GOOD, true);
        assertEquals(50, holding.overrides().cap(), "successful trial should be retained");
        var recovered = controller.update(46 * SECOND, game, STABLE, GOOD, true);
        assertEquals(Adjustments.NONE, recovered.overrides(), "stable window should try restoring quality");
    }

    private static void checkManualAndContext(Path directory) throws Exception {
        Controller controller = controller(directory);
        GameSample game = world("base", 120);
        for (int s = 10; s <= 13; s++) controller.update(s * SECOND, game, BAD, GPU, true);
        var decision = controller.update(14 * SECOND, world("base", 100), BAD, GPU, true);
        assertTrue(decision.overrides().equals(Adjustments.NONE) && decision.message().contains("manual"),
            "manual limit change must cancel the override");
        decision = controller.update(17 * SECOND, world("nether", 100), BAD, GPU, true);
        assertEquals(Adjustments.NONE, decision.overrides(), "dimension changes must clear adaptation");
    }

    private static GameSample world(String context, int cap) {
        return new GameSample(new GameSample.Scene(1, context, true), new GameSample.Settings(60, cap, 0, 1),
            new GameSample.Workload(1, 2, -1, 0, 75, 0, 60));
    }
}
