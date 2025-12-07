package modplayer.ui;

import modplayer.core.ModPlayer;

import javax.sound.sampled.*;
import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.awt.image.BufferStrategy;
import java.io.File;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Modern MOD Player UI - Fully custom painted
 * ProTracker meets modern aesthetics
 * High framerate visualization with integrated copper bars
 */
public class ModPlayerUI extends JPanel implements Runnable {

    // Player
    private ModPlayer player;
    private volatile boolean isPlaying = false;
    private volatile boolean isPaused = false;
    private Thread playThread;
    private Thread renderThread;

    // Audio data for visualization - lock-free circular buffer
    private static final int RING_SIZE = 4096;
    private float[] ringLeft = new float[RING_SIZE];
    private float[] ringRight = new float[RING_SIZE];
    private float[][] ringChannels = new float[4][RING_SIZE];  // Per-channel ring buffers
    private AtomicInteger ringWritePos = new AtomicInteger(0);

    // Raw audio data from callback (volatile for visibility)
    private volatile float[] rawLeft = new float[512];
    private volatile float[] rawRight = new float[512];
    private volatile float[] rawLevels = new float[4];
    private volatile float[][] rawChannels = new float[4][512];  // Per-channel raw buffers
    private volatile boolean newAudioData = false;

    // Processed data for rendering (updated in render thread)
    private float[] channelLevels = new float[4];
    private float[] channelPeaks = new float[4];
    private float[] smoothLevels = new float[4];
    private long[] peakTimes = new long[4];
    private float[] spectrum = new float[128];
    private float[] smoothSpectrum = new float[128];
    private List<Particle> particles = new CopyOnWriteArrayList<>();

    // Double buffering
    private Canvas canvas;
    private BufferStrategy bufferStrategy;

    // Boing Ball state
    private double boingX = 0.3, boingY = 0.2;
    private double boingVX = 0.004, boingVY = 0.005;  // Slower lateral movement
    private double boingRotation = 0;
    private double boingSquash = 1.0;
    private double boingRotationSpeed = 0.06;
    private float boingBassEnergy = 0;

    // UI State
    private String modTitle = "No module loaded";
    private String modInfo = "Drop a .mod file or click to load";
    private int currentPos = 0, currentPat = 0, currentRow = 0, songLength = 1;
    private int[][][] patternData;
    private boolean hoveredPlay, hoveredPause, hoveredStop, hoveredLoad, hoveredClose;
    private Rectangle playBtn, pauseBtn, stopBtn, loadBtn, closeBtn;
    private Rectangle patternArea = new Rectangle(); // For Boing Ball bounds

    // Design colors - Cyberpunk/Synthwave theme
    private static final Color BG_DARK = new Color(10, 10, 18);
    private static final Color BG_PANEL = new Color(15, 15, 25);
    private static final Color BG_LIGHTER = new Color(22, 22, 35);
    private static final Color ACCENT_CYAN = new Color(0, 255, 255);
    private static final Color ACCENT_MAGENTA = new Color(255, 0, 128);
    private static final Color ACCENT_PURPLE = new Color(138, 43, 226);
    private static final Color ACCENT_ORANGE = new Color(255, 140, 0);
    private static final Color TEXT_PRIMARY = new Color(220, 220, 240);
    private static final Color TEXT_DIM = new Color(100, 100, 130);

    // Channel colors - neon style
    private static final Color[] CHANNEL_COLORS = {
        new Color(255, 80, 120),    // CH1 - Hot Pink
        new Color(80, 255, 160),    // CH2 - Neon Green
        new Color(80, 180, 255),    // CH3 - Electric Blue
        new Color(255, 200, 80)     // CH4 - Golden Yellow
    };

    // Copper bar gradient colors per channel
    private static final Color[][] COPPER_GRADIENTS = {
        {new Color(60, 20, 30), new Color(150, 40, 60), new Color(255, 80, 120), new Color(255, 150, 180)},
        {new Color(20, 60, 40), new Color(40, 150, 80), new Color(80, 255, 160), new Color(160, 255, 200)},
        {new Color(20, 40, 60), new Color(40, 100, 150), new Color(80, 180, 255), new Color(150, 210, 255)},
        {new Color(60, 50, 20), new Color(150, 120, 40), new Color(255, 200, 80), new Color(255, 230, 160)}
    };

    // Fonts
    private Font fontTitle, fontInfo, fontMono, fontSmall, fontTiny;

    // Animation
    private double time = 0;

    // Note names
    private static final String[] NOTE_NAMES = {
        "C-", "C#", "D-", "D#", "E-", "F-", "F#", "G-", "G#", "A-", "A#", "B-"
    };

    public ModPlayerUI() {
        setPreferredSize(new Dimension(1152, 648));  // 16:9 ratio
        setBackground(BG_DARK);
        setLayout(new BorderLayout());
        setFocusable(true);

        // Canvas for BufferStrategy rendering
        canvas = new Canvas();
        canvas.setPreferredSize(new Dimension(1152, 648));  // 16:9 ratio
        canvas.setBackground(BG_DARK);
        canvas.setIgnoreRepaint(true);
        add(canvas, BorderLayout.CENTER);

        // Initialize fonts
        fontTitle = new Font("SansSerif", Font.BOLD, 22);
        fontInfo = new Font("SansSerif", Font.PLAIN, 13);
        fontMono = new Font("Monospaced", Font.BOLD, 18);
        fontSmall = new Font("SansSerif", Font.PLAIN, 11);
        fontTiny = new Font("Monospaced", Font.PLAIN, 10);

        // Button rectangles
        playBtn = new Rectangle();
        pauseBtn = new Rectangle();
        stopBtn = new Rectangle();
        loadBtn = new Rectangle();
        closeBtn = new Rectangle();

        // Mouse listeners on canvas
        canvas.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                handleClick(e.getX(), e.getY());
            }
            @Override
            public void mousePressed(MouseEvent e) {
                if (dragOffset == null) dragOffset = new Point();
                dragOffset.setLocation(e.getPoint());
            }
        });

        canvas.addMouseMotionListener(new MouseMotionAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                updateHover(e.getX(), e.getY());
            }
            @Override
            public void mouseDragged(MouseEvent e) {
                if (parentFrame != null && dragOffset != null && e.getY() < 70) {
                    Point loc = parentFrame.getLocation();
                    parentFrame.setLocation(loc.x + e.getX() - dragOffset.x, loc.y + e.getY() - dragOffset.y);
                }
            }
        });

        // Drag and drop (on JPanel, not Canvas)
        setTransferHandler(new TransferHandler() {
            @Override
            public boolean canImport(TransferSupport support) {
                return support.isDataFlavorSupported(java.awt.datatransfer.DataFlavor.javaFileListFlavor);
            }

            @Override
            @SuppressWarnings("unchecked")
            public boolean importData(TransferSupport support) {
                try {
                    List<File> files = (List<File>) support.getTransferable()
                            .getTransferData(java.awt.datatransfer.DataFlavor.javaFileListFlavor);
                    if (!files.isEmpty()) {
                        loadMod(files.get(0));
                        return true;
                    }
                } catch (Exception ex) {
                    ex.printStackTrace();
                }
                return false;
            }
        });
    }

    public void initBufferStrategy() {
        // Wait for canvas to be displayable (required on Windows)
        int retries = 0;
        while (!canvas.isDisplayable() && retries < 50) {
            try { Thread.sleep(10); } catch (InterruptedException e) { break; }
            retries++;
        }

        if (!canvas.isDisplayable()) {
            System.err.println("Warning: Canvas not displayable, using fallback rendering");
            return;
        }

        try {
            canvas.createBufferStrategy(2);  // Double buffering
            bufferStrategy = canvas.getBufferStrategy();
        } catch (Exception e) {
            System.err.println("Warning: Could not create BufferStrategy: " + e.getMessage());
            return;
        }

        // Start render thread after buffer strategy is ready
        renderThread = new Thread(this);
        renderThread.setDaemon(true);
        renderThread.setPriority(Thread.MAX_PRIORITY);
        renderThread.start();
    }

    private void handleClick(int x, int y) {
        if (closeBtn.contains(x, y)) {
            closeApp();
        } else if (loadBtn.contains(x, y)) {
            openFileDialog();
        } else if (playBtn.contains(x, y)) {
            play();
        } else if (pauseBtn.contains(x, y)) {
            pause();
        } else if (stopBtn.contains(x, y)) {
            stop();
        }
    }

    private void updateHover(int x, int y) {
        hoveredClose = closeBtn.contains(x, y);
        hoveredLoad = loadBtn.contains(x, y);
        hoveredPlay = playBtn.contains(x, y);
        hoveredPause = pauseBtn.contains(x, y);
        hoveredStop = stopBtn.contains(x, y);
    }

    private void openFileDialog() {
        JFileChooser chooser = new JFileChooser();
        chooser.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("MOD files", "mod", "MOD"));
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            loadMod(chooser.getSelectedFile());
        }
    }

    public void loadMod(File file) {
        stop();
        try {
            player = new ModPlayer();
            player.load(file.getAbsolutePath());
            modTitle = player.getTitle();
            modInfo = String.format("%d patterns  |  %d positions  |  4 channels",
                    player.getNumPatterns(), player.getSongLength());
            songLength = player.getSongLength();
            patternData = player.getPatternData(0);
        } catch (Exception e) {
            modTitle = "Error loading file";
            modInfo = e.getMessage();
        }
    }

    private void play() {
        if (player == null) return;

        if (isPaused) {
            isPaused = false;
            player.setPaused(false);
            return;
        }

        if (isPlaying) return;

        isPlaying = true;
        isPaused = false;

        playThread = new Thread(() -> {
            try {
                player.initAudio();
                player.playWithCallback(this::onAudioData);
            } catch (Exception e) {
                e.printStackTrace();
            }
            isPlaying = false;
        });
        playThread.setPriority(Thread.MAX_PRIORITY);
        playThread.start();
    }

    private void pause() {
        if (player != null && isPlaying) {
            isPaused = !isPaused;
            player.setPaused(isPaused);
        }
    }

    private void stop() {
        isPlaying = false;
        isPaused = false;
        if (player != null) {
            player.stop();
        }
        for (int i = 0; i < 4; i++) {
            channelLevels[i] = 0;
            channelPeaks[i] = 0;
            smoothLevels[i] = 0;
        }
        for (int i = 0; i < spectrum.length; i++) {
            spectrum[i] = 0;
            smoothSpectrum[i] = 0;
        }
    }

    private void onAudioData(float[] left, float[] right, float[] levels, float[][] channels) {
        // Lock-free: just copy raw data, processing happens in render thread
        // Copy to ring buffer atomically
        int pos = ringWritePos.get();
        int len = Math.min(left.length, RING_SIZE / 2);
        for (int i = 0; i < len; i++) {
            ringLeft[pos] = left[i];
            ringRight[pos] = right[i];
            // Copy per-channel data to ring buffers
            for (int ch = 0; ch < 4; ch++) {
                ringChannels[ch][pos] = channels[ch][i];
            }
            pos = (pos + 1) % RING_SIZE;
        }
        ringWritePos.set(pos);

        // Store raw data for render thread to process
        System.arraycopy(left, 0, rawLeft, 0, Math.min(left.length, rawLeft.length));
        System.arraycopy(right, 0, rawRight, 0, Math.min(right.length, rawRight.length));
        System.arraycopy(levels, 0, rawLevels, 0, Math.min(levels.length, rawLevels.length));
        // Copy per-channel raw data
        for (int ch = 0; ch < 4; ch++) {
            System.arraycopy(channels[ch], 0, rawChannels[ch], 0, Math.min(channels[ch].length, rawChannels[ch].length));
        }
        newAudioData = true;

        // Update position info
        if (player != null) {
            currentPos = player.getCurrentPosition();
            currentPat = player.getCurrentPattern();
            currentRow = player.getCurrentRow();
            patternData = player.getPatternData(currentPat);
        }

        // Spawn particles on strong beats
        if (levels[0] > 0.6f || levels[1] > 0.6f) {
            spawnParticles();
        }
    }

    // Process audio data in render thread (not audio thread)
    private void processAudioData() {
        if (!newAudioData) return;
        newAudioData = false;

        float[] left = rawLeft;
        float[] right = rawRight;
        float[] levels = rawLevels;

        long now = System.currentTimeMillis();
        for (int i = 0; i < 4; i++) {
            channelLevels[i] = levels[i];
            if (levels[i] > channelPeaks[i]) {
                channelPeaks[i] = levels[i];
                peakTimes[i] = now;
            } else if (now - peakTimes[i] > 600) {
                channelPeaks[i] *= 0.92f;
            }
        }

        // Real FFT with Hann window for proper spectrum analysis
        int fftSize = 512;  // Fixed size for consistent resolution
        double[] fftReal = new double[fftSize];
        double[] fftImag = new double[fftSize];

        // Apply Hann window and mix L+R to mono
        // Use data from ring buffer for more samples if needed
        int availableSamples = Math.min(fftSize, left.length);
        for (int i = 0; i < fftSize; i++) {
            double window = 0.5 * (1 - Math.cos(2 * Math.PI * i / (fftSize - 1)));
            if (i < availableSamples) {
                fftReal[i] = (left[i] + right[i]) * 0.5 * window;
            } else {
                fftReal[i] = 0;  // Zero-pad if not enough samples
            }
            fftImag[i] = 0;
        }

        // In-place FFT (Cooley-Tukey)
        int n = fftSize;
        int bits = (int)(Math.log(n) / Math.log(2));
        for (int i = 0; i < n; i++) {
            int j = Integer.reverse(i) >>> (32 - bits);
            if (j > i) {
                double tempR = fftReal[i]; fftReal[i] = fftReal[j]; fftReal[j] = tempR;
                double tempI = fftImag[i]; fftImag[i] = fftImag[j]; fftImag[j] = tempI;
            }
        }
        for (int size = 2; size <= n; size *= 2) {
            double angle = -2 * Math.PI / size;
            double wR = Math.cos(angle), wI = Math.sin(angle);
            for (int i = 0; i < n; i += size) {
                double curR = 1, curI = 0;
                for (int j = 0; j < size / 2; j++) {
                    int u = i + j, v = i + j + size / 2;
                    double tR = curR * fftReal[v] - curI * fftImag[v];
                    double tI = curR * fftImag[v] + curI * fftReal[v];
                    fftReal[v] = fftReal[u] - tR; fftImag[v] = fftImag[u] - tI;
                    fftReal[u] += tR; fftImag[u] += tI;
                    double newR = curR * wR - curI * wI;
                    curI = curR * wI + curI * wR;
                    curR = newR;
                }
            }
        }

        // Calculate magnitude spectrum with logarithmic frequency mapping
        // Range: -70dB to 0dB
        double dbFloor = -70.0;
        double dbRange = -dbFloor;

        // Frequency range: bins 2-256 at 44100Hz/512 = ~172Hz to ~22kHz
        int minBin = 2;   // Skip DC and very low freq
        int maxBin = fftSize / 2;

        for (int i = 0; i < spectrum.length; i++) {
            // Logarithmic frequency mapping
            double t = (double)i / (spectrum.length - 1);
            double logMin = Math.log(minBin);
            double logMax = Math.log(maxBin);
            double logBin = logMin + t * (logMax - logMin);
            int bin = (int)Math.round(Math.exp(logBin));
            bin = Math.max(minBin, Math.min(bin, maxBin - 1));

            // Get magnitude directly from this bin (no averaging for accuracy)
            double mag = Math.sqrt(fftReal[bin] * fftReal[bin] + fftImag[bin] * fftImag[bin]);
            mag = mag * 2.0 / fftSize;  // Normalize by FFT size

            double db = 20 * Math.log10(Math.max(mag, 1e-10));
            // Map to 0-1 range
            float normalized = (float)((db - dbFloor) / dbRange);
            normalized = Math.max(0, Math.min(1, normalized));
            spectrum[i] = normalized;
        }

        // Calculate bass energy for boing ball
        float bass = 0;
        for (int i = 0; i < 8; i++) {
            bass += spectrum[i];
        }
        boingBassEnergy = Math.max(boingBassEnergy * 0.85f, bass / 8f);
    }

    private void spawnParticles() {
        if (particles.size() < 80) {
            int w = getWidth();
            for (int i = 0; i < 2; i++) {
                int ch = (int)(Math.random() * 4);
                particles.add(new Particle(
                    w / 2 + (Math.random() - 0.5) * w * 0.6,
                    getHeight() - 80,
                    (Math.random() - 0.5) * 3,
                    -Math.random() * 4 - 2,
                    CHANNEL_COLORS[ch]
                ));
            }
        }
    }

    private void updateBoingBall(double delta) {
        double dt = delta * 60;  // Normalize to 60fps

        // Gravity
        boingVY += 0.002 * dt;

        // Move
        boingX += boingVX * dt;
        boingY += boingVY * dt;

        // Bounce off left wall
        if (boingX < 0.1) {
            boingX = 0.1;
            boingVX = Math.abs(boingVX);
            boingSquash = 0.92;
        }
        // Bounce off right wall
        if (boingX > 0.9) {
            boingX = 0.9;
            boingVX = -Math.abs(boingVX);
            boingSquash = 0.92;
        }

        // Bounce off floor - height depends on bass energy
        if (boingY > 0.85) {
            boingY = 0.85;
            // Bounce height proportional to bass energy
            double bounceStrength = 0.015 + boingBassEnergy * 0.04;
            boingVY = -bounceStrength;
            boingSquash = 0.8;
        }

        // Bounce off ceiling
        if (boingY < 0.08) {
            boingY = 0.08;
            boingVY = Math.abs(boingVY) * 0.7;
            boingSquash = 0.92;
        }

        // Constant rotation (like the original Amiga boing ball)
        boingRotation += boingRotationSpeed * dt;

        // Squash recovery
        boingSquash += (1.0 - boingSquash) * 0.12;
    }

    private static final long TARGET_FPS = 60;
    private static final long FRAME_TIME_NS = 1_000_000_000L / TARGET_FPS;
    private volatile boolean running = true;

    @Override
    public void run() {
        // Wait for buffer strategy
        while (bufferStrategy == null && running) {
            try { Thread.sleep(10); } catch (InterruptedException e) { return; }
        }

        long lastFrame = System.nanoTime();
        long nextFrame = lastFrame + FRAME_TIME_NS;

        while (running) {
            long now = System.nanoTime();
            double delta = (now - lastFrame) / 1_000_000_000.0;
            lastFrame = now;

            time += delta;

            // Process audio data (moved from audio thread)
            processAudioData();

            // Smooth interpolation for levels and spectrum
            for (int i = 0; i < 4; i++) {
                smoothLevels[i] += (channelLevels[i] - smoothLevels[i]) * 0.3f;
            }
            for (int i = 0; i < spectrum.length; i++) {
                smoothSpectrum[i] += (spectrum[i] - smoothSpectrum[i]) * 0.4f;
                if (!isPlaying) smoothSpectrum[i] *= 0.95f;
            }

            // Update Boing Ball physics
            updateBoingBall(delta);

            // Update particles
            particles.removeIf(p -> !p.update());

            // Decay when not playing
            if (!isPlaying) {
                for (int i = 0; i < 4; i++) {
                    smoothLevels[i] *= 0.92f;
                    channelLevels[i] *= 0.92f;
                }
            }

            // Render directly to buffer (bypass EDT)
            render();

            // Precise frame timing with hybrid sleep/yield/busy-wait
            nextFrame += FRAME_TIME_NS;
            long sleepTime = nextFrame - System.nanoTime();

            if (sleepTime > 0) {
                // Sleep for most of the time (leave 2ms margin)
                long sleepMs = (sleepTime - 2_000_000) / 1_000_000;
                if (sleepMs > 0) {
                    try {
                        Thread.sleep(sleepMs);
                    } catch (InterruptedException e) {
                        break;
                    }
                }

                // Yield for ~1ms
                while (nextFrame - System.nanoTime() > 1_000_000) {
                    Thread.yield();
                }

                // Busy-wait for final precision
                while (System.nanoTime() < nextFrame) {
                    // Spin
                }
            } else {
                // Behind schedule - reset timing
                nextFrame = System.nanoTime() + FRAME_TIME_NS;
            }
        }
    }

    private void render() {
        if (bufferStrategy == null) return;

        do {
            do {
                Graphics2D g2 = (Graphics2D) bufferStrategy.getDrawGraphics();
                try {
                    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HRGB);
                    g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_SPEED);

                    renderFrame(g2, canvas.getWidth(), canvas.getHeight());
                } finally {
                    g2.dispose();
                }
            } while (bufferStrategy.contentsRestored());

            bufferStrategy.show();
        } while (bufferStrategy.contentsLost());
    }

    private void renderFrame(Graphics2D g2, int w, int h) {

        // Background
        g2.setColor(BG_DARK);
        g2.fillRect(0, 0, w, h);

        // Subtle animated scanlines
        drawScanlines(g2, w, h);

        // Draw particles behind everything
        drawParticles(g2);

        // Layout
        int margin = 15;
        int headerH = 70;
        int controlsH = 55;
        int visH = 120;
        int patternH = h - headerH - controlsH - visH - margin * 4;

        int y = margin;

        // Header
        drawHeader(g2, margin, y, w - margin * 2, headerH);
        y += headerH + margin;

        // Visualization (spectrum + oscilloscope)
        drawVisualization(g2, margin, y, w - margin * 2, visH);
        y += visH + margin;

        // Pattern display with integrated copper bars
        patternArea.setBounds(margin, y, w - margin * 2, patternH);
        drawPatternWithCopperBars(g2, margin, y, w - margin * 2, patternH);

        // Boing Ball in foreground over patterns
        drawBoingBallOverlay(g2, patternArea);

        y += patternH + margin;

        // Controls
        drawControls(g2, margin, y, w - margin * 2, controlsH);
    }

    private void drawBoingBallOverlay(Graphics2D g2, Rectangle area) {
        int ballRadius = (int)(Math.min(area.width, area.height) * 0.12);
        int cx = area.x + (int)(boingX * area.width);
        int cy = area.y + (int)(boingY * area.height);

        // === 1. FLOOR GRADIENT (background layer) ===
        // Lighter gradient at bottom to make shadow visible
        int floorGradientH = (int)(area.height * 0.22);
        int floorY = area.y + area.height - floorGradientH;
        GradientPaint floorGrad = new GradientPaint(
            area.x, floorY, new Color(25, 20, 35, 0),
            area.x, area.y + area.height, new Color(45, 35, 60, 200)
        );
        g2.setPaint(floorGrad);
        g2.fillRect(area.x, floorY, area.width, floorGradientH);

        // Subtle horizon line
        g2.setColor(new Color(80, 60, 100, 80));
        g2.drawLine(area.x, floorY + 5, area.x + area.width, floorY + 5);

        // === 2. SHADOW (middle layer) ===
        int shadowY = area.y + (int)(area.height * 0.93);
        float shadowScale = 0.5f + 0.5f * (1f - (float)boingY);
        int shadowW = (int)(ballRadius * 2.0 * shadowScale);
        int shadowH = (int)(shadowW * 0.22);

        // Layered shadow for soft edge effect
        for (int i = 4; i >= 0; i--) {
            float expand = 1f + i * 0.2f;
            int alpha = 80 - i * 16;
            g2.setColor(new Color(0, 0, 0, alpha));
            g2.fillOval(cx - (int)(shadowW * expand / 2), shadowY - (int)(shadowH * expand / 2),
                       (int)(shadowW * expand), (int)(shadowH * expand));
        }

        // === 3. BOING BALL (foreground layer) ===
        double squashAmount = (1.0 - boingSquash) * 0.12;

        Graphics2D g2b = (Graphics2D) g2.create();
        g2b.setClip(area);
        g2b.translate(cx, cy);
        g2b.scale(1.0 + squashAmount, 1.0 - squashAmount);

        // Draw 3D checkered sphere - 8 segments like original Amiga
        int segments = 8;
        for (int lat = 0; lat < segments; lat++) {
            for (int lon = 0; lon < segments * 2; lon++) {
                double lat1 = Math.PI * lat / segments - Math.PI/2;
                double lat2 = Math.PI * (lat + 1) / segments - Math.PI/2;
                double lon1 = Math.PI * lon / segments + boingRotation;
                double lon2 = Math.PI * (lon + 1) / segments + boingRotation;

                double x1 = Math.cos(lat1) * Math.cos(lon1);
                double y1 = Math.sin(lat1);
                double z1 = Math.cos(lat1) * Math.sin(lon1);

                double x2 = Math.cos(lat1) * Math.cos(lon2);
                double y2 = Math.sin(lat1);
                double z2 = Math.cos(lat1) * Math.sin(lon2);

                double x3 = Math.cos(lat2) * Math.cos(lon2);
                double y3 = Math.sin(lat2);
                double z3 = Math.cos(lat2) * Math.sin(lon2);

                double x4 = Math.cos(lat2) * Math.cos(lon1);
                double y4 = Math.sin(lat2);
                double z4 = Math.cos(lat2) * Math.sin(lon1);

                double avgZ = (z1 + z2 + z3 + z4) / 4;
                if (avgZ > -0.15) {
                    int[] xPts = {
                        (int)(x1 * ballRadius), (int)(x2 * ballRadius),
                        (int)(x3 * ballRadius), (int)(x4 * ballRadius)
                    };
                    int[] yPts = {
                        (int)(y1 * ballRadius), (int)(y2 * ballRadius),
                        (int)(y3 * ballRadius), (int)(y4 * ballRadius)
                    };

                    boolean isRed = (lat + lon) % 2 == 0;
                    float depth = (float)(0.5 + 0.5 * avgZ);

                    if (isRed) {
                        g2b.setColor(new Color(
                            (int)(220 * depth + 35), (int)(25 * depth), (int)(25 * depth)
                        ));
                    } else {
                        g2b.setColor(new Color(
                            (int)(245 * depth + 10), (int)(245 * depth + 10), (int)(245 * depth + 10)
                        ));
                    }
                    g2b.fillPolygon(xPts, yPts, 4);
                }
            }
        }

        // Specular highlight
        g2b.setColor(new Color(255, 255, 255, 200));
        g2b.fillOval(-ballRadius/2, -ballRadius/2, ballRadius/3, ballRadius/4);

        g2b.dispose();
    }

    private void drawScanlines(Graphics2D g2, int w, int h) {
        g2.setColor(new Color(255, 255, 255, 3));
        for (int y = 0; y < h; y += 3) {
            g2.drawLine(0, y, w, y);
        }
    }

    private void drawParticles(Graphics2D g2) {
        for (Particle p : particles) {
            int alpha = Math.max(0, Math.min(255, (int)(p.life * 200)));
            g2.setColor(new Color(p.color.getRed(), p.color.getGreen(), p.color.getBlue(), alpha));
            int size = (int)(p.life * 5) + 1;
            g2.fillOval((int)p.x - size/2, (int)p.y - size/2, size, size);

            // Glow
            int glowAlpha = Math.max(0, Math.min(255, alpha / 4));
            g2.setColor(new Color(p.color.getRed(), p.color.getGreen(), p.color.getBlue(), glowAlpha));
            g2.fillOval((int)p.x - size, (int)p.y - size, size * 2, size * 2);
        }
    }

    private void drawHeader(Graphics2D g2, int x, int y, int w, int h) {
        drawPanel(g2, x, y, w, h);

        // Close button (top right)
        int closeBtnSize = 28;
        closeBtn.setBounds(x + w - closeBtnSize - 10, y + 8, closeBtnSize, closeBtnSize);
        drawCloseButton(g2, closeBtn);

        // Title with glow
        g2.setFont(fontTitle);
        String title = modTitle.length() > 35 ? modTitle.substring(0, 35) + "..." : modTitle;

        // Glow effect
        g2.setColor(new Color(ACCENT_CYAN.getRed(), ACCENT_CYAN.getGreen(), ACCENT_CYAN.getBlue(), 40));
        g2.drawString(title, x + 21, y + 31);

        g2.setColor(TEXT_PRIMARY);
        g2.drawString(title, x + 20, y + 30);

        // Info
        g2.setFont(fontInfo);
        g2.setColor(TEXT_DIM);
        g2.drawString(modInfo, x + 20, y + 50);

        // Position display (right side, before close button)
        String posStr = String.format("POS %02d/%02d   PAT %02d   ROW %02d", currentPos, songLength, currentPat, currentRow);
        g2.setFont(fontMono);
        g2.setColor(ACCENT_CYAN);
        int posX = x + w - g2.getFontMetrics().stringWidth(posStr) - closeBtnSize - 25;
        g2.drawString(posStr, posX, y + 30);

        // Status with pulsing indicator
        String status = isPlaying ? (isPaused ? "PAUSED" : "PLAYING") : "READY";
        Color statusColor = isPlaying ? (isPaused ? ACCENT_ORANGE : ACCENT_CYAN) : TEXT_DIM;
        g2.setColor(statusColor);
        g2.drawString(status, posX, y + 50);

        if (isPlaying && !isPaused) {
            float pulse = (float)(0.5 + 0.5 * Math.sin(time * 6));
            g2.setColor(new Color(0, 255, 255, (int)(pulse * 255)));
            g2.fillOval(posX - 12, y + 42, 6, 6);
        }

        // Drag hint
        g2.setFont(fontTiny);
        g2.setColor(new Color(80, 80, 100));
        g2.drawString("⋮⋮ drag to move", x + w / 2 - 40, y + 12);
    }

    private void drawCloseButton(Graphics2D g2, Rectangle r) {
        // Background
        Color bgColor = hoveredClose ? new Color(200, 50, 50) : new Color(60, 30, 30);
        g2.setColor(bgColor);
        g2.fillRoundRect(r.x, r.y, r.width, r.height, 8, 8);

        // Border
        g2.setColor(hoveredClose ? ACCENT_MAGENTA : new Color(100, 50, 50));
        g2.setStroke(new BasicStroke(1.5f));
        g2.drawRoundRect(r.x, r.y, r.width, r.height, 8, 8);

        // X icon
        g2.setColor(hoveredClose ? Color.WHITE : new Color(180, 100, 100));
        g2.setStroke(new BasicStroke(2.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        int pad = 8;
        g2.drawLine(r.x + pad, r.y + pad, r.x + r.width - pad, r.y + r.height - pad);
        g2.drawLine(r.x + r.width - pad, r.y + pad, r.x + pad, r.y + r.height - pad);
    }

    private void drawVisualization(Graphics2D g2, int x, int y, int w, int h) {
        drawPanel(g2, x, y, w, h);

        int spectrumW = w / 2 - 15;
        int scopeAreaW = w / 2 - 15;
        int scopeAreaX = x + spectrumW + 25;

        // === Spectrum analyzer - fewer bands for performance ===
        int barCount = 32;
        float barW = (float)spectrumW / barCount;

        for (int i = 0; i < barCount; i++) {
            float val = Math.min(1f, smoothSpectrum[i * 4]);
            int barH = (int)(val * (h - 20));
            int barX = x + 8 + (int)(i * barW);
            int barY = y + h - 8 - barH;

            if (barH > 2) {
                float hue = 0.85f - (i / (float)barCount) * 0.6f;
                Color barColor = Color.getHSBColor(hue, 0.9f, 0.9f);

                g2.setColor(barColor);
                g2.fillRect(barX, barY, (int)barW - 2, barH);
            }
        }

        // === 4 Channel Oscilloscopes - horizontal layout ===
        int scopeW = (scopeAreaW - 15) / 4;
        int scopeH = h - 10;

        for (int ch = 0; ch < 4; ch++) {
            int sx = scopeAreaX + ch * (scopeW + 3);
            int sy = y + 5;

            drawChannelOscilloscopeSimple(g2, sx, sy, scopeW, scopeH, ch);
        }
    }

    private void drawChannelOscilloscopeSimple(Graphics2D g2, int x, int y, int w, int h, int channel) {
        Color chColor = CHANNEL_COLORS[channel];

        // Simple dark background
        g2.setColor(new Color(8, 8, 15));
        g2.fillRect(x, y, w, h);

        // Waveform from per-channel circular buffer
        float[] ring = ringChannels[channel];
        int samples = w;
        int centerY = y + h / 2;
        int halfH = h / 2 - 4;  // Leave margin for border

        g2.setColor(chColor);

        // Lock-free read from ring buffer
        int readPos = (ringWritePos.get() - samples * 4 + RING_SIZE) % RING_SIZE;

        // First pass: find max amplitude for auto-scaling
        float maxAmp = 0.001f;  // Avoid division by zero
        for (int i = 0; i < samples; i++) {
            int idx = (readPos + i * 4) % RING_SIZE;
            float amp = Math.abs(ring[idx]);
            if (amp > maxAmp) maxAmp = amp;
        }

        // Scale factor: normalize to use ~80% of available height
        float scale = (halfH * 0.8f) / maxAmp;
        // Clamp scale to reasonable range
        scale = Math.min(scale, halfH * 1.5f);  // Don't over-amplify quiet signals

        int prevX = x, prevY = centerY;
        for (int i = 0; i < samples; i++) {
            int idx = (readPos + i * 4) % RING_SIZE;
            float sample = ring[idx];

            int wx = x + i;
            // Scale and center the sample
            int wy = centerY - (int)(sample * scale);
            // Clamp to oscilloscope bounds
            wy = Math.max(y + 2, Math.min(y + h - 2, wy));

            if (i > 0) {
                g2.drawLine(prevX, prevY, wx, wy);
            }
            prevX = wx;
            prevY = wy;
        }

        // Center line (subtle)
        g2.setColor(new Color(chColor.getRed(), chColor.getGreen(), chColor.getBlue(), 40));
        g2.drawLine(x + 1, centerY, x + w - 2, centerY);

        // Border
        g2.setColor(new Color(chColor.getRed(), chColor.getGreen(), chColor.getBlue(), 100));
        g2.drawRect(x, y, w - 1, h - 1);
    }

    private void drawBoingFloor(Graphics2D g2, int x, int y, int w, int h) {
        // Simple checkered floor with perspective
        int floorY = y + (int)(h * 0.75);
        int floorH = h - (int)(h * 0.75);

        for (int row = 0; row < 4; row++) {
            int rowY = floorY + row * floorH / 4;
            int rowH = floorH / 4;
            float perspective = 1f - row * 0.15f;

            for (int col = 0; col < 8; col++) {
                int colW = (int)(w / 8 * perspective);
                int colX = x + w/2 + (int)((col - 4) * colW * 0.9);

                boolean isWhite = (row + col) % 2 == 0;
                g2.setColor(isWhite ? new Color(60, 60, 80, 150) : new Color(30, 30, 50, 150));
                g2.fillRect(colX, rowY, colW, rowH);
            }
        }
    }

    private void drawBoingBall(Graphics2D g2, int areaX, int areaY, int areaW, int areaH) {
        int ballSize = (int)(Math.min(areaW, areaH) * 0.35);
        int cx = areaX + (int)(boingX * areaW);
        int cy = areaY + (int)(boingY * areaH * 0.7) + 10;

        // Apply squash/stretch
        int ballW = (int)(ballSize * (2 - boingSquash));
        int ballH = (int)(ballSize * boingSquash);

        // Shadow
        int shadowY = areaY + (int)(areaH * 0.72);
        float shadowScale = 1f - (float)(boingY - 0.5) * 0.5f;
        int shadowW = (int)(ballW * shadowScale * 0.8);
        int shadowH = (int)(ballH * 0.3 * shadowScale);
        g2.setColor(new Color(0, 0, 0, 80));
        g2.fillOval(cx - shadowW/2, shadowY - shadowH/2, shadowW, shadowH);

        // Ball with checkered pattern
        Graphics2D g2b = (Graphics2D) g2.create();
        g2b.translate(cx, cy);

        // Draw 3D checkered sphere
        int segments = 8;
        for (int lat = 0; lat < segments; lat++) {
            for (int lon = 0; lon < segments * 2; lon++) {
                double lat1 = Math.PI * lat / segments - Math.PI/2;
                double lat2 = Math.PI * (lat + 1) / segments - Math.PI/2;
                double lon1 = Math.PI * lon / segments + boingRotation;
                double lon2 = Math.PI * (lon + 1) / segments + boingRotation;

                // Calculate 3D points and project to 2D
                double x1 = Math.cos(lat1) * Math.cos(lon1);
                double y1 = Math.sin(lat1);
                double z1 = Math.cos(lat1) * Math.sin(lon1);

                double x2 = Math.cos(lat1) * Math.cos(lon2);
                double y2 = Math.sin(lat1);
                double z2 = Math.cos(lat1) * Math.sin(lon2);

                double x3 = Math.cos(lat2) * Math.cos(lon2);
                double y3 = Math.sin(lat2);
                double z3 = Math.cos(lat2) * Math.sin(lon2);

                double x4 = Math.cos(lat2) * Math.cos(lon1);
                double y4 = Math.sin(lat2);
                double z4 = Math.cos(lat2) * Math.sin(lon1);

                // Only draw front-facing
                if (z1 > -0.3 || z2 > -0.3 || z3 > -0.3 || z4 > -0.3) {
                    int[] xPts = {
                        (int)(x1 * ballW/2), (int)(x2 * ballW/2),
                        (int)(x3 * ballW/2), (int)(x4 * ballW/2)
                    };
                    int[] yPts = {
                        (int)(y1 * ballH/2 * boingSquash), (int)(y2 * ballH/2 * boingSquash),
                        (int)(y3 * ballH/2 * boingSquash), (int)(y4 * ballH/2 * boingSquash)
                    };

                    boolean isRed = (lat + lon) % 2 == 0;
                    float depth = (float)(0.5 + 0.5 * (z1 + z2 + z3 + z4) / 4);

                    if (isRed) {
                        g2b.setColor(new Color(
                            (int)(255 * depth), (int)(30 * depth), (int)(30 * depth)
                        ));
                    } else {
                        g2b.setColor(new Color(
                            (int)(255 * depth), (int)(255 * depth), (int)(255 * depth)
                        ));
                    }
                    g2b.fillPolygon(xPts, yPts, 4);
                }
            }
        }

        // Specular highlight
        g2b.setColor(new Color(255, 255, 255, 120));
        g2b.fillOval(-ballW/4 - ballW/8, -ballH/3, ballW/4, ballH/4);

        g2b.dispose();
    }

    private void drawPatternWithCopperBars(Graphics2D g2, int x, int y, int w, int h) {
        drawPanel(g2, x, y, w, h);

        if (patternData == null) {
            g2.setFont(fontInfo);
            g2.setColor(TEXT_DIM);
            g2.drawString("Load a MOD file to see pattern data", x + 20, y + 40);
            return;
        }

        g2.setFont(fontMono);
        FontMetrics fm = g2.getFontMetrics();
        int lineH = fm.getHeight() + 4;  // More spacing for larger font
        int visibleRows = (h - 30) / lineH;
        int startRow = Math.max(0, currentRow - visibleRows / 2);

        // Calculate column positions
        int rowNumW = 45;
        int channelW = (w - rowNumW - 30) / 4;

        // Pattern rows
        int dataY = y + 25;
        for (int i = 0; i < visibleRows && startRow + i < 64; i++) {
            int row = startRow + i;
            int rowY = dataY + i * lineH;
            boolean isCurrent = (row == currentRow);

            // Highlight current row
            if (isCurrent) {
                // Glow background
                GradientPaint glow = new GradientPaint(
                    x, rowY - lineH + 6, new Color(0, 255, 255, 30),
                    x + w, rowY - lineH + 6, new Color(255, 0, 128, 30)
                );
                g2.setPaint(glow);
                g2.fillRect(x + 5, rowY - lineH + 6, w - 10, lineH);

                // Border
                g2.setColor(new Color(0, 255, 255, 80));
                g2.drawRect(x + 5, rowY - lineH + 6, w - 10, lineH);
            }

            // Row number
            g2.setFont(fontMono);
            g2.setColor(isCurrent ? ACCENT_CYAN : TEXT_DIM);
            g2.drawString(String.format("%02d", row), x + 10, rowY);

            // Channel data
            for (int ch = 0; ch < 4; ch++) {
                int colX = x + rowNumW + ch * channelW;
                int[] note = patternData[row][ch];
                String noteStr = formatNote(note);

                // Note text
                Color c = CHANNEL_COLORS[ch];
                if (!isCurrent) {
                    c = new Color(c.getRed() / 2, c.getGreen() / 2, c.getBlue() / 2);
                }
                g2.setColor(c);
                g2.drawString(noteStr, colX, rowY);
            }
        }

        // === COPPER BARS overlay - wide bars, half height ===
        int maxBarH = (h - 20) / 2;  // Half height
        int copperBarW = 32;  // Wide bars

        for (int ch = 0; ch < 4; ch++) {
            // Position at center of each channel column + 16px offset to the right
            int barX = x + rowNumW + ch * channelW + channelW / 2 - copperBarW / 2 + 16;
            float level = smoothLevels[ch];
            // Level is already normalized 0-1 from RMS/dB calculation in ModPlayer
            int barH = (int)(level * maxBarH);
            barH = Math.min(barH, maxBarH);

            // Draw copper bar overlay rising from bottom of pattern area
            int barY = y + h - maxBarH - 10;
            drawCopperBarOverlay(g2, barX, barY, copperBarW, maxBarH, barH, ch);
        }

        // Scrollbar
        float scrollPos = currentRow / 63f;
        int sbH = h - 30;
        int sbY = y + 20 + (int)(scrollPos * (sbH - 25));
        g2.setColor(new Color(ACCENT_CYAN.getRed(), ACCENT_CYAN.getGreen(), ACCENT_CYAN.getBlue(), 150));
        g2.fillRoundRect(x + w - 8, sbY, 4, 25, 2, 2);
    }

    private void drawCopperBarOverlay(Graphics2D g2, int x, int y, int w, int maxH, int h, int channel) {
        if (h < 3) return;

        Color[] colors = COPPER_GRADIENTS[channel];
        int barY = y + maxH - h;

        // Ethereal gradient bar - fades out at base
        for (int i = 0; i < h; i++) {
            float t = i / (float)maxH;  // 0 at bottom, 1 at top
            int colorIdx = (int)(t * (colors.length - 1));
            float blend = (t * (colors.length - 1)) - colorIdx;

            Color c1 = colors[Math.min(colorIdx, colors.length - 1)];
            Color c2 = colors[Math.min(colorIdx + 1, colors.length - 1)];
            Color c = blendColors(c1, c2, blend);

            // Ethereal fade: very transparent at bottom, solid towards top
            // Uses smooth curve for natural fade
            float fadePosition = i / (float)h;  // Position within the bar itself
            float fadeAlpha = (float)Math.pow(fadePosition, 0.4);  // Quick fade in from base
            int alpha = (int)(fadeAlpha * (140 + t * 80));
            alpha = Math.min(220, alpha);

            g2.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue(), alpha));

            int segY = y + maxH - i - 1;
            g2.fillRect(x, segY, w, 1);
        }

        // Bright peak line at top (only if bar is tall enough)
        if (h > 10) {
            Color chColor = CHANNEL_COLORS[channel];
            g2.setColor(new Color(chColor.getRed(), chColor.getGreen(), chColor.getBlue(), 200));
            g2.fillRect(x, barY, w, 2);

            // Soft glow at peak
            g2.setColor(new Color(chColor.getRed(), chColor.getGreen(), chColor.getBlue(), 40));
            g2.fillRect(x - 3, barY - 3, w + 6, 8);
        }
    }

    private void drawCopperBarVertical(Graphics2D g2, int x, int y, int w, int maxH, int h, int channel) {
        if (h < 2) h = 2;

        Color[] colors = COPPER_GRADIENTS[channel];
        int barY = y + maxH - h;

        // Dark background
        g2.setColor(new Color(10, 10, 15));
        g2.fillRoundRect(x, y, w, maxH, 4, 4);

        // Gradient bar
        for (int i = 0; i < h; i++) {
            float t = i / (float)maxH;
            int colorIdx = (int)(t * (colors.length - 1));
            float blend = (t * (colors.length - 1)) - colorIdx;

            Color c1 = colors[Math.min(colorIdx, colors.length - 1)];
            Color c2 = colors[Math.min(colorIdx + 1, colors.length - 1)];
            Color c = blendColors(c1, c2, blend);

            int segY = y + maxH - i - 1;
            g2.setColor(c);
            g2.fillRect(x + 2, segY, w - 4, 1);
        }

        // Shine on left side
        g2.setColor(new Color(255, 255, 255, 40));
        g2.fillRect(x + 2, barY, 3, h);

        // Peak glow
        if (h > 5) {
            Color chColor = CHANNEL_COLORS[channel];
            g2.setColor(new Color(chColor.getRed(), chColor.getGreen(), chColor.getBlue(), 150));
            g2.fillRect(x + 2, barY, w - 4, 2);
        }

        // Border
        g2.setColor(new Color(50, 50, 70));
        g2.drawRoundRect(x, y, w, maxH, 4, 4);
    }

    private void drawCopperBar(Graphics2D g2, int x, int y, int w, int maxH, int h, int channel) {
        if (h < 1) return;
        h = Math.min(h, maxH);

        Color[] colors = COPPER_GRADIENTS[channel];
        int barY = y + maxH - h;

        // Draw gradient segments
        int segments = Math.max(1, h / 2);
        for (int i = 0; i < segments; i++) {
            float t = i / (float)segments;
            int colorIdx = (int)(t * (colors.length - 1));
            float blend = (t * (colors.length - 1)) - colorIdx;

            Color c1 = colors[Math.min(colorIdx, colors.length - 1)];
            Color c2 = colors[Math.min(colorIdx + 1, colors.length - 1)];
            Color c = blendColors(c1, c2, blend);

            int segY = barY + h - (i + 1) * 2;
            g2.setColor(c);
            g2.fillRect(x, segY, w, 2);
        }

        // Shine effect
        g2.setColor(new Color(255, 255, 255, 80));
        g2.fillRect(x, barY, w / 3, h);

        // Peak line
        g2.setColor(Color.WHITE);
        g2.fillRect(x, barY, w, 1);
    }

    private void drawMiniCopperBar(Graphics2D g2, int x, int y, int w, int maxH, int h, int channel) {
        if (h < 1) h = 1;
        h = Math.min(h, maxH);

        Color[] colors = COPPER_GRADIENTS[channel];
        int barY = y + maxH - h;

        GradientPaint grad = new GradientPaint(
            x, y + maxH, colors[0],
            x, barY, colors[colors.length - 1]
        );
        g2.setPaint(grad);
        g2.fillRoundRect(x, barY, w, h, 2, 2);
    }

    private Color blendColors(Color c1, Color c2, float t) {
        return new Color(
            (int)(c1.getRed() + (c2.getRed() - c1.getRed()) * t),
            (int)(c1.getGreen() + (c2.getGreen() - c1.getGreen()) * t),
            (int)(c1.getBlue() + (c2.getBlue() - c1.getBlue()) * t)
        );
    }

    private String formatNote(int[] note) {
        if (note == null) return "--- -- ---";

        int period = note[0];
        int sample = note[1];
        int effect = note[2];
        int param = note[3];

        String noteStr = "---";
        if (period > 0) {
            int noteNum = periodToNote(period);
            if (noteNum >= 0 && noteNum < 36) {
                noteStr = NOTE_NAMES[noteNum % 12] + (noteNum / 12 + 1);
            }
        }

        String sampleStr = sample > 0 ? String.format("%02d", sample) : "--";
        String effectStr = (effect > 0 || param > 0) ? String.format("%X%02X", effect, param) : "---";

        return String.format("%s %s %s", noteStr, sampleStr, effectStr);
    }

    private int periodToNote(int period) {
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
        return minDiff < 10 ? closest : -1;
    }

    private void drawControls(Graphics2D g2, int x, int y, int w, int h) {
        drawPanel(g2, x, y, w, h);

        // Signature
        g2.setFont(new Font("SansSerif", Font.BOLD | Font.ITALIC, 14));
        String sig = "Pixs - 2025";
        int sigW = g2.getFontMetrics().stringWidth(sig);
        int sigX = x + w - sigW - 15;
        int sigY = y + h - 8;
        // Glow
        g2.setColor(new Color(ACCENT_MAGENTA.getRed(), ACCENT_MAGENTA.getGreen(), ACCENT_MAGENTA.getBlue(), 50));
        g2.drawString(sig, sigX + 1, sigY + 1);
        // Text
        g2.setColor(new Color(ACCENT_MAGENTA.getRed(), ACCENT_MAGENTA.getGreen(), ACCENT_MAGENTA.getBlue(), 180));
        g2.drawString(sig, sigX, sigY);

        int btnW = 90;
        int btnH = 35;
        int spacing = 15;
        int totalW = btnW * 4 + spacing * 3;
        int startX = x + (w - totalW) / 2;
        int btnY = y + (h - btnH) / 2;

        loadBtn.setBounds(startX, btnY, btnW, btnH);
        playBtn.setBounds(startX + btnW + spacing, btnY, btnW, btnH);
        pauseBtn.setBounds(startX + (btnW + spacing) * 2, btnY, btnW, btnH);
        stopBtn.setBounds(startX + (btnW + spacing) * 3, btnY, btnW, btnH);

        drawButton(g2, loadBtn, "LOAD", hoveredLoad, ACCENT_PURPLE);
        drawButton(g2, playBtn, "PLAY", hoveredPlay, ACCENT_CYAN);
        drawButton(g2, pauseBtn, isPaused ? "RESUME" : "PAUSE", hoveredPause, ACCENT_ORANGE);
        drawButton(g2, stopBtn, "STOP", hoveredStop, ACCENT_MAGENTA);
    }

    private void drawButton(Graphics2D g2, Rectangle r, String text, boolean hovered, Color accentColor) {
        // Glow on hover
        if (hovered) {
            g2.setColor(new Color(accentColor.getRed(), accentColor.getGreen(), accentColor.getBlue(), 40));
            g2.fillRoundRect(r.x - 3, r.y - 3, r.width + 6, r.height + 6, 12, 12);
        }

        // Button background
        GradientPaint grad = new GradientPaint(
            r.x, r.y, hovered ? accentColor.darker() : BG_LIGHTER,
            r.x, r.y + r.height, hovered ? accentColor.darker().darker() : BG_PANEL
        );
        g2.setPaint(grad);
        g2.fillRoundRect(r.x, r.y, r.width, r.height, 8, 8);

        // Border
        g2.setColor(hovered ? accentColor : new Color(60, 60, 80));
        g2.setStroke(new BasicStroke(1.5f));
        g2.drawRoundRect(r.x, r.y, r.width, r.height, 8, 8);

        // Text
        g2.setFont(fontMono);
        g2.setColor(hovered ? Color.WHITE : TEXT_PRIMARY);
        FontMetrics fm = g2.getFontMetrics();
        int textX = r.x + (r.width - fm.stringWidth(text)) / 2;
        int textY = r.y + (r.height + fm.getAscent() - fm.getDescent()) / 2;
        g2.drawString(text, textX, textY);
    }

    private void drawPanel(Graphics2D g2, int x, int y, int w, int h) {
        // Shadow
        g2.setColor(new Color(0, 0, 0, 40));
        g2.fillRoundRect(x + 2, y + 2, w, h, 12, 12);

        // Panel
        g2.setColor(BG_PANEL);
        g2.fillRoundRect(x, y, w, h, 12, 12);

        // Subtle border
        g2.setColor(new Color(50, 50, 70));
        g2.setStroke(new BasicStroke(1f));
        g2.drawRoundRect(x, y, w, h, 12, 12);
    }

    // Particle class
    static class Particle {
        double x, y, vx, vy;
        float life = 1f;
        Color color;

        Particle(double x, double y, double vx, double vy, Color color) {
            this.x = x; this.y = y; this.vx = vx; this.vy = vy; this.color = color;
        }

        boolean update() {
            x += vx;
            y += vy;
            vy += 0.08;
            life -= 0.02f;
            return life > 0;
        }
    }

    // Main
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            JFrame frame = new JFrame("MOD Player");
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            frame.setUndecorated(true);  // Borderless
            // Don't set transparent background - causes issues with BufferStrategy on Windows
            frame.setBackground(BG_DARK);

            ModPlayerUI ui = new ModPlayerUI();
            ui.setupFrameDrag(frame);
            frame.add(ui);
            frame.pack();
            frame.setLocationRelativeTo(null);
            frame.setVisible(true);

            // Initialize BufferStrategy after frame is fully visible
            // Use invokeLater to ensure the frame is properly realized on all platforms
            SwingUtilities.invokeLater(() -> {
                ui.initBufferStrategy();
            });

            if (args.length > 0) {
                ui.loadMod(new File(args[0]));
            }
        });
    }

    // Frame drag support for borderless window
    private Point dragOffset;
    private JFrame parentFrame;

    private void setupFrameDrag(JFrame frame) {
        this.parentFrame = frame;
        addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                dragOffset = e.getPoint();
                handleClick(e.getX(), e.getY());
            }
        });
        addMouseMotionListener(new MouseMotionAdapter() {
            @Override
            public void mouseDragged(MouseEvent e) {
                if (dragOffset != null && e.getY() < 70) { // Only drag from header area
                    Point loc = frame.getLocation();
                    frame.setLocation(loc.x + e.getX() - dragOffset.x, loc.y + e.getY() - dragOffset.y);
                }
            }
            @Override
            public void mouseMoved(MouseEvent e) {
                updateHover(e.getX(), e.getY());
            }
        });
    }

    private void closeApp() {
        if (parentFrame != null) {
            running = false;  // Stop render thread
            stop();
            parentFrame.dispose();
            System.exit(0);
        }
    }
}
