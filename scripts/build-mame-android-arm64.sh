#!/usr/bin/env bash
set -euo pipefail

: "${ANDROID_NDK_HOME:?ANDROID_NDK_HOME must point to the Android NDK}"
: "${SDL_INSTALL_ROOT:?SDL_INSTALL_ROOT must point to the SDL2 Android install}"
: "${MAME_SOURCE_DIR:=mame-source}"
: "${BUILD_JOBS:=2}"

if [[ ! -f "$MAME_SOURCE_DIR/makefile" ]]; then
  echo "MAME source tree not found at: $MAME_SOURCE_DIR" >&2
  exit 1
fi

# MAME 0.289's Android make target expects SDL2 and builds libmain.so.
# Keep the target list explicit so unrelated SNK systems are not included.
MAME_SOURCES="src/mame/snk/neogeo.cpp,src/mame/snk/neogeo_v.cpp,src/mame/snk/neogeo_spr.cpp,src/mame/snk/ng_memcard.cpp"

# SDLActivity locates SDL_main with dlsym(), so the definition in MAME's
# SDL entry-point translation unit must be present in the ELF dynamic symbol
# table. MAME's Android trampoline already references this function, but that
# reference alone does not guarantee default symbol visibility.
python3 - "$MAME_SOURCE_DIR/src/osd/sdl/sdlmain.cpp" <<'PY'
from pathlib import Path
import sys

source = Path(sys.argv[1])
text = source.read_text()
needle = "int main(int argc, char** argv)"
replacement = (
    '#if defined(SDLMAME_ANDROID)\n'
    '__attribute__((visibility("default")))\n'
    '#endif\n'
    + needle
)
if replacement in text:
    print("SDL_main default-visibility annotation is already present.")
elif text.count(needle) == 1:
    source.write_text(text.replace(needle, replacement, 1))
    print("Enabled default visibility for MAME's SDL entry point.")
else:
    raise SystemExit(
        f"Expected exactly one SDL main definition in {source}; "
        f"found {text.count(needle)}"
    )
PY

make -C "$MAME_SOURCE_DIR" \
  SUBTARGET=neogeox \
  SOURCES="$MAME_SOURCES" \
  SDL_INSTALL_ROOT="$SDL_INSTALL_ROOT" \
  REGENIE=1 \
  android-arm64 \
  "-j$BUILD_JOBS"

NATIVE_LIB_DIR="$MAME_SOURCE_DIR/android-project/app/src/main/libs/arm64-v8a"
LLVM_BIN="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin"
STRIP_TOOL="$LLVM_BIN/llvm-strip"
READELF_TOOL="$LLVM_BIN/llvm-readelf"

if [[ ! -x "$STRIP_TOOL" || ! -x "$READELF_TOOL" ]]; then
  echo "NDK llvm-strip/llvm-readelf tools were not found." >&2
  exit 1
fi

# Confirm the entry point is dynamically visible before stripping.
if ! "$READELF_TOOL" --dyn-syms --wide "$NATIVE_LIB_DIR/libmain.so" | grep -Eq '[[:space:]]SDL_main
  if [[ ! -s "$NATIVE_LIB_DIR/$library" ]]; then
    echo "Expected native library was not produced: $NATIVE_LIB_DIR/$library" >&2
    exit 1
  fi
  echo "Before strip: $(du -h "$NATIVE_LIB_DIR/$library" | cut -f1) $library"
  "$STRIP_TOOL" --strip-unneeded "$NATIVE_LIB_DIR/$library"
  if "$READELF_TOOL" -S "$NATIVE_LIB_DIR/$library" | grep -q '\.debug_'; then
    echo "Debug sections remain after stripping: $library" >&2
    exit 1
  fi
  echo "After strip:  $(du -h "$NATIVE_LIB_DIR/$library" | cut -f1) $library"
done

# SDLActivity resolves this exported C entry point at runtime using dlsym.
if ! "$READELF_TOOL" --dyn-syms --wide "$NATIVE_LIB_DIR/libmain.so" | grep -Eq '[[:space:]]SDL_main$'; then
  echo "SDL_main is not exported from libmain.so after stripping." >&2
  exit 1
fi

mkdir -p native-libs/arm64-v8a
cp "$NATIVE_LIB_DIR/libmain.so" native-libs/arm64-v8a/
cp "$NATIVE_LIB_DIR/libSDL2.so" native-libs/arm64-v8a/
cp "$NATIVE_LIB_DIR/libc++_shared.so" native-libs/arm64-v8a/

cat > native-libs/BUILD-INFO.txt <<EOF
MAME version: 0.289 (tag mame0289)
SDL version: 2.26.3
SDL Android looper fix: upstream SDL commit 558630d59c2db73ac7c0c0cae000e4bee6ef42cf
Native symbol handling: SDL_main default visibility; llvm-strip --strip-unneeded; dynamic export verified
Android ABI: arm64-v8a
Minimum Android API target for SDL: 26
Driver source selection: $MAME_SOURCES
Build profile: Release
EOF

echo "Native Neo Geo libraries prepared:"
ls -lh native-libs/arm64-v8a
; then
  echo "SDL_main is missing from libmain.so's dynamic symbol table before stripping." >&2
  "$READELF_TOOL" --syms --wide "$NATIVE_LIB_DIR/libmain.so" | grep -E 'SDL_main|main
  if [[ ! -s "$NATIVE_LIB_DIR/$library" ]]; then
    echo "Expected native library was not produced: $NATIVE_LIB_DIR/$library" >&2
    exit 1
  fi
  echo "Before strip: $(du -h "$NATIVE_LIB_DIR/$library" | cut -f1) $library"
  "$STRIP_TOOL" --strip-unneeded "$NATIVE_LIB_DIR/$library"
  if "$READELF_TOOL" -S "$NATIVE_LIB_DIR/$library" | grep -q '\.debug_'; then
    echo "Debug sections remain after stripping: $library" >&2
    exit 1
  fi
  echo "After strip:  $(du -h "$NATIVE_LIB_DIR/$library" | cut -f1) $library"
done

# SDLActivity resolves this exported C entry point at runtime using dlsym.
if ! "$READELF_TOOL" --dyn-syms --wide "$NATIVE_LIB_DIR/libmain.so" | grep -Eq '[[:space:]]SDL_main$'; then
  echo "SDL_main is not exported from libmain.so after stripping." >&2
  exit 1
fi

mkdir -p native-libs/arm64-v8a
cp "$NATIVE_LIB_DIR/libmain.so" native-libs/arm64-v8a/
cp "$NATIVE_LIB_DIR/libSDL2.so" native-libs/arm64-v8a/
cp "$NATIVE_LIB_DIR/libc++_shared.so" native-libs/arm64-v8a/

cat > native-libs/BUILD-INFO.txt <<EOF
MAME version: 0.289 (tag mame0289)
SDL version: 2.26.3
SDL Android looper fix: upstream SDL commit 558630d59c2db73ac7c0c0cae000e4bee6ef42cf
Native symbol handling: llvm-strip --strip-unneeded; SDL_main export verified
Android ABI: arm64-v8a
Minimum Android API target for SDL: 26
Driver source selection: $MAME_SOURCES
Build profile: Release
EOF

echo "Native Neo Geo libraries prepared:"
ls -lh native-libs/arm64-v8a
 || true
  exit 1
fi

for library in libmain.so libSDL2.so libc++_shared.so; do
  if [[ ! -s "$NATIVE_LIB_DIR/$library" ]]; then
    echo "Expected native library was not produced: $NATIVE_LIB_DIR/$library" >&2
    exit 1
  fi
  echo "Before strip: $(du -h "$NATIVE_LIB_DIR/$library" | cut -f1) $library"
  "$STRIP_TOOL" --strip-unneeded "$NATIVE_LIB_DIR/$library"
  if "$READELF_TOOL" -S "$NATIVE_LIB_DIR/$library" | grep -q '\.debug_'; then
    echo "Debug sections remain after stripping: $library" >&2
    exit 1
  fi
  echo "After strip:  $(du -h "$NATIVE_LIB_DIR/$library" | cut -f1) $library"
done

# SDLActivity resolves this exported C entry point at runtime using dlsym.
if ! "$READELF_TOOL" --dyn-syms --wide "$NATIVE_LIB_DIR/libmain.so" | grep -Eq '[[:space:]]SDL_main$'; then
  echo "SDL_main is not exported from libmain.so after stripping." >&2
  exit 1
fi

mkdir -p native-libs/arm64-v8a
cp "$NATIVE_LIB_DIR/libmain.so" native-libs/arm64-v8a/
cp "$NATIVE_LIB_DIR/libSDL2.so" native-libs/arm64-v8a/
cp "$NATIVE_LIB_DIR/libc++_shared.so" native-libs/arm64-v8a/

cat > native-libs/BUILD-INFO.txt <<EOF
MAME version: 0.289 (tag mame0289)
SDL version: 2.26.3
SDL Android looper fix: upstream SDL commit 558630d59c2db73ac7c0c0cae000e4bee6ef42cf
Native symbol handling: llvm-strip --strip-unneeded; SDL_main export verified
Android ABI: arm64-v8a
Minimum Android API target for SDL: 26
Driver source selection: $MAME_SOURCES
Build profile: Release
EOF

echo "Native Neo Geo libraries prepared:"
ls -lh native-libs/arm64-v8a
