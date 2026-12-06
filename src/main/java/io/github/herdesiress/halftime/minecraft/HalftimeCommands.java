package io.github.herdesiress.halftime.minecraft;

import io.github.herdesiress.halftime.control.Adjustments;
import io.github.herdesiress.halftime.control.AnalysisLoop;
import io.github.herdesiress.halftime.control.Config;
import java.util.Locale;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.minecraft.network.chat.Component;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal;

final class HalftimeCommands {
    private final AnalysisLoop analysis;

    HalftimeCommands(AnalysisLoop analysis) {
        this.analysis = analysis;
    }

    void register() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registry) -> {
            var root = literal("halftime").executes(command -> {
                command.getSource().sendFeedback(Component.literal(analysis.publication().status()));
                return 1;
            });
            for (Config.Mode mode : Config.Mode.values()) {
                root.then(literal(mode.name().toLowerCase(Locale.ROOT)).executes(command -> {
                    LiveHooks.live = Adjustments.NONE;
                    boolean changed = analysis.setMode(mode);
                    LiveHooks.recording = changed && mode != Config.Mode.OFF;
                    command.getSource().sendFeedback(Component.literal(changed
                        ? "Halftime " + mode.name().toLowerCase(Locale.ROOT)
                        : "Halftime disabled after an error. See the client log."));
                    return changed ? 1 : 0;
                }));
            }
            root.then(literal("export").executes(command -> {
                boolean exporting = !analysis.capturing();
                if (!analysis.export(exporting)) {
                    command.getSource().sendError(Component.literal("Halftime is disabled. See the client log."));
                    return 0;
                }
                LiveHooks.recording = analysis.mode() != Config.Mode.OFF || exporting;
                command.getSource().sendFeedback(Component.literal(exporting
                    ? "Halftime is recording a CSV in config/halftime." : "Halftime CSV capture stopped."));
                return 1;
            }));
            root.then(literal("reset").executes(command -> {
                analysis.reset();
                LiveHooks.live = Adjustments.NONE;
                command.getSource().sendFeedback(Component.literal("Halftime profile reset requested."));
                return 1;
            }));
            root.then(literal("report").executes(command -> {
                command.getSource().sendFeedback(Component.literal(analysis.report()));
                return 1;
            }));
            dispatcher.register(root);
        });
    }
}
