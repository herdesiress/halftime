package io.github.herdesiress.halftime.minecraft;

import io.github.herdesiress.halftime.control.Adjustments;
import io.github.herdesiress.halftime.control.AnalysisLoop;
import io.github.herdesiress.halftime.control.Config;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class HalftimeClient implements ClientModInitializer {
    private static final Logger LOGGER = LoggerFactory.getLogger("Halftime");

    @Override
    public void onInitializeClient() {
        var loader = FabricLoader.getInstance();
        Path directory = loader.getConfigDir().resolve("halftime");
        try {
            Files.createDirectories(directory);
            var analysis = new AnalysisLoop(directory, Config.load(directory.resolve("halftime.properties")), LiveHooks.FRAMES, LOGGER);
            var sensors = new GameSensors(analysis, IrisState.discover(loader.isModLoaded("iris"), LOGGER),
                loader.isModLoaded("sodium"), LOGGER);
            LiveHooks.recording = analysis.mode() != Config.Mode.OFF;
            ClientLifecycleEvents.CLIENT_STARTED.register(sensors::clientStarted);
            ClientTickEvents.START_CLIENT_TICK.register(sensors::startTick);
            ClientTickEvents.END_CLIENT_TICK.register(sensors::endTick);
            ClientLifecycleEvents.CLIENT_STOPPING.register(game -> {
                LiveHooks.live = Adjustments.NONE;
                LiveHooks.recording = false;
                analysis.close();
            });
            new HalftimeCommands(analysis).register();
        } catch (IOException | RuntimeException | LinkageError error) {
            LOGGER.error("Could not start Halftime", error);
        }
    }
}
