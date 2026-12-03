package farm;

/** Kilit altında üretilen, GUI'nin güvenle okuyabileceği değişmez anlık görüntü. */
public final class ChickenSnapshot {
    public final ChickenConfig config;
    public final ChickenState state;
    public final int eatenSeconds;
    public final int satietySecondsRemaining;
    public final int deadlineSecondsRemaining;
    public final int absoluteDeadline;
    public final double satietyPercent;
    public final int preemptions;
    public final int meals;
    public final int deathSecond;

    public ChickenSnapshot(ChickenConfig config, ChickenState state, int eatenSeconds,
                           int satietySecondsRemaining, int deadlineSecondsRemaining,
                           int absoluteDeadline, double satietyPercent, int preemptions,
                           int meals, int deathSecond) {
        this.config = config;
        this.state = state;
        this.eatenSeconds = eatenSeconds;
        this.satietySecondsRemaining = satietySecondsRemaining;
        this.deadlineSecondsRemaining = deadlineSecondsRemaining;
        this.absoluteDeadline = absoluteDeadline;
        this.satietyPercent = Math.max(-100.0, Math.min(100.0, satietyPercent));
        this.preemptions = preemptions;
        this.meals = meals;
        this.deathSecond = deathSecond;
    }
}
