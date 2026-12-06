package io.github.herdesiress.halftime.minecraft;

import io.github.herdesiress.halftime.control.AnalysisLoop;
import io.github.herdesiress.halftime.control.Config;
import io.github.herdesiress.halftime.control.GameSample;
import io.github.herdesiress.halftime.control.Adjustments;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;

final class GameSensors {
    private final AnalysisLoop analysis;
    private final Logger LOGGER;
    private final IrisState iris;
    private final boolean sodium;
    private ClientLevel level;
    private Vec3 location;
    private long epoch;
    private long holdUntil;
    private long nextSnapshot = Long.MIN_VALUE;
    private long tickStart;
    private double tickPeak;
    private int refreshRate = 60;
    private String worldKey = "";

    GameSensors(AnalysisLoop analysis, IrisState iris, boolean sodium, Logger logger) {
        this.analysis = analysis;
        this.iris = iris;
        this.sodium = sodium;
        this.LOGGER = logger;
    }

    void clientStarted(Minecraft game) {
        refreshRate = displayRefresh(game, 60);
    }

    void startTick(Minecraft game) {
        if (LiveHooks.recording) tickStart = System.nanoTime();
    }

    void endTick(Minecraft game) {
        try {
            update(game);
        } catch (RuntimeException | LinkageError error) {
            LiveHooks.recording = false;
            LiveHooks.live = Adjustments.NONE;
            analysis.setMode(Config.Mode.OFF);
            LOGGER.error("Halftime disabled after a game sensor error", error);
        }
    }

    private void update(Minecraft game) {
        var mode = analysis.mode();
        LiveHooks.recording = mode != Config.Mode.OFF || analysis.capturing();
        if (!LiveHooks.recording) {
            LiveHooks.live = Adjustments.NONE;
            return;
        }
        long now = System.nanoTime();
        if (tickStart != 0) tickPeak = Math.max(tickPeak, (now - tickStart) / 1e6);
        boolean focused = game.isWindowActive();
        ClientLevel current = game.level;
        boolean eligible = focused && current != null && game.player != null && game.screen == null
            && game.getOverlay() == null && !game.isPaused();
        if (current != level) {
            level = current;
            location = null;
            worldKey = current == null ? "" : worldKey(game);
            nextSnapshot = Long.MIN_VALUE;
            epoch++;
            holdUntil = now + 10_000_000_000L;
        }
        if (!eligible) holdUntil = now + 5_000_000_000L;
        if (eligible) {
            Vec3 position = game.player.position();
            if (location != null && position.distanceToSqr(location) > 256) {
                holdUntil = now + 8_000_000_000L;
                epoch++;
            }
            location = position;
        }
        eligible &= now >= holdUntil;
        var publication = analysis.publication();
        int userCap = game.options.framerateLimit().get();
        int particles = game.options.particles().get().ordinal();
        double entityDistance = game.options.entityDistanceScaling().get();
        GameSample origin = publication.game();
        LiveHooks.live = mode == Config.Mode.ACTIVE && eligible && now < publication.expiresAt() && origin.scene().epoch() == epoch
            && origin.settings().userCap() == userCap && origin.settings().particles() == particles
            && Double.compare(origin.settings().entityDistance(), entityDistance) == 0
            ? publication.overrides() : Adjustments.NONE;
        if (now < nextSnapshot) return;
        nextSnapshot = now + 1_000_000_000L;
        refreshRate = displayRefresh(game, refreshRate);
        int target = Math.min(refreshRate, userCap >= 260 ? refreshRate : userCap);
        var server = game.getSingleplayerServer();
        var dispatcher = sodium ? null : game.levelRenderer.getSectionRenderDispatcher();
        String context = current == null ? "" : worldKey + "/" + current.dimension().identifier()
            + (iris.active() ? "/shader" : "/default");
        analysis.setGame(new GameSample(new GameSample.Scene(epoch, context, eligible),
            new GameSample.Settings(Math.max(10, target), userCap, particles, entityDistance),
            new GameSample.Workload(Thread.currentThread().threadId(), tickPeak,
            server == null ? -1 : server.getAverageTickTimeNanos() / 1e6,
            dispatcher == null ? -1 : dispatcher.getCompileQueueSize(),
            current == null ? -1 : current.getEntityCount(),
            current == null ? -1 : current.getGloballyRenderedBlockEntities().size(),
            Integer.parseInt(game.particleEngine.countParticles()))));
        tickPeak = 0;
    }

    private static int displayRefresh(Minecraft game, int fallback) {
        int refresh = game.getWindow().getRefreshRate();
        return refresh > 0 ? refresh : fallback;
    }

    private static String worldKey(Minecraft game) {
        var dedicated = game.getCurrentServer();
        var integrated = game.getSingleplayerServer();
        String identifier = dedicated != null ? dedicated.ip : integrated != null
            ? integrated.getWorldPath(LevelResource.ROOT).toString() : "local";
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(identifier.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash, 0, 8);
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException("SHA-256 unavailable", error);
        }
    }

}
