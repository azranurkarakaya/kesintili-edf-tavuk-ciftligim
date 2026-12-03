package farm;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Ödevdeki asıl veri seti ve üç ölüm eşiğinin kısaltıldığı karşılaştırma. */
public enum Scenario {
    STANDARD("Standart veri seti"),
    SHORT_DEADLINES("Kısa ölüm eşikleri");

    private final String displayName;

    Scenario(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }

    public List<ChickenConfig> configs() {
        int[][] values = {
            {15, 20, 25}, {4, 15, 6}, {12, 25, 22}, {5, 12, 7}, {15, 30, 28},
            {6, 18, 8}, {10, 22, 15}, {3, 10, 4}, {14, 28, 24}, {7, 19, 10}
        };
        if (this == SHORT_DEADLINES) {
            values[0][2] = 10;
            values[2][2] = 11;
            values[8][2] = 12;
        }
        List<ChickenConfig> result = new ArrayList<ChickenConfig>();
        for (int id = 0; id < values.length; id++) {
            result.add(new ChickenConfig(id, values[id][0], values[id][1], values[id][2]));
        }
        return Collections.unmodifiableList(result);
    }

    @Override public String toString() {
        return displayName;
    }
}
