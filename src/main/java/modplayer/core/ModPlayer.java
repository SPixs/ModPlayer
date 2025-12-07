package modplayer.core;

import javax.sound.sampled.*;
import java.io.*;
import java.nio.file.*;

/**
 * Lecteur MOD ProTracker 2.3D fidèle.
 * Basé sur le code source officiel pt2-clone de 8bitbubsy.
 * https://github.com/8bitbubsy/pt2-clone
 */
public class ModPlayer {

    private static final int SAMPLE_RATE = 44100;
    private static final int BUFFER_SIZE = 512;  // Low latency (~11.6ms)
    private static final double AMIGA_CLOCK = 7093789.2; // PAL

    // Table vibrato EXACTE de ProTracker (32 entrées, 0-255, demi-onde sinus)
    private static final int[] VIBRATO_TABLE = {
        0x00, 0x18, 0x31, 0x4A, 0x61, 0x78, 0x8D, 0xA1,
        0xB4, 0xC5, 0xD4, 0xE0, 0xEB, 0xF4, 0xFA, 0xFD,
        0xFF, 0xFD, 0xFA, 0xF4, 0xEB, 0xE0, 0xD4, 0xC5,
        0xB4, 0xA1, 0x8D, 0x78, 0x61, 0x4A, 0x31, 0x18
    };

    // Table des périodes ProTracker avec 37 entrées par finetune
    // Index 0-35 = C-1 à B-3, index 36 = période 0 (pour arpeggio overflow)
    private static final int[][] PERIOD_TABLE = {
        // Finetune 0
        {856,808,762,720,678,640,604,570,538,508,480,453,
         428,404,381,360,339,320,302,285,269,254,240,226,
         214,202,190,180,170,160,151,143,135,127,120,113,0},
        // Finetune 1
        {850,802,757,715,674,637,601,567,535,505,477,450,
         425,401,379,357,337,318,300,284,268,253,239,225,
         213,201,189,179,169,159,150,142,134,126,119,113,0},
        // Finetune 2
        {844,796,752,709,670,632,597,563,532,502,474,447,
         422,398,376,355,335,316,298,282,266,251,237,224,
         211,199,188,177,167,158,149,141,133,125,118,112,0},
        // Finetune 3
        {838,791,746,704,665,628,592,559,528,498,470,444,
         419,395,373,352,332,314,296,280,264,249,235,222,
         209,198,187,176,166,157,148,140,132,125,118,111,0},
        // Finetune 4
        {832,785,741,699,660,623,588,555,524,494,467,441,
         416,392,370,350,330,312,294,278,262,247,233,220,
         208,196,185,175,165,156,147,139,131,124,117,110,0},
        // Finetune 5
        {826,779,736,694,655,619,584,551,520,491,463,437,
         413,390,368,347,328,309,292,276,260,245,232,219,
         206,195,184,174,164,155,146,138,130,123,116,109,0},
        // Finetune 6
        {820,774,730,689,651,614,580,547,516,487,460,434,
         410,387,365,345,325,307,290,274,258,244,230,217,
         205,193,183,172,163,154,145,137,129,122,115,109,0},
        // Finetune 7
        {814,768,725,684,646,610,575,543,513,484,457,431,
         407,384,363,342,323,305,288,272,256,242,228,216,
         204,192,181,171,161,152,144,136,128,121,114,108,0},
        // Finetune -8
        {907,856,808,762,720,678,640,604,570,538,508,480,
         453,428,404,381,360,339,320,302,285,269,254,240,
         226,214,202,190,180,170,160,151,143,135,127,120,0},
        // Finetune -7
        {900,850,802,757,715,675,636,601,567,535,505,477,
         450,425,401,379,357,337,318,300,284,268,253,238,
         225,212,200,189,179,169,159,150,142,134,126,119,0},
        // Finetune -6
        {894,844,796,752,709,670,632,597,563,532,502,474,
         447,422,398,376,355,335,316,298,282,266,251,237,
         223,211,199,188,177,167,158,149,141,133,125,118,0},
        // Finetune -5
        {887,838,791,746,704,665,628,592,559,528,498,470,
         444,419,395,373,352,332,314,296,280,264,249,235,
         222,209,198,187,176,166,157,148,140,132,125,118,0},
        // Finetune -4
        {881,832,785,741,699,660,623,588,555,524,494,467,
         441,416,392,370,350,330,312,294,278,262,247,233,
         220,208,196,185,175,165,156,147,139,131,123,117,0},
        // Finetune -3
        {875,826,779,736,694,655,619,584,551,520,491,463,
         437,413,390,368,347,328,309,292,276,260,245,232,
         219,206,195,184,174,164,155,146,138,130,123,116,0},
        // Finetune -2
        {868,820,774,730,689,651,614,580,547,516,487,460,
         434,410,387,365,345,325,307,290,274,258,244,230,
         217,205,193,183,172,163,154,145,137,129,122,115,0},
        // Finetune -1
        {862,814,768,725,684,646,610,575,543,513,484,457,
         431,407,384,363,342,323,305,288,272,256,242,228,
         216,203,192,181,171,161,152,144,136,128,121,114,0}
    };

    // Données du MOD
    private byte[] modData;
    private String title;
    private ModSample[] samples = new ModSample[32];
    private int songLength;
    private int restartPosition;
    private int[] patternOrder = new int[128];
    private int numPatterns;
    private int numChannels = 4;
    private int numSamples = 31;  // 31 for M.K., 15 for old Soundtracker
    private int patternOffset = 1084;  // Offset where patterns start
    private ModPattern[] patterns;

    // État de lecture
    private ModChannel[] channels;
    private int currentPosition;
    private int currentRow;
    private int currentTick;
    private int speed = 6;
    private int tempo = 125;
    private int samplesPerTick;
    private int tickSampleCount;

    // Pattern break/jump
    private int breakRow = -1;
    private int jumpPosition = -1;
    private boolean posJumpAssert;
    private boolean pBreakFlag;
    private int patternDelay = 0;
    private int patternDelayCount = 0;

    // Pattern loop (E6x)
    private int patternLoopRow = 0;      // Row où le loop commence (E60)
    private int patternLoopCount = 0;    // Compteur de boucles restantes

    // Audio
    private SourceDataLine audioLine;
    private volatile boolean playing;
    private Thread playThread;

    private static class ModSample {
        String name;
        int length;
        int finetune; // 0-15 (0-7 = 0 to +7, 8-15 = -8 to -1)
        int volume;
        int repeatStart;
        int repeatLength;
        byte[] data;
    }

    private static class ModPattern {
        ModNote[][] notes;
        ModPattern(int channels) {
            notes = new ModNote[64][channels];
        }
    }

    private static class ModNote {
        int period;
        int sample;
        int effect;
        int effectParam;
    }

    private static class ModChannel {
        // Sample
        int sampleNum;
        byte[] sampleData;
        int sampleLength;
        int repeatStart;
        int repeatLength;
        int finetune;

        // Position
        double position;
        double increment;

        // Période
        int period;
        int wantedPeriod; // pour tone portamento

        // Volume
        int volume;

        // Vibrato (comme ProTracker)
        int vibratoPos;      // 0-255 (position * 4)
        int vibratoCmd;      // speed (high nibble) | depth (low nibble)
        int waveControl;     // vibrato waveform (low nibble) | tremolo waveform (high nibble)

        // Tremolo
        int tremoloPos;
        int tremoloCmd;

        // Portamento
        int portaSpeed;

        // Glissando/Funk
        int glissFunk;

        // Pour le retrigger
        byte[] sampleStart;
        int sampleStartLength;

        void reset() {
            position = 0;
            increment = 0;
            period = 0;
            wantedPeriod = 0;
            volume = 0;
            sampleNum = 0;
            sampleData = null;
            vibratoPos = 0;
            vibratoCmd = 0;
            tremoloPos = 0;
            tremoloCmd = 0;
            waveControl = 0;
            glissFunk = 0;
        }
    }

    public void load(String filename) throws IOException {
        modData = Files.readAllBytes(Paths.get(filename));
        detectFormat();
        parseHeader();
        parsePatterns();
        loadSamples();
        initChannels();
    }

    private void detectFormat() {
        // Check for M.K. signature at offset 1080 (31-sample ProTracker format)
        if (modData.length >= 1084) {
            String sig = readString(1080, 4);
            if (sig.equals("M.K.") || sig.equals("M!K!") || sig.equals("FLT4") ||
                sig.equals("4CHN") || sig.equals("6CHN") || sig.equals("8CHN")) {
                numSamples = 31;
                patternOffset = 1084;
                if (sig.equals("6CHN")) numChannels = 6;
                else if (sig.equals("8CHN")) numChannels = 8;
                return;
            }
        }

        // No M.K. signature - assume 15-sample Soundtracker format
        numSamples = 15;
        patternOffset = 600;  // 20 + 15*30 + 1 + 1 + 128
        numChannels = 4;
    }

    private void parseHeader() {
        int pos = 0;
        title = readString(pos, 20);
        pos += 20;

        // Parse samples (15 or 31 depending on format)
        for (int i = 1; i <= numSamples; i++) {
            samples[i] = new ModSample();
            samples[i].name = readString(pos, 22);
            pos += 22;
            samples[i].length = readWord(pos) * 2;
            pos += 2;
            samples[i].finetune = modData[pos] & 0x0F;
            pos++;
            samples[i].volume = Math.min(64, modData[pos] & 0xFF);
            pos++;
            samples[i].repeatStart = readWord(pos) * 2;
            pos += 2;
            samples[i].repeatLength = readWord(pos) * 2;
            pos += 2;
        }

        // Initialize remaining samples if 15-sample format
        for (int i = numSamples + 1; i <= 31; i++) {
            samples[i] = new ModSample();
            samples[i].name = "";
            samples[i].length = 0;
            samples[i].volume = 0;
        }

        songLength = modData[pos] & 0xFF;
        pos++;
        restartPosition = modData[pos] & 0xFF;
        pos++;

        int maxPat = 0;
        for (int i = 0; i < 128; i++) {
            patternOrder[i] = modData[pos + i] & 0xFF;
            if (patternOrder[i] > maxPat) maxPat = patternOrder[i];
        }
        numPatterns = maxPat + 1;
    }

    private void parsePatterns() {
        int pos = patternOffset;
        patterns = new ModPattern[numPatterns];

        for (int p = 0; p < numPatterns; p++) {
            patterns[p] = new ModPattern(numChannels);
            for (int row = 0; row < 64; row++) {
                for (int ch = 0; ch < numChannels; ch++) {
                    ModNote note = new ModNote();
                    int b0 = modData[pos++] & 0xFF;
                    int b1 = modData[pos++] & 0xFF;
                    int b2 = modData[pos++] & 0xFF;
                    int b3 = modData[pos++] & 0xFF;

                    note.period = ((b0 & 0x0F) << 8) | b1;
                    note.sample = (b0 & 0xF0) | ((b2 & 0xF0) >> 4);
                    note.effect = b2 & 0x0F;
                    note.effectParam = b3;

                    patterns[p].notes[row][ch] = note;
                }
            }
        }
    }

    private void loadSamples() {
        int pos = patternOffset + (numPatterns * 64 * numChannels * 4);

        for (int i = 1; i <= 31; i++) {
            if (samples[i].length > 0) {
                samples[i].data = new byte[samples[i].length];
                int copyLen = Math.min(samples[i].length, modData.length - pos);
                if (copyLen > 0) {
                    System.arraycopy(modData, pos, samples[i].data, 0, copyLen);
                }
                pos += samples[i].length;
            }
        }
    }

    private void initChannels() {
        channels = new ModChannel[numChannels];
        for (int i = 0; i < numChannels; i++) {
            channels[i] = new ModChannel();
        }
    }

    private String readString(int offset, int length) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < length; i++) {
            char c = (char) (modData[offset + i] & 0xFF);
            if (c == 0) break;
            if (c >= 32 && c < 127) sb.append(c);
        }
        return sb.toString().trim();
    }

    private int readWord(int offset) {
        return ((modData[offset] & 0xFF) << 8) | (modData[offset + 1] & 0xFF);
    }

    public void initAudio() throws LineUnavailableException {
        AudioFormat format = new AudioFormat(SAMPLE_RATE, 16, 2, true, false);
        DataLine.Info info = new DataLine.Info(SourceDataLine.class, format);
        audioLine = (SourceDataLine) AudioSystem.getLine(info);
        audioLine.open(format, BUFFER_SIZE * 4);
    }

    public void play() {
        if (playing) return;

        playing = true;
        currentPosition = 0;
        currentRow = 0;
        currentTick = 0;
        speed = 6;
        tempo = 125;
        calculateSamplesPerTick();
        breakRow = -1;
        jumpPosition = -1;
        posJumpAssert = false;
        pBreakFlag = false;
        patternDelay = 0;
        patternDelayCount = 0;

        for (ModChannel ch : channels) {
            ch.reset();
        }

        audioLine.start();
        playThread = new Thread(this::playLoop, "MOD-Player");
        playThread.setPriority(Thread.MAX_PRIORITY);
        playThread.start();
    }

    private void calculateSamplesPerTick() {
        // ProTracker: CIA period = 1773447 / BPM, samples = sampleRate / (CIA_CLK / period)
        // Simplifié: samples = sampleRate * 2.5 / BPM
        samplesPerTick = (int) (SAMPLE_RATE * 2.5 / tempo);
    }

    private void playLoop() {
        byte[] buffer = new byte[BUFFER_SIZE * 4];

        // Premier tick = tick 0
        processRow();

        while (playing) {
            int idx = 0;

            for (int i = 0; i < BUFFER_SIZE; i++) {
                double left = 0, right = 0;

                for (int ch = 0; ch < numChannels; ch++) {
                    double sample = mixChannel(channels[ch]);
                    // Panning Amiga: canaux 0,3 à gauche, 1,2 à droite
                    if (ch == 0 || ch == 3) {
                        left += sample;
                        right += sample * 0.25;
                    } else {
                        left += sample * 0.25;
                        right += sample;
                    }
                }

                left *= 0.4;
                right *= 0.4;

                short l = (short) Math.max(-32768, Math.min(32767, left * 32767));
                short r = (short) Math.max(-32768, Math.min(32767, right * 32767));

                buffer[idx++] = (byte) (l & 0xFF);
                buffer[idx++] = (byte) ((l >> 8) & 0xFF);
                buffer[idx++] = (byte) (r & 0xFF);
                buffer[idx++] = (byte) ((r >> 8) & 0xFF);

                tickSampleCount++;
                if (tickSampleCount >= samplesPerTick) {
                    tickSampleCount = 0;
                    advanceTick();
                }
            }

            audioLine.write(buffer, 0, buffer.length);
        }

        audioLine.drain();
    }

    private double mixChannel(ModChannel ch) {
        if (ch.sampleData == null || ch.period == 0) {
            return 0;
        }

        int pos = (int) ch.position;

        // Gestion du loop: la zone de loop est [repeatStart, repeatStart+repeatLength]
        int loopEnd = ch.repeatStart + ch.repeatLength;

        if (ch.repeatLength > 2) {
            // Sample avec loop
            if (pos >= loopEnd) {
                // Wrap dans la zone de loop
                ch.position = ch.repeatStart + ((ch.position - loopEnd) % ch.repeatLength);
                pos = (int) ch.position;
            }
        } else {
            // Sample sans loop (one-shot)
            if (pos >= ch.sampleLength) {
                ch.sampleData = null;
                return 0;
            }
        }

        // Vérification des bornes
        if (pos < 0 || pos >= ch.sampleLength) {
            return 0;
        }

        // Interpolation linéaire
        int pos2 = pos + 1;
        if (ch.repeatLength > 2) {
            // Avec loop: wrap pos2 dans la zone de loop
            if (pos2 >= loopEnd) {
                pos2 = ch.repeatStart;
            }
        } else {
            // Sans loop: clamp à la fin du sample
            if (pos2 >= ch.sampleLength) {
                pos2 = ch.sampleLength - 1;
            }
        }

        // Final bounds check for both positions
        pos = Math.max(0, Math.min(pos, ch.sampleLength - 1));
        pos2 = Math.max(0, Math.min(pos2, ch.sampleLength - 1));

        double frac = ch.position - (int)ch.position;
        double s1 = ch.sampleData[pos] / 128.0;
        double s2 = ch.sampleData[pos2] / 128.0;
        double sample = s1 + (s2 - s1) * frac;

        ch.position += ch.increment;

        // Re-wrap si nécessaire après incrémentation
        if (ch.repeatLength > 2 && ch.position >= loopEnd) {
            ch.position = ch.repeatStart + ((ch.position - loopEnd) % ch.repeatLength);
        }

        return sample * (ch.volume / 64.0);
    }

    private void advanceTick() {
        currentTick++;

        if (currentTick >= speed) {
            currentTick = 0;

            // Pattern delay (EEx): ajoute x notes (rows) de délai
            // Chaque "note" = speed ticks
            if (patternDelay > 0) {
                patternDelayCount++;
                if (patternDelayCount > patternDelay) {
                    patternDelayCount = 0;
                    patternDelay = 0;
                    nextRow();
                }
                // Pendant le délai, on reste sur la même row mais on traite les effets
                else {
                    for (int ch = 0; ch < numChannels; ch++) {
                        processEffects(ch);
                    }
                }
            } else {
                nextRow();
            }
        } else {
            // Effets continus (ticks > 0)
            for (int ch = 0; ch < numChannels; ch++) {
                processEffects(ch);
            }
        }
    }

    private void nextRow() {
        // Gérer pattern break / position jump
        if (posJumpAssert || pBreakFlag) {
            int prevPosition = currentPosition;
            if (posJumpAssert) {
                currentPosition = jumpPosition;
                if (currentPosition >= songLength) {
                    currentPosition = 0;
                }
            } else {
                currentPosition++;
                if (currentPosition >= songLength) {
                    currentPosition = 0;
                }
            }
            currentRow = breakRow >= 0 ? breakRow : 0;
            breakRow = -1;
            jumpPosition = -1;
            posJumpAssert = false;
            pBreakFlag = false;
            // Reset pattern loop seulement si on change VRAIMENT de pattern
            if (currentPosition != prevPosition) {
                patternLoopRow = 0;
                patternLoopCount = 0;
            }
        } else {
            currentRow++;
            if (currentRow >= 64) {
                currentRow = 0;
                currentPosition++;
                if (currentPosition >= songLength) {
                    currentPosition = 0;
                }
                // Reset pattern loop quand on change de pattern
                patternLoopRow = 0;
                patternLoopCount = 0;
            }
        }

        processRow();
    }

    private void processRow() {
        ModPattern pattern = patterns[patternOrder[currentPosition]];

        for (int ch = 0; ch < numChannels; ch++) {
            // Restaurer l'incrément basé sur la période de base avant de traiter la note
            // Ceci annule les modifications temporaires du vibrato
            if (channels[ch].period > 0) {
                updatePeriod(channels[ch]);
            }

            ModNote note = pattern.notes[currentRow][ch];
            processNote(ch, note);
        }
    }

    private void processNote(int chNum, ModNote note) {
        ModChannel ch = channels[chNum];
        int effect = note.effect;
        int param = note.effectParam;
        int x = (param >> 4) & 0x0F;

        // Si effet ED (Note Delay), ne pas déclencher la note au tick 0
        boolean hasNoteDelay = (effect == 0xE && x == 0xD);

        // Charger le sample si spécifié (sauf si note delay)
        if (!hasNoteDelay && note.sample > 0 && note.sample <= 31) {
            ModSample smp = samples[note.sample];
            if (smp != null) {
                ch.sampleNum = note.sample;
                ch.sampleLength = smp.length;
                ch.repeatStart = smp.repeatStart;
                ch.repeatLength = smp.repeatLength;
                ch.volume = smp.volume;
                ch.finetune = smp.finetune;
                ch.sampleData = smp.data;
                ch.sampleStart = smp.data;
                ch.sampleStartLength = smp.length;
            }
        }

        // Gérer la période/note (sauf si note delay)
        if (!hasNoteDelay && note.period > 0) {
            // Waveform retrigger si bit 2 non set
            if ((ch.waveControl & 0x04) == 0) ch.vibratoPos = 0;
            if ((ch.waveControl & 0x40) == 0) ch.tremoloPos = 0;

            // Pour tone portamento, stocker comme cible
            if (effect == 3 || effect == 5) {
                ch.wantedPeriod = note.period;
            } else {
                ch.period = note.period;
                ch.wantedPeriod = note.period;

                // Sample offset
                if (effect == 9) {
                    int offset = param * 256;
                    if (offset >= ch.sampleLength) {
                        if (ch.repeatLength > 2) {
                            offset = ch.repeatStart;
                        } else {
                            offset = 0;
                        }
                    }
                    ch.position = offset;
                } else {
                    ch.position = 0;
                }

                updatePeriod(ch);
            }
        }

        // Traiter l'effet au tick 0
        processEffectTick0(chNum, note);
    }

    private void processEffectTick0(int chNum, ModNote note) {
        ModChannel ch = channels[chNum];
        int effect = note.effect;
        int param = note.effectParam;
        int x = (param >> 4) & 0x0F;
        int y = param & 0x0F;

        switch (effect) {
            case 0x0: // Arpeggio - rien au tick 0
                break;

            case 0x3: // Tone portamento
                if (param != 0) ch.portaSpeed = param;
                break;

            case 0x4: // Vibrato
                if (x != 0) ch.vibratoCmd = (ch.vibratoCmd & 0x0F) | (x << 4);
                if (y != 0) ch.vibratoCmd = (ch.vibratoCmd & 0xF0) | y;
                break;

            case 0x5: // Tone porta + volume slide
                // Rien au tick 0
                break;

            case 0x6: // Vibrato + volume slide
                // Rien au tick 0
                break;

            case 0x7: // Tremolo
                if (x != 0) ch.tremoloCmd = (ch.tremoloCmd & 0x0F) | (x << 4);
                if (y != 0) ch.tremoloCmd = (ch.tremoloCmd & 0xF0) | y;
                break;

            case 0x9: // Sample offset - déjà traité dans processNote
                break;

            case 0xA: // Volume slide - rien au tick 0
                break;

            case 0xB: // Position jump
                jumpPosition = param;
                pBreakFlag = true;
                posJumpAssert = true;
                break;

            case 0xC: // Set volume
                ch.volume = Math.min(64, param);
                break;

            case 0xD: // Pattern break (BCD!)
                breakRow = x * 10 + y;
                if (breakRow > 63) breakRow = 0;
                if (!posJumpAssert) pBreakFlag = true;
                break;

            case 0xE: // Extended
                processExtendedTick0(ch, x, y);
                break;

            case 0xF: // Set speed/tempo
                if (param == 0) {
                    // Stop (certains trackers)
                } else if (param < 32) {
                    speed = param;
                } else {
                    tempo = param;
                    calculateSamplesPerTick();
                }
                break;
        }
    }

    private void processExtendedTick0(ModChannel ch, int x, int y) {
        switch (x) {
            case 0x1: // Fine portamento up
                ch.period -= y;
                if (ch.period < 113) ch.period = 113;
                updatePeriod(ch);
                break;

            case 0x2: // Fine portamento down
                ch.period += y;
                if (ch.period > 856) ch.period = 856;
                updatePeriod(ch);
                break;

            case 0x3: // Glissando control
                ch.glissFunk = (ch.glissFunk & 0xF0) | y;
                break;

            case 0x4: // Set vibrato waveform
                ch.waveControl = (ch.waveControl & 0xF0) | y;
                break;

            case 0x5: // Set finetune
                ch.finetune = y;
                break;

            case 0x6: // Pattern loop
                if (y == 0) {
                    // E60: Set loop point to current row
                    patternLoopRow = currentRow;
                } else {
                    // E6x: Loop x times
                    if (patternLoopCount == 0) {
                        // First time: set counter and jump
                        patternLoopCount = y;
                        // Use pBreakFlag mechanism to jump
                        breakRow = patternLoopRow;
                        pBreakFlag = true;
                        // Don't change position, just row
                        jumpPosition = currentPosition;
                        posJumpAssert = true;
                    } else {
                        patternLoopCount--;
                        if (patternLoopCount > 0) {
                            // Still looping, jump back
                            breakRow = patternLoopRow;
                            pBreakFlag = true;
                            jumpPosition = currentPosition;
                            posJumpAssert = true;
                        }
                        // If patternLoopCount == 0, continue normally (don't jump)
                    }
                }
                break;

            case 0x7: // Set tremolo waveform
                ch.waveControl = (ch.waveControl & 0x0F) | (y << 4);
                break;

            case 0xA: // Fine volume slide up
                ch.volume += y;
                if (ch.volume > 64) ch.volume = 64;
                break;

            case 0xB: // Fine volume slide down
                ch.volume -= y;
                if (ch.volume < 0) ch.volume = 0;
                break;

            case 0xE: // Pattern delay
                patternDelay = y;
                break;
        }
    }

    private void processEffects(int chNum) {
        ModChannel ch = channels[chNum];
        ModPattern pattern = patterns[patternOrder[currentPosition]];
        ModNote note = pattern.notes[currentRow][chNum];
        int effect = note.effect;
        int param = note.effectParam;
        int x = (param >> 4) & 0x0F;
        int y = param & 0x0F;

        switch (effect) {
            case 0x0: // Arpeggio
                if (param != 0) {
                    doArpeggio(ch, param);
                }
                break;

            case 0x1: // Portamento up
                ch.period -= param;
                if (ch.period < 113) ch.period = 113;
                updatePeriod(ch);
                break;

            case 0x2: // Portamento down
                ch.period += param;
                if (ch.period > 856) ch.period = 856;
                updatePeriod(ch);
                break;

            case 0x3: // Tone portamento
                doTonePortamento(ch);
                break;

            case 0x4: // Vibrato
                doVibrato(ch);
                break;

            case 0x5: // Tone porta + volume slide
                doTonePortamento(ch);
                doVolumeSlide(ch, param);
                break;

            case 0x6: // Vibrato + volume slide
                doVibrato(ch);
                doVolumeSlide(ch, param);
                break;

            case 0x7: // Tremolo
                doTremolo(ch);
                break;

            case 0xA: // Volume slide
                doVolumeSlide(ch, param);
                break;

            case 0xE: // Extended
                if (x == 0x9 && y > 0) { // Retrigger
                    if (currentTick % y == 0) {
                        ch.position = 0;
                    }
                } else if (x == 0xC) { // Note cut
                    if (currentTick == y) {
                        ch.volume = 0;
                    }
                } else if (x == 0xD) { // Note delay
                    if (currentTick == y) {
                        // Charger le sample si spécifié
                        if (note.sample > 0 && note.sample <= 31) {
                            ModSample smp = samples[note.sample];
                            if (smp != null) {
                                ch.sampleNum = note.sample;
                                ch.sampleLength = smp.length;
                                ch.repeatStart = smp.repeatStart;
                                ch.repeatLength = smp.repeatLength;
                                ch.volume = smp.volume;
                                ch.finetune = smp.finetune;
                                ch.sampleData = smp.data;
                            }
                        }
                        // Jouer la note
                        if (note.period > 0) {
                            ch.period = note.period;
                            ch.position = 0;
                            updatePeriod(ch);
                        }
                    }
                }
                break;
        }
    }

    // Arpeggio EXACT comme ProTracker
    private void doArpeggio(ModChannel ch, int param) {
        int arpTick = currentTick % 3;
        int arpNote;

        if (arpTick == 1) {
            arpNote = (param >> 4) & 0x0F;
        } else if (arpTick == 2) {
            arpNote = param & 0x0F;
        } else {
            // Tick 0, 3, 6... : période de base
            updatePeriod(ch);
            return;
        }

        // Rechercher dans la table des périodes (comme ProTracker)
        int ft = ch.finetune;
        int[] periods = PERIOD_TABLE[ft];

        for (int baseNote = 0; baseNote < 37; baseNote++) {
            if (ch.period >= periods[baseNote]) {
                int newNote = baseNote + arpNote;
                if (newNote < 37) {
                    int newPeriod = periods[newNote];
                    ch.increment = AMIGA_CLOCK / (newPeriod * 2.0) / SAMPLE_RATE;
                }
                break;
            }
        }
    }

    // Vibrato EXACT comme ProTracker 2.3D
    // Référence: pt2-clone de 8bitbubsy, libxmp, documentation FireLight
    private void doVibrato(ModChannel ch) {
        int vibratoType = ch.waveControl & 3;

        // ProTracker utilise un cycle de 64 positions (vibratoPos de 0 à 63)
        // La table sinus a 32 entrées, on la lit avec pos & 31
        int pos = ch.vibratoPos & 0x3F;  // 0-63
        int tablePos = pos & 0x1F;       // 0-31 pour la table

        int vibratoData;
        if (vibratoType == 0) {
            // Sinus (waveform par défaut)
            vibratoData = VIBRATO_TABLE[tablePos];
        } else if (vibratoType == 1) {
            // Ramp down: 255 au début, descend linéairement
            vibratoData = 255 - (pos << 2);
            if (vibratoData < 0) vibratoData = 0;
        } else if (vibratoType == 2) {
            // Square: 255 pour la première moitié, 255 pour la seconde aussi (plein)
            vibratoData = 255;
        } else {
            // Random (type 3): utilise la table sinus comme approximation
            vibratoData = VIBRATO_TABLE[tablePos];
        }

        // Appliquer la profondeur: delta = (tableValue * depth) / 128
        int depth = ch.vibratoCmd & 0x0F;
        int delta = (vibratoData * depth) >> 7;

        // Direction: positions 0-31 = période augmente (son grave)
        //            positions 32-63 = période diminue (son aigu)
        int newPeriod;
        if (pos < 32) {
            newPeriod = ch.period + delta;
        } else {
            newPeriod = ch.period - delta;
        }

        // Clamping aux limites Amiga
        if (newPeriod < 113) newPeriod = 113;
        if (newPeriod > 856) newPeriod = 856;

        ch.increment = AMIGA_CLOCK / (newPeriod * 2.0) / SAMPLE_RATE;

        // Avancer la position: speed incrémente directement (pas *4 dans PT original)
        int speed = (ch.vibratoCmd >> 4) & 0x0F;
        ch.vibratoPos = (ch.vibratoPos + speed) & 0x3F;  // Wraparound à 64
    }

    // Tremolo comme ProTracker
    private void doTremolo(ModChannel ch) {
        int tremoloPos = (ch.tremoloPos >> 2) & 0x1F;
        int tremoloType = (ch.waveControl >> 4) & 3;

        int tremoloData;
        if (tremoloType == 0) {
            tremoloData = VIBRATO_TABLE[tremoloPos];
        } else if (tremoloType == 1) {
            if (ch.tremoloPos < 128) {
                tremoloData = tremoloPos << 3;
            } else {
                tremoloData = 255 - (tremoloPos << 3);
            }
        } else {
            tremoloData = 255;
        }

        tremoloData = (tremoloData * (ch.tremoloCmd & 0x0F)) >> 6;

        int newVol;
        if (ch.tremoloPos < 128) {
            newVol = ch.volume + tremoloData;
        } else {
            newVol = ch.volume - tremoloData;
        }

        if (newVol < 0) newVol = 0;
        if (newVol > 64) newVol = 64;

        // Note: tremolo n'affecte que la sortie, pas ch.volume
        ch.tremoloPos = (ch.tremoloPos + ((ch.tremoloCmd >> 4) << 2)) & 0xFF;
    }

    private void doTonePortamento(ModChannel ch) {
        if (ch.period < ch.wantedPeriod) {
            ch.period += ch.portaSpeed;
            if (ch.period > ch.wantedPeriod) {
                ch.period = ch.wantedPeriod;
            }
        } else if (ch.period > ch.wantedPeriod) {
            ch.period -= ch.portaSpeed;
            if (ch.period < ch.wantedPeriod) {
                ch.period = ch.wantedPeriod;
            }
        }
        updatePeriod(ch);
    }

    private void doVolumeSlide(ModChannel ch, int param) {
        int x = (param >> 4) & 0x0F;
        int y = param & 0x0F;

        if (x > 0) {
            ch.volume += x;
            if (ch.volume > 64) ch.volume = 64;
        } else if (y > 0) {
            ch.volume -= y;
            if (ch.volume < 0) ch.volume = 0;
        }
    }

    private void updatePeriod(ModChannel ch) {
        if (ch.period > 0) {
            // Appliquer le finetune
            int period = ch.period;
            if (ch.finetune != 0) {
                // Le finetune ajuste la période
                // Finetune 0-7 = 0 à +7, finetune 8-15 = -8 à -1
                // Utiliser la table de périodes avec le finetune
                int ft = ch.finetune;
                int[] ftPeriods = PERIOD_TABLE[ft];

                // Chercher la note correspondant à la période et utiliser la période ajustée
                for (int i = 0; i < 36; i++) {
                    // Comparer avec la table de finetune 0
                    if (ch.period >= PERIOD_TABLE[0][i]) {
                        period = ftPeriods[i];
                        break;
                    }
                }
            }
            ch.increment = AMIGA_CLOCK / (period * 2.0) / SAMPLE_RATE;
        }
    }

    public void stop() {
        playing = false;
        if (playThread != null) {
            try {
                playThread.join(1000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        if (audioLine != null) {
            audioLine.stop();
        }
    }

    public void close() {
        stop();
        if (audioLine != null) {
            audioLine.close();
        }
    }

    public boolean isPlaying() {
        return playing;
    }

    public String getTitle() {
        return title;
    }

    public int getCurrentPosition() {
        return currentPosition;
    }

    public int getCurrentRow() {
        return currentRow;
    }

    public int getSongLength() {
        return songLength;
    }

    public void exportToWav(String filename, int maxSeconds) throws IOException {
        playing = true;
        currentPosition = 0;
        currentRow = 0;
        currentTick = 0;
        speed = 6;
        tempo = 125;
        calculateSamplesPerTick();
        breakRow = -1;
        jumpPosition = -1;
        posJumpAssert = false;
        pBreakFlag = false;
        patternDelay = 0;
        patternDelayCount = 0;
        patternLoopRow = 0;
        patternLoopCount = 0;

        for (ModChannel ch : channels) {
            ch.reset();
        }

        int totalSamples = SAMPLE_RATE * maxSeconds;
        byte[] audioData = new byte[totalSamples * 4];
        int idx = 0;

        processRow();

        // Pour détecter les boucles: on note la plus haute position atteinte
        int maxPositionReached = 0;
        boolean songEnded = false;

        for (int i = 0; i < totalSamples && playing && !songEnded; i++) {
            double left = 0, right = 0;

            for (int ch = 0; ch < numChannels; ch++) {
                double sample = mixChannel(channels[ch]);
                if (ch == 0 || ch == 3) {
                    left += sample;
                    right += sample * 0.25;
                } else {
                    left += sample * 0.25;
                    right += sample;
                }
            }

            left *= 0.4;
            right *= 0.4;

            short l = (short) Math.max(-32768, Math.min(32767, left * 32767));
            short r = (short) Math.max(-32768, Math.min(32767, right * 32767));

            audioData[idx++] = (byte) (l & 0xFF);
            audioData[idx++] = (byte) ((l >> 8) & 0xFF);
            audioData[idx++] = (byte) (r & 0xFF);
            audioData[idx++] = (byte) ((r >> 8) & 0xFF);

            tickSampleCount++;
            if (tickSampleCount >= samplesPerTick) {
                tickSampleCount = 0;

                int prevPosition = currentPosition;
                advanceTick();

                // Mettre à jour la position max atteinte
                if (currentPosition > maxPositionReached) {
                    maxPositionReached = currentPosition;
                }

                // Détecter un saut arrière (boucle) via Position Jump
                // Si on saute vers une position <= à une position déjà visitée
                if (currentPosition < prevPosition && currentPosition <= maxPositionReached) {
                    // C'est une boucle! On arrête
                    songEnded = true;
                }
            }
        }

        playing = false;
        writeWav(filename, audioData, idx);
        System.out.println("Exporté: " + filename + " (" + (idx / 4 / SAMPLE_RATE) + " secondes)");
    }

    private void writeWav(String filename, byte[] data, int length) throws IOException {
        try (DataOutputStream out = new DataOutputStream(new FileOutputStream(filename))) {
            out.writeBytes("RIFF");
            writeIntLE(out, 36 + length);
            out.writeBytes("WAVE");
            out.writeBytes("fmt ");
            writeIntLE(out, 16);
            writeShortLE(out, (short) 1);
            writeShortLE(out, (short) 2);
            writeIntLE(out, SAMPLE_RATE);
            writeIntLE(out, SAMPLE_RATE * 4);
            writeShortLE(out, (short) 4);
            writeShortLE(out, (short) 16);
            out.writeBytes("data");
            writeIntLE(out, length);
            out.write(data, 0, length);
        }
    }

    private void writeIntLE(DataOutputStream out, int v) throws IOException {
        out.writeByte(v & 0xFF);
        out.writeByte((v >> 8) & 0xFF);
        out.writeByte((v >> 16) & 0xFF);
        out.writeByte((v >> 24) & 0xFF);
    }

    private void writeShortLE(DataOutputStream out, short v) throws IOException {
        out.writeByte(v & 0xFF);
        out.writeByte((v >> 8) & 0xFF);
    }

    public void printInfo() {
        System.out.println("╔══════════════════════════════════════════════════════════════╗");
        System.out.println("║         MOD PLAYER - PROTRACKER 2.3D COMPATIBLE              ║");
        System.out.println("╠══════════════════════════════════════════════════════════════╣");
        System.out.printf("║  Titre: %-52s ║%n", title);
        System.out.printf("║  Patterns: %-49d ║%n", numPatterns);
        System.out.printf("║  Longueur: %-49d ║%n", songLength);
        System.out.println("╠══════════════════════════════════════════════════════════════╣");
        System.out.println("║  Instruments:                                                ║");
        for (int i = 1; i <= 31; i++) {
            if (samples[i] != null && samples[i].length > 0) {
                System.out.printf("║  %02d: %-20s vol=%2d len=%5d ft=%2d      ║%n",
                        i, samples[i].name, samples[i].volume, samples[i].length, samples[i].finetune);
            }
        }
        System.out.println("╚══════════════════════════════════════════════════════════════╝");
    }

    // =========================================================================
    // GUI Support Methods
    // =========================================================================

    private volatile boolean paused = false;
    private AudioCallback audioCallback;
    private float[] channelLevels = new float[4];

    @FunctionalInterface
    public interface AudioCallback {
        void onAudioData(float[] leftBuffer, float[] rightBuffer, float[] channelLevels, float[][] channelBuffers);
    }

    public void setPaused(boolean paused) {
        this.paused = paused;
    }

    public boolean isPaused() {
        return paused;
    }

    public int getNumPatterns() {
        return numPatterns;
    }

    public int getCurrentPattern() {
        if (patternOrder != null && currentPosition < songLength) {
            return patternOrder[currentPosition];
        }
        return 0;
    }

    /**
     * Get pattern data for display.
     * Returns [row][channel][0=period, 1=sample, 2=effect, 3=param]
     */
    public int[][][] getPatternData(int patternNum) {
        if (patterns == null || patternNum < 0 || patternNum >= patterns.length) {
            return null;
        }

        ModPattern pattern = patterns[patternNum];
        int[][][] data = new int[64][numChannels][4];

        for (int row = 0; row < 64; row++) {
            for (int ch = 0; ch < numChannels; ch++) {
                ModNote note = pattern.notes[row][ch];
                if (note != null) {
                    data[row][ch][0] = note.period;
                    data[row][ch][1] = note.sample;
                    data[row][ch][2] = note.effect;
                    data[row][ch][3] = note.effectParam;
                }
            }
        }
        return data;
    }

    /**
     * Play with audio callback for visualization.
     */
    public void playWithCallback(AudioCallback callback) throws LineUnavailableException {
        this.audioCallback = callback;
        playing = true;
        paused = false;

        // Reset all playback state (same as play())
        currentPosition = 0;
        currentRow = 0;
        currentTick = 0;
        speed = 6;
        tempo = 125;
        calculateSamplesPerTick();
        tickSampleCount = 0;

        // Reset pattern control
        breakRow = -1;
        jumpPosition = -1;
        posJumpAssert = false;
        pBreakFlag = false;
        patternDelay = 0;
        patternDelayCount = 0;
        patternLoopRow = 0;
        patternLoopCount = 0;

        for (ModChannel ch : channels) {
            ch.reset();
        }

        audioLine.start();
        processRow();

        byte[] buffer = new byte[BUFFER_SIZE * 4];
        float[] leftBuffer = new float[BUFFER_SIZE];
        float[] rightBuffer = new float[BUFFER_SIZE];
        float[][] channelBuffers = new float[4][BUFFER_SIZE];  // Individual channel buffers

        while (playing) {
            if (paused) {
                try {
                    Thread.sleep(50);
                } catch (InterruptedException e) {
                    break;
                }
                continue;
            }

            int bufIdx = 0;
            // RMS accumulators for proper VU meter measurement
            double[] rmsSum = new double[4];
            int[] rmsSamples = new int[4];

            for (int i = 0; i < BUFFER_SIZE && playing; i++) {
                double left = 0, right = 0;

                for (int ch = 0; ch < numChannels; ch++) {
                    double sample = mixChannel(channels[ch]);

                    // Store individual channel sample for oscilloscope
                    channelBuffers[ch][i] = (float) sample;

                    // Accumulate squared samples for RMS calculation
                    rmsSum[ch] += sample * sample;
                    rmsSamples[ch]++;

                    // Amiga stereo: ch 0,3 left, ch 1,2 right (with some crossfeed)
                    if (ch == 0 || ch == 3) {
                        left += sample;
                        right += sample * 0.25;
                    } else {
                        left += sample * 0.25;
                        right += sample;
                    }
                }

                left *= 0.4;
                right *= 0.4;

                leftBuffer[i] = (float) left;
                rightBuffer[i] = (float) right;

                short l = (short) Math.max(-32768, Math.min(32767, left * 32767));
                short r = (short) Math.max(-32768, Math.min(32767, right * 32767));

                buffer[bufIdx++] = (byte) (l & 0xFF);
                buffer[bufIdx++] = (byte) ((l >> 8) & 0xFF);
                buffer[bufIdx++] = (byte) (r & 0xFF);
                buffer[bufIdx++] = (byte) ((r >> 8) & 0xFF);

                tickSampleCount++;
                if (tickSampleCount >= samplesPerTick) {
                    tickSampleCount = 0;
                    advanceTick();
                }
            }

            audioLine.write(buffer, 0, bufIdx);

            // Calculate RMS levels and convert to normalized 0-1 range using dB scale
            // Reference: -48dB to 0dB range, typical for VU meters
            for (int ch = 0; ch < 4; ch++) {
                if (rmsSamples[ch] > 0) {
                    double rms = Math.sqrt(rmsSum[ch] / rmsSamples[ch]);
                    // Convert to dB (reference level ~0.5 for typical MOD output)
                    double db = 20 * Math.log10(Math.max(rms, 0.00001) / 0.5);
                    // Map -48dB..0dB to 0..1
                    channelLevels[ch] = (float) Math.max(0, Math.min(1, (db + 48) / 48));
                } else {
                    channelLevels[ch] = 0;
                }
            }

            // Callback for visualization
            if (audioCallback != null) {
                audioCallback.onAudioData(leftBuffer, rightBuffer, channelLevels, channelBuffers);
            }
        }
    }

    public static void main(String[] args) {
        if (args.length < 1) {
            System.out.println("Usage: java ModPlayer <fichier.mod> [--export fichier.wav durée]");
            return;
        }

        try {
            ModPlayer player = new ModPlayer();
            player.load(args[0]);
            player.printInfo();

            if (args.length >= 3 && args[1].equals("--export")) {
                String outFile = args[2];
                int duration = args.length > 3 ? Integer.parseInt(args[3]) : 600;
                System.out.println("\nExport vers " + outFile + "...");
                player.exportToWav(outFile, duration);
            } else {
                player.initAudio();
                System.out.println("\nLecture... (Ctrl+C pour arrêter)");
                player.play();

                while (player.isPlaying()) {
                    System.out.printf("\rPos: %02d/%02d  Pat: %02d  Row: %02d  ",
                            player.getCurrentPosition(), player.getSongLength(),
                            player.patternOrder[player.getCurrentPosition()],
                            player.getCurrentRow());
                    Thread.sleep(50);
                }
                player.close();
            }
        } catch (Exception e) {
            System.err.println("Erreur: " + e.getMessage());
            e.printStackTrace();
        }
    }
}
