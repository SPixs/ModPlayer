# MOD Player

A Java-based Amiga MOD file player with a retro-inspired visual interface.

![Screenshot](snapshot.png)

## Features

- **MOD Playback**: Supports ProTracker (31-sample) and Soundtracker (15-sample) formats
- **Drag & Drop**: Simply drop MOD files onto the window to play them
- **Per-channel oscilloscopes**: Real-time waveform display for each of the 4 MOD channels
- **Spectrum analyzer**: Real FFT with Hann window and logarithmic frequency mapping
- **VU meters**: RMS-based dB measurement with copper bar effects
- **Boing Ball**: Animated Amiga-style bouncing ball with shadow
- **Low latency**: 512 sample buffer (~11.6ms latency)
- **60 FPS rendering**: Double-buffered graphics with BufferStrategy

## Supported Effects

| Effect | Description |
|--------|-------------|
| 0xy | Arpeggio |
| 1xx | Portamento up |
| 2xx | Portamento down |
| 3xx | Tone portamento |
| 4xy | Vibrato |
| 5xy | Tone portamento + volume slide |
| 6xy | Vibrato + volume slide |
| 9xx | Sample offset |
| Axy | Volume slide |
| Bxx | Position jump |
| Cxx | Set volume |
| Dxx | Pattern break |
| E6x | Pattern loop |
| E9x | Retrigger note |
| EEx | Pattern delay |
| Fxx | Set speed/tempo |

## Build

```bash
# Compile
javac -d build src/main/java/modplayer/**/*.java

# Create JAR
jar cfm ModPlayer.jar MANIFEST.MF -C build .
```

## Usage

```bash
# Run with a MOD file
java -jar ModPlayer.jar [file.mod]

# Or double-click the JAR and use drag & drop
```

**Arguments:**
- `file.mod` - Optional path to a MOD file to load on startup

**Controls:**
- Drag window to move (borderless window)
- Drop MOD files to load and play

## Project Structure

```
src/main/java/modplayer/
├── core/       # MOD player engine
├── ui/         # GUI components
├── synth/      # Synthesizer classes
└── tools/      # Analysis tools
```

## Requirements

- Java 11 or higher
- No external dependencies

## License

MIT
