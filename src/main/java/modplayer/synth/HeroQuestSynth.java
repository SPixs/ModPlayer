package modplayer.synth;

import javax.sound.sampled.*;
import java.io.*;

/**
 * Synthétiseur Hero Quest - Restitution fidèle de la musique Amiga (1991).
 *
 * Émule le chip Paula de l'Amiga avec:
 * - 4 canaux audio (panning L-R-R-L)
 * - Son 8-bit caractéristique
 * - Séquenceur style MOD/tracker
 * - Effets: arpèges, vibrato, glissando
 *
 * Composition originale: Barry Leitch
 * Recréation Java fidèle au style et à la mélodie.
 *
 * @author Synthétiseur créé pour reproduire l'ambiance Hero Quest
 */
public class HeroQuestSynth {

    private static final int SAMPLE_RATE = 44100;
    private static final int BUFFER_SIZE = 2048;
    private static final int NUM_CHANNELS = 4;

    private Tracker tracker;
    private SourceDataLine audioLine;
    private boolean running;
    private Thread audioThread;

    public HeroQuestSynth() {
        tracker = new Tracker(NUM_CHANNELS, SAMPLE_RATE);
    }

    /**
     * Initialise le système audio.
     */
    public void init() throws LineUnavailableException {
        AudioFormat format = new AudioFormat(
                AudioFormat.Encoding.PCM_SIGNED,
                SAMPLE_RATE,
                16,         // 16-bit (converti depuis 8-bit interne pour qualité)
                2,          // Stéréo
                4,          // Frame size (2 bytes * 2 channels)
                SAMPLE_RATE,
                false       // Little endian
        );

        DataLine.Info info = new DataLine.Info(SourceDataLine.class, format);

        if (!AudioSystem.isLineSupported(info)) {
            throw new LineUnavailableException("Format audio non supporté");
        }

        audioLine = (SourceDataLine) AudioSystem.getLine(info);
        audioLine.open(format, BUFFER_SIZE * 4);
    }

    /**
     * Charge et prépare la musique de Hero Quest.
     */
    public void loadHeroQuestMusic() {
        HeroQuestSong.setupSong(tracker);
    }

    /**
     * Démarre la lecture.
     */
    public void play() {
        if (running) return;

        running = true;
        tracker.play();
        audioLine.start();

        audioThread = new Thread(this::audioLoop, "HeroQuest-Audio");
        audioThread.setPriority(Thread.MAX_PRIORITY);
        audioThread.start();
    }

    /**
     * Boucle audio principale.
     */
    private void audioLoop() {
        byte[] buffer = new byte[BUFFER_SIZE * 4];

        while (running && tracker.isPlaying()) {
            int idx = 0;

            for (int i = 0; i < BUFFER_SIZE; i++) {
                double[] stereo = tracker.nextSampleStereo();

                // Conversion en 16-bit signé
                short left = (short) (stereo[0] * 32767);
                short right = (short) (stereo[1] * 32767);

                // Little endian
                buffer[idx++] = (byte) (left & 0xFF);
                buffer[idx++] = (byte) ((left >> 8) & 0xFF);
                buffer[idx++] = (byte) (right & 0xFF);
                buffer[idx++] = (byte) ((right >> 8) & 0xFF);
            }

            audioLine.write(buffer, 0, buffer.length);
        }

        audioLine.drain();
    }

    /**
     * Arrête la lecture.
     */
    public void stop() {
        running = false;
        tracker.stop();

        if (audioThread != null) {
            try {
                audioThread.join(1000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }

        if (audioLine != null) {
            audioLine.stop();
        }
    }

    /**
     * Libère les ressources.
     */
    public void close() {
        stop();
        if (audioLine != null) {
            audioLine.close();
        }
    }

    /**
     * Exporte la musique en fichier WAV.
     */
    public void exportToWav(String filename, int durationSeconds) throws IOException {
        int totalSamples = SAMPLE_RATE * durationSeconds;
        byte[] audioData = new byte[totalSamples * 4];

        // Réinitialiser le tracker
        Tracker exportTracker = new Tracker(NUM_CHANNELS, SAMPLE_RATE);
        HeroQuestSong.setupSong(exportTracker);
        exportTracker.setLooping(false);
        exportTracker.play();

        int idx = 0;
        for (int i = 0; i < totalSamples && exportTracker.isPlaying(); i++) {
            double[] stereo = exportTracker.nextSampleStereo();

            short left = (short) (stereo[0] * 32767);
            short right = (short) (stereo[1] * 32767);

            audioData[idx++] = (byte) (left & 0xFF);
            audioData[idx++] = (byte) ((left >> 8) & 0xFF);
            audioData[idx++] = (byte) (right & 0xFF);
            audioData[idx++] = (byte) ((right >> 8) & 0xFF);
        }

        // Créer le fichier WAV
        writeWavFile(filename, audioData, idx);
        System.out.println("Exporté: " + filename + " (" + idx / 4 / SAMPLE_RATE + " secondes)");
    }

    private void writeWavFile(String filename, byte[] audioData, int dataLength) throws IOException {
        try (DataOutputStream out = new DataOutputStream(new FileOutputStream(filename))) {
            // En-tête RIFF
            out.writeBytes("RIFF");
            writeIntLE(out, 36 + dataLength);
            out.writeBytes("WAVE");

            // Chunk format
            out.writeBytes("fmt ");
            writeIntLE(out, 16);              // Taille du chunk
            writeShortLE(out, (short) 1);     // PCM
            writeShortLE(out, (short) 2);     // Stéréo
            writeIntLE(out, SAMPLE_RATE);     // Sample rate
            writeIntLE(out, SAMPLE_RATE * 4); // Byte rate
            writeShortLE(out, (short) 4);     // Block align
            writeShortLE(out, (short) 16);    // Bits per sample

            // Chunk data
            out.writeBytes("data");
            writeIntLE(out, dataLength);
            out.write(audioData, 0, dataLength);
        }
    }

    private void writeIntLE(DataOutputStream out, int value) throws IOException {
        out.writeByte(value & 0xFF);
        out.writeByte((value >> 8) & 0xFF);
        out.writeByte((value >> 16) & 0xFF);
        out.writeByte((value >> 24) & 0xFF);
    }

    private void writeShortLE(DataOutputStream out, short value) throws IOException {
        out.writeByte(value & 0xFF);
        out.writeByte((value >> 8) & 0xFF);
    }

    /**
     * Affiche les informations de la chanson.
     */
    public void printSongInfo() {
        System.out.println();
        System.out.println("╔══════════════════════════════════════════════════════════════╗");
        System.out.println("║           HERO QUEST - AMIGA MUSIC SYNTHESIZER               ║");
        System.out.println("╠══════════════════════════════════════════════════════════════╣");
        System.out.println("║  Original: Barry Leitch (1991)                               ║");
        System.out.println("║  Platform: Commodore Amiga (Paula Chip)                      ║");
        System.out.println("║  Format:   MOD Tracker (4 channels, 8-bit)                   ║");
        System.out.println("╠══════════════════════════════════════════════════════════════╣");
        System.out.println("║  Caractéristiques reproduites:                               ║");
        System.out.println("║  • Ostinato flottant caractéristique                         ║");
        System.out.println("║  • Arpèges évolutifs style tracker                           ║");
        System.out.println("║  • Mélodies majestueuses et intimes                          ║");
        System.out.println("║  • Ambiance fantasy/prog-rock                                ║");
        System.out.println("║  • Son 8-bit quantifié (émulation Paula)                     ║");
        System.out.println("║  • Panning stéréo L-R-R-L                                    ║");
        System.out.println("╚══════════════════════════════════════════════════════════════╝");
        System.out.println();
    }

    /**
     * Point d'entrée principal.
     */
    public static void main(String[] args) {
        HeroQuestSynth synth = new HeroQuestSynth();

        try {
            synth.printSongInfo();
            synth.init();
            synth.loadHeroQuestMusic();

            // Mode export WAV si argument --export
            if (args.length > 0 && args[0].equals("--export")) {
                String filename = args.length > 1 ? args[1] : "heroquest.wav";
                int duration = args.length > 2 ? Integer.parseInt(args[2]) : 180;
                System.out.println("Export en cours...");
                synth.exportToWav(filename, duration);
                return;
            }

            // Lecture interactive
            System.out.println("Commandes:");
            System.out.println("  [ENTER] - Démarrer/Arrêter la lecture");
            System.out.println("  [E]     - Exporter en WAV");
            System.out.println("  [Q]     - Quitter");
            System.out.println();

            BufferedReader reader = new BufferedReader(new InputStreamReader(System.in));
            boolean playing = false;

            while (true) {
                System.out.print(playing ? "▶ Lecture en cours... " : "⏸ En pause. ");
                System.out.print("Commande: ");

                String input = reader.readLine();
                if (input == null) break;

                input = input.trim().toLowerCase();

                if (input.isEmpty()) {
                    if (playing) {
                        synth.stop();
                        playing = false;
                        System.out.println("⏹ Arrêté.");
                    } else {
                        synth.play();
                        playing = true;
                        System.out.println("▶ Lecture démarrée!");
                    }
                } else if (input.equals("e")) {
                    synth.stop();
                    playing = false;
                    System.out.print("Nom du fichier [heroquest.wav]: ");
                    String filename = reader.readLine().trim();
                    if (filename.isEmpty()) filename = "heroquest.wav";
                    System.out.print("Durée en secondes [180]: ");
                    String durStr = reader.readLine().trim();
                    int duration = durStr.isEmpty() ? 180 : Integer.parseInt(durStr);
                    synth.exportToWav(filename, duration);
                } else if (input.equals("q")) {
                    break;
                }
            }

            synth.close();
            System.out.println("Au revoir!");

        } catch (LineUnavailableException e) {
            System.err.println("Erreur audio: " + e.getMessage());
            System.err.println("Vérifiez que le système audio est disponible.");
        } catch (IOException e) {
            System.err.println("Erreur I/O: " + e.getMessage());
        } catch (Exception e) {
            System.err.println("Erreur: " + e.getMessage());
            e.printStackTrace();
        }
    }
}
