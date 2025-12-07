package modplayer.synth;

/**
 * Enveloppe ADSR (Attack, Decay, Sustain, Release).
 * Reproduit le comportement des instruments dans les trackers Amiga.
 */
public class Envelope {

    public enum State {
        IDLE,
        ATTACK,
        DECAY,
        SUSTAIN,
        RELEASE
    }

    private State state = State.IDLE;
    private double level = 0;
    private double sampleRate;

    // Paramètres ADSR en secondes
    private double attackTime = 0.01;
    private double decayTime = 0.1;
    private double sustainLevel = 0.7;
    private double releaseTime = 0.3;

    // Incréments calculés
    private double attackIncrement;
    private double decayIncrement;
    private double releaseIncrement;

    public Envelope(double sampleRate) {
        this.sampleRate = sampleRate;
        calculateIncrements();
    }

    public void setAttack(double seconds) {
        this.attackTime = Math.max(0.001, seconds);
        calculateIncrements();
    }

    public void setDecay(double seconds) {
        this.decayTime = Math.max(0.001, seconds);
        calculateIncrements();
    }

    public void setSustain(double level) {
        this.sustainLevel = Math.max(0, Math.min(1, level));
        calculateIncrements();
    }

    public void setRelease(double seconds) {
        this.releaseTime = Math.max(0.001, seconds);
        calculateIncrements();
    }

    public void setADSR(double attack, double decay, double sustain, double release) {
        this.attackTime = Math.max(0.001, attack);
        this.decayTime = Math.max(0.001, decay);
        this.sustainLevel = Math.max(0, Math.min(1, sustain));
        this.releaseTime = Math.max(0.001, release);
        calculateIncrements();
    }

    private void calculateIncrements() {
        attackIncrement = 1.0 / (attackTime * sampleRate);
        decayIncrement = (1.0 - sustainLevel) / (decayTime * sampleRate);
        releaseIncrement = sustainLevel / (releaseTime * sampleRate);
    }

    /**
     * Déclenche l'enveloppe (note on).
     */
    public void trigger() {
        state = State.ATTACK;
        // Pour un son plus doux style Amiga, on ne repart pas de zéro
        // si une note est déjà en cours (legato)
    }

    /**
     * Relâche l'enveloppe (note off).
     */
    public void release() {
        if (state != State.IDLE) {
            state = State.RELEASE;
        }
    }

    /**
     * Réinitialise l'enveloppe.
     */
    public void reset() {
        state = State.IDLE;
        level = 0;
    }

    /**
     * Retourne true si l'enveloppe est active.
     */
    public boolean isActive() {
        return state != State.IDLE;
    }

    /**
     * Génère la prochaine valeur d'enveloppe.
     */
    public double nextValue() {
        switch (state) {
            case ATTACK:
                level += attackIncrement;
                if (level >= 1.0) {
                    level = 1.0;
                    state = State.DECAY;
                }
                break;

            case DECAY:
                level -= decayIncrement;
                if (level <= sustainLevel) {
                    level = sustainLevel;
                    state = State.SUSTAIN;
                }
                break;

            case SUSTAIN:
                // Maintient le niveau de sustain
                level = sustainLevel;
                break;

            case RELEASE:
                level -= releaseIncrement;
                if (level <= 0) {
                    level = 0;
                    state = State.IDLE;
                }
                break;

            case IDLE:
            default:
                level = 0;
                break;
        }

        return level;
    }

    public State getState() {
        return state;
    }

    public double getLevel() {
        return level;
    }

    /**
     * Crée une enveloppe rapide style chiptune/Amiga.
     */
    public static Envelope createChiptuneEnvelope(double sampleRate) {
        Envelope env = new Envelope(sampleRate);
        env.setADSR(0.005, 0.05, 0.6, 0.15);
        return env;
    }

    /**
     * Crée une enveloppe pad pour les sons soutenus.
     */
    public static Envelope createPadEnvelope(double sampleRate) {
        Envelope env = new Envelope(sampleRate);
        env.setADSR(0.2, 0.3, 0.7, 0.5);
        return env;
    }

    /**
     * Crée une enveloppe percussive courte.
     */
    public static Envelope createPercussiveEnvelope(double sampleRate) {
        Envelope env = new Envelope(sampleRate);
        env.setADSR(0.001, 0.1, 0.0, 0.1);
        return env;
    }
}
