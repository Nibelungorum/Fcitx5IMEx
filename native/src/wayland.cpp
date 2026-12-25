#include "backend.hpp"
#include "text-input-v3.h"
#include <wayland-client.h>
#include <cstring>
#include <string>

namespace ime {
namespace {
wl_seat* seat;
wl_surface* target;
zwp_text_input_manager_v3* manager;
zwp_text_input_v3* input;
bool focused;
bool preedit;
std::string pending;

// GLFW dispatches the default Wayland queue on the game thread.
JNIEnv* currentEnv() {
    JNIEnv* env = nullptr;
    vm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_8);
    return env;
}

void global(void*, wl_registry* registry, uint32_t id, const char* name, uint32_t) {
    if (!seat && !std::strcmp(name, wl_seat_interface.name)) {
        seat = static_cast<wl_seat*>(wl_registry_bind(registry, id, &wl_seat_interface, 1));
    } else if (!manager && !std::strcmp(name, zwp_text_input_manager_v3_interface.name)) {
        manager = static_cast<zwp_text_input_manager_v3*>(
                wl_registry_bind(registry, id, &zwp_text_input_manager_v3_interface, 1));
    }
}

void removed(void*, wl_registry*, uint32_t) {}
const wl_registry_listener registryListener{global, removed};

void enter(void*, zwp_text_input_v3* ctx, wl_surface* surface) {
    if (surface != target) return;
    focused = true;
    zwp_text_input_v3_enable(ctx);
    zwp_text_input_v3_commit(ctx);
}

void leave(void*, zwp_text_input_v3*, wl_surface* surface) {
    if (surface != target) return;
    focused = false;
    pending.clear();
    preedit = false;
    if (auto* env = currentEnv()) focusLost(env);
}

void onPreedit(void*, zwp_text_input_v3*, const char* text, int32_t, int32_t) {
    preedit = text && *text;
}

void onCommit(void*, zwp_text_input_v3*, const char* text) {
    pending = text ? text : "";
}

void onDelete(void*, zwp_text_input_v3*, uint32_t, uint32_t) {}

void done(void*, zwp_text_input_v3*, uint32_t) {
    std::string text;
    text.swap(pending);
    bool active = preedit;
    preedit = false;
    auto* env = currentEnv();
    if (!focused || !env) return;
    if (!text.empty()) commit(env, text.c_str());
    if (!env->ExceptionCheck()) composition(env, active);
}

const zwp_text_input_v3_listener listener{enter, leave, onPreedit, onCommit, onDelete, done};
}

void stopWayland() {
    if (input) {
        if (focused) {
            zwp_text_input_v3_disable(input);
            zwp_text_input_v3_commit(input);
        }
        zwp_text_input_v3_destroy(input);
    }
    if (manager) zwp_text_input_manager_v3_destroy(manager);
    if (seat) wl_seat_destroy(seat);
    input = nullptr;
    manager = nullptr;
    seat = nullptr;
    target = nullptr;
    focused = preedit = false;
    pending.clear();
}

bool startWayland(wl_display* display, wl_surface* surface) {
    // Discover globals on a temporary queue without re-entering Minecraft's GLFW callbacks.
    auto* queue = wl_display_create_queue(display);
    if (!queue) return false;
    auto* registry = wl_display_get_registry(display);
    wl_proxy_set_queue(reinterpret_cast<wl_proxy*>(registry), queue);
    wl_registry_add_listener(registry, &registryListener, nullptr);
    int result = wl_display_roundtrip_queue(display, queue);
    wl_registry_destroy(registry);
    if (seat) wl_proxy_set_queue(reinterpret_cast<wl_proxy*>(seat), nullptr);
    if (manager) wl_proxy_set_queue(reinterpret_cast<wl_proxy*>(manager), nullptr);
    wl_event_queue_destroy(queue);
    if (result < 0 || !seat || !manager) {
        stopWayland();
        return false;
    }
    target = surface;
    input = zwp_text_input_manager_v3_get_text_input(manager, seat);
    zwp_text_input_v3_add_listener(input, &listener, nullptr);
    return true;
}
}
