#include "backend.hpp"
#include <cstring>

namespace ime {
JavaVM* vm;
static jclass bridge;
static jmethodID changed, lost, committed;

void composition(JNIEnv* env, bool active) {
    env->CallStaticVoidMethod(bridge, changed, static_cast<jboolean>(active));
}

void focusLost(JNIEnv* env) {
    env->CallStaticVoidMethod(bridge, lost);
}

void commit(JNIEnv* env, const char* utf8) {
    // Wayland strings are standard UTF-8, not JNI's modified UTF-8.
    auto size = static_cast<jsize>(std::strlen(utf8));
    auto bytes = env->NewByteArray(size);
    if (!bytes) return;
    env->SetByteArrayRegion(bytes, 0, size, reinterpret_cast<const jbyte*>(utf8));
    env->CallStaticVoidMethod(bridge, committed, bytes);
    env->DeleteLocalRef(bytes);
}
}

extern "C" JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM* vm, void*) {
    JNIEnv* env = nullptr;
    if (vm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_8) != JNI_OK) return JNI_ERR;
    ime::vm = vm;
    auto cls = env->FindClass("cn/howxu/fcitx5imex/NativeBridge");
    if (!cls) return JNI_ERR;
    ime::bridge = static_cast<jclass>(env->NewGlobalRef(cls));
    ime::changed = env->GetStaticMethodID(cls, "onCompositionChanged", "(Z)V");
    ime::lost = env->GetStaticMethodID(cls, "onFocusLost", "()V");
    ime::committed = env->GetStaticMethodID(cls, "onCommit", "([B)V");
    return env->ExceptionCheck() ? JNI_ERR : JNI_VERSION_1_8;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_cn_howxu_fcitx5imex_NativeBridge_startX11(JNIEnv*, jclass, jlong xid) {
    return xid && ime::startX11(static_cast<uint32_t>(xid));
}

extern "C" JNIEXPORT void JNICALL
Java_cn_howxu_fcitx5imex_NativeBridge_stopX11(JNIEnv*, jclass) {
    ime::stopX11();
}

extern "C" JNIEXPORT jboolean JNICALL
Java_cn_howxu_fcitx5imex_NativeBridge_startWayland(JNIEnv*, jclass, jlong display, jlong window) {
    return display && window && ime::startWayland(reinterpret_cast<wl_display*>(display),
                                                 reinterpret_cast<wl_surface*>(window));
}

extern "C" JNIEXPORT void JNICALL
Java_cn_howxu_fcitx5imex_NativeBridge_stopWayland(JNIEnv*, jclass) {
    ime::stopWayland();
}
