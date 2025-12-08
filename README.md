```
    __  _______  ____     ____  __    _____  ____________
   /  |/  / __ \/ __ \   / __ \/ /   /   \ \/ / ____/ __ \
  / /|_/ / / / / / / /  / /_/ / /   / /| |\  / __/ / /_/ /
 / /  / / /_/ / /_/ /  / ____/ /___/ ___ |/ / /___/ _, _/
/_/  /_/\____/_____/  /_/   /_____/_/  |_/_/_____/_/ |_|

         ____________________________________________
        |  ________________________________________  |
        | |                                        | |
        | |  ProTracker Compatible MOD Player      | |
        | |  Written in Java - No Dependencies     | |
        | |________________________________________| |
        |____________________________________________|
```

[![Watch the demo video](https://img.youtube.com/vi/OUO8SXJbGDs/maxresdefault.jpg)](https://www.youtube.com/watch?v=OUO8SXJbGDs)

**Click the image above to watch the demo video**

![Screenshot](snapshot.png)

```
 _______________________________________________________________
|                                                               |
|   F E A T U R E S                                             |
|_______________________________________________________________|
```

```
  [X] MOD Playback ......... ProTracker (31-sample) & Soundtracker (15-sample)
  [X] Drag & Drop .......... Drop MOD files onto the window to play
  [X] 4-Channel Scopes ..... Real-time waveform per voice
  [X] Spectrum Analyzer .... Real FFT with Hann window
  [X] VU Meters ............ RMS-based dB with copper bar fx
  [X] Boing Ball ........... Animated Amiga-style with shadow
  [X] Low Latency .......... 512 samples buffer (~11.6ms)
  [X] 60 FPS Rendering ..... Double-buffered BufferStrategy
```

```
 _______________________________________________________________
|                                                               |
|   S U P P O R T E D   E F F E C T S                           |
|_______________________________________________________________|

  Cmd  Effect                    Cmd  Effect
  ---  ----------------------    ---  ----------------------
  0xy  Arpeggio                  Axy  Volume slide
  1xx  Portamento up             Bxx  Position jump
  2xx  Portamento down           Cxx  Set volume
  3xx  Tone portamento           Dxx  Pattern break
  4xy  Vibrato                   E6x  Pattern loop
  5xy  Porta + vol slide         E9x  Retrigger note
  6xy  Vibrato + vol slide       EEx  Pattern delay
  9xx  Sample offset             Fxx  Set speed/tempo
```

```
 _______________________________________________________________
|                                                               |
|   B U I L D                                                   |
|_______________________________________________________________|
```

```bash
# Compile all sources
javac -d build src/main/java/modplayer/**/*.java

# Create executable JAR
jar cfm ModPlayer.jar MANIFEST.MF -C build .
```

```
 _______________________________________________________________
|                                                               |
|   U S A G E                                                   |
|_______________________________________________________________|
```

```bash
# Launch with a MOD file
java -jar ModPlayer.jar [file.mod]

# Play one of the included MOD files
java -jar ModPlayer.jar mods/space_debris.mod

# Or double-click JAR and drag & drop files
```

```
  Arguments:
    file.mod        Optional MOD file to load on startup

  Controls:
    Mouse drag      Move window (borderless)
    File drop       Load and play MOD file
```

```
 _______________________________________________________________
|                                                               |
|   S A M P L E   M O D   F I L E S                             |
|_______________________________________________________________|

  The mods/ folder contains a selection of classic MOD files
  for testing. These are public domain tracker modules from
  the Amiga demoscene era.

  Try:  java -jar ModPlayer.jar mods/space_debris.mod
```

```
 _______________________________________________________________
|                                                               |
|   P R O J E C T   S T R U C T U R E                           |
|_______________________________________________________________|

  src/main/java/modplayer/
         |
         +-- core/    MOD player engine
         +-- ui/      GUI components
         +-- synth/   Synthesizer classes
         +-- tools/   Analysis tools
```

```
 _______________________________________________________________
|                                                               |
|   R E Q U I R E M E N T S                                     |
|_______________________________________________________________|

  - Java 11 or higher
  - No external dependencies
```

```
 _______________________________________________________________
|                                                               |
|   L I C E N S E                                               |
|_______________________________________________________________|

  MIT License - Do what you want with it!

         _____
        /     \        "Amiga Forever"
       | () () |
        \  ^  /
         |||||
         |||||
```
