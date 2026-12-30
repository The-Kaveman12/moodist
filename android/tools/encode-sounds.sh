#!/usr/bin/env bash
# Makes the smaller Opus copies in ../sounds from the web app's MP3s. Run it after adding or changing a sound.
# Needs ffmpeg with libopus.
set -euo pipefail
cd "$(dirname "$0")/.."
SOURCE=$(realpath ../public/sounds)
TARGET=$PWD/sounds
rm -rf "$TARGET"
export SOURCE TARGET
encode() {
  local out="$TARGET/${1%.mp3}.opus"
  mkdir -p "$(dirname "$out")"
  # Long packets wake the decoder less often, which saves battery.
  ffmpeg -v error -nostdin -y -i "$SOURCE/$1" -map 0:a -map_metadata -1 \
    -c:a libopus -b:a 64k -frame_duration 120 -f ogg "$out"
  # A few MP3s are smaller already, so the app packages those as they are.
  if [ "$(stat -c %s "$out")" -ge "$(stat -c %s "$SOURCE/$1")" ]; then rm "$out"; fi
}
export -f encode
# The alarm is played by the system, not by the app's own mixer.
(cd "$SOURCE" && find . -name '*.mp3' ! -path './binaural/*' ! -name alarm.mp3 -printf '%P\0') |
  xargs -0 -P "$(nproc)" -I{} bash -c 'encode "$1"' _ {}
echo "$(find "$TARGET" -name '*.opus' | wc -l) files, $(du -sh "$TARGET" | cut -f1)"
