package farm;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Aynı simülasyon saniyesine ait on tavuğun tutarlı görüntüsü. */
public final class FarmSnapshot {
    public final int second;
    public final List<ChickenSnapshot> chickens;
    public final List<String> events;

    public FarmSnapshot(int second, List<ChickenSnapshot> chickens, List<String> events) {
        this.second = second;
        this.chickens = Collections.unmodifiableList(new ArrayList<ChickenSnapshot>(chickens));
        this.events = Collections.unmodifiableList(new ArrayList<String>(events));
    }

    public int eatingCount() {
        int count = 0;
        for (ChickenSnapshot chicken : chickens) {
            if (chicken.state == ChickenState.EATING) count++;
        }
        return count;
    }

    public int aliveCount() {
        int count = 0;
        for (ChickenSnapshot chicken : chickens) {
            if (chicken.state != ChickenState.DEAD) count++;
        }
        return count;
    }
}
