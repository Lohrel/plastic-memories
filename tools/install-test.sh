#!/usr/bin/env bash
# Installs the play jar the last bundledJar build made (build/libs/plastic_memories-b<N>.jar) into a Prism
# instance, backs up what was there as <store>/builds/<its build>.jar, and logs it in <store>/builds/INSTALLED.md.
#
#   tools/install-test.sh "what this build brings, in plain words"
#
# INSTANCE overrides the target (default "PlasticMemories test"); ALLOW_DEV=1 allows a -dev build
# (one built with uncommitted changes). Voice files are copied from <store>/voice-models/voice only into an
# instance that has none yet, so a model swapped in by hand is never overwritten.
# <store> is ~/Projects/plastic-memories/store unless PM_STORE says otherwise.
set -euo pipefail

summary="${1:?usage: tools/install-test.sh \"what this build brings\"}"
# One table row: a "|" would split the cell, a newline would end the row.
summary="${summary//|/\\|}"
summary="${summary//$'\n'/ }"
instance_name="${INSTANCE:-PlasticMemories test}"
instance="$HOME/.local/share/PrismLauncher/instances/$instance_name/minecraft"
store="${PM_STORE:-$HOME/Projects/plastic-memories/store}"
backups="$store/builds"
voice="$store/voice-models/voice"
log="$backups/INSTALLED.md"
repo="$(cd "$(dirname "$0")/.." && pwd)"

# The bracket keeps grep from matching its own command line.
if ps -eo args | grep -q "[j]ava-runtime-delta/bin/java"; then
    echo "Minecraft is running; close it first." >&2
    exit 1
fi
[ -d "$instance/mods" ] || { echo "No mods folder at $instance" >&2; exit 1; }

# Exactly the jar the last build made: the newest file in libs/ may be another branch's.
latest="$repo/build/libs/latest-play-jar.txt"
[ -f "$latest" ] || { echo "No play jar: run ./gradlew bundledJar -PdecisionModelBundle=... first" >&2; exit 1; }
jar="$repo/build/libs/$(head -1 "$latest")"
[ -f "$jar" ] || { echo "$jar is missing; build again" >&2; exit 1; }
name="$(basename "$jar" .jar)"
name="${name#plastic_memories-}"
if [[ "$name" == *-dev && "${ALLOW_DEV:-}" != 1 ]]; then
    echo "$name was built with uncommitted changes; commit and rebuild, or set ALLOW_DEV=1." >&2
    exit 1
fi
commit="$(unzip -p "$jar" plastic_memories_build.properties 2>/dev/null | sed -n 's/^commit=//p' || true)"

build_of() {
    local found
    found="$(unzip -p "$1" plastic_memories_build.properties 2>/dev/null | sed -n 's/^name=//p' || true)"
    echo "${found:-unnamed-$(sha256sum "$1" | cut -c1-8)}"
}

mkdir -p "$backups"
shopt -s nullglob
for old in "$instance"/mods/plastic_memories*.jar; do
    dest="$backups/$(build_of "$old").jar"
    # Build numbers repeat across branches, and -dev builds share one name: never let a different jar
    # be skipped as "already backed up".
    if [ -e "$dest" ] && ! cmp -s "$old" "$dest"; then
        dest="${dest%.jar}-$(sha256sum "$old" | cut -c1-8).jar"
    fi
    [ -e "$dest" ] || cp "$old" "$dest"
    cmp -s "$old" "$dest" || { echo "Backup of $old did not verify; nothing removed." >&2; exit 1; }
    rm "$old"
    echo "Backed up $(basename "$old") -> $dest"
done
cp "$jar" "$instance/mods/"
# Voice files are copied once, into an instance that has none: a model swapped in by hand stays.
instance_voice="$instance/config/plastic_memories/voice"
if [ -d "$voice" ] && [ ! -d "$instance_voice/speech-to-text" ]; then
    mkdir -p "$instance_voice"
    cp -rn "$voice/." "$instance_voice/"
    echo "Voice files copied into the instance (it had none)."
fi

if [ ! -f "$log" ]; then
    printf '# Plastic Memories installs\n\n| Build | Installed | Instance | What it brings |\n| --- | --- | --- | --- |\n' > "$log"
fi
printf '| %s | %s | %s | %s |\n' "$name${commit:+ ($commit)}" "$(date '+%Y-%m-%d %H:%M')" "$instance_name" "$summary" >> "$log"
echo "Installed $name into $instance_name."
