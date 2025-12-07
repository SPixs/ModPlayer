package modplayer.synth;

import modplayer.synth.Tracker.Instrument;
import modplayer.synth.Tracker.Note;
import modplayer.synth.Tracker.Pattern;

/**
 * Recrée la musique iconique de Hero Quest (Amiga, 1991).
 * Composée originalement par Barry Leitch.
 *
 * Caractéristiques fidèlement reproduites:
 * - Ostinato flottant caractéristique
 * - Arpèges évolutifs sur 3 canaux
 * - Mélodie majestueuse et intime
 * - Style prog-rock/fantasy
 * - Ambiance onirique et héroïque
 */
public class HeroQuestSong {

    // Notes MIDI pour faciliter la composition
    private static final int C3 = 48, D3 = 50, E3 = 52, F3 = 53, G3 = 55, A3 = 57, B3 = 59;
    private static final int C4 = 60, D4 = 62, E4 = 64, F4 = 65, G4 = 67, A4 = 69, B4 = 71;
    private static final int C5 = 72, D5 = 74, E5 = 76, F5 = 77, G5 = 79, A5 = 81, B5 = 83;
    private static final int Cs4 = 61, Ds4 = 63, Fs4 = 66, Gs4 = 68, As4 = 70;
    private static final int Cs5 = 73, Ds5 = 75, Fs5 = 78, Gs5 = 80, As5 = 82;
    private static final int Fs3 = 54, Gs3 = 56, As3 = 58;

    private static final int OFF = -1;
    private static final int NONE = 0;

    /**
     * Configure le tracker avec la musique de Hero Quest.
     */
    public static void setupSong(Tracker tracker) {
        // === INSTRUMENTS ===
        // Style Barry Leitch: sons simples mais expressifs

        // 0: Lead principal - onde carrée douce pour la mélodie
        tracker.addInstrument(new Instrument("Lead", Oscillator.Waveform.SQUARE)
                .withADSR(0.02, 0.15, 0.5, 0.4)
                .withFilter(0.7)
                .withVolume(0.75));

        // 1: Arpège/Ostinato - triangle pour le fond flottant
        tracker.addInstrument(new Instrument("Arpeggio", Oscillator.Waveform.TRIANGLE)
                .withADSR(0.01, 0.08, 0.4, 0.2)
                .withFilter(0.85)
                .withVolume(0.5));

        // 2: Basse - onde en dents de scie filtrée
        tracker.addInstrument(new Instrument("Bass", Oscillator.Waveform.SAWTOOTH)
                .withADSR(0.01, 0.2, 0.6, 0.3)
                .withFilter(0.4)
                .withVolume(0.7));

        // 3: Pad atmosphérique - sinusoïde douce
        tracker.addInstrument(new Instrument("Pad", Oscillator.Waveform.SINE)
                .withADSR(0.3, 0.4, 0.7, 0.6)
                .withFilter(0.95)
                .withVolume(0.35));

        // 4: Accent/Stab - pulse court
        tracker.addInstrument(new Instrument("Stab", Oscillator.Waveform.PULSE_25)
                .withADSR(0.005, 0.1, 0.3, 0.15)
                .withFilter(0.6)
                .withVolume(0.6));

        // === PATTERNS ===

        // Pattern 0: Intro - Ostinato flottant caractéristique
        Pattern intro = createIntroPattern();
        tracker.addPattern(intro);

        // Pattern 1: Thème A - Mélodie principale majestueuse
        Pattern themeA = createThemeAPattern();
        tracker.addPattern(themeA);

        // Pattern 2: Thème A (variation)
        Pattern themeA2 = createThemeA2Pattern();
        tracker.addPattern(themeA2);

        // Pattern 3: Thème B - Section plus intime
        Pattern themeB = createThemeBPattern();
        tracker.addPattern(themeB);

        // Pattern 4: Pont - Transition atmosphérique
        Pattern bridge = createBridgePattern();
        tracker.addPattern(bridge);

        // Pattern 5: Thème C - Montée héroïque
        Pattern themeC = createThemeCPattern();
        tracker.addPattern(themeC);

        // Pattern 6: Outro - Retour à l'ostinato
        Pattern outro = createOutroPattern();
        tracker.addPattern(outro);

        // === ORDRE DES PATTERNS ===
        // Structure: Intro -> Thème A -> A2 -> B -> Pont -> C -> A -> Outro
        tracker.setPatternOrder(new int[]{0, 1, 2, 3, 4, 5, 1, 6});

        // Tempo style Hero Quest (légèrement lent, majestueux)
        tracker.setTempo(95);
        tracker.setSpeed(6);
    }

    /**
     * Pattern d'intro avec l'ostinato flottant caractéristique.
     */
    private static Pattern createIntroPattern() {
        Pattern p = new Pattern(64, 4);

        // Canal 0: Arpège flottant (ostinato signature)
        int[] arpNotes = {E4, G4, B4, E5, B4, G4, E4, G4, B4, E5, B4, G4, E4, G4, B4, E5};
        for (int i = 0; i < 64; i++) {
            if (i % 4 == 0) {
                p.setNote(i, 0, new Note(arpNotes[(i / 4) % arpNotes.length], 1));
            }
        }

        // Canal 1: Basse lente (notes tenues)
        int[] bassNotes = {E3, E3, G3, G3, A3, A3, B3, B3};
        for (int i = 0; i < 64; i += 8) {
            p.setNote(i, 1, new Note(bassNotes[(i / 8) % bassNotes.length], 2));
        }

        // Canal 2: Pad atmosphérique (accord tenu)
        p.setNote(0, 2, new Note(E4, 3));
        p.setNote(32, 2, new Note(G4, 3));

        // Canal 3: Silence pour l'intro

        return p;
    }

    /**
     * Thème A - Mélodie principale, majestueuse mais intime.
     */
    private static Pattern createThemeAPattern() {
        Pattern p = new Pattern(64, 4);

        // Canal 0: Mélodie principale (Lead)
        // Mélodie inspirée du thème de Hero Quest
        int[][] melody = {
            {0, E5}, {4, G5}, {8, Fs5}, {12, E5},
            {16, D5}, {20, E5}, {24, B4}, {28, NONE},
            {32, E5}, {36, G5}, {40, A5}, {44, G5},
            {48, Fs5}, {52, E5}, {56, D5}, {60, E5}
        };
        for (int[] m : melody) {
            if (m[1] != NONE) {
                p.setNote(m[0], 0, new Note(m[1], 0));
            }
        }
        p.setNote(28, 0, Note.off());

        // Canal 1: Arpège continu
        int[] arpNotes = {E4, B4, E5, B4};
        for (int i = 0; i < 64; i += 4) {
            p.setNote(i, 1, new Note(arpNotes[(i / 4) % arpNotes.length], 1));
        }

        // Canal 2: Basse
        int[] bassNotes = {E3, E3, G3, A3, B3, A3, G3, E3};
        for (int i = 0; i < 64; i += 8) {
            p.setNote(i, 2, new Note(bassNotes[(i / 8) % bassNotes.length], 2));
        }

        // Canal 3: Contre-mélodie subtile
        int[][] counter = {
            {8, B4}, {24, G4}, {40, D5}, {56, B4}
        };
        for (int[] c : counter) {
            p.setNote(c[0], 3, new Note(c[1], 3));
        }

        return p;
    }

    /**
     * Thème A variation - Développement de la mélodie.
     */
    private static Pattern createThemeA2Pattern() {
        Pattern p = new Pattern(64, 4);

        // Mélodie avec ornements
        int[][] melody = {
            {0, Fs5}, {4, G5}, {8, A5}, {12, G5},
            {16, Fs5}, {20, E5}, {24, D5}, {28, Cs5},
            {32, D5}, {36, E5}, {40, Fs5}, {44, G5},
            {48, A5}, {52, B5}, {56, A5}, {60, G5}
        };
        for (int[] m : melody) {
            Note n = new Note(m[1], 0);
            // Ajouter vibrato sur les notes longues
            if (m[0] % 16 == 0) {
                n.effect = Note.FX_VIBRATO;
                n.effectParam = 0x42; // Speed 4, Depth 2
            }
            p.setNote(m[0], 0, n);
        }

        // Arpège modifié (plus riche)
        int[] arpNotes = {D4, Fs4, A4, D5, A4, Fs4};
        for (int i = 0; i < 64; i += 4) {
            p.setNote(i, 1, new Note(arpNotes[(i / 4) % arpNotes.length], 1));
        }

        // Basse avec mouvement
        int[][] bass = {
            {0, D3}, {16, A3}, {32, G3}, {48, D3}
        };
        for (int[] b : bass) {
            p.setNote(b[0], 2, new Note(b[1], 2));
        }

        // Pad harmonique
        p.setNote(0, 3, new Note(D4, 3));
        p.setNote(32, 3, new Note(G4, 3));

        return p;
    }

    /**
     * Thème B - Section plus intime et mélancolique.
     */
    private static Pattern createThemeBPattern() {
        Pattern p = new Pattern(64, 4);

        // Mélodie en mineur, plus contemplative
        int[][] melody = {
            {0, A4}, {8, C5}, {16, B4}, {24, A4},
            {32, G4}, {40, A4}, {48, E4}, {56, NONE}
        };
        for (int[] m : melody) {
            if (m[1] != NONE) {
                Note n = new Note(m[1], 0);
                n.effect = Note.FX_VIBRATO;
                n.effectParam = 0x31;
                p.setNote(m[0], 0, n);
            } else {
                p.setNote(m[0], 0, Note.off());
            }
        }

        // Arpège en Am
        int[] arpNotes = {A3, C4, E4, A4, E4, C4};
        for (int i = 0; i < 64; i += 4) {
            p.setNote(i, 1, new Note(arpNotes[(i / 4) % arpNotes.length], 1));
        }

        // Basse Am
        int[][] bass = {
            {0, A3}, {16, F3}, {32, G3}, {48, E3}
        };
        for (int[] b : bass) {
            p.setNote(b[0], 2, new Note(b[1], 2));
        }

        // Harmonies pad
        p.setNote(0, 3, new Note(C4, 3));
        p.setNote(32, 3, new Note(E4, 3));

        return p;
    }

    /**
     * Pont - Transition atmosphérique avec glissandi.
     */
    private static Pattern createBridgePattern() {
        Pattern p = new Pattern(64, 4);

        // Montée dramatique de la basse (glissando caractéristique)
        int[] bassGliss = {E3, F3, Fs3, G3, Gs3, A3, As3, B3};
        for (int i = 0; i < 64; i += 8) {
            p.setNote(i, 2, new Note(bassGliss[(i / 8) % bassGliss.length], 2));
        }

        // Arpèges ascendants
        int[][] arps = {
            {0, E4}, {2, G4}, {4, B4}, {6, E5},
            {8, F4}, {10, A4}, {12, C5}, {14, F5},
            {16, Fs4}, {18, A4}, {20, Cs5}, {22, Fs5},
            {24, G4}, {26, B4}, {28, D5}, {30, G5},
            {32, A4}, {34, C5}, {36, E5}, {38, A5},
            {40, B4}, {42, D5}, {44, Fs5}, {46, B5},
            {48, E4}, {50, G4}, {52, B4}, {54, E5},
            {56, NONE}
        };
        for (int[] a : arps) {
            if (a[1] != NONE) {
                p.setNote(a[0], 0, new Note(a[1], 1));
            }
        }

        // Pad tenu
        p.setNote(0, 3, new Note(E4, 3));
        p.setNote(16, 3, new Note(F4, 3));
        p.setNote(32, 3, new Note(G4, 3));
        p.setNote(48, 3, new Note(E4, 3));

        return p;
    }

    /**
     * Thème C - Montée héroïque, climax.
     */
    private static Pattern createThemeCPattern() {
        Pattern p = new Pattern(64, 4);

        // Mélodie héroïque culminante
        int[][] melody = {
            {0, E5}, {4, Fs5}, {8, G5}, {12, A5},
            {16, B5}, {24, A5}, {28, G5},
            {32, A5}, {36, B5}, {40, C5 + 12}, {44, B5},
            {48, A5}, {52, G5}, {56, Fs5}, {60, E5}
        };
        for (int[] m : melody) {
            Note n = new Note(m[1], 0);
            if (m[0] == 16 || m[0] == 40) {
                n.effect = Note.FX_VIBRATO;
                n.effectParam = 0x53;
            }
            p.setNote(m[0], 0, n);
        }

        // Arpèges en puissance
        int[] arpNotes = {E4, G4, B4, E5, G5, E5, B4, G4};
        for (int i = 0; i < 64; i += 2) {
            p.setNote(i, 1, new Note(arpNotes[(i / 2) % arpNotes.length], 1));
        }

        // Basse puissante
        int[][] bass = {
            {0, E3}, {8, E3}, {16, G3}, {24, A3},
            {32, B3}, {40, A3}, {48, G3}, {56, E3}
        };
        for (int[] b : bass) {
            p.setNote(b[0], 2, new Note(b[1], 2));
        }

        // Accords stabs
        int[] stabs = {0, 16, 32, 48};
        for (int s : stabs) {
            p.setNote(s, 3, new Note(E4, 4));
        }

        return p;
    }

    /**
     * Outro - Retour calme à l'ostinato initial.
     */
    private static Pattern createOutroPattern() {
        Pattern p = new Pattern(64, 4);

        // Arpège qui s'éteint progressivement
        int[] arpNotes = {E4, G4, B4, E5, B4, G4, E4, D4, C4, B3, A3, G3};
        for (int i = 0; i < 48; i += 4) {
            Note n = new Note(arpNotes[(i / 4) % 8], 1);
            // Diminuer le volume progressivement
            n.volume = 64 - (i);
            p.setNote(i, 0, n);
        }
        // Silence final
        p.setNote(48, 0, Note.off());

        // Dernière note de basse tenue
        p.setNote(0, 2, new Note(E3, 2));
        p.setNote(32, 2, Note.off());

        // Pad final
        p.setNote(0, 3, new Note(E4, 3));
        p.setNote(48, 3, Note.off());

        return p;
    }
}
