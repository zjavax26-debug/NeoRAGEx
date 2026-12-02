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

make -C "$MAME_SOURCE_DIR" \
  SUBTARGET=neogeox \
  SOURCES="$MAME_SOURCES" \
  SDL_INSTALL_ROOT="$SDL_INSTALL_ROOT" \
  REGENIE=1 \
  android-arm64 \
  "-j$BUILD_JOBS"

NATIVE_LIB_DIR="$MAME_SOURCE_DIR/android-project/app/src/main/libs/arm64-v8a"
for library in libmain.so libSDL2.so libc++_shared.so; do
  if [[ ! -s "$NATIVE_LIB_DIR/$library" ]]; then
    echo "Expected native library was not produced: $NATIVE_LIB_DIR/$library" >&2
    exit 1
  fi
done

mkdir -p native-libs/arm64-v8a
cp "$NATIVE_LIB_DIR/libmain.so" native-libs/arm64-v8a/
cp "$NATIVE_LIB_DIR/libSDL2.so" native-libs/arm64-v8a/
cp "$NATIVE_LIB_DIR/libc++_shared.so" native-libs/arm64-v8a/

cat > native-libs/BUILD-INFO.txt <<EOF
MAME version: 0.289 (tag mame0289)
SDL version: 2.26.3
Android ABI: arm64-v8a
Minimum Android API target for SDL: 26
Driver source selection: $MAME_SOURCES
Build profile: Release
EOF

echo "Native Neo Geo libraries prepared:"
ls -lh native-libs/arm64-v8a
