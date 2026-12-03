package farm;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/** Swing'den bağımsız saat ve iş parçacığı yaşam döngüsü. Her motor bir kez başlatılır. */
public final class SimulationEngine implements AutoCloseable {
    public static final int DURATION_SECONDS = 90;
    private final Scenario scenario;
    private final Consumer<FarmSnapshot> onSnapshot;
    private final Consumer<SimulationResult> onComplete;
    private volatile boolean running;
    private volatile boolean cancelled;
    private volatile FeederMonitor feeder;
    private Thread coordinator;
    private boolean started;

    public SimulationEngine(Scenario scenario, Consumer<FarmSnapshot> onSnapshot,
                            Consumer<SimulationResult> onComplete) {
        if (scenario == null) throw new IllegalArgumentException("Senaryo gerekli.");
        this.scenario = scenario;
        this.onSnapshot = onSnapshot;
        this.onComplete = onComplete;
    }

    public synchronized void start() {
        if (started) throw new IllegalStateException("Yeni deneme için yeni bir SimulationEngine oluşturun.");
        started = true;
        cancelled = false;
        running = true;
        coordinator = new Thread(new Runnable() {
            @Override public void run() {
                SimulationResult result = null;
                try {
                    result = execute(scenario.configs(), DURATION_SECONDS, true);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                } finally {
                    running = false;
                }
                if (result != null && !cancelled && onComplete != null) onComplete.accept(result);
            }
        }, "Ciftlik-Saat");
        coordinator.setDaemon(true);
        coordinator.start();
    }

    /** EDT'yi bekletmez; monitör tüm Condition bekleyişlerini hemen uyandırır. */
    public void stop() {
        cancelled = true;
        running = false;
        FeederMonitor current = feeder;
        if (current != null) current.close();
        Thread clock;
        synchronized (this) {
            clock = coordinator;
        }
        if (clock != null) clock.interrupt();
    }

    public boolean isRunning() {
        return running;
    }

    @Override public void close() {
        stop();
    }

    /** Test/komut satırı çalışması: aynı on thread ve aynı monitör; yalnızca duvar saati beklenmez. */
    public static SimulationResult runFast(Scenario scenario) {
        return runFast(scenario, scenario.configs(), DURATION_SECONDS);
    }

    static SimulationResult runFast(List<ChickenConfig> configs) {
        return runFast(Scenario.STANDARD, configs, DURATION_SECONDS);
    }

    static SimulationResult runFast(List<ChickenConfig> configs, int durationSeconds) {
        return runFast(Scenario.STANDARD, configs, durationSeconds);
    }

    private static SimulationResult runFast(Scenario scenario, List<ChickenConfig> configs, int durationSeconds) {
        SimulationEngine engine = new SimulationEngine(scenario, null, null);
        try {
            return engine.execute(configs, durationSeconds, false);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Hızlı simülasyon kesildi.", interrupted);
        }
    }

    private SimulationResult execute(List<ChickenConfig> configs, int durationSeconds, boolean realTime)
            throws InterruptedException {
        if (durationSeconds < 0) throw new IllegalArgumentException("Süre negatif olamaz.");
        FeederMonitor monitor = new FeederMonitor(configs);
        feeder = monitor;
        List<Chicken> workers = new ArrayList<Chicken>();
        List<FarmSnapshot> history = new ArrayList<FarmSnapshot>();
        try {
            if (cancelled) return null;
            List<ChickenConfig> orderedConfigs = monitor.orderedConfigs();
            for (int index = 0; index < orderedConfigs.size(); index++) {
                Chicken worker = new Chicken(orderedConfigs.get(index), index, monitor);
                workers.add(worker);
                worker.start();
            }
            long startNanos = System.nanoTime();
            FarmSnapshot initial = monitor.initialSnapshot();
            history.add(initial);
            if (onSnapshot != null && !cancelled) onSnapshot.accept(initial);
            for (int second = 1; second <= durationSeconds; second++) {
                if (realTime) awaitSecond(startNanos + TimeUnit.SECONDS.toNanos(second));
                if (cancelled) return null;
                FarmSnapshot snapshot = monitor.advanceTo(second);
                if (snapshot == null) return null;
                history.add(snapshot);
                if (onSnapshot != null && !cancelled) onSnapshot.accept(snapshot);
            }
            return cancelled ? null : new SimulationResult(scenario, history);
        } finally {
            monitor.close();
            // Durdurmayı çağıran EDT beklemez; thread birleştirme saat thread'inde yapılır.
            boolean interrupted = Thread.interrupted();
            for (Chicken worker : workers) {
                while (worker.isAlive()) {
                    try {
                        worker.join();
                    } catch (InterruptedException interruption) {
                        interrupted = true;
                    }
                }
            }
            feeder = null;
            if (interrupted) Thread.currentThread().interrupt();
        }
    }

    private void awaitSecond(long targetNanos) throws InterruptedException {
        long remaining;
        while (!cancelled && (remaining = targetNanos - System.nanoTime()) > 0L) {
            TimeUnit.NANOSECONDS.sleep(remaining);
        }
    }
}
