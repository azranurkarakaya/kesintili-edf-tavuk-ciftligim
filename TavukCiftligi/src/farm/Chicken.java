package farm;

/** Her tavuğun gerçek, bağımsız iş parçacığı; duruma yalnızca monitör üzerinden erişir. */
public final class Chicken extends Thread {
    private final FeederMonitor feeder;
    private final int workerIndex;

    Chicken(ChickenConfig config, int workerIndex, FeederMonitor feeder) {
        super("Tavuk-" + config.id);
        this.workerIndex = workerIndex;
        this.feeder = feeder;
        setDaemon(true);
    }

    @Override public void run() {
        int lastSecond = 0;
        try {
            while ((lastSecond = feeder.awaitAndAdvance(workerIndex, lastSecond)) >= 0) {
                // DEAD olan tavuk da kapanışa dek bariyere katılır; diğerlerini kilitlemez.
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } finally {
            // Beklenmeyen worker çıkışı da saat thread'ini bariyerde asılı bırakmaz.
            feeder.close();
        }
    }
}
