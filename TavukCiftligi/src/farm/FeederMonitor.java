package farm;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Üç yerli yemliğin monitörü. Durum, kuyruk ve zaman güncellemelerinin tamamı aynı
 * kilidin koruduğu kritik alandadır. Condition.await() beklerken kilidi bırakır.
 *
 * Her saniyede iki aşama vardır: on iş parçacığı kendi sayacını ilerletir; son
 * katılımcı EDF seçimini yapar. Böylece işletim sisteminin thread sırası, aynı
 * saniyedeki acıkma/ölüm/tamamlama olaylarının sonucunu değiştirmez.
 */
public final class FeederMonitor implements AutoCloseable {
    public static final int CAPACITY = 3;

    private static final Comparator<Resident> EDF = new Comparator<Resident>() {
        @Override public int compare(Resident left, Resident right) {
            int deadlineOrder = Integer.compare(left.deadline, right.deadline);
            return deadlineOrder != 0 ? deadlineOrder : Integer.compare(left.config.id, right.config.id);
        }
    };

    private final ReentrantLock lock = new ReentrantLock();
    private final Condition nextTick = lock.newCondition();
    private final Condition tickFinished = lock.newCondition();
    private final List<Resident> residents = new ArrayList<Resident>();
    private int second;
    private int remainingWorkers;
    private boolean closed;
    private FarmSnapshot latest;

    public FeederMonitor(List<ChickenConfig> configs) {
        if (configs == null || configs.isEmpty()) {
            throw new IllegalArgumentException("En az bir tavuk gerekir.");
        }
        List<ChickenConfig> ordered = new ArrayList<ChickenConfig>(configs);
        Collections.sort(ordered, new Comparator<ChickenConfig>() {
            @Override public int compare(ChickenConfig left, ChickenConfig right) {
                return Integer.compare(left.id, right.id);
            }
        });
        Set<Integer> ids = new HashSet<Integer>();
        for (ChickenConfig config : ordered) {
            if (!ids.add(config.id)) throw new IllegalArgumentException("Tavuk numaraları benzersiz olmalı.");
            residents.add(new Resident(config));
        }
        latest = snapshot(Collections.singletonList("Başlangıç: tüm tavuklar tam tok, yemlik boş."));
    }

    List<ChickenConfig> orderedConfigs() {
        List<ChickenConfig> configs = new ArrayList<ChickenConfig>();
        for (Resident resident : residents) configs.add(resident.config);
        return configs;
    }

    public FarmSnapshot initialSnapshot() {
        lock.lock();
        try {
            return latest;
        } finally {
            lock.unlock();
        }
    }

    /** Saat iş parçacığı bu metotta tüm tavukların o saniyeyi tamamlamasını bekler. */
    FarmSnapshot advanceTo(int nextSecond) throws InterruptedException {
        lock.lockInterruptibly();
        try {
            if (closed) return null;
            if (nextSecond != second + 1 || remainingWorkers != 0) {
                throw new IllegalArgumentException("Simülasyon saati birer saniye ilerlemeli.");
            }
            second = nextSecond;
            remainingWorkers = residents.size();
            for (Resident resident : residents) resident.events.clear();
            nextTick.signalAll();
            while (!closed && remainingWorkers > 0) tickFinished.await();
            return closed ? null : latest;
        } finally {
            lock.unlock();
        }
    }

    /** Yalnızca ilgili tavuğun iş parçacığı çağırır. */
    int awaitAndAdvance(int workerIndex, int lastSecond) throws InterruptedException {
        lock.lockInterruptibly();
        try {
            while (!closed && second <= lastSecond) nextTick.await();
            if (closed) return -1;
            advanceResident(residents.get(workerIndex));
            if (--remainingWorkers == 0) {
                List<String> events = new ArrayList<String>();
                // Sabit numara sırası, olay günlüğünü de deterministik tutar.
                for (Resident resident : residents) events.addAll(resident.events);
                dispatchEdf(events);
                latest = snapshot(events);
                tickFinished.signalAll();
            }
            return second;
        } finally {
            lock.unlock();
        }
    }

    private void advanceResident(Resident resident) {
        switch (resident.state) {
            case SATIATED:
                if (--resident.restRemaining == 0) {
                    resident.state = ChickenState.HUNGRY;
                    resident.eaten = 0;
                    resident.hungrySince = second;
                    resident.deadline = second + resident.config.starvationSeconds;
                    resident.events.add(name(resident) + " acıktı; deadline " + resident.deadline + " sn.");
                }
                break;
            case EATING:
                resident.eaten++;
                // C ile S aynı anda biterse yemek tamamlanmıştır; deadline kaçırılmaz.
                if (resident.eaten >= resident.config.eatingSeconds) {
                    resident.meals++;
                    rest(resident, resident.config.fullSeconds, 100.0);
                    resident.events.add(name(resident) + " tam doydu; " + resident.config.fullSeconds + " sn tok.");
                } else if (second >= resident.deadline) {
                    die(resident);
                }
                break;
            case HUNGRY:
                if (second >= resident.deadline) die(resident);
                break;
            case DEAD:
                // Ölüm yalnızca bu tavuğun durumudur; simülasyon devam eder.
                break;
            default:
                throw new AssertionError(resident.state);
        }
    }

    private void die(Resident resident) {
        resident.state = ChickenState.DEAD;
        resident.deathSecond = second;
        resident.restRemaining = 0;
        resident.events.add(name(resident) + " öldü: deadline kaçırıldı (" + resident.eaten
                + "/" + resident.config.eatingSeconds + " sn yemişti).");
    }

    private void dispatchEdf(List<String> events) {
        PriorityQueue<Resident> waiting = new PriorityQueue<Resident>(residents.size(), EDF);
        List<Resident> eating = new ArrayList<Resident>();
        for (Resident resident : residents) {
            if (resident.state == ChickenState.HUNGRY) waiting.add(resident);
            if (resident.state == ChickenState.EATING) eating.add(resident);
        }
        while (!waiting.isEmpty()) {
            Resident urgent = waiting.peek();
            if (eating.size() < CAPACITY) {
                waiting.remove();
                admit(urgent, events);
                eating.add(urgent);
                continue;
            }
            Resident mostComfortable = Collections.max(eating, EDF);
            // Eşit deadline kovulma sebebi değildir; daha yakın olması gerekir.
            if (urgent.deadline >= mostComfortable.deadline) break;
            waiting.remove();
            eating.remove(mostComfortable);
            mostComfortable.preemptions++;
            if (mostComfortable.eaten > 0) {
                double fraction = (double) mostComfortable.eaten / mostComfortable.config.eatingSeconds;
                // Sayaçlar tam saniye olduğundan pozitif kısmi tokluk yukarı yuvarlanır.
                int partialRest = (int) Math.ceil((double) mostComfortable.config.fullSeconds
                        * mostComfortable.eaten / mostComfortable.config.eatingSeconds);
                rest(mostComfortable, partialRest, fraction * 100.0);
                events.add(name(mostComfortable) + " kovuldu: " + mostComfortable.eaten + "/"
                        + mostComfortable.config.eatingSeconds + " yeme → " + partialRest + " sn kısmi tokluk.");
            } else {
                mostComfortable.state = ChickenState.HUNGRY;
                waiting.add(mostComfortable);
                events.add(name(mostComfortable) + " yem yemeden kovuldu; eski deadline korundu.");
            }
            admit(urgent, events);
            eating.add(urgent);
        }
    }

    private void admit(Resident resident, List<String> events) {
        resident.state = ChickenState.EATING;
        // Açlık anındaki mutlak deadline değişmez; yer almak açlığı sıfırlamaz.
        events.add(name(resident) + " yemliğe girdi (deadline " + resident.deadline + " sn).");
    }

    private static void rest(Resident resident, int duration, double strength) {
        resident.state = ChickenState.SATIATED;
        resident.restRemaining = duration;
        resident.restDuration = duration;
        resident.restStrength = strength;
        resident.deadline = -1;
    }

    private FarmSnapshot snapshot(List<String> events) {
        List<ChickenSnapshot> chickens = new ArrayList<ChickenSnapshot>();
        for (Resident resident : residents) {
            int remainingDeadline;
            double satiety;
            switch (resident.state) {
                case SATIATED:
                    remainingDeadline = resident.config.starvationSeconds;
                    satiety = resident.restStrength * resident.restRemaining / resident.restDuration;
                    break;
                case HUNGRY:
                    remainingDeadline = Math.max(0, resident.deadline - second);
                    satiety = -100.0 * (second - resident.hungrySince) / resident.config.starvationSeconds;
                    break;
                case EATING:
                    remainingDeadline = Math.max(0, resident.deadline - second);
                    satiety = 100.0 * resident.eaten / resident.config.eatingSeconds;
                    break;
                case DEAD:
                    remainingDeadline = 0;
                    satiety = -100.0;
                    break;
                default:
                    throw new AssertionError(resident.state);
            }
            chickens.add(new ChickenSnapshot(resident.config, resident.state, resident.eaten,
                    resident.restRemaining, remainingDeadline, resident.deadline, satiety,
                    resident.preemptions, resident.meals, resident.deathSecond));
        }
        return new FarmSnapshot(second, chickens, events);
    }

    private static String name(Resident resident) {
        return "Tavuk " + resident.config.id;
    }

    @Override public void close() {
        lock.lock();
        try {
            closed = true;
            nextTick.signalAll();
            tickFinished.signalAll();
        } finally {
            lock.unlock();
        }
    }

    private static final class Resident {
        final ChickenConfig config;
        final List<String> events = new ArrayList<String>();
        ChickenState state = ChickenState.SATIATED;
        int eaten;
        int restRemaining;
        int restDuration;
        double restStrength = 100.0;
        int hungrySince;
        int deadline = -1;
        int preemptions;
        int meals;
        int deathSecond = -1;

        Resident(ChickenConfig config) {
            this.config = config;
            restRemaining = config.fullSeconds;
            restDuration = config.fullSeconds;
        }
    }
}
