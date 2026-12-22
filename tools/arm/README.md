# The recogniser on a real ARM Android, without a phone

Google's emulator images for Android 11 and 12 translate ARM code, and that translation crashes in ONNX
Runtime (a null pointer 0.2 s after it loads). To tell such a crash from the app's, `try.sh` runs the
app's own `libonnxruntime.so` and speech model on Android's own ARM system files (its linker, libc and
libm, out of Google's ARM images), under `qemu-user` with a phone's kind of processor:

    ANDROID_NDK=<ndk 27> tools/arm/try.sh <work folder> 30 cortex-a53      # Android 11, 64-bit
    ANDROID_NDK=<ndk 27> tools/arm/try.sh <work folder> 24 cortex-a15      # 32-bit (Android 7: the last 32-bit ARM image)

It needs `qemu-user-static`, `debugfs` and 5 GB. Give clips to read as features files (`read.c` says how).
