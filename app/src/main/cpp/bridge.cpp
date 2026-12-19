#include "engine.hpp"

#include <android/bitmap.h>
#include <jni.h>
#include <pthread.h>

#include <algorithm>
#include <atomic>
#include <climits>

namespace {

// Each call owns one unpublished, tightly packed bitmap. Distribute short
// strips dynamically since the work in neighbouring rows can differ sharply.
struct Job {
    mb::Request request;
    std::uint32_t* pixels;
    int strip;
    std::atomic<int> next{0};
    std::atomic<bool> stopped{false};
    const mb::Plan plan = mb::prepare(request);

    bool paintStrip() {
        const int first = next.fetch_add(strip, std::memory_order_relaxed);
        if (first >= request.height) return false;
        const int end = std::min(first + strip, request.height);
        mb::render(request, pixels, first, end, &plan);

        // Android's RGBA bytes correspond to ABGR integers on little-endian CPUs.
        for (int i = first * request.width; i < end * request.width; ++i) {
            const auto v = pixels[i];
            pixels[i] = (v & 0xff00ff00u) | ((v >> 16) & 255) | ((v & 255) << 16);
        }
        return true;
    }
};

void* assist(void* data) {
    Job& job = *static_cast<Job*>(data);
    while (!job.stopped.load(std::memory_order_relaxed) && job.paintStrip()) {}
    return nullptr;
}

} // namespace

extern "C" JNIEXPORT jboolean JNICALL
Java_au_djw_mandelbrot_Renderer_draw(JNIEnv* env, jclass, jobject bitmap, jint place,
        jint formula, jint palette, jint iterations, jint samples, jdouble x, jdouble y,
        jdouble span, jdouble phase, jdouble juliaX, jdouble juliaY, jint threads, jobject stop,
        jdoubleArray orbit, jint exponent, jint juliaExponent) {
    AndroidBitmapInfo info{};
    void* pixels = nullptr;
    const auto cancelled = stop ? env->GetMethodID(env->GetObjectClass(stop), "get", "()Z") : nullptr;
    if (stop && !cancelled) return JNI_FALSE;
    if (AndroidBitmap_getInfo(env, bitmap, &info) != ANDROID_BITMAP_RESULT_SUCCESS ||
        info.format != ANDROID_BITMAP_FORMAT_RGBA_8888 || info.width == 0 || info.height == 0 ||
        info.width * 4 != info.stride || info.width > INT_MAX / info.height ||
        AndroidBitmap_lockPixels(env, bitmap, &pixels) != ANDROID_BITMAP_RESULT_SUCCESS) {
        if (!env->ExceptionCheck())
            env->ThrowNew(env->FindClass("java/lang/IllegalStateException"), "Cannot access bitmap");
        return JNI_FALSE;
    }

    // Keep the array alive for every worker. A normal JNI array (not a
    // critical section) lets the caller poll cancellation during long frames.
    const int points = orbit ? env->GetArrayLength(orbit) / 2 : 0;
    jdouble* path = orbit ? env->GetDoubleArrayElements(orbit, nullptr) : nullptr;
    if (orbit && !path) {
        AndroidBitmap_unlockPixels(env, bitmap);
        return JNI_FALSE;
    }
    const int w = static_cast<int>(info.width), h = static_cast<int>(info.height);
    Job job{{w, h, place, formula, palette, iterations, samples, x, y, span, phase, juliaX, juliaY,
             path, points, exponent, juliaExponent},
            static_cast<std::uint32_t*>(pixels), std::clamp(2048 / (w * samples), 1, 12)};
    pthread_t helpers[3];
    int count = 0;
    while (count < std::min(3, threads - 1) &&
           pthread_create(&helpers[count], nullptr, assist, &job) == 0) {
        ++count;
    }

    // Only the calling thread enters the VM. Cancellation never blocks the UI
    // or leaves a helper writing into a bitmap after it has been unlocked.
    do {
        if (stop) {
            const bool requested = env->CallBooleanMethod(stop, cancelled);
            if (env->ExceptionCheck() || requested) {
                job.stopped.store(true, std::memory_order_relaxed);
                break;
            }
        }
    } while (job.paintStrip());
    for (int i = 0; i < count; ++i) pthread_join(helpers[i], nullptr);
    if (path) env->ReleaseDoubleArrayElements(orbit, path, JNI_ABORT);
    AndroidBitmap_unlockPixels(env, bitmap);
    return !job.stopped.load();
}

extern "C" JNIEXPORT jintArray JNICALL
Java_au_djw_mandelbrot_Renderer_swatch(JNIEnv* env, jclass, jint palette) {
    if (palette < 0 || palette >= 13) return nullptr;
    jint stops[6];
    for (int i = 0; i < 6; ++i) stops[i] = static_cast<jint>(mb::paletteStop(palette, i));
    auto result = env->NewIntArray(6);
    if (result) env->SetIntArrayRegion(result, 0, 6, stops);
    return result;
}
