package modplayer.ui;

import modplayer.core.ModPlayer;

import javax.swing.*;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.io.File;
import java.util.Random;

/**
 * MOD Player GUI - ProTracker style with Winamp visualization
 *
 * Features:
 * - Pattern display like a tracker
 * - 4 VU-meters with copper bar effect
 * - Winamp-style visualization (spectrum + oscilloscope)
 * - Standard playback controls
 */
public class ModPlayerGUI extends JFrame {

    private ModPlayer player;
    private volatile boolean isPlaying = false;
    private volatile boolean isPaused = false;

    // UI Components
    private PatternPanel patternPanel;
    private VUMeterPanel vuMeterPanel;
    private VisualizationPanel visualizationPanel;
    private JLabel titleLabel;
    private JLabel infoLabel;
    private JLabel positionLabel;
    private JButton playButton, pauseButton, stopButton, loadButton;
    private JSlider volumeSlider;

    // Playback thread
    private Thread playbackThread;
    private Thread uiUpdateThread;

    // Colors - ProTracker/Amiga style
    private static final Color BG_COLOR = new Color(32, 32, 40);
    private static final Color PANEL_BG = new Color(24, 24, 32);
    private static final Color TEXT_COLOR = new Color(170, 170, 200);
    private static final Color HIGHLIGHT_COLOR = new Color(255, 200, 100);
    private static final Color ACCENT_COLOR = new Color(100, 150, 255);

    public ModPlayerGUI() {
        super("MOD Player - ProTracker Style");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setBackground(BG_COLOR);

        initComponents();
        layoutComponents();

        setSize(900, 750);
        setLocationRelativeTo(null);
        setResizable(true);

        // Start UI update thread
        startUIUpdateThread();
    }

    private void initComponents() {
        // Title and info labels
        titleLabel = new JLabel("No module loaded", SwingConstants.CENTER);
        titleLabel.setFont(new Font("Monospaced", Font.BOLD, 18));
        titleLabel.setForeground(HIGHLIGHT_COLOR);

        infoLabel = new JLabel("Load a MOD file to start", SwingConstants.CENTER);
        infoLabel.setFont(new Font("Monospaced", Font.PLAIN, 12));
        infoLabel.setForeground(TEXT_COLOR);

        positionLabel = new JLabel("Pos: --/-- Pat: -- Row: --", SwingConstants.CENTER);
        positionLabel.setFont(new Font("Monospaced", Font.BOLD, 14));
        positionLabel.setForeground(ACCENT_COLOR);

        // Panels
        patternPanel = new PatternPanel();
        vuMeterPanel = new VUMeterPanel();
        visualizationPanel = new VisualizationPanel();

        // Buttons
        loadButton = createStyledButton("LOAD");
        playButton = createStyledButton("PLAY");
        pauseButton = createStyledButton("PAUSE");
        stopButton = createStyledButton("STOP");

        loadButton.addActionListener(e -> loadMod());
        playButton.addActionListener(e -> play());
        pauseButton.addActionListener(e -> pause());
        stopButton.addActionListener(e -> stop());

        // Volume slider
        volumeSlider = new JSlider(0, 100, 80);
        volumeSlider.setBackground(PANEL_BG);
        volumeSlider.setForeground(TEXT_COLOR);
    }

    private JButton createStyledButton(String text) {
        JButton btn = new JButton(text);
        btn.setFont(new Font("Monospaced", Font.BOLD, 12));
        btn.setBackground(new Color(60, 60, 80));
        btn.setForeground(TEXT_COLOR);
        btn.setFocusPainted(false);
        btn.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(new Color(80, 80, 100), 1),
            BorderFactory.createEmptyBorder(8, 16, 8, 16)
        ));
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

        btn.addMouseListener(new MouseAdapter() {
            public void mouseEntered(MouseEvent e) {
                btn.setBackground(new Color(80, 80, 110));
            }
            public void mouseExited(MouseEvent e) {
                btn.setBackground(new Color(60, 60, 80));
            }
        });

        return btn;
    }

    private void layoutComponents() {
        setLayout(new BorderLayout(5, 5));
        getContentPane().setBackground(BG_COLOR);

        // Top panel - Title and info
        JPanel topPanel = new JPanel(new GridLayout(3, 1, 2, 2));
        topPanel.setBackground(PANEL_BG);
        topPanel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        topPanel.add(titleLabel);
        topPanel.add(infoLabel);
        topPanel.add(positionLabel);

        // Center panel - Pattern display and visualization
        JPanel centerPanel = new JPanel(new BorderLayout(5, 5));
        centerPanel.setBackground(BG_COLOR);

        // Pattern display (left/center)
        patternPanel.setPreferredSize(new Dimension(600, 300));
        patternPanel.setBorder(BorderFactory.createLineBorder(new Color(60, 60, 80), 2));

        // Visualization (right)
        visualizationPanel.setPreferredSize(new Dimension(250, 300));
        visualizationPanel.setBorder(BorderFactory.createLineBorder(new Color(60, 60, 80), 2));

        centerPanel.add(patternPanel, BorderLayout.CENTER);
        centerPanel.add(visualizationPanel, BorderLayout.EAST);

        // VU Meters panel
        vuMeterPanel.setPreferredSize(new Dimension(0, 80));
        vuMeterPanel.setBorder(BorderFactory.createLineBorder(new Color(60, 60, 80), 2));

        // Bottom panel - Controls
        JPanel controlPanel = new JPanel(new FlowLayout(FlowLayout.CENTER, 15, 10));
        controlPanel.setBackground(PANEL_BG);
        controlPanel.add(loadButton);
        controlPanel.add(playButton);
        controlPanel.add(pauseButton);
        controlPanel.add(stopButton);
        controlPanel.add(new JLabel("Vol:") {{ setForeground(TEXT_COLOR); }});
        controlPanel.add(volumeSlider);

        // Assemble
        add(topPanel, BorderLayout.NORTH);
        add(centerPanel, BorderLayout.CENTER);
        add(vuMeterPanel, BorderLayout.SOUTH);

        // Control panel at very bottom
        JPanel bottomContainer = new JPanel(new BorderLayout());
        bottomContainer.setBackground(BG_COLOR);
        bottomContainer.add(vuMeterPanel, BorderLayout.CENTER);
        bottomContainer.add(controlPanel, BorderLayout.SOUTH);
        add(bottomContainer, BorderLayout.SOUTH);
    }

    private void loadMod() {
        JFileChooser chooser = new JFileChooser();
        chooser.setFileFilter(new FileNameExtensionFilter("MOD files", "mod", "MOD"));
        chooser.setCurrentDirectory(new File(System.getProperty("user.home")));

        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            loadMod(chooser.getSelectedFile());
        }
    }

    public void loadMod(File file) {
        stop();

        try {
            player = new ModPlayer();
            player.load(file.getAbsolutePath());

            titleLabel.setText(player.getTitle());
            infoLabel.setText(String.format("Patterns: %d | Length: %d | Channels: 4",
                    player.getNumPatterns(), player.getSongLength()));

            patternPanel.setPlayer(player);
            patternPanel.repaint();

        } catch (Exception e) {
            JOptionPane.showMessageDialog(this, "Error loading MOD: " + e.getMessage(),
                    "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void play() {
        if (player == null) return;

        if (isPaused) {
            isPaused = false;
            return;
        }

        if (isPlaying) return;

        isPlaying = true;
        isPaused = false;

        playbackThread = new Thread(() -> {
            try {
                player.initAudio();
                player.playWithCallback(this::onAudioData);
            } catch (Exception e) {
                e.printStackTrace();
            }
        });
        playbackThread.start();
    }

    private void pause() {
        isPaused = !isPaused;
        if (player != null) {
            player.setPaused(isPaused);
        }
        pauseButton.setText(isPaused ? "RESUME" : "PAUSE");
    }

    private void stop() {
        isPlaying = false;
        isPaused = false;
        pauseButton.setText("PAUSE");

        if (player != null) {
            player.stop();
        }

        if (playbackThread != null) {
            playbackThread.interrupt();
            playbackThread = null;
        }

        vuMeterPanel.reset();
        visualizationPanel.reset();
    }

    // Callback from audio thread
    private void onAudioData(float[] leftBuffer, float[] rightBuffer, float[] channelLevels, float[][] channelBuffers) {
        vuMeterPanel.setLevels(channelLevels);
        visualizationPanel.setAudioData(leftBuffer, rightBuffer);
        // channelBuffers available for per-channel visualization if needed
    }

    private void startUIUpdateThread() {
        uiUpdateThread = new Thread(() -> {
            while (true) {
                try {
                    Thread.sleep(33); // ~30 FPS

                    if (player != null && isPlaying && !isPaused) {
                        SwingUtilities.invokeLater(() -> {
                            positionLabel.setText(String.format("Pos: %02d/%02d  Pat: %02d  Row: %02d",
                                    player.getCurrentPosition(), player.getSongLength(),
                                    player.getCurrentPattern(), player.getCurrentRow()));
                            patternPanel.repaint();
                        });
                    }

                    vuMeterPanel.repaint();
                    visualizationPanel.repaint();

                } catch (InterruptedException e) {
                    break;
                }
            }
        });
        uiUpdateThread.setDaemon(true);
        uiUpdateThread.start();
    }

    // =========================================================================
    // Pattern Display Panel
    // =========================================================================
    class PatternPanel extends JPanel {
        private ModPlayer player;
        private final int ROWS_VISIBLE = 17;
        private final Font monoFont = new Font("Monospaced", Font.PLAIN, 11);

        // Note names
        private final String[] NOTE_NAMES = {
            "C-", "C#", "D-", "D#", "E-", "F-", "F#", "G-", "G#", "A-", "A#", "B-"
        };

        // Channel colors (Amiga style)
        private final Color[] CHANNEL_COLORS = {
            new Color(255, 100, 100),  // Channel 1 - Red
            new Color(100, 255, 100),  // Channel 2 - Green
            new Color(100, 100, 255),  // Channel 3 - Blue
            new Color(255, 255, 100)   // Channel 4 - Yellow
        };

        public PatternPanel() {
            setBackground(PANEL_BG);
        }

        public void setPlayer(ModPlayer player) {
            this.player = player;
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g;
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                                RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

            if (player == null) {
                g2.setColor(TEXT_COLOR);
                g2.setFont(monoFont);
                g2.drawString("No module loaded", 20, 30);
                return;
            }

            g2.setFont(monoFont);
            int fontHeight = g2.getFontMetrics().getHeight();
            int y = fontHeight;

            int currentRow = player.getCurrentRow();
            int currentPattern = player.getCurrentPattern();
            int startRow = Math.max(0, currentRow - ROWS_VISIBLE / 2);

            // Header
            g2.setColor(HIGHLIGHT_COLOR);
            g2.drawString("Row  | CH1          | CH2          | CH3          | CH4", 10, y);
            y += fontHeight;

            g2.setColor(new Color(60, 60, 80));
            g2.drawLine(10, y - 5, getWidth() - 10, y - 5);
            y += 5;

            // Pattern data
            int[][][] patternData = player.getPatternData(currentPattern);
            if (patternData == null) return;

            for (int row = startRow; row < Math.min(startRow + ROWS_VISIBLE, 64); row++) {
                boolean isCurrentRow = (row == currentRow);

                // Highlight current row
                if (isCurrentRow) {
                    g2.setColor(new Color(60, 60, 100));
                    g2.fillRect(5, y - fontHeight + 3, getWidth() - 10, fontHeight);
                }

                // Row number
                g2.setColor(isCurrentRow ? HIGHLIGHT_COLOR : TEXT_COLOR);
                g2.drawString(String.format("%02d   |", row), 10, y);

                // Channel data
                int x = 70;
                for (int ch = 0; ch < 4; ch++) {
                    int[] note = patternData[row][ch];
                    String noteStr = formatNote(note);

                    g2.setColor(isCurrentRow ? CHANNEL_COLORS[ch] :
                                new Color(CHANNEL_COLORS[ch].getRed() / 2,
                                         CHANNEL_COLORS[ch].getGreen() / 2,
                                         CHANNEL_COLORS[ch].getBlue() / 2));
                    g2.drawString(noteStr, x, y);
                    x += 105;

                    if (ch < 3) {
                        g2.setColor(new Color(50, 50, 60));
                        g2.drawString("|", x - 10, y);
                    }
                }

                y += fontHeight;
            }

            // Draw scrollbar indicator
            g2.setColor(new Color(80, 80, 100));
            int sbHeight = getHeight() - 40;
            int sbY = 30 + (int)((currentRow / 64.0) * sbHeight);
            g2.fillRect(getWidth() - 8, sbY, 5, 20);
        }

        private String formatNote(int[] note) {
            if (note == null || note.length < 4) return "... .. ...";

            int period = note[0];
            int sample = note[1];
            int effect = note[2];
            int param = note[3];

            String noteStr = "...";
            if (period > 0) {
                int noteNum = periodToNote(period);
                if (noteNum >= 0) {
                    int octave = noteNum / 12 + 1;
                    int n = noteNum % 12;
                    noteStr = NOTE_NAMES[n] + octave;
                }
            }

            String sampleStr = sample > 0 ? String.format("%02d", sample) : "..";
            String effectStr = String.format("%X%02X", effect, param);

            return String.format("%s %s %s", noteStr, sampleStr, effectStr);
        }

        private int periodToNote(int period) {
            // ProTracker period table (approximate)
            int[] periods = {
                856, 808, 762, 720, 678, 640, 604, 570, 538, 508, 480, 453,
                428, 404, 381, 360, 339, 320, 302, 285, 269, 254, 240, 226,
                214, 202, 190, 180, 170, 160, 151, 143, 135, 127, 120, 113
            };

            int closest = 0;
            int minDiff = Integer.MAX_VALUE;
            for (int i = 0; i < periods.length; i++) {
                int diff = Math.abs(periods[i] - period);
                if (diff < minDiff) {
                    minDiff = diff;
                    closest = i;
                }
            }
            return closest;
        }
    }

    // =========================================================================
    // VU Meter Panel (Copper Bars style)
    // =========================================================================
    class VUMeterPanel extends JPanel {
        private float[] levels = new float[4];
        private float[] peakLevels = new float[4];
        private long[] peakTimes = new long[4];

        // Copper bar gradient colors
        private final Color[] COPPER_COLORS = {
            new Color(0, 50, 0),
            new Color(0, 100, 0),
            new Color(0, 180, 0),
            new Color(100, 220, 0),
            new Color(200, 255, 0),
            new Color(255, 200, 0),
            new Color(255, 100, 0),
            new Color(255, 50, 0),
            new Color(255, 0, 0)
        };

        public VUMeterPanel() {
            setBackground(PANEL_BG);
        }

        public void setLevels(float[] channelLevels) {
            if (channelLevels != null && channelLevels.length >= 4) {
                long now = System.currentTimeMillis();
                for (int i = 0; i < 4; i++) {
                    levels[i] = channelLevels[i];
                    if (levels[i] > peakLevels[i]) {
                        peakLevels[i] = levels[i];
                        peakTimes[i] = now;
                    } else if (now - peakTimes[i] > 1000) {
                        peakLevels[i] *= 0.95f;
                    }
                }
            }
        }

        public void reset() {
            for (int i = 0; i < 4; i++) {
                levels[i] = 0;
                peakLevels[i] = 0;
            }
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g;
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                                RenderingHints.VALUE_ANTIALIAS_ON);

            int width = getWidth();
            int height = getHeight();
            int barWidth = (width - 50) / 4;
            int barHeight = height - 30;
            int x = 25;

            // Channel labels
            String[] labels = {"CH1", "CH2", "CH3", "CH4"};
            Color[] labelColors = {
                new Color(255, 100, 100),
                new Color(100, 255, 100),
                new Color(100, 100, 255),
                new Color(255, 255, 100)
            };

            g2.setFont(new Font("Monospaced", Font.BOLD, 10));

            for (int ch = 0; ch < 4; ch++) {
                int barX = x + ch * barWidth + 5;
                int actualBarWidth = barWidth - 15;

                // Background
                g2.setColor(new Color(20, 20, 30));
                g2.fillRoundRect(barX, 10, actualBarWidth, barHeight, 5, 5);

                // Copper bar segments
                int numSegments = 20;
                int segmentHeight = (barHeight - 4) / numSegments;
                float level = Math.min(1.0f, levels[ch]);
                int litSegments = (int)(level * numSegments);

                for (int seg = 0; seg < numSegments; seg++) {
                    int segY = 12 + (numSegments - 1 - seg) * segmentHeight;

                    if (seg < litSegments) {
                        // Lit segment - copper gradient
                        int colorIdx = (int)((seg / (float)numSegments) * (COPPER_COLORS.length - 1));
                        g2.setColor(COPPER_COLORS[colorIdx]);
                        g2.fillRoundRect(barX + 2, segY, actualBarWidth - 4, segmentHeight - 2, 2, 2);

                        // Shine effect
                        g2.setColor(new Color(255, 255, 255, 50));
                        g2.fillRect(barX + 3, segY + 1, actualBarWidth / 3, segmentHeight - 4);
                    } else {
                        // Unlit segment
                        g2.setColor(new Color(30, 35, 30));
                        g2.fillRoundRect(barX + 2, segY, actualBarWidth - 4, segmentHeight - 2, 2, 2);
                    }
                }

                // Peak indicator
                int peakSeg = (int)(peakLevels[ch] * numSegments);
                if (peakSeg > 0 && peakSeg < numSegments) {
                    int peakY = 12 + (numSegments - 1 - peakSeg) * segmentHeight;
                    g2.setColor(Color.WHITE);
                    g2.fillRect(barX + 2, peakY, actualBarWidth - 4, 2);
                }

                // Channel label
                g2.setColor(labelColors[ch]);
                int labelWidth = g2.getFontMetrics().stringWidth(labels[ch]);
                g2.drawString(labels[ch], barX + (actualBarWidth - labelWidth) / 2, height - 5);
            }

            // Decay animation
            for (int i = 0; i < 4; i++) {
                levels[i] *= 0.85f;
            }
        }
    }

    // =========================================================================
    // Visualization Panel (Winamp style)
    // =========================================================================
    class VisualizationPanel extends JPanel {
        private float[] leftBuffer = new float[512];
        private float[] rightBuffer = new float[512];
        private float[] spectrum = new float[64];
        private int visMode = 0; // 0=spectrum, 1=oscilloscope, 2=both
        private Random random = new Random();

        // Spectrum bar colors
        private final Color[] SPECTRUM_COLORS = new Color[64];

        public VisualizationPanel() {
            setBackground(new Color(0, 0, 0));

            // Generate rainbow gradient for spectrum
            for (int i = 0; i < 64; i++) {
                float hue = i / 64.0f * 0.8f; // Purple to red
                SPECTRUM_COLORS[i] = Color.getHSBColor(hue, 1.0f, 1.0f);
            }

            // Click to change mode
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
                    visMode = (visMode + 1) % 3;
                }
            });
        }

        public void setAudioData(float[] left, float[] right) {
            if (left != null) {
                System.arraycopy(left, 0, leftBuffer, 0, Math.min(left.length, leftBuffer.length));
            }
            if (right != null) {
                System.arraycopy(right, 0, rightBuffer, 0, Math.min(right.length, rightBuffer.length));
            }

            // Simple spectrum analysis (fake FFT for visual effect)
            updateSpectrum();
        }

        private void updateSpectrum() {
            int samplesPerBand = leftBuffer.length / spectrum.length;
            for (int i = 0; i < spectrum.length; i++) {
                float sum = 0;
                for (int j = 0; j < samplesPerBand; j++) {
                    int idx = i * samplesPerBand + j;
                    if (idx < leftBuffer.length) {
                        sum += Math.abs(leftBuffer[idx]);
                    }
                }
                float newVal = sum / samplesPerBand * 3.0f;
                spectrum[i] = Math.max(spectrum[i] * 0.8f, newVal);
            }
        }

        public void reset() {
            for (int i = 0; i < spectrum.length; i++) {
                spectrum[i] = 0;
            }
            for (int i = 0; i < leftBuffer.length; i++) {
                leftBuffer[i] = 0;
                rightBuffer[i] = 0;
            }
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g;
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                                RenderingHints.VALUE_ANTIALIAS_ON);

            int width = getWidth();
            int height = getHeight();

            // Background gradient
            GradientPaint bgGrad = new GradientPaint(0, 0, new Color(10, 10, 30),
                                                      0, height, new Color(5, 5, 15));
            g2.setPaint(bgGrad);
            g2.fillRect(0, 0, width, height);

            if (visMode == 0 || visMode == 2) {
                drawSpectrum(g2, width, height);
            }

            if (visMode == 1 || visMode == 2) {
                drawOscilloscope(g2, width, height);
            }

            // Mode indicator
            g2.setColor(new Color(100, 100, 100));
            g2.setFont(new Font("Monospaced", Font.PLAIN, 9));
            String modeStr = visMode == 0 ? "SPECTRUM" : visMode == 1 ? "SCOPE" : "BOTH";
            g2.drawString(modeStr, 5, height - 5);
        }

        private void drawSpectrum(Graphics2D g2, int width, int height) {
            int barWidth = width / spectrum.length;
            int maxHeight = visMode == 2 ? height / 2 - 10 : height - 20;
            int baseY = visMode == 2 ? height / 2 : height - 10;

            for (int i = 0; i < spectrum.length; i++) {
                int barHeight = (int)(spectrum[i] * maxHeight);
                barHeight = Math.min(barHeight, maxHeight);

                int x = i * barWidth;
                int y = baseY - barHeight;

                // Bar with gradient
                GradientPaint grad = new GradientPaint(
                    x, baseY, SPECTRUM_COLORS[i].darker(),
                    x, y, SPECTRUM_COLORS[i]
                );
                g2.setPaint(grad);
                g2.fillRect(x + 1, y, barWidth - 2, barHeight);

                // Reflection
                g2.setColor(new Color(SPECTRUM_COLORS[i].getRed(),
                                      SPECTRUM_COLORS[i].getGreen(),
                                      SPECTRUM_COLORS[i].getBlue(), 30));
                g2.fillRect(x + 1, baseY, barWidth - 2, barHeight / 3);

                // Peak dot
                g2.setColor(Color.WHITE);
                g2.fillRect(x + 1, y - 3, barWidth - 2, 2);
            }
        }

        private void drawOscilloscope(Graphics2D g2, int width, int height) {
            int centerY = visMode == 2 ? height * 3 / 4 : height / 2;
            int amplitude = visMode == 2 ? height / 4 - 10 : height / 2 - 20;

            // Left channel (cyan)
            g2.setColor(new Color(0, 255, 255, 200));
            g2.setStroke(new BasicStroke(1.5f));

            int[] xPoints = new int[leftBuffer.length];
            int[] yPointsL = new int[leftBuffer.length];
            int[] yPointsR = new int[leftBuffer.length];

            for (int i = 0; i < leftBuffer.length; i++) {
                xPoints[i] = i * width / leftBuffer.length;
                yPointsL[i] = centerY - (int)(leftBuffer[i] * amplitude);
                yPointsR[i] = centerY - (int)(rightBuffer[i] * amplitude);
            }

            g2.drawPolyline(xPoints, yPointsL, leftBuffer.length);

            // Right channel (magenta)
            g2.setColor(new Color(255, 0, 255, 150));
            g2.drawPolyline(xPoints, yPointsR, rightBuffer.length);

            // Center line
            g2.setColor(new Color(50, 50, 50));
            g2.setStroke(new BasicStroke(0.5f));
            g2.drawLine(0, centerY, width, centerY);
        }
    }

    // =========================================================================
    // Main
    // =========================================================================
    public static void main(String[] args) {
        try {
            UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
        } catch (Exception e) {
            // Use default
        }

        SwingUtilities.invokeLater(() -> {
            ModPlayerGUI gui = new ModPlayerGUI();
            gui.setVisible(true);

            // If a file was passed as argument, load it
            if (args.length > 0) {
                gui.loadMod(new File(args[0]));
            }
        });
    }
}
