package modplayer.tools;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/**
 * Analyseur de fichiers MOD (ProTracker/SoundTracker).
 * Parse et affiche la structure complète d'un fichier MOD Amiga.
 */
public class ModAnalyzer {

    // Structure MOD
    private String title;
    private Sample[] samples = new Sample[31];
    private int songLength;
    private int restartPosition;
    private int[] patternTable = new int[128];
    private String signature;
    private int numChannels;
    private int numPatterns;
    private Pattern[] patterns;
    private byte[] rawData;

    /**
     * Représente un échantillon/instrument MOD.
     */
    public static class Sample {
        public String name;
        public int length;          // En words (x2 pour bytes)
        public int finetune;        // -8 à +7
        public int volume;          // 0-64
        public int repeatOffset;    // En words
        public int repeatLength;    // En words

        @Override
        public String toString() {
            if (length == 0) return null;
            return String.format("%-22s len=%5d vol=%2d fine=%2d rep=%d+%d",
                    name, length * 2, volume, finetune, repeatOffset * 2, repeatLength * 2);
        }
    }

    /**
     * Représente un pattern (64 lignes x N canaux).
     */
    public static class Pattern {
        public Note[][] notes;  // [row][channel]

        public Pattern(int channels) {
            notes = new Note[64][channels];
            for (int r = 0; r < 64; r++) {
                for (int c = 0; c < channels; c++) {
                    notes[r][c] = new Note();
                }
            }
        }
    }

    /**
     * Représente une note dans un pattern.
     */
    public static class Note {
        public int period;      // Période Amiga (0 = pas de note)
        public int sample;      // Numéro d'échantillon (1-31, 0 = aucun)
        public int effect;      // Type d'effet (0-F)
        public int effectParam; // Paramètre de l'effet

        // Table des périodes Amiga -> notes
        private static final int[] PERIOD_TABLE = {
            // C-1 to B-1
            856, 808, 762, 720, 678, 640, 604, 570, 538, 508, 480, 453,
            // C-2 to B-2
            428, 404, 381, 360, 339, 320, 302, 285, 269, 254, 240, 226,
            // C-3 to B-3
            214, 202, 190, 180, 170, 160, 151, 143, 135, 127, 120, 113
        };

        private static final String[] NOTE_NAMES = {
            "C-", "C#", "D-", "D#", "E-", "F-", "F#", "G-", "G#", "A-", "A#", "B-"
        };

        public String getNoteName() {
            if (period == 0) return "---";

            // Trouver la note la plus proche
            int bestMatch = 0;
            int bestDiff = Integer.MAX_VALUE;
            for (int i = 0; i < PERIOD_TABLE.length; i++) {
                int diff = Math.abs(PERIOD_TABLE[i] - period);
                if (diff < bestDiff) {
                    bestDiff = diff;
                    bestMatch = i;
                }
            }

            int octave = (bestMatch / 12) + 1;
            int note = bestMatch % 12;
            return NOTE_NAMES[note] + octave;
        }

        public int getMidiNote() {
            if (period == 0) return 0;

            // Trouver la note la plus proche
            int bestMatch = 0;
            int bestDiff = Integer.MAX_VALUE;
            for (int i = 0; i < PERIOD_TABLE.length; i++) {
                int diff = Math.abs(PERIOD_TABLE[i] - period);
                if (diff < bestDiff) {
                    bestDiff = diff;
                    bestMatch = i;
                }
            }

            // Convertir en MIDI (C-1 = 24)
            return bestMatch + 36;
        }

        public double getFrequency() {
            if (period == 0) return 0;
            // Fréquence Amiga: 7093789.2 / (period * 2)
            return 7093789.2 / (period * 2);
        }

        public String getEffectName() {
            switch (effect) {
                case 0x0: return effectParam != 0 ? "Arpeggio" : "";
                case 0x1: return "Porta Up";
                case 0x2: return "Porta Dn";
                case 0x3: return "Tone Porta";
                case 0x4: return "Vibrato";
                case 0x5: return "Tone+VolSld";
                case 0x6: return "Vib+VolSld";
                case 0x7: return "Tremolo";
                case 0x8: return "Pan";
                case 0x9: return "SmpOffset";
                case 0xA: return "VolSlide";
                case 0xB: return "PosJump";
                case 0xC: return "SetVol";
                case 0xD: return "PatBreak";
                case 0xE: return "Extended";
                case 0xF: return effectParam < 32 ? "SetSpeed" : "SetTempo";
                default: return "?";
            }
        }

        @Override
        public String toString() {
            String note = getNoteName();
            String smp = sample > 0 ? String.format("%02d", sample) : "--";
            String eff = effect != 0 || effectParam != 0 ?
                    String.format("%X%02X", effect, effectParam) : "---";
            return note + " " + smp + " " + eff;
        }
    }

    /**
     * Charge et parse un fichier MOD.
     */
    public void load(String filename) throws IOException {
        rawData = Files.readAllBytes(Paths.get(filename));
        parse();
    }

    private void parse() {
        int pos = 0;

        // Titre (20 octets)
        title = readString(pos, 20);
        pos += 20;

        // 31 échantillons
        for (int i = 0; i < 31; i++) {
            samples[i] = new Sample();
            samples[i].name = readString(pos, 22);
            pos += 22;
            samples[i].length = readWord(pos);
            pos += 2;
            samples[i].finetune = rawData[pos] & 0x0F;
            if (samples[i].finetune > 7) samples[i].finetune -= 16;
            pos++;
            samples[i].volume = rawData[pos] & 0xFF;
            pos++;
            samples[i].repeatOffset = readWord(pos);
            pos += 2;
            samples[i].repeatLength = readWord(pos);
            pos += 2;
        }

        // Longueur de la chanson
        songLength = rawData[pos] & 0xFF;
        pos++;

        // Position de restart
        restartPosition = rawData[pos] & 0xFF;
        pos++;

        // Table des patterns
        int maxPattern = 0;
        for (int i = 0; i < 128; i++) {
            patternTable[i] = rawData[pos + i] & 0xFF;
            if (patternTable[i] > maxPattern) {
                maxPattern = patternTable[i];
            }
        }
        pos += 128;
        numPatterns = maxPattern + 1;

        // Signature (M.K., 4CHN, 8CHN, etc.)
        signature = readString(pos, 4);
        pos += 4;

        // Déterminer le nombre de canaux
        numChannels = 4; // Par défaut
        if (signature.equals("6CHN")) numChannels = 6;
        else if (signature.equals("8CHN") || signature.equals("OCTA")) numChannels = 8;
        else if (signature.endsWith("CHN")) {
            try {
                numChannels = Integer.parseInt(signature.substring(0, 1));
            } catch (NumberFormatException e) {
                numChannels = 4;
            }
        }

        // Parser les patterns
        patterns = new Pattern[numPatterns];
        for (int p = 0; p < numPatterns; p++) {
            patterns[p] = new Pattern(numChannels);
            for (int row = 0; row < 64; row++) {
                for (int ch = 0; ch < numChannels; ch++) {
                    Note note = patterns[p].notes[row][ch];

                    // Format MOD: 4 octets par note
                    int b0 = rawData[pos++] & 0xFF;
                    int b1 = rawData[pos++] & 0xFF;
                    int b2 = rawData[pos++] & 0xFF;
                    int b3 = rawData[pos++] & 0xFF;

                    // Période (12 bits)
                    note.period = ((b0 & 0x0F) << 8) | b1;

                    // Sample (bits hauts)
                    note.sample = (b0 & 0xF0) | ((b2 & 0xF0) >> 4);

                    // Effet
                    note.effect = b2 & 0x0F;
                    note.effectParam = b3;
                }
            }
        }
    }

    private String readString(int offset, int length) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < length; i++) {
            char c = (char) (rawData[offset + i] & 0xFF);
            if (c == 0) break;
            if (c >= 32 && c < 127) sb.append(c);
        }
        return sb.toString().trim();
    }

    private int readWord(int offset) {
        return ((rawData[offset] & 0xFF) << 8) | (rawData[offset + 1] & 0xFF);
    }

    /**
     * Affiche l'analyse complète du MOD.
     */
    public void printAnalysis() {
        System.out.println("╔══════════════════════════════════════════════════════════════════════════╗");
        System.out.println("║                    ANALYSE DU FICHIER MOD                                ║");
        System.out.println("╚══════════════════════════════════════════════════════════════════════════╝");
        System.out.println();

        System.out.println("┌─ INFORMATIONS GÉNÉRALES ─────────────────────────────────────────────────┐");
        System.out.printf("│ Titre:         %-58s │%n", title);
        System.out.printf("│ Signature:     %-58s │%n", signature);
        System.out.printf("│ Canaux:        %-58d │%n", numChannels);
        System.out.printf("│ Patterns:      %-58d │%n", numPatterns);
        System.out.printf("│ Longueur:      %-58d │%n", songLength);
        System.out.printf("│ Restart:       %-58d │%n", restartPosition);
        System.out.printf("│ Taille:        %-58s │%n", rawData.length + " octets");
        System.out.println("└──────────────────────────────────────────────────────────────────────────┘");
        System.out.println();

        System.out.println("┌─ ÉCHANTILLONS/INSTRUMENTS ───────────────────────────────────────────────┐");
        int usedSamples = 0;
        for (int i = 0; i < 31; i++) {
            String info = samples[i].toString();
            if (info != null) {
                System.out.printf("│ %02d: %-70s │%n", i + 1, info);
                usedSamples++;
            }
        }
        System.out.printf("│ Total: %d échantillons utilisés %-42s │%n", usedSamples, "");
        System.out.println("└──────────────────────────────────────────────────────────────────────────┘");
        System.out.println();

        System.out.println("┌─ ORDRE DES PATTERNS ────────────────────────────────────────────────────┐");
        System.out.print("│ ");
        for (int i = 0; i < songLength; i++) {
            System.out.printf("%02d ", patternTable[i]);
            if ((i + 1) % 16 == 0 && i < songLength - 1) {
                System.out.println("│");
                System.out.print("│ ");
            }
        }
        System.out.println();
        System.out.println("└──────────────────────────────────────────────────────────────────────────┘");
        System.out.println();
    }

    /**
     * Affiche un pattern spécifique.
     */
    public void printPattern(int patternNum) {
        if (patternNum < 0 || patternNum >= numPatterns) {
            System.out.println("Pattern invalide: " + patternNum);
            return;
        }

        Pattern p = patterns[patternNum];
        System.out.println("┌─ PATTERN " + patternNum + " ─────────────────────────────────────────────────────────────┐");
        System.out.print("│ ROW │");
        for (int ch = 0; ch < numChannels; ch++) {
            System.out.printf("   CH%d      │", ch + 1);
        }
        System.out.println();
        System.out.print("├─────┼");
        for (int ch = 0; ch < numChannels; ch++) {
            System.out.print("───────────┼");
        }
        System.out.println();

        for (int row = 0; row < 64; row++) {
            System.out.printf("│ %02d  │", row);
            for (int ch = 0; ch < numChannels; ch++) {
                System.out.printf(" %-9s │", p.notes[row][ch].toString());
            }
            System.out.println();
        }
        System.out.println("└─────┴───────────┴───────────┴───────────┴───────────┘");
    }

    /**
     * Extrait les notes utilisées et leur fréquence.
     */
    public void printNoteStatistics() {
        Map<String, Integer> noteCount = new TreeMap<>();
        Map<Integer, Integer> effectCount = new TreeMap<>();
        int totalNotes = 0;

        for (Pattern p : patterns) {
            for (int row = 0; row < 64; row++) {
                for (int ch = 0; ch < numChannels; ch++) {
                    Note n = p.notes[row][ch];
                    if (n.period > 0) {
                        String noteName = n.getNoteName();
                        noteCount.merge(noteName, 1, Integer::sum);
                        totalNotes++;
                    }
                    if (n.effect != 0 || n.effectParam != 0) {
                        effectCount.merge(n.effect, 1, Integer::sum);
                    }
                }
            }
        }

        System.out.println("┌─ STATISTIQUES DES NOTES ────────────────────────────────────────────────┐");
        System.out.printf("│ Total notes: %-61d │%n", totalNotes);
        System.out.println("│ Distribution:                                                            │");
        for (Map.Entry<String, Integer> entry : noteCount.entrySet()) {
            int bars = (entry.getValue() * 40) / totalNotes;
            System.out.printf("│   %s: %4d │%-40s│ │%n",
                    entry.getKey(), entry.getValue(), "█".repeat(Math.max(1, bars)));
        }
        System.out.println("└──────────────────────────────────────────────────────────────────────────┘");

        System.out.println();
        System.out.println("┌─ EFFETS UTILISÉS ───────────────────────────────────────────────────────┐");
        for (Map.Entry<Integer, Integer> entry : effectCount.entrySet()) {
            Note dummy = new Note();
            dummy.effect = entry.getKey();
            dummy.effectParam = 1;
            System.out.printf("│   %X (%s): %d occurrences %-43s│%n",
                    entry.getKey(), dummy.getEffectName(), entry.getValue(), "");
        }
        System.out.println("└──────────────────────────────────────────────────────────────────────────┘");
    }

    /**
     * Génère le code Java pour reproduire ce MOD.
     */
    public void generateJavaCode() {
        System.out.println("┌─ CODE JAVA GÉNÉRÉ ──────────────────────────────────────────────────────┐");
        System.out.println();

        // Instruments
        System.out.println("// === INSTRUMENTS ===");
        for (int i = 0; i < 31; i++) {
            if (samples[i].length > 0) {
                System.out.printf("// Instrument %d: %s (vol=%d, len=%d)%n",
                        i + 1, samples[i].name, samples[i].volume, samples[i].length * 2);
            }
        }
        System.out.println();

        // Ordre des patterns
        System.out.println("// === ORDRE DES PATTERNS ===");
        System.out.print("int[] patternOrder = {");
        for (int i = 0; i < songLength; i++) {
            System.out.print(patternTable[i]);
            if (i < songLength - 1) System.out.print(", ");
        }
        System.out.println("};");
        System.out.println();

        // Extraire les notes clés de chaque pattern
        System.out.println("// === NOTES PRINCIPALES PAR PATTERN ===");
        for (int p = 0; p < numPatterns; p++) {
            System.out.printf("// Pattern %d:%n", p);
            for (int ch = 0; ch < numChannels; ch++) {
                System.out.printf("//   Canal %d: ", ch + 1);
                List<String> notes = new ArrayList<>();
                for (int row = 0; row < 64; row++) {
                    Note n = patterns[p].notes[row][ch];
                    if (n.period > 0) {
                        notes.add(n.getNoteName() + "@" + row);
                    }
                }
                System.out.println(notes.isEmpty() ? "(silence)" : String.join(", ", notes));
            }
            System.out.println();
        }
    }

    /**
     * Export les données du pattern pour reconstruction.
     */
    public void exportPatternData() {
        System.out.println("\n// === DONNÉES COMPLÈTES DES PATTERNS ===\n");

        for (int p = 0; p < numPatterns; p++) {
            System.out.printf("// Pattern %d%n", p);
            System.out.printf("private static int[][] pattern%d = {%n", p);

            for (int row = 0; row < 64; row++) {
                System.out.print("    {");
                for (int ch = 0; ch < numChannels; ch++) {
                    Note n = patterns[p].notes[row][ch];
                    int midiNote = n.getMidiNote();
                    System.out.printf("%2d,%2d,0x%X%02X",
                            midiNote, n.sample, n.effect, n.effectParam);
                    if (ch < numChannels - 1) System.out.print(", ");
                }
                System.out.println("},  // Row " + row);
            }
            System.out.println("};\n");
        }
    }

    // Getters pour l'intégration
    public int getNumPatterns() { return numPatterns; }
    public int getNumChannels() { return numChannels; }
    public int getSongLength() { return songLength; }
    public int[] getPatternTable() { return patternTable; }
    public Pattern[] getPatterns() { return patterns; }
    public Sample[] getSamples() { return samples; }
    public String getTitle() { return title; }

    public static void main(String[] args) {
        if (args.length < 1) {
            System.out.println("Usage: java ModAnalyzer <fichier.mod> [pattern_num]");
            System.out.println("       java ModAnalyzer <fichier.mod> --all");
            System.out.println("       java ModAnalyzer <fichier.mod> --code");
            return;
        }

        try {
            ModAnalyzer analyzer = new ModAnalyzer();
            analyzer.load(args[0]);
            analyzer.printAnalysis();

            if (args.length > 1) {
                if (args[1].equals("--all")) {
                    for (int p = 0; p < analyzer.numPatterns; p++) {
                        analyzer.printPattern(p);
                        System.out.println();
                    }
                } else if (args[1].equals("--code")) {
                    analyzer.generateJavaCode();
                    analyzer.exportPatternData();
                } else if (args[1].equals("--stats")) {
                    analyzer.printNoteStatistics();
                } else {
                    int patternNum = Integer.parseInt(args[1]);
                    analyzer.printPattern(patternNum);
                }
            } else {
                analyzer.printNoteStatistics();
            }

        } catch (IOException e) {
            System.err.println("Erreur de lecture: " + e.getMessage());
        } catch (Exception e) {
            System.err.println("Erreur d'analyse: " + e.getMessage());
            e.printStackTrace();
        }
    }
}
