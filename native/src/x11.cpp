#include "backend.hpp"
#include <xcb/xcb.h>
#include <poll.h>
#include <sys/eventfd.h>
#include <unistd.h>
#include <cerrno>
#include <cstdlib>
#include <cstring>
#include <initializer_list>
#include <system_error>
#include <thread>

namespace ime {
namespace {
std::thread worker;
int wake = -1;

bool candidate(xcb_connection_t* conn, uint32_t id, xcb_atom_t netName) {
    constexpr char title[] = "Fcitx5 Input Window";
    for (auto atom : {netName, xcb_atom_t(XCB_ATOM_WM_NAME)}) {
        if (!atom) continue;
        auto cookie = xcb_get_property(conn, false, id, atom, XCB_ATOM_ANY, 0, 64);
        auto* reply = xcb_get_property_reply(conn, cookie, nullptr);
        if (!reply) continue;
        bool match = xcb_get_property_value_length(reply) == sizeof(title) - 1 &&
                     std::memcmp(xcb_get_property_value(reply), title, sizeof(title) - 1) == 0;
        std::free(reply);
        if (match) return true;
    }
    return false;
}

void observe(JNIEnv* env, xcb_connection_t* conn, uint32_t root, uint32_t game) {
    uint32_t mask = XCB_EVENT_MASK_SUBSTRUCTURE_NOTIFY;
    xcb_change_window_attributes(conn, root, XCB_CW_EVENT_MASK, &mask);
    mask = XCB_EVENT_MASK_FOCUS_CHANGE;
    xcb_change_window_attributes(conn, game, XCB_CW_EVENT_MASK, &mask);
    auto* atom = xcb_intern_atom_reply(conn, xcb_intern_atom(conn, false, 12, "_NET_WM_NAME"), nullptr);
    if (!atom) return;
    const auto name = atom->atom;
    std::free(atom);
    auto* focus = xcb_get_input_focus_reply(conn, xcb_get_input_focus(conn), nullptr);
    bool focused = focus && focus->focus == game;
    std::free(focus);
    uint32_t visible = 0;
    auto* tree = xcb_query_tree_reply(conn, xcb_query_tree(conn, root), nullptr);
    if (tree) {
        auto* children = xcb_query_tree_children(tree);
        for (int i = 0; i < xcb_query_tree_children_length(tree); ++i) {
            if (!candidate(conn, children[i], name)) continue;
            auto* attrs = xcb_get_window_attributes_reply(conn, xcb_get_window_attributes(conn, children[i]), nullptr);
            if (attrs && attrs->map_state == XCB_MAP_STATE_VIEWABLE) visible = children[i];
            std::free(attrs);
        }
        std::free(tree);
    }
    if (focused && visible) composition(env, true);

    pollfd fds[] = {{xcb_get_file_descriptor(conn), POLLIN, 0}, {wake, POLLIN, 0}};
    while (!xcb_connection_has_error(conn)) {
        while (auto* event = xcb_poll_for_event(conn)) {
            switch (event->response_type & 0x7f) {
                case XCB_FOCUS_IN:
                    focused = true;
                    break;
                case XCB_FOCUS_OUT:
                    focused = false;
                    visible = 0;
                    focusLost(env);
                    break;
                case XCB_MAP_NOTIFY: {
                    auto id = reinterpret_cast<xcb_map_notify_event_t*>(event)->window;
                    if (focused && candidate(conn, id, name)) {
                        visible = id;
                        composition(env, true);
                    }
                    break;
                }
                case XCB_UNMAP_NOTIFY:
                case XCB_DESTROY_NOTIFY: {
                    auto id = (event->response_type & 0x7f) == XCB_UNMAP_NOTIFY
                            ? reinterpret_cast<xcb_unmap_notify_event_t*>(event)->window
                            : reinterpret_cast<xcb_destroy_notify_event_t*>(event)->window;
                    if (id == visible) {
                        visible = 0;
                        composition(env, false);
                    }
                    break;
                }
            }
            std::free(event);
        }
        if (xcb_connection_has_error(conn)) break;
        if (poll(fds, 2, -1) < 0) {
            if (errno == EINTR) continue;
            break;
        }
        if (fds[1].revents) break;
    }
}
}

bool startX11(uint32_t window) {
    int screen = 0;
    auto* conn = xcb_connect(nullptr, &screen);
    if (xcb_connection_has_error(conn)) {
        xcb_disconnect(conn);
        return false;
    }
    auto iter = xcb_setup_roots_iterator(xcb_get_setup(conn));
    while (screen-- > 0) xcb_screen_next(&iter);
    wake = eventfd(0, EFD_CLOEXEC);
    if (wake < 0) {
        xcb_disconnect(conn);
        return false;
    }
    try {
        worker = std::thread([conn, root = iter.data->root, window] {
            JNIEnv* env = nullptr;
            if (vm->AttachCurrentThreadAsDaemon(reinterpret_cast<void**>(&env), nullptr) == JNI_OK) {
                observe(env, conn, root, window);
                focusLost(env);
                vm->DetachCurrentThread();
            }
            xcb_disconnect(conn);
        });
    } catch (const std::system_error&) {
        close(wake);
        xcb_disconnect(conn);
        return false;
    }
    return true;
}

void stopX11() {
    if (!worker.joinable()) return;
    eventfd_write(wake, 1);
    worker.join();
    close(wake);
    wake = -1;
}
}
