package modplayer.synth;

import java.util.ArrayList;
import java.util.List;

/**
 * Séquenceur de patterns style MOD/Tracker Amiga.
 * Émule le comportement des trackers comme ProTracker, OctaMED.
 */
public class Tracker {

    /**
     * Représente une note dans un pattern.
     */
    public static class Note {
        public int note;           // Note MIDI (0 = pas de note, -1 = note off)
        public int instrument;      // Numéro d'instrument
        public int volume;          // Volume (0-64, -1 = pas de changement)
        public int effect;          // Type d'effet
        public int effectParam;     // Paramètre de l'effet

        // Effets classiques des trackers
        public static final int FX_NONE = 0;
        public static final int FX_ARPEGGIO = 1;
        public static final int FX_PORTAMENTO_UP = 2;
        public static final int FX_PORTAMENTO_DOWN = 3;
        public static final int FX_TONE_PORTAMENTO = 4;
        public static final int FX_VIBRATO = 5;
        public static final int FX_VOLUME_SLIDE = 6;
        public static final int FX_SET_VOLUME = 7;
        public static final int FX_SET_TEMPO = 8;
        public static final int FX_SET_SPEED = 9;

        public Note() {
            this.note = 0;
            this.instrument = -1;
            this.volume = -1;
            this.effect = FX_NONE;
            this.effectParam = 0;
        }

        public Note(int note) {
            this();
            this.note = note;
        }

        public Note(int note, int instrument) {
            this(note);
            this.instrument = instrument;
        }

        public Note(int note, int instrument, int effect, int effectParam) {
            this(note, instrument);
            this.effect = effect;
            this.effectParam = effectParam;
        }

        public static Note off() {
            Note n = new Note();
            n.note = -1;
            return n;
        }
    }

    /**
     * Un pattern contient plusieurs lignes pour chaque canal.
     */
    public static class Pattern {
        private int rows;
        private int channels;
        private Note[][] data;

        public Pattern(int rows, int channels) {
            this.rows = rows;
            this.channels = channels;
            this.data = new Note[rows][channels];

            // Initialiser avec des notes vides
            for (int r = 0; r < rows; r++) {
                for (int c = 0; c < channels; c++) {
                    data[r][c] = new Note();
                }
            }
        }

        public void setNote(int row, int channel, Note note) {
            if (row >= 0 && row < rows && channel >= 0 && channel < channels) {
                data[row][channel] = note;
            }
        }

        public Note getNote(int row, int channel) {
            if (row >= 0 && row < rows && channel >= 0 && channel < channels) {
                return data[row][channel];
            }
            return new Note();
        }

        public int getRows() {
            return rows;
        }

        public int getChannels() {
            return channels;
        }
    }

    /**
     * Définition d'un instrument.
     */
    public static class Instrument {
        public String name;
        public Oscillator.Waveform waveform;
        public double attack;
        public double decay;
        public double sustain;
        public double release;
        public double filterCutoff;
        public double volume;

        public Instrument(String name, Oscillator.Waveform waveform) {
            this.name = name;
            this.waveform = waveform;
            this.attack = 0.01;
            this.decay = 0.1;
            this.sustain = 0.6;
            this.release = 0.2;
            this.filterCutoff = 0.9;
            this.volume = 0.8;
        }

        public Instrument withADSR(double a, double d, double s, double r) {
            this.attack = a;
            this.decay = d;
            this.sustain = s;
            this.release = r;
            return this;
        }

        public Instrument withFilter(double cutoff) {
            this.filterCutoff = cutoff;
            return this;
        }

        public Instrument withVolume(double vol) {
            this.volume = vol;
            return this;
        }
    }

    // Configuration du tracker
    private int numChannels;
    private double sampleRate;

    // Patterns et ordre de lecture
    private List<Pattern> patterns;
    private int[] patternOrder;
    private int currentOrderIndex;
    private int currentRow;

    // Instruments
    private List<Instrument> instruments;

    // Canaux audio
    private Channel[] channels;

    // Timing (style Amiga)
    private int tempo = 125;          // BPM
    private int speed = 6;            // Ticks par ligne
    private int currentTick;
    private int samplesPerTick;
    private int sampleCounter;

    // État
    private boolean playing;
    private boolean looping = true;

    public Tracker(int numChannels, double sampleRate) {
        this.numChannels = numChannels;
        this.sampleRate = sampleRate;
        this.patterns = new ArrayList<>();
        this.instruments = new ArrayList<>();
        this.channels = new Channel[numChannels];

        for (int i = 0; i < numChannels; i++) {
            channels[i] = new Channel(sampleRate);
            // Panning style Amiga: L-R-R-L
            if (i == 0 || i == 3) {
                channels[i].setPan(0.3);
            } else {
                channels[i].setPan(0.7);
            }
        }

        calculateSamplesPerTick();
    }

    private void calculateSamplesPerTick() {
        // Formule ProTracker: samplesPerTick = sampleRate * 2.5 / tempo
        samplesPerTick = (int) (sampleRate * 2.5 / tempo);
    }

    public void setTempo(int bpm) {
        this.tempo = bpm;
        calculateSamplesPerTick();
    }

    public void setSpeed(int ticksPerRow) {
        this.speed = ticksPerRow;
    }

    public void addPattern(Pattern pattern) {
        patterns.add(pattern);
    }

    public void setPatternOrder(int[] order) {
        this.patternOrder = order;
    }

    public void addInstrument(Instrument instrument) {
        instruments.add(instrument);
    }

    public void play() {
        playing = true;
        currentOrderIndex = 0;
        currentRow = 0;
        currentTick = 0;
        sampleCounter = 0;

        // Réinitialiser les canaux
        for (Channel ch : channels) {
            ch.reset();
        }

        // Jouer la première ligne
        playCurrentRow();
    }

    public void stop() {
        playing = false;
        for (Channel ch : channels) {
            ch.noteOff();
        }
    }

    public boolean isPlaying() {
        return playing;
    }

    /**
     * Génère les prochains échantillons stéréo.
     */
    public double[] nextSampleStereo() {
        if (!playing) {
            return new double[]{0, 0};
        }

        // Avancer le timing
        sampleCounter++;
        if (sampleCounter >= samplesPerTick) {
            sampleCounter = 0;
            currentTick++;

            if (currentTick >= speed) {
                currentTick = 0;
                advanceRow();
            }
        }

        // Mixer tous les canaux
        double left = 0;
        double right = 0;

        for (Channel ch : channels) {
            double[] stereo = ch.nextSampleStereo();
            left += stereo[0];
            right += stereo[1];
        }

        // Normaliser pour éviter la saturation
        double normalize = 1.0 / numChannels;
        left *= normalize;
        right *= normalize;

        return new double[]{left, right};
    }

    private void advanceRow() {
        currentRow++;

        Pattern currentPattern = patterns.get(patternOrder[currentOrderIndex]);
        if (currentRow >= currentPattern.getRows()) {
            currentRow = 0;
            currentOrderIndex++;

            if (currentOrderIndex >= patternOrder.length) {
                if (looping) {
                    currentOrderIndex = 0;
                } else {
                    stop();
                    return;
                }
            }
        }

        playCurrentRow();
    }

    private void playCurrentRow() {
        if (!playing || patternOrder == null || patternOrder.length == 0) {
            return;
        }

        Pattern pattern = patterns.get(patternOrder[currentOrderIndex]);

        for (int ch = 0; ch < numChannels; ch++) {
            Note note = pattern.getNote(currentRow, ch);
            processNote(ch, note);
        }
    }

    private void processNote(int channelIndex, Note note) {
        Channel channel = channels[channelIndex];

        // Appliquer l'instrument
        if (note.instrument >= 0 && note.instrument < instruments.size()) {
            Instrument inst = instruments.get(note.instrument);
            channel.setWaveform(inst.waveform);
            channel.setEnvelope(inst.attack, inst.decay, inst.sustain, inst.release);
            channel.setFilterCutoff(inst.filterCutoff);
            channel.setVolume(inst.volume);
        }

        // Note on/off
        if (note.note > 0) {
            channel.noteOn(note.note);
        } else if (note.note == -1) {
            channel.noteOff();
        }

        // Volume
        if (note.volume >= 0) {
            channel.setVolume(note.volume / 64.0);
        }

        // Effets
        processEffect(channel, note);
    }

    private void processEffect(Channel channel, Note note) {
        int param = note.effectParam;

        switch (note.effect) {
            case Note.FX_ARPEGGIO:
                if (param != 0) {
                    int x = (param >> 4) & 0x0F;
                    int y = param & 0x0F;
                    channel.setArpeggio(note.note > 0 ? note.note : 60, x, y, 100);
                } else {
                    channel.disableArpeggio();
                }
                break;

            case Note.FX_VIBRATO:
                if (param != 0) {
                    int speed = (param >> 4) & 0x0F;
                    int depth = param & 0x0F;
                    channel.setVibrato(depth / 15.0, speed);
                }
                break;

            case Note.FX_SET_VOLUME:
                channel.setVolume(param / 64.0);
                break;

            case Note.FX_SET_TEMPO:
                if (param > 0) {
                    setTempo(param);
                }
                break;

            case Note.FX_SET_SPEED:
                if (param > 0) {
                    setSpeed(param);
                }
                break;

            default:
                channel.disableArpeggio();
                channel.disableVibrato();
                break;
        }
    }

    public void setLooping(boolean looping) {
        this.looping = looping;
    }

    public int getCurrentRow() {
        return currentRow;
    }

    public int getCurrentPattern() {
        return currentOrderIndex < patternOrder.length ? patternOrder[currentOrderIndex] : 0;
    }
}
