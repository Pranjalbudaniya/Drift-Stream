#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
DESKTOP_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"

VLC_VERSION="3.0.24"
VLC_ZIP_NAME="vlc-${VLC_VERSION}-win64.zip"
VLC_BASE_URL="https://download.videolan.org/pub/videolan/vlc/${VLC_VERSION}/win64"
VLC_ZIP_URL="${VLC_BASE_URL}/${VLC_ZIP_NAME}"
VLC_SHA_URL="${VLC_ZIP_URL}.sha256"

CACHE_DIR="${DESKTOP_DIR}/build/vlc-cache/win64"
UNPACK_DIR="${CACHE_DIR}/unpacked"
TARGET_DIR="${DESKTOP_DIR}/build/vlc-resources/windows-x64/vlc"
TRIM_FILE="${SCRIPT_DIR}/vlc-windows-plugin-trim.txt"

pick_unpack_tool() {
  if command -v unzip >/dev/null 2>&1; then
    echo "unzip"
  elif command -v bsdtar >/dev/null 2>&1; then
    echo "bsdtar"
  elif command -v python3 >/dev/null 2>&1; then
    echo "python3"
  elif command -v powershell.exe >/dev/null 2>&1; then
    echo "powershell"
  else
    echo "ERROR: No unpack tool found (tried unzip, bsdtar, python3, powershell.exe)" >&2
    exit 1
  fi
}

unpack_zip() {
  local tool="$1"
  local zip_path="$2"
  local dest_dir="$3"
  case "$tool" in
    unzip)
      unzip -q "$zip_path" -d "$dest_dir"
      ;;
    bsdtar)
      bsdtar -xf "$zip_path" -C "$dest_dir"
      ;;
    python3)
      python3 -m zipfile -e "$zip_path" "$dest_dir"
      ;;
    powershell)
      local win_zip win_dest
      if command -v cygpath >/dev/null 2>&1; then
        win_zip="$(cygpath -w "$zip_path")"
        win_dest="$(cygpath -w "$dest_dir")"
      else
        win_zip="$zip_path"
        win_dest="$dest_dir"
      fi
      powershell.exe -NoProfile -Command "Expand-Archive -LiteralPath '$win_zip' -DestinationPath '$win_dest' -Force"
      ;;
  esac
}

list_zip_head() {
  local tool="$1"
  local zip_path="$2"
  case "$tool" in
    unzip)
      unzip -l "$zip_path" | awk 'NR <= 40 { print }'
      ;;
    bsdtar)
      bsdtar -tf "$zip_path" | awk 'NR <= 40 { print }'
      ;;
    python3)
      python3 -m zipfile -l "$zip_path" | awk 'NR <= 40 { print }'
      ;;
    powershell)
      ZIP_PATH="$zip_path" python3 -c "import os, zipfile; z=zipfile.ZipFile(os.environ['ZIP_PATH']); print('\n'.join(z.namelist()[:40]))" 2>/dev/null || echo "archive listing unavailable"
      ;;
  esac
}

dir_bytes() {
  du -sb "$1" | awk '{print $1}'
}

echo "=== prepare-vlc-windows (${VLC_VERSION}) ==="
command -v curl >/dev/null 2>&1 || { echo "ERROR: curl missing" >&2; exit 1; }
command -v sha256sum >/dev/null 2>&1 || { echo "ERROR: sha256sum missing" >&2; exit 1; }
UNPACK_TOOL="$(pick_unpack_tool)"
echo "unpack_tool=$UNPACK_TOOL"

mkdir -p "$CACHE_DIR"
curl --connect-timeout 30 --retry 3 -fL -sS "$VLC_SHA_URL" -o "${CACHE_DIR}/${VLC_ZIP_NAME}.sha256"

NEED_DOWNLOAD=1
if [[ -f "${CACHE_DIR}/${VLC_ZIP_NAME}" ]]; then
  if (cd "$CACHE_DIR" && sha256sum -c "${VLC_ZIP_NAME}.sha256" >/dev/null 2>&1); then
    NEED_DOWNLOAD=0
    echo "cached_zip_verified=true"
  else
    rm -f "${CACHE_DIR}/${VLC_ZIP_NAME}"
  fi
fi

if [[ "$NEED_DOWNLOAD" -eq 1 ]]; then
  echo "downloading=$VLC_ZIP_URL"
  curl --connect-timeout 30 --retry 3 -fL -sS "$VLC_ZIP_URL" -o "${CACHE_DIR}/${VLC_ZIP_NAME}"
fi

(cd "$CACHE_DIR" && sha256sum -c "${VLC_ZIP_NAME}.sha256")

echo "--- zip top-level layout (first 40 entries) ---"
list_zip_head "$UNPACK_TOOL" "${CACHE_DIR}/${VLC_ZIP_NAME}"

rm -rf "$UNPACK_DIR" "$TARGET_DIR"
mkdir -p "$UNPACK_DIR" "$TARGET_DIR"
unpack_zip "$UNPACK_TOOL" "${CACHE_DIR}/${VLC_ZIP_NAME}" "$UNPACK_DIR"

SRC_VLC_DIR="${UNPACK_DIR}/vlc-${VLC_VERSION}"
if [[ ! -d "$SRC_VLC_DIR" ]]; then
  echo "ERROR: Expected directory not found inside archive: $SRC_VLC_DIR" >&2
  exit 1
fi

ZIP_BYTES="$(wc -c < "${CACHE_DIR}/${VLC_ZIP_NAME}" | tr -d ' ')"
UNPACKED_BYTES="$(dir_bytes "$SRC_VLC_DIR")"

echo "--- pre-trim plugin folder bytes (du -sb) ---"
du -sb "$SRC_VLC_DIR"/plugins/* | sort -nr

cp "${SRC_VLC_DIR}/libvlc.dll" "${TARGET_DIR}/"
cp "${SRC_VLC_DIR}/libvlccore.dll" "${TARGET_DIR}/"
for txt in COPYING.txt AUTHORS.txt THANKS.txt README.txt NEWS.txt; do
  if [[ -f "${SRC_VLC_DIR}/${txt}" ]]; then
    cp "${SRC_VLC_DIR}/${txt}" "${TARGET_DIR}/"
  fi
done
cp -R "${SRC_VLC_DIR}/plugins" "${TARGET_DIR}/plugins"
rm -f "${TARGET_DIR}/plugins/plugins.dat"

PRE_TRIM_BUNDLE_BYTES="$(dir_bytes "$TARGET_DIR")"

while IFS= read -r raw_line || [[ -n "$raw_line" ]]; do
  rule="${raw_line%%#*}"
  rule="$(echo "$rule" | xargs)"
  [[ -z "$rule" ]] && continue
  rm -rf "${TARGET_DIR}/plugins/${rule}"
done < "$TRIM_FILE"

POST_TRIM_BUNDLE_BYTES="$(dir_bytes "$TARGET_DIR")"
POST_TRIM_PLUGINS_BYTES="$(dir_bytes "${TARGET_DIR}/plugins")"

echo "--- Windows size summary (bytes) ---"
echo "vlc_version=${VLC_VERSION}"
echo "zip_bytes=${ZIP_BYTES}"
echo "unpacked_bytes=${UNPACKED_BYTES}"
echo "bundle_before_trim_bytes=${PRE_TRIM_BUNDLE_BYTES}"
echo "bundle_after_trim_bytes=${POST_TRIM_BUNDLE_BYTES}"
echo "plugins_after_trim_bytes=${POST_TRIM_PLUGINS_BYTES}"
echo "vlc_cache_gen_present=$([[ -f "${SRC_VLC_DIR}/vlc-cache-gen.exe" ]] && echo true || echo false)"
echo "bundle_dir=${TARGET_DIR}"
