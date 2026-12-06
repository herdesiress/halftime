package io.github.herdesiress.halftime.capture;

import com.sun.management.GarbageCollectionNotificationInfo;
import com.sun.management.ThreadMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import javax.management.NotificationEmitter;
import javax.management.NotificationListener;
import javax.management.ListenerNotFoundException;
import javax.management.openmbean.CompositeData;
import org.slf4j.Logger;

public final class JvmSensors implements AutoCloseable {
    private final MemoryMXBean memory = ManagementFactory.getMemoryMXBean();
    private final java.lang.management.ThreadMXBean threads = ManagementFactory.getThreadMXBean();
    private final AtomicReference<Pauses> pauses = new AtomicReference<>(Pauses.NONE);
    private final List<NotificationEmitter> emitters = new ArrayList<>();
    private final NotificationListener listener = (notification, unused) -> {
        if (!GarbageCollectionNotificationInfo.GARBAGE_COLLECTION_NOTIFICATION.equals(notification.getType())
            || !(notification.getUserData() instanceof CompositeData data)) return;
        var gc = GarbageCollectionNotificationInfo.from(data);
        if (!gc.getGcAction().equals("end of minor GC") && !gc.getGcAction().equals("end of major GC")) return;
        if (gc.getGcName().contains("Concurrent") || gc.getGcName().contains("Cycles")) return;
        long duration = gc.getGcInfo().getDuration();
        pauses.updateAndGet(old -> new Pauses(old.count + 1, old.total + duration, Math.max(old.max, duration)));
    };
    private final Logger logger;
    private long lastAllocation = -1;
    private long lastCpu = -1;
    private long lastSample;

    public JvmSensors(Logger logger) {
        this.logger = logger;
        for (var collector : ManagementFactory.getGarbageCollectorMXBeans()) {
            if (collector instanceof NotificationEmitter emitter) {
                emitter.addNotificationListener(listener, null, null);
                emitters.add(emitter);
            }
        }
    }

    public Sample sample(long now, long renderThread) {
        var heap = memory.getHeapMemoryUsage();
        long allocated = threads instanceof ThreadMXBean bean && bean.isThreadAllocatedMemoryEnabled()
            ? bean.getTotalThreadAllocatedBytes() : -1;
        long cpu = threads.isThreadCpuTimeSupported() && threads.isThreadCpuTimeEnabled() && renderThread > 0
            ? threads.getThreadCpuTime(renderThread) : -1;
        long elapsed = now - lastSample;
        double allocationRate = rate(lastAllocation, allocated, elapsed, 1e9);
        double renderCpu = rate(lastCpu, cpu, elapsed, 100);
        lastSample = now;
        lastAllocation = allocated;
        lastCpu = cpu;
        return new Sample(heap.getUsed(), heap.getCommitted(), heap.getMax(), allocationRate, renderCpu,
            pauses.getAndSet(Pauses.NONE));
    }

    private static double rate(long first, long last, long elapsed, double scale) {
        return first >= 0 && last >= first && elapsed > 0 ? (last - first) * scale / elapsed : -1;
    }

    @Override
    public void close() {
        for (var emitter : emitters) {
            try {
                emitter.removeNotificationListener(listener);
            } catch (ListenerNotFoundException error) {
                logger.debug("GC listener was already removed", error);
            }
        }
    }

    public record Pauses(int count, long total, long max) {
        static final Pauses NONE = new Pauses(0, 0, 0);
    }

    public record Sample(long heapUsed, long heapCommitted, long heapMax, double allocationBytesPerSecond,
                         double renderCpuPercent, Pauses pauses) {}
}
