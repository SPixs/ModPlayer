package modplayer.synth;

/**
 * Canal audio émulant un canal du chip Paula de l'Amiga.
 * L'Amiga avait 4 canaux matériels avec panning fixe (L-R-R-L).
 */
public class Channel {

    private Oscillator oscillator;
    private Envelope envelope;
    private double sampleRate;

    // Volume et panning
    private double volume = 0.8;
    private double pan = 0.5; // 0 = gauche, 1 = droite

    // Effets tracker
    private boolean arpeggioEnabled = false;
    private int[] arpeggioNotes = new int[3];
    private int arpeggioIndex = 0;
    private int arpeggioSpeed = 1;
    private int arpeggioCounter = 0;

    private boolean vibratoEnabled = false;
    private double vibratoDepth = 0.5;
    private double vibratoSpeed = 5.0;
    private double vibratoPhase = 0;

    private boolean portamentoEnabled = false;
    private double portamentoTarget = 0;
    private double portamentoSpeed = 0.1;
    private double currentFrequency = 0;

    private int baseNote = 60;
    private boolean noteOn = false;

    // Filtre passe-bas style Amiga
    private double filterState = 0;
    private double filterCutoff = 0.8;

    public Channel(double sampleRate) {
        this.sampleRate = sampleRate;
        this.oscillator = new Oscillator(sampleRate);
        this.envelope = new Envelope(sampleRate);
    }

    public void setWaveform(Oscillator.Waveform waveform) {
        oscillator.setWaveform(waveform);
    }

    public void setEnvelope(double attack, double decay, double sustain, double release) {
        envelope.setADSR(attack, decay, sustain, release);
    }

    public void setVolume(double volume) {
        this.volume = Math.max(0, Math.min(1, volume));
    }

    public void setPan(double pan) {
        this.pan = Math.max(0, Math.min(1, pan));
    }

    public void setFilterCutoff(double cutoff) {
        this.filterCutoff = Math.max(0.01, Math.min(1, cutoff));
    }

    /**
     * Joue une note (style tracker).
     */
    public void noteOn(int midiNote) {
        this.baseNote = midiNote;
        this.currentFrequency = Oscillator.noteToFrequency(midiNote);
        oscillator.setFrequency(currentFrequency);
        envelope.trigger();
        noteOn = true;
        arpeggioIndex = 0;
        vibratoPhase = 0;
    }

    /**
     * Joue une note avec portamento.
     */
    public void noteOnPortamento(int midiNote) {
        this.portamentoTarget = Oscillator.noteToFrequency(midiNote);
        this.baseNote = midiNote;
        if (!noteOn) {
            currentFrequency = portamentoTarget;
            oscillator.setFrequency(currentFrequency);
            envelope.trigger();
            noteOn = true;
        }
        portamentoEnabled = true;
    }

    /**
     * Arrête la note.
     */
    public void noteOff() {
        envelope.release();
        noteOn = false;
    }

    /**
     * Configure l'arpège (effet classique des trackers).
     */
    public void setArpeggio(int note1, int note2, int note3, int speed) {
        arpeggioNotes[0] = note1;
        arpeggioNotes[1] = note1 + note2;
        arpeggioNotes[2] = note1 + note3;
        arpeggioSpeed = Math.max(1, speed);
        arpeggioEnabled = true;
    }

    public void disableArpeggio() {
        arpeggioEnabled = false;
    }

    /**
     * Configure le vibrato.
     */
    public void setVibrato(double depth, double speed) {
        this.vibratoDepth = depth;
        this.vibratoSpeed = speed;
        this.vibratoEnabled = true;
    }

    public void disableVibrato() {
        vibratoEnabled = false;
    }

    /**
     * Configure la vitesse du portamento.
     */
    public void setPortamentoSpeed(double speed) {
        this.portamentoSpeed = speed;
    }

    public void disablePortamento() {
        portamentoEnabled = false;
    }

    /**
     * Génère le prochain échantillon audio.
     */
    public double nextSample() {
        if (!envelope.isActive()) {
            return 0;
        }

        // Traitement des effets
        processEffects();

        // Génération du son
        double sample = oscillator.nextSample();

        // Application de l'enveloppe
        sample *= envelope.nextValue();

        // Filtre passe-bas style Amiga (Paula avait un filtre RC)
        filterState += filterCutoff * (sample - filterState);
        sample = filterState;

        // Application du volume
        sample *= volume;

        return sample;
    }

    /**
     * Retourne l'échantillon avec les informations de panning.
     * [0] = gauche, [1] = droite
     */
    public double[] nextSampleStereo() {
        double mono = nextSample();
        double[] stereo = new double[2];

        // Panning style Amiga (les canaux 1 et 4 à gauche, 2 et 3 à droite)
        stereo[0] = mono * (1 - pan);
        stereo[1] = mono * pan;

        return stereo;
    }

    private void processEffects() {
        double frequency = Oscillator.noteToFrequency(baseNote);

        // Arpège
        if (arpeggioEnabled && noteOn) {
            arpeggioCounter++;
            if (arpeggioCounter >= arpeggioSpeed) {
                arpeggioCounter = 0;
                arpeggioIndex = (arpeggioIndex + 1) % 3;
            }
            frequency = Oscillator.noteToFrequency(arpeggioNotes[arpeggioIndex]);
        }

        // Portamento
        if (portamentoEnabled) {
            if (currentFrequency < portamentoTarget) {
                currentFrequency += portamentoSpeed;
                if (currentFrequency > portamentoTarget) {
                    currentFrequency = portamentoTarget;
                }
            } else if (currentFrequency > portamentoTarget) {
                currentFrequency -= portamentoSpeed;
                if (currentFrequency < portamentoTarget) {
                    currentFrequency = portamentoTarget;
                }
            }
            frequency = currentFrequency;
        }

        // Vibrato
        if (vibratoEnabled && noteOn) {
            vibratoPhase += vibratoSpeed / sampleRate;
            double vibratoMod = Math.sin(2 * Math.PI * vibratoPhase) * vibratoDepth;
            frequency *= Math.pow(2, vibratoMod / 12.0);
        }

        oscillator.setFrequency(frequency);
    }

    public boolean isActive() {
        return envelope.isActive();
    }

    public void reset() {
        envelope.reset();
        oscillator.reset();
        noteOn = false;
        arpeggioEnabled = false;
        vibratoEnabled = false;
        portamentoEnabled = false;
    }
}
