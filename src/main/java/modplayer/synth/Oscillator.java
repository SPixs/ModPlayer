package modplayer.synth;

/**
 * Générateur de formes d'onde style Amiga Paula chip.
 * Supporte les formes d'onde classiques des trackers MOD.
 */
public class Oscillator {

    public enum Waveform {
        SINE,       // Onde sinusoïdale douce
        SQUARE,     // Onde carrée (style chiptune)
        TRIANGLE,   // Onde triangulaire
        SAWTOOTH,   // Dents de scie
        PULSE_25,   // Pulse 25% duty cycle
        NOISE       // Bruit pour percussions
    }

    private Waveform waveform;
    private double phase;
    private double frequency;
    private double sampleRate;
    private double pulseWidth = 0.5;

    // Pour le bruit
    private long noiseSeed = 0xACE1;

    public Oscillator(double sampleRate) {
        this.sampleRate = sampleRate;
        this.waveform = Waveform.SQUARE;
        this.phase = 0;
        this.frequency = 440;
    }

    public void setWaveform(Waveform waveform) {
        this.waveform = waveform;
    }

    public void setFrequency(double frequency) {
        this.frequency = frequency;
    }

    public void setPulseWidth(double width) {
        this.pulseWidth = Math.max(0.1, Math.min(0.9, width));
    }

    public void reset() {
        this.phase = 0;
    }

    /**
     * Génère le prochain échantillon audio.
     * Émule le son 8-bit caractéristique de l'Amiga.
     */
    public double nextSample() {
        double sample = 0;

        switch (waveform) {
            case SINE:
                sample = Math.sin(2 * Math.PI * phase);
                break;

            case SQUARE:
                sample = phase < 0.5 ? 1.0 : -1.0;
                break;

            case TRIANGLE:
                sample = 4.0 * Math.abs(phase - 0.5) - 1.0;
                break;

            case SAWTOOTH:
                sample = 2.0 * phase - 1.0;
                break;

            case PULSE_25:
                sample = phase < pulseWidth ? 1.0 : -1.0;
                break;

            case NOISE:
                // Générateur de bruit pseudo-aléatoire style Amiga
                noiseSeed = (noiseSeed * 1103515245 + 12345) & 0x7FFFFFFF;
                sample = (noiseSeed / (double) 0x7FFFFFFF) * 2.0 - 1.0;
                break;
        }

        // Avancer la phase
        phase += frequency / sampleRate;
        if (phase >= 1.0) {
            phase -= 1.0;
        }

        // Quantification 8-bit pour le son Amiga authentique
        sample = quantize8bit(sample);

        return sample;
    }

    /**
     * Quantifie le signal en 8-bit pour émuler le son Paula de l'Amiga.
     */
    private double quantize8bit(double sample) {
        int quantized = (int) (sample * 127);
        return quantized / 127.0;
    }

    /**
     * Convertit une note MIDI en fréquence.
     */
    public static double noteToFrequency(int midiNote) {
        return 440.0 * Math.pow(2.0, (midiNote - 69) / 12.0);
    }

    /**
     * Convertit une note style tracker (C-4, D#5, etc.) en note MIDI.
     */
    public static int trackerNoteToMidi(String note) {
        if (note == null || note.length() < 2) return 0;

        String noteName = note.substring(0, note.length() - 1).toUpperCase();
        int octave = Character.getNumericValue(note.charAt(note.length() - 1));

        int semitone = 0;
        switch (noteName) {
            case "C": semitone = 0; break;
            case "C#": case "DB": semitone = 1; break;
            case "D": semitone = 2; break;
            case "D#": case "EB": semitone = 3; break;
            case "E": semitone = 4; break;
            case "F": semitone = 5; break;
            case "F#": case "GB": semitone = 6; break;
            case "G": semitone = 7; break;
            case "G#": case "AB": semitone = 8; break;
            case "A": semitone = 9; break;
            case "A#": case "BB": semitone = 10; break;
            case "B": semitone = 11; break;
        }

        return (octave + 1) * 12 + semitone;
    }
}
