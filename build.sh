#!/bin/bash
# Script de compilation et exécution du synthétiseur Hero Quest

set -e

SRC_DIR="src/main/java"
OUT_DIR="build"

echo "╔═══════════════════════════════════════════════════════╗"
echo "║     Hero Quest Synthesizer & MOD Player - Build       ║"
echo "╚═══════════════════════════════════════════════════════╝"
echo

# Créer le répertoire de build
mkdir -p "$OUT_DIR"

# Compiler
echo "📦 Compilation..."
javac -d "$OUT_DIR" "$SRC_DIR"/heroquest/*.java

if [ $? -eq 0 ]; then
    echo "✓ Compilation réussie!"
    echo

    case "$1" in
        run)
            echo "🎵 Lancement du synthétiseur (version synthétique)..."
            echo
            java -cp "$OUT_DIR" heroquest.HeroQuestSynth
            ;;

        play)
            MOD_FILE="${2:-heroquest_original.mod}"
            echo "🎵 Lecture du fichier MOD: $MOD_FILE"
            echo
            java -cp "$OUT_DIR" heroquest.ModPlayer "$MOD_FILE"
            ;;

        export)
            echo "💾 Export WAV (synthétiseur)..."
            java -cp "$OUT_DIR" heroquest.HeroQuestSynth --export "${2:-heroquest_synth.wav}" "${3:-180}"
            ;;

        export-mod)
            MOD_FILE="${2:-heroquest_original.mod}"
            WAV_FILE="${3:-heroquest_mod.wav}"
            DURATION="${4:-300}"
            echo "💾 Export du MOD vers WAV..."
            java -cp "$OUT_DIR" heroquest.ModPlayer "$MOD_FILE" --export "$WAV_FILE" "$DURATION"
            ;;

        analyze)
            MOD_FILE="${2:-heroquest_original.mod}"
            echo "🔍 Analyse du fichier MOD: $MOD_FILE"
            echo
            java -cp "$OUT_DIR" heroquest.ModAnalyzer "$MOD_FILE" "${3:---stats}"
            ;;

        pattern)
            MOD_FILE="${2:-heroquest_original.mod}"
            PATTERN_NUM="${3:-0}"
            echo "🎼 Affichage du pattern $PATTERN_NUM"
            echo
            java -cp "$OUT_DIR" heroquest.ModAnalyzer "$MOD_FILE" "$PATTERN_NUM"
            ;;

        *)
            echo "Usage:"
            echo "  ./build.sh                    - Compiler uniquement"
            echo
            echo "  SYNTHÉTISEUR (reconstruction Java):"
            echo "  ./build.sh run                - Lancer le synthétiseur interactif"
            echo "  ./build.sh export [wav] [sec] - Exporter en WAV"
            echo
            echo "  LECTEUR MOD (fichier original):"
            echo "  ./build.sh play [mod]         - Jouer un fichier MOD"
            echo "  ./build.sh export-mod [mod] [wav] [sec]"
            echo "                                - Exporter MOD vers WAV"
            echo
            echo "  ANALYSE:"
            echo "  ./build.sh analyze [mod]      - Analyser un fichier MOD"
            echo "  ./build.sh pattern [mod] [n]  - Afficher le pattern n"
            echo
            echo "Exemples:"
            echo "  ./build.sh play heroquest_original.mod"
            echo "  ./build.sh export-mod heroquest_original.mod output.wav 300"
            echo "  ./build.sh analyze heroquest_original.mod"
            echo "  ./build.sh pattern heroquest_original.mod 3"
            ;;
    esac
else
    echo "✗ Erreur de compilation!"
    exit 1
fi
