#pragma once

#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

// Lifecycle & audio stream (SDL3 48 kHz stereo float + optional mono mic capture)
int pc_toggle_midi(void);
void pc_panic(void);
int pc_load_sample(const char* path, int impulse);
int pc_live_event(int scene);
void pc_take_command(const char* name, int op, int first, int last);
void pc_take_info(float* out);
void pc_init(const char* rec_dir);
void pc_shutdown(void);
int  pc_start_audio(void);
void pc_stop_audio(void);
int  pc_set_mic_enabled(int enabled);
void pc_set_master_mute(int muted);
void pc_trigger_jack_click(int plug_in);
void pc_set_record_dir(const char* rec_dir);

// Patch graph control (thread-safe; never blocks RT audio thread)
void pc_clear_patch(void);
int  pc_add_module(int type_ord, int req_id);
void pc_remove_module(int mod_id);
void pc_set_param(int mod_id, int param_idx, float value);
void pc_set_cv_atten(int mod_id, int param_idx, float value);
void pc_set_desk_channel_param(int ch, int param_idx, float value);
void pc_set_desk_master_param(int param_idx, float value);
int  pc_add_cable(int fm, int fp, int tm, int tp, int req_id);
void pc_remove_cable(int cable_id);
void pc_commit(void);

// Lock-free telemetry & diagnostics (matches Android NativeDsp flat float layout 1:1)
void pc_read_telemetry(float* out_buf, int max_floats);
void pc_read_diagnostics(int* out4);
// Offline/smoke DSP tick helper (used when SDL audio driver is dummy)
float pc_render_smoke_rms(int num_frames);
// List saved WAV takes in rec_dir, newline-separated, returning byte count written
int  pc_list_wav_takes(const char* rec_dir, char* out_buf, int max_bytes);

// Single-draw nearest-neighbor ARGB8888 Cartridge surface blitter over SDL_Renderer*
void pc_blit_argb(void* sdl_renderer, int slot, const int32_t* argb, int w, int h, float left, float top, int scale);
void pc_release_texture(void);
int  pc_save_bmp(void* sdl_renderer, const char* path);

#ifdef __cplusplus
}
#endif
