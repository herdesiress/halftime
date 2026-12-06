package io.github.herdesiress.halftime.minecraft;

import java.lang.reflect.Method;
import org.slf4j.Logger;

final class IrisState {
    private final Logger logger;
    private final Method instance;
    private Method active;

    private IrisState(Logger logger, Method instance, Method active) {
        this.logger = logger;
        this.instance = instance;
        this.active = active;
    }

    static IrisState discover(boolean installed, Logger logger) {
        if (installed) {
            try {
                Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi", false, IrisState.class.getClassLoader());
                return new IrisState(logger, api.getMethod("getInstance"), api.getMethod("isShaderPackInUse"));
            } catch (ReflectiveOperationException | LinkageError error) {
                logger.warn("Iris shader status is unavailable", error);
            }
        }
        return new IrisState(logger, null, null);
    }

    boolean active() {
        if (active == null) return false;
        try {
            return (boolean) active.invoke(instance.invoke(null));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            logger.warn("Halftime stopped reading Iris shader status", error);
            active = null;
            return false;
        }
    }
}
