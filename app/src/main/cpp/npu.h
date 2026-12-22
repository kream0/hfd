// Recite's encoder on the phone's NPU (a Snapdragon's Hexagon, through Qualcomm's QNN): Tarteel's
// tiny encoder compiled ahead of time for the phone's Hexagon (.github/workflows/npu.yml), run in
// place of whisper.cpp's own (whisper-encoder.patch: whisper_waraqa_init_state). Built only with
// QNN's headers (WARAQA_QNN, CMakeLists.txt); without them waraqa_npu_new says so.
#ifndef WARAQA_NPU_H
#define WARAQA_NPU_H

#include <stdbool.h>
#include <stddef.h>
#include <stdint.h>

typedef struct waraqa_npu waraqa_npu;

// Loads QNN's HTP backend from the app's libraries ([lib_dir], where the Hexagon's own part is
// read from too) and the compiled encoder at [binary]. NULL on failure, with why in [err].
waraqa_npu *waraqa_npu_new(const char *binary, const char *lib_dir, char *err, size_t err_cap);

void waraqa_npu_free(waraqa_npu *n);

// whisper_waraqa_encoder_callback: the encoder's output for a log-mel input, on the NPU.
bool waraqa_npu_encode(const float *mel, int n_mel, int n_frames, float *out, int n_ctx, int n_state, void *user);

// The last encoding's time on the NPU (µs), and its QNN error if it failed (0 if not).
int64_t waraqa_npu_last_us(const waraqa_npu *n);
uint64_t waraqa_npu_last_error(const waraqa_npu *n);

// The NPU (its Hexagon, SoC, VTCM), what the binary was compiled for, and the graph's input and output.
const char *waraqa_npu_info(const waraqa_npu *n);

// The NPU's encoder output against the CPU's for the same audio (both n_ctx rows of n_state), for
// the diagnostics: their cosine (and the NPU's read transposed), sizes, and NaN / infinite / zero values.
void waraqa_npu_compare(const float *cpu, const float *npu, int n_ctx, int n_state, char *out, size_t cap);

#endif
