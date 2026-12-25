#pragma once

#include <jni.h>
#include <cstdint>

struct wl_display;
struct wl_surface;

namespace ime {
extern JavaVM* vm;
void composition(JNIEnv* env, bool active);
void focusLost(JNIEnv* env);
void commit(JNIEnv* env, const char* utf8);

bool startX11(uint32_t window);
void stopX11();
bool startWayland(wl_display* display, wl_surface* surface);
void stopWayland();
}
