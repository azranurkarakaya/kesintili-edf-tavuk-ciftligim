package farm;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** Ek test kütüphanesi gerektirmeyen, gerçek tavuk iş parçacıklarıyla çalışan kontroller. */
public final class SimulationSelfTest {
    private static int checks;

    private SimulationSelfTest() { }

    public static void main(String[] args) throws Exception {
        long started = System.nanoTime();
        checkScenarioParameters();
        SimulationResult standard = SimulationEngine.runFast(Scenario.STANDARD);
        SimulationResult shortDeadlines = SimulationEngine.runFast(Scenario.SHORT_DEADLINES);
        checkHistory(standard, 10);
        checkHistory(shortDeadlines, 10);
        require(shortDeadlines.history.get(90).aliveCount() < 10,
                "Kısa ölüm eşikleri deadline miss üretmeli.");
        checkDeterminism(standard, SimulationEngine.runFast(Scenario.STANDARD));
        checkDeterminism(shortDeadlines, SimulationEngine.runFast(Scenario.SHORT_DEADLINES));
        checkSimultaneousReleases();
        checkCompletionOnDeadline();
        checkDeathWhileEating();
        checkWaitingDeadlinePreserved();
        checkPreemptionAndPartialSatiety();
        checkPartialRestRounding();
        checkEqualDeadlineDoesNotPreempt();
        checkCancellation();
        awaitWorkerTermination();
        System.out.println("BAŞARILI: " + checks + " kontrol; iki veri seti, EDF, kesinti, ölüm ve iş parçacıkları doğrulandı.");
        System.out.printf(java.util.Locale.ROOT, "Test süresi: %.2f sn%n", (System.nanoTime() - started) / 1_000_000_000.0);
    }

    private static void checkScenarioParameters() {
        int[][] expected = {
                {15, 20, 25}, {4, 15, 6}, {12, 25, 22}, {5, 12, 7}, {15, 30, 28},
                {6, 18, 8}, {10, 22, 15}, {3, 10, 4}, {14, 28, 24}, {7, 19, 10}
        };
        List<ChickenConfig> normal = Scenario.STANDARD.configs();
        List<ChickenConfig> modified = Scenario.SHORT_DEADLINES.configs();
        require(normal.size() == 10 && modified.size() == 10, "Her senaryoda 10 tavuk bulunmalı.");
        for (int i = 0; i < expected.length; i++) {
            ChickenConfig config = normal.get(i);
            ChickenConfig shortConfig = modified.get(i);
            require(config.id == i && shortConfig.id == i, "Tavuk kimlikleri 0–9 olmalı.");
            require(config.eatingSeconds == expected[i][0] && config.fullSeconds == expected[i][1]
                    && config.starvationSeconds == expected[i][2], "Standart veri seti yanlış: Tavuk " + i);
            int expectedS = i == 0 ? 10 : i == 2 ? 11 : i == 8 ? 12 : expected[i][2];
            require(shortConfig.eatingSeconds == config.eatingSeconds && shortConfig.fullSeconds == config.fullSeconds
                    && shortConfig.starvationSeconds == expectedS, "Kısa eşik veri seti yanlış: Tavuk " + i);
        }
    }

    private static void checkHistory(SimulationResult result, int chickenCount) {
        require(result.history.size() == 91, "0–90 dahil 91 saniyelik örnek bulunmalı.");
        Set<Integer> dead = new HashSet<Integer>();
        int previousAlive = chickenCount;
        for (int second = 0; second <= 90; second++) {
            FarmSnapshot snapshot = result.history.get(second);
            require(snapshot.second == second, "Saniye atlanmamalı veya tekrarlanmamalı.");
            require(snapshot.chickens.size() == chickenCount, "Ölen tavuklar kayıt listesinden silinmemeli.");
            require(snapshot.eatingCount() <= 3, "Yemlik kapasitesi aşıldı: " + second);
            require(snapshot.aliveCount() <= previousAlive, "Ölü tavuk yeniden canlandı.");
            previousAlive = snapshot.aliveCount();
            int hungryCount = 0;
            for (ChickenSnapshot chicken : snapshot.chickens) {
                ChickenConfig config = chicken.config;
                require(chicken.eatenSeconds >= 0 && chicken.eatenSeconds <= config.eatingSeconds,
                        "Yeme süresi aralık dışında.");
                require(chicken.satietySecondsRemaining >= 0 && chicken.satietySecondsRemaining <= config.fullSeconds,
                        "Tokluk süresi aralık dışında.");
                require(Double.isFinite(chicken.satietyPercent) && chicken.satietyPercent >= -100.000001
                        && chicken.satietyPercent <= 100.000001, "Grafik doygunluğu yüzde aralığı dışında.");
                if (second == 0) {
                    require(chicken.state == ChickenState.SATIATED && chicken.satietySecondsRemaining == config.fullSeconds
                            && close(chicken.satietyPercent, 100), "Tavuklar başlangıçta tam tok olmalı.");
                }
                if (dead.contains(config.id)) {
                    require(chicken.state == ChickenState.DEAD, "DEAD son durum olmalı.");
                }
                if (chicken.state == ChickenState.DEAD) {
                    require(chicken.deathSecond > 0 && chicken.deathSecond <= second,
                            "Ölüm anı kaydı geçersiz.");
                    require(close(chicken.satietyPercent, -100), "Ölü tavuğun grafik değeri -%100 olmalı.");
                    if (dead.add(config.id)) {
                        ChickenSnapshot previous = find(result.history.get(second - 1), config.id);
                        require(previous.state == ChickenState.HUNGRY || previous.state == ChickenState.EATING,
                                "Yalnız aç veya yiyen tavuk deadline kaçırabilir.");
                        require(previous.absoluteDeadline == second && chicken.deathSecond == second,
                                "Ölüm tam mutlak deadline anında olmalı.");
                    }
                } else {
                    require(chicken.deathSecond == -1, "Hayattaki tavuğun ölüm kaydı olmamalı.");
                }
                if (chicken.state == ChickenState.HUNGRY || chicken.state == ChickenState.EATING) {
                    require(chicken.deadlineSecondsRemaining > 0 && chicken.absoluteDeadline - second == chicken.deadlineSecondsRemaining,
                            "Açlık deadline'ı yemlikte de ilerlemeli.");
                }
                if (chicken.state == ChickenState.HUNGRY) {
                    hungryCount++;
                    for (ChickenSnapshot eater : snapshot.chickens) {
                        if (eater.state == ChickenState.EATING) {
                            require(chicken.absoluteDeadline >= eater.absoluteDeadline,
                                    "EDF ihlali: daha acil tavuk dışarıda bekliyor, sn=" + second);
                        }
                    }
                }
            }
            require(hungryCount == 0 || snapshot.eatingCount() == 3, "Boş yemlik varken aç tavuk beklememeli.");
        }
    }

    private static void checkDeterminism(SimulationResult first, SimulationResult second) {
        require(first.history.size() == second.history.size(), "Tekrar yürütmede kayıt sayısı değişti.");
        for (int t = 0; t < first.history.size(); t++) {
            FarmSnapshot a = first.history.get(t);
            FarmSnapshot b = second.history.get(t);
            for (int i = 0; i < a.chickens.size(); i++) {
                ChickenSnapshot x = a.chickens.get(i);
                ChickenSnapshot y = b.chickens.get(i);
                require(x.config.id == y.config.id && x.state == y.state && x.eatenSeconds == y.eatenSeconds
                        && x.satietySecondsRemaining == y.satietySecondsRemaining
                        && x.deadlineSecondsRemaining == y.deadlineSecondsRemaining
                        && x.absoluteDeadline == y.absoluteDeadline && x.preemptions == y.preemptions
                        && x.meals == y.meals && x.deathSecond == y.deathSecond
                        && close(x.satietyPercent, y.satietyPercent),
                        "İş parçacığı sırası sonucu değiştirdi: sn=" + t + ", Tavuk " + x.config.id);
            }
        }
    }

    private static void checkSimultaneousReleases() {
        SimulationResult result = custom(new ChickenConfig(0, 2, 1, 10), new ChickenConfig(1, 2, 1, 4),
                new ChickenConfig(2, 2, 1, 7), new ChickenConfig(3, 2, 1, 3));
        FarmSnapshot release = result.history.get(1);
        require(find(release, 0).state == ChickenState.HUNGRY, "Aynı anda acıkanların EDF sırası topluca hesaplanmalı.");
        require(find(release, 1).state == ChickenState.EATING && find(release, 2).state == ChickenState.EATING
                && find(release, 3).state == ChickenState.EATING, "En yakın üç deadline yemliğe alınmalı.");
    }

    private static void checkCompletionOnDeadline() {
        SimulationResult result = custom(new ChickenConfig(0, 3, 1, 3));
        require(find(result.history.get(4), 0).state == ChickenState.SATIATED,
                "Tam deadline anındaki yemek tamamlanması başarılı sayılmalı.");
        require(result.history.get(90).aliveCount() == 1, "C=S ve bekleme yokken tavuk ölmemeli.");
    }

    private static void checkDeathWhileEating() {
        SimulationResult result = custom(new ChickenConfig(0, 5, 1, 2));
        require(find(result.history.get(2), 0).state == ChickenState.EATING, "Ölüm öncesinde tavuk yemlikte olmalı.");
        ChickenSnapshot dead = find(result.history.get(3), 0);
        require(dead.state == ChickenState.DEAD && dead.deathSecond == 3,
                "Yemliğe giriş ölüm sayacını durdurmamalı veya sıfırlamamalı.");
        require(result.history.size() == 91 && result.history.get(90).aliveCount() == 0,
                "Tüm tavuklar ölse de simülasyon 90. saniyeye ulaşmalı.");
    }

    private static void checkWaitingDeadlinePreserved() {
        SimulationResult result = custom(new ChickenConfig(0, 3, 1, 5), new ChickenConfig(1, 3, 1, 5),
                new ChickenConfig(2, 3, 1, 5), new ChickenConfig(3, 3, 1, 6));
        ChickenSnapshot waiting = find(result.history.get(1), 3);
        ChickenSnapshot admitted = find(result.history.get(4), 3);
        require(waiting.state == ChickenState.HUNGRY && waiting.absoluteDeadline == 7,
                "Bekleme başlangıcı deadline'ı yanlış.");
        require(admitted.state == ChickenState.EATING && admitted.absoluteDeadline == 7
                && admitted.deadlineSecondsRemaining == 3, "Yemliğe girerken eski mutlak deadline korunmalı.");
        require(find(result.history.get(7), 3).state == ChickenState.SATIATED,
                "Beklemeden sonraki tam deadline tamamlanması yanlış.");
    }

    private static void checkPreemptionAndPartialSatiety() {
        SimulationResult result = custom(new ChickenConfig(0, 8, 8, 20), new ChickenConfig(1, 8, 8, 30),
                new ChickenConfig(2, 8, 8, 25), new ChickenConfig(3, 2, 10, 3));
        FarmSnapshot tick = result.history.get(10);
        ChickenSnapshot expelled = find(tick, 1);
        require(expelled.state == ChickenState.SATIATED && expelled.preemptions == 1,
                "Deadline'ı en uzak yiyen tavuk kovulmalı.");
        require(expelled.satietySecondsRemaining == 2 && close(expelled.satietyPercent, 25),
                "İki saniye / C=8 için Tyeni=2 ve doygunluk %25 olmalı.");
        require(find(tick, 3).state == ChickenState.EATING, "Acil tavuk boşaltılan yeri hemen almalı.");
        ChickenSnapshot next = find(result.history.get(11), 1);
        require(next.state == ChickenState.SATIATED && next.satietySecondsRemaining == 1
                && close(next.satietyPercent, 12.5), "Kısmi tokluk zamanla orantılı azalmalı.");
        ChickenSnapshot hungryAgain = find(result.history.get(12), 1);
        require((hungryAgain.state == ChickenState.HUNGRY || hungryAgain.state == ChickenState.EATING)
                && hungryAgain.absoluteDeadline == 42, "Kısmi tokluk bitince yeni açlık dönemi başlamalı.");
    }

    private static void checkEqualDeadlineDoesNotPreempt() {
        SimulationResult result = custom(new ChickenConfig(0, 8, 8, 20), new ChickenConfig(1, 8, 8, 30),
                new ChickenConfig(2, 8, 8, 25), new ChickenConfig(3, 2, 10, 28));
        FarmSnapshot tick = result.history.get(10);
        require(find(tick, 1).state == ChickenState.EATING && find(tick, 1).preemptions == 0,
                "Eşit deadline mevcut yiyeni kovmamalı.");
        require(find(tick, 3).state == ChickenState.HUNGRY,
                "Yalnız kesinlikle daha yakın deadline kesinti yapmalı.");
    }

    private static void checkPartialRestRounding() {
        SimulationResult result = custom(new ChickenConfig(0, 8, 7, 20), new ChickenConfig(1, 8, 7, 30),
                new ChickenConfig(2, 8, 7, 25), new ChickenConfig(3, 2, 9, 3));
        ChickenSnapshot expelled = find(result.history.get(9), 1);
        require(expelled.state == ChickenState.SATIATED && expelled.satietySecondsRemaining == 2,
                "Tyeni=7*2/8=1.75 sn, bir saniyelik hassasiyet için 2 sn'ye yuvarlanmalı.");
        require(close(expelled.satietyPercent, 25), "Yukarı yuvarlama yenen yem oranını artırmamalı.");
    }

    private static void checkCancellation() throws Exception {
        CountDownLatch firstTick = new CountDownLatch(1);
        AtomicInteger completions = new AtomicInteger();
        AtomicInteger snapshots = new AtomicInteger();
        SimulationEngine engine = new SimulationEngine(Scenario.STANDARD, snapshot -> {
            snapshots.incrementAndGet();
            if (snapshot.second == 1) firstTick.countDown();
        }, result -> completions.incrementAndGet());
        engine.start();
        require(firstTick.await(3, TimeUnit.SECONDS), "Canlı motor ilk saniyeyi tamamlamadı.");
        engine.stop();
        engine.stop();
        awaitWorkerTermination();
        require(!engine.isRunning(), "Durdurulan motor çalışıyor görünmemeli.");
        require(completions.get() == 0, "İptal edilen koşu 90 saniyelik sonuç üretmemeli.");
        int count = snapshots.get();
        Thread.sleep(40);
        require(snapshots.get() == count, "Durdurulduktan sonra yeni saniye üretilmemeli.");
        // Saat/monitör kurulurken hemen durdurmak da bekleyen thread bırakmamalı.
        for (int attempt = 0; attempt < 10; attempt++) {
            SimulationEngine immediatelyStopped = new SimulationEngine(Scenario.STANDARD, null, null);
            immediatelyStopped.start();
            immediatelyStopped.stop();
            immediatelyStopped.stop();
        }
        awaitWorkerTermination();
    }

    private static void awaitWorkerTermination() throws InterruptedException {
        long limit = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        List<String> threads;
        do {
            threads = new ArrayList<String>();
            for (Thread thread : Thread.getAllStackTraces().keySet()) {
                if (thread.isAlive() && (thread.getName().startsWith("Tavuk-") || thread.getName().startsWith("Ciftlik-Saat"))) {
                    threads.add(thread.getName());
                }
            }
            if (threads.isEmpty()) {
                require(true, "İş parçacıkları sonlandı.");
                return;
            }
            Thread.sleep(10);
        } while (System.nanoTime() < limit);
        throw new AssertionError("Sonlanmayan simülasyon iş parçacıkları: " + threads);
    }

    private static SimulationResult custom(ChickenConfig... configs) {
        return SimulationEngine.runFast(Arrays.asList(configs));
    }

    private static ChickenSnapshot find(FarmSnapshot snapshot, int id) {
        for (ChickenSnapshot chicken : snapshot.chickens) {
            if (chicken.config.id == id) {
                return chicken;
            }
        }
        throw new AssertionError("Tavuk bulunamadı: " + id);
    }

    private static boolean close(double a, double b) {
        return Math.abs(a - b) < 0.000001;
    }

    private static void require(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
