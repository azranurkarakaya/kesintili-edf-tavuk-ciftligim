package farm;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Tamamlanan denemenin 0..90 saniye kayıtları ve kayıtlardan üretilen kısa yorum. */
public final class SimulationResult {
    public final Scenario scenario;
    public final List<FarmSnapshot> history;

    public SimulationResult(Scenario scenario, List<FarmSnapshot> history) {
        if (scenario == null || history == null || history.isEmpty()) {
            throw new IllegalArgumentException("Sonuç için senaryo ve en az bir örnek gerekir.");
        }
        this.scenario = scenario;
        this.history = Collections.unmodifiableList(new ArrayList<FarmSnapshot>(history));
    }

    /** Sabit bir tahmin yerine, gerçekten kaydedilmiş durumlar yorumlanır. */
    public String summary() {
        FarmSnapshot last = history.get(history.size() - 1);
        StringBuilder result = new StringBuilder();
        result.append(scenario.displayName()).append(" • ").append(last.second).append(" saniye\n");
        result.append("Hayatta: ").append(last.aliveCount()).append("/").append(last.chickens.size()).append("\n");
        int totalPreemptions = 0;
        for (ChickenSnapshot chicken : last.chickens) totalPreemptions += chicken.preemptions;
        result.append("Toplam kovulma: ").append(totalPreemptions).append("\n\n");
        for (int index = 0; index < last.chickens.size(); index++) {
            ChickenSnapshot chicken = last.chickens.get(index);
            int closest = Integer.MAX_VALUE;
            int closestSecond = -1;
            for (FarmSnapshot tick : history) {
                ChickenSnapshot sample = tick.chickens.get(index);
                if ((sample.state == ChickenState.HUNGRY || sample.state == ChickenState.EATING)
                        && sample.deadlineSecondsRemaining < closest) {
                    closest = sample.deadlineSecondsRemaining;
                    closestSecond = tick.second;
                }
            }
            result.append("Tavuk ").append(chicken.config.id).append(": ");
            if (chicken.state == ChickenState.DEAD) {
                result.append(chicken.deathSecond).append(". sn'de öldü; deadline anında ")
                        .append(chicken.eatenSeconds).append("/").append(chicken.config.eatingSeconds)
                        .append(" sn yemişti.");
                if (chicken.config.starvationSeconds >= chicken.config.eatingSeconds) {
                    int waited = chicken.config.starvationSeconds - chicken.eatenSeconds;
                    result.append(" Yemlik yoğunluğunda ").append(waited)
                            .append(" sn bekledi; kalan süre öğünü tamamlamaya yetmedi.");
                }
            } else {
                result.append("hayatta, ").append(chicken.meals).append(" tam öğün, ")
                        .append(chicken.preemptions).append(" kovulma");
                if (closest != Integer.MAX_VALUE) {
                    result.append("; en az ").append(closest).append(" sn ölüm payı (")
                            .append(closestSecond).append(". sn)");
                    if (closest <= 2) result.append(" — kritik eşik atlattı");
                }
                result.append('.');
            }
            result.append('\n');
        }
        if (scenario == Scenario.SHORT_DEADLINES) {
            result.append("\nTavuk 0, 2 ve 8 için S < C: acıktıktan hemen sonra yemliğe girseler bile ")
                    .append("tek öğünü ölüm eşiğinden önce tamamlayamazlar. Kısmi beslenme sonrası ")
                    .append("kovulup dinlenmek ölümlerini erteleyebilir. EDF öncelik verir; kapasiteyi ")
                    .append("ve yeme süresi gereksinimini ortadan kaldırmaz.\n");
        }
        result.append("\nDeadline yemek yerken de ilerler. Ölüm bütün sistemi durdurmaz. ")
                .append("Grafikte +100 tam tokluk, 0 yeni açlık, -100 ölümdür; yemek yerken ")
                .append("pozitif değer yeme ilerlemesini gösterir.");
        return result.toString();
    }
}
