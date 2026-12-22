#!/bin/bash
# The recogniser on Android's own ARM system files: try.sh <work folder> <api: 24, 29, 30, 31> <qemu cpu> [features folder, first, last]
# (README.md). 24 is 32-bit, the others 64-bit. "session ok" then "DONE" is a pass.
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd); work=$(realpath -m "$1"); api=$2; cpu=$3; feats=$(realpath -m "${4:-/nowhere}"); first=${5:-0}; last=${6:-0}
mkdir -p "$work"; cd "$work"
ndk=$ANDROID_NDK/toolchains/llvm/prebuilt/linux-x86_64/bin
google=https://dl.google.com/android/repository/sys-img
case $api in
  24) image=$google/android/armeabi-v7a-24_r07.zip abi=armeabi-v7a cc=armv7a-linux-androideabi24-clang qemu=qemu-arm-static lib=lib linker=linker ;;
  29) image=$google/google_apis/arm64-v8a-29_r13.zip ;;
  30) image=$google/google_apis/arm64-v8a-30_r16.zip ;;
  31) image=$google/google_apis/arm64-v8a-31_r11.zip ;;
esac
: "${abi:=arm64-v8a}" "${cc:=aarch64-linux-android26-clang}" "${qemu:=qemu-aarch64-static}" "${lib:=lib64}" "${linker:=linker64}"
ort=1.28.0  # as gradle/libs.versions.toml
[ -d ort ] || { curl -sSfL -o ort.aar "https://maven-central.storage-download.googleapis.com/maven2/com/microsoft/onnxruntime/onnxruntime-android/$ort/onnxruntime-android-$ort.aar"; unzip -qo ort.aar -d ort; }
[ -f model.onnx ] || curl -sSfL -o model.onnx https://github.com/kream0/waraqa/releases/download/speech-model/quran-fastconformer-ctc-ar-int8.onnx
root=$work/root$api; sys=$work/sys$api.ext4
if [ ! -f "$sys" ]; then
  curl -sSfL -o "img$api.zip" "$image"; unzip -qo "img$api.zip" '*/system.img' -d "x$api"
  if [ "$api" = 24 ]; then ln -f "x$api/$abi/system.img" "$sys"; else python3 -I "$here/lp.py" "x$api/$abi/system.img" "$sys"; fi
fi
mkdir -p "$root/system/bin" "$root/system/$lib" "$root/data"
take() { debugfs -R "dump $1 $2" "$sys" 2>/dev/null; }
if [ "$api" = 24 ]; then at="" boot=""; else at=/system boot=/bootstrap; fi  # Android 10+: the linker and libc are in an APEX, a copy in "bootstrap"
take "$at/bin$boot/$linker" "$root/system/bin/$linker"; chmod +x "$root/system/bin/$linker"
for l in libc libm libdl; do take "$at/$lib$boot/$l.so" "$root/system/$lib/$l.so"; done
for l in liblog libc++; do take "$at/$lib/$l.so" "$root/system/$lib/$l.so"; done
echo 'int none;' > stub.c; "$ndk/$cc" -shared -Wl,-soname,libandroid.so -o "$root/system/$lib/libandroid.so" stub.c  # (asked for, nothing of it used)
cp "ort/jni/$abi/libonnxruntime.so" "$root/system/$lib/"; ln -f model.onnx "$root/data/model.onnx"
"$ndk/$cc" -w -O2 -Iort/headers -o "$root/data/read" "$here/read.c" -L"ort/jni/$abi" -lonnxruntime -Wl,--allow-shlib-undefined
"$qemu" -L "$root" -E "LD_LIBRARY_PATH=/system/$lib" -cpu "$cpu" "$root/data/read" "$root/data/model.onnx" "$feats" "$first" "$last" 2>&1 | grep -v "^WARNING: linker"
