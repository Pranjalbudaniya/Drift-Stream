#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
OUT_DIR="$SCRIPT_DIR/media"
mkdir -p "$OUT_DIR"

generate_clip() {
    local name="$1"
    local width="$2"
    local height="$3"
    local out_file="$OUT_DIR/$name"
    local third=$((width / 3))
    local right_w=$((width - 2 * third))
    local box_size=$((height / 15))
    local box_y=$((height - box_size - 24))

    ffmpeg -y -hide_banner -loglevel error \
        -f lavfi -i "color=c=red:s=${third}x${height}:r=30:d=10" \
        -f lavfi -i "color=c=lime:s=${third}x${height}:r=30:d=10" \
        -f lavfi -i "color=c=blue:s=${right_w}x${height}:r=30:d=10" \
        -f lavfi -i "color=c=white:s=${box_size}x${box_size}:r=30:d=10" \
        -f lavfi -i "sine=frequency=440:sample_rate=44100:duration=10" \
        -filter_complex "[0:v][1:v][2:v]hstack=inputs=3[bars];[bars][3:v]overlay=x='mod(n*8,W-${box_size})':y=${box_y}:shortest=1[v]" \
        -map "[v]" -map 4:a \
        -c:v libx264 -preset medium -crf 28 -pix_fmt yuv420p -r 30 \
        -c:a aac -ac 2 -b:a 96k -t 10 -movflags +faststart \
        "$out_file"
}

generate_clip "pcs1-720p30.mp4" 1280 720
generate_clip "pcs1-1080p30.mp4" 1920 1080
ffmpeg -y -hide_banner -loglevel error \
    -i "$OUT_DIR/pcs1-1080p30.mp4" \
    -c copy \
    "$OUT_DIR/pcs2-tailindex-1080p30.mp4"

ls -lh "$OUT_DIR"
for clip in "$OUT_DIR/pcs1-720p30.mp4" "$OUT_DIR/pcs1-1080p30.mp4" "$OUT_DIR/pcs2-tailindex-1080p30.mp4"; do
    echo "=== ffprobe: $(basename "$clip") ==="
    ffprobe -v error -select_streams v:0 \
        -count_frames \
        -show_entries stream=codec_name,width,height,r_frame_rate,nb_read_frames,duration \
        -show_entries format=size,duration \
        -of default=noprint_wrappers=1 \
        "$clip"
done
