#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
DESKTOP_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"
TARGET_DIR="${DESKTOP_DIR}/build/vlc-resources/linux-x64/vlc"

find_lib_path() {
  local soname="$1"
  local candidate
  candidate="$(ldconfig -p 2>/dev/null | awk -v name="$soname" '$1 == name {print $NF; exit}')"
  if [[ -n "$candidate" && -e "$candidate" ]]; then
    echo "$candidate"
    return 0
  fi
  for dir in /usr/lib /usr/lib64 /usr/lib/x86_64-linux-gnu; do
    if [[ -e "${dir}/${soname}" ]]; then
      echo "${dir}/${soname}"
      return 0
    fi
  done
  return 1
}

find_plugins_dir() {
  local candidate=""
  if command -v pacman >/dev/null 2>&1; then
    candidate="$(pacman -Ql vlc-plugins-base libvlc 2>/dev/null | awk '/\/vlc\/plugins\/$/ {print $2; exit}')"
  elif command -v dpkg >/dev/null 2>&1; then
    candidate="$(dpkg -L libvlc5 vlc-plugin-base 2>/dev/null | awk '/\/vlc\/plugins$/ {print $0; exit}')"
  fi
  if [[ -n "$candidate" && -d "$candidate" ]]; then
    echo "${candidate%/}"
    return 0
  fi
  for dir in /usr/lib/x86_64-linux-gnu/vlc/plugins /usr/lib64/vlc/plugins /usr/lib/vlc/plugins; do
    if [[ -d "$dir" ]]; then
      echo "$dir"
      return 0
    fi
  done
  return 1
}

LIBVLC_SO5="$(find_lib_path "libvlc.so.5")" || { echo "ERROR: libvlc.so.5 not found" >&2; exit 1; }
LIBVLCCORE_SO9="$(find_lib_path "libvlccore.so.9")" || { echo "ERROR: libvlccore.so.9 not found" >&2; exit 1; }
PLUGINS_SRC_DIR="$(find_plugins_dir)" || { echo "ERROR: VLC plugins folder not found" >&2; exit 1; }

rm -rf "$TARGET_DIR"
mkdir -p "$TARGET_DIR"

# JNA loads "vlc" -> libvlc.so on Linux, while ELF DT_NEEDED references libvlc.so.5 and libvlccore.so.9.
cp -L "$LIBVLC_SO5" "${TARGET_DIR}/libvlc.so.5"
cp -L "$LIBVLC_SO5" "${TARGET_DIR}/libvlc.so"
cp -L "$LIBVLCCORE_SO9" "${TARGET_DIR}/libvlccore.so.9"
cp -RL "$PLUGINS_SRC_DIR" "${TARGET_DIR}/plugins"
rm -f "${TARGET_DIR}/plugins/plugins.dat"

echo "=== prepare-vlc-linux ==="
echo "source_libvlc=${LIBVLC_SO5} (real=$(readlink -f "$LIBVLC_SO5"))"
echo "source_libvlccore=${LIBVLCCORE_SO9} (real=$(readlink -f "$LIBVLCCORE_SO9"))"
echo "source_plugins=${PLUGINS_SRC_DIR}"
echo "bundle_dir=${TARGET_DIR}"
echo "bundle_bytes=$(du -sb "$TARGET_DIR" | awk '{print $1}')"
