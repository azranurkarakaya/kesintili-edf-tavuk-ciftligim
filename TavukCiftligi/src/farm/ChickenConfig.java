package farm;

/** Değiştirilemeyen, saniye cinsinden tavuk parametreleri. */
public final class ChickenConfig {
    public final int id;
    public final int eatingSeconds;
    public final int fullSeconds;
    public final int starvationSeconds;

    public ChickenConfig(int id, int eatingSeconds, int fullSeconds, int starvationSeconds) {
        if (id < 0 || eatingSeconds <= 0 || fullSeconds <= 0 || starvationSeconds <= 0) {
            throw new IllegalArgumentException("Tavuk numarası negatif, süreler sıfır olamaz.");
        }
        this.id = id;
        this.eatingSeconds = eatingSeconds;
        this.fullSeconds = fullSeconds;
        this.starvationSeconds = starvationSeconds;
    }
}
