#include "window_corner_curve.h"

#include <android/log.h>
#include <android/binder_ibinder.h>
#include <android/binder_parcel.h>
#include <array>
#include <atomic>
#include <chrono>
#include <cstdint>
#include <cstring>
#include <dlfcn.h>
#include <jni.h>
#include <link.h>
#include <mutex>
#include <string>

namespace {
using Hook = int (*)(void*, void*, void**);
using Unhook = int (*)(void*);
using Radius = void (*)(void*, const void*, float, float);
using MiRadius = void (*)(void*, const void*, const float*);
using Matrix = void (*)(void*, const void*, float, float, float, float);
using StartSfAnimation = void (*)(void*, const void*, const float*, size_t,
        int, const void*, const int*, size_t, int);
using AdjustSfAnimation = void (*)(void*, const void*, const float*, size_t, int, int);
using Pointer = const void* (*)(const void*);
using Integer = int (*)(const void*);
using Name = const std::string& (*)(const void*);

struct TargetBounds {
    uint8_t absent;
    int left, top, right, bottom;
};
static_assert(sizeof(TargetBounds) == 20);
using Bounds = TargetBounds (*)(const void*);

struct SurfaceFrame {
    int layer = -1;
    float factor = 1.f;
    float rx = 0, ry = 0;
    bool has_radius = false;
    bool has_mi_radii = false;
    bool pre_startup = false;
    std::array<float, 8> mi_radii{};
};

Hook hook;
Unhook unhook;
Radius original_radius;
MiRadius original_mi_radius;
StartSfAnimation original_sf_start;
AdjustSfAnimation original_sf_adjust;
Matrix original_matrix;
Pointer original_leash;
Pointer original_change_leash;
Pointer native_surface, window_config;
Integer layer_id, target_mode, task_id, activity_type, window_mode;
Integer change_mode, change_display;
Pointer change_container, change_task_info, change_start_bounds, change_end_bounds;
Name surface_name;
Bounds screen_bounds;
std::atomic<bool> enabled{false};
std::atomic<void*> ui_library{nullptr};
std::atomic<void*> gui_library{nullptr};
std::atomic<void*> app_library{nullptr};
std::mutex config_lock;
std::array<SurfaceFrame, 32> frames;
size_t next_frame;
int display_width, display_height;
bool attempts_done;
bool install_hooks(void* ui, void* gui, void* app);
void configure(int width, int height);
std::atomic<bool> native_workspace{false};
std::atomic<int64_t> next_query{0};

// Only the native launcher uses this query. A failed transaction has the same
// effect as an inactive workspace.
int64_t query_workspace() {
    constexpr char descriptor[] = "android.view.IWindowManager";
    using FindService = AIBinder* (*)(const char*);
    static void* library = dlopen("libbinder_ndk.so", RTLD_NOW | RTLD_NOLOAD);
    static auto find = library ? reinterpret_cast<FindService>(
            dlsym(library, "AServiceManager_checkService")) : nullptr;
    if (!find) return 0;
    AIBinder* binder = find("window");
    if (!binder) return 0;
    static AIBinder_Class* type = AIBinder_Class_define(descriptor,
            [](void* value) { return value; }, [](void*) {},
            [](AIBinder*, transaction_code_t, const AParcel*, AParcel*) -> binder_status_t {
                return STATUS_UNKNOWN_TRANSACTION;
            });
    AParcel* input = nullptr;
    AParcel* output = nullptr;
    int64_t dimensions = 0;
    const AIBinder_Class* existing = AIBinder_getClass(binder);
    const bool associated = existing
            ? std::strcmp(AIBinder_Class_getDescriptor(existing), descriptor) == 0
            : AIBinder_associateClass(binder, type);
    if (associated
            && AIBinder_prepareTransaction(binder, &input) == STATUS_OK
            && AIBinder_transact(binder, 0x004f5343, &input, &output, 0) == STATUS_OK)
        AParcel_readInt64(output, &dimensions);
    if (input) AParcel_delete(input);
    if (output) AParcel_delete(output);
    AIBinder_decStrong(binder);
    return dimensions;
}

void refresh_workspace() {
    if (!native_workspace.load(std::memory_order_acquire)) return;
    const int64_t now = std::chrono::duration_cast<std::chrono::milliseconds>(
            std::chrono::steady_clock::now().time_since_epoch()).count();
    int64_t due = next_query.load(std::memory_order_relaxed);
    if (now < due || !next_query.compare_exchange_strong(due, now + 80)) return;
    const uint64_t dimensions = static_cast<uint64_t>(query_workspace());
    std::lock_guard<std::mutex> lock(config_lock);
    configure(static_cast<int>(dimensions >> 32), static_cast<int>(dimensions));
}

SurfaceFrame* find_frame(int id) {
    for (auto& frame : frames)
        if (frame.layer == id) return &frame;
    return nullptr;
}

SurfaceFrame* remember_frame(int id) {
    if (SurfaceFrame* frame = find_frame(id)) return frame;
    SurfaceFrame& frame = frames[next_frame++ % frames.size()];
    frame = {};
    frame.layer = id;
    return &frame;
}

bool startup_leash(const void* surface) {
    const auto& name = surface_name(surface);
    return name.compare(0, sizeof("Pre startup opening leash") - 1, "Pre startup opening leash") == 0;
}

const void* animation_leash(const void* target) {
    const void* leash = original_leash(target);
    if (!leash || !target) return leash;
    const int mode = target_mode(target);
    if ((mode != 0 && mode != 1) || task_id(target) <= 0) return leash;
    const void* config = window_config(target);
    if (!config || activity_type(config) != 1 || window_mode(config) != 1) return leash;
    const void* surface = native_surface(leash);
    if (!surface) return leash;
    const int id = layer_id(surface);
    const TargetBounds bounds = screen_bounds(target);
    if (id < 0 || bounds.absent != 0 || bounds.left != 0 || bounds.top != 0) return leash;
    refresh_workspace();
    std::lock_guard<std::mutex> lock(config_lock);
    if (enabled.load(std::memory_order_relaxed) && !find_frame(id)
            && bounds.right == display_width && bounds.bottom == display_height) {
        remember_frame(id);
        __android_log_print(ANDROID_LOG_DEBUG, "OneStepLiteCorners", "tracked app animation layer %d", id);
    }
    return leash;
}

const void* pre_startup_change_leash(const void* change) {
    const void* leash = original_change_leash(change);
    // HyperOS represents its opening snapshot as an OPEN change with no
    // task or container token, using the same full-display bounds at both ends.
    if (!leash || change_mode(change) != 1 || change_container(change) || change_task_info(change))
        return leash;
    const int display = change_display(change);
    if (display != 0 && display != -1) return leash;
    const auto* start = static_cast<const int*>(change_start_bounds(change));
    const auto* end = static_cast<const int*>(change_end_bounds(change));
    if (!start || !end || start[0] != 0 || start[1] != 0
            || !std::equal(start, start + 4, end)) return leash;
    const void* surface = native_surface(leash);
    if (!surface) return leash;
    const int id = layer_id(surface);
    if (id < 0) return leash;
    refresh_workspace();
    std::lock_guard<std::mutex> lock(config_lock);
    if (enabled.load(std::memory_order_relaxed)
            && end[2] == display_width && end[3] == display_height) {
        auto* frame = remember_frame(id);
        if (!frame->pre_startup) {
            frame->pre_startup = true;
            __android_log_print(ANDROID_LOG_DEBUG, "OneStepLiteCorners", "tracked pre-startup layer %d", id);
        }
    }
    return leash;
}

bool adjust_opening_spring(float* params, size_t size, int width, int height) {
    size_t spring = 0;
    size_t adjusted = 0;
    for (size_t i = 0; i < size;) {
        const float kind = params[i];
        const size_t stride = kind == -1.f ? 2 : kind == 1.f ? 5
                : kind == 2.f || kind == 3.f ? 9 : 0;
        if (stride == 0 || stride > size - i) return false;
        if (kind == 2.f) {
            if (spring == 2 && !(std::abs(params[i + 2] - width) <= 2.f)) return false;
            if (spring == 3 && !(std::abs(params[i + 2] - height) <= 2.f)) return false;
            // OPEN stores a pixel radius, a normalized ratio, and the eight
            // normalized corner axes at indices 6 through 15.
            if (spring >= 6 && spring <= 15) {
                float& end = params[i + 2];
                float& response = params[i + 6];
                const float max_radius = spring == 6 ? 4096.f : 1.f;
                if (!(end >= 0.f && end <= max_radius && response > 0.f && response <= 1.f))
                    return false;
                end = 0.f;
                response *= .7f;
                ++adjusted;
            }
            ++spring;
        }
        i += stride;
    }
    return adjusted == 10;
}

const float* opening_spring_params(const void* leash, const float* params, size_t size,
        std::array<float, 256>& adjusted) {
    if (!leash || !params || size > adjusted.size() || !enabled.load(std::memory_order_acquire))
        return params;
    const void* surface = native_surface(leash);
    if (!surface) return params;
    refresh_workspace();
    int width, height;
    {
        std::lock_guard<std::mutex> lock(config_lock);
        if (!enabled.load(std::memory_order_relaxed) || !find_frame(layer_id(surface))) return params;
        width = display_width;
        height = display_height;
    }
    std::copy_n(params, size, adjusted.begin());
    return adjust_opening_spring(adjusted.data(), size, width, height) ? adjusted.data() : params;
}

void start_sf_animation(void* transaction, const void* leash, const float* params, size_t size,
        int type, const void* optional, const int* options, size_t options_size, int session) {
    std::array<float, 256> adjusted;
    if (type == 2) params = opening_spring_params(leash, params, size, adjusted);
    original_sf_start(transaction, leash, params, size, type, optional, options, options_size, session);
}

void adjust_sf_animation(void* transaction, const void* leash, const float* params, size_t size,
        int type, int session) {
    std::array<float, 256> adjusted;
    const float* next = opening_spring_params(leash, params, size, adjusted);
    if (next != params) __android_log_print(ANDROID_LOG_DEBUG, "OneStepLiteCorners",
            "adjusted reopened app corner springs");
    original_sf_adjust(transaction, leash, next, size, type, session);
}

void refresh_startup(const void* surface) {
    if (native_workspace.load(std::memory_order_relaxed)
            && startup_leash(surface)) refresh_workspace();
}

SurfaceFrame* frame_for(const void* surface) {
    const int id = layer_id(surface);
    if (id < 0) return nullptr;
    if (SurfaceFrame* frame = find_frame(id)) return frame;
    // The desktop pre-startup layer exists before Shell supplies a task target.
    if (startup_leash(surface)) return remember_frame(id);
    return nullptr;
}

std::array<float, 8> scale_mi_radii(const std::array<float, 8>& radii, float factor) {
    auto result = radii;
    for (float& value : result) value *= factor;
    return result;
}

void mi_corner_radii(void* transaction, const void* leash, const float* values) {
    if (leash && values && (enabled.load(std::memory_order_acquire) || native_workspace.load())) {
        const void* surface = native_surface(leash);
        if (surface) {
            refresh_startup(surface);
            std::array<float, 8> adjusted;
            bool apply = false;
            {
                std::lock_guard<std::mutex> lock(config_lock);
                SurfaceFrame* frame = enabled.load(std::memory_order_relaxed) ? frame_for(surface) : nullptr;
                if (frame) {
                    std::copy_n(values, frame->mi_radii.size(), frame->mi_radii.begin());
                    frame->has_mi_radii = std::all_of(frame->mi_radii.begin(), frame->mi_radii.end(),
                            [](float value) { return std::isfinite(value) && value >= 0.f; });
                    apply = frame->has_mi_radii;
                    if (apply) adjusted = scale_mi_radii(frame->mi_radii, frame->factor);
                }
            }
            if (apply) {
                original_mi_radius(transaction, leash, adjusted.data());
                return;
            }
        }
    }
    original_mi_radius(transaction, leash, values);
}

void corner_radius(void* transaction, const void* leash, float x, float y) {
    if (leash && (enabled.load(std::memory_order_acquire) || native_workspace.load())) {
        const void* surface = native_surface(leash);
        if (surface) {
            refresh_startup(surface);
            std::lock_guard<std::mutex> lock(config_lock);
            if (enabled.load(std::memory_order_relaxed)) {
                if (SurfaceFrame* frame = frame_for(surface)) {
                    frame->rx = x;
                    frame->ry = y;
                    frame->has_radius = std::isfinite(x) && std::isfinite(y) && x >= 0.f && y >= 0.f;
                    if (frame->has_radius) {
                        x *= frame->factor;
                        y *= frame->factor;
                    }
                }
            }
        }
    }
    original_radius(transaction, leash, x, y);
}

void transform(void* transaction, const void* leash, float xx, float xy, float yx, float yy) {
    original_matrix(transaction, leash, xx, xy, yx, yy);
    if (!leash || !(enabled.load(std::memory_order_acquire) || native_workspace.load())) return;
    const void* surface = native_surface(leash);
    if (!surface) return;
    refresh_startup(surface);
    float rx, ry;
    bool has_radius, has_mi_radii;
    std::array<float, 8> mi_radii;
    {
        std::lock_guard<std::mutex> lock(config_lock);
        if (!enabled.load(std::memory_order_relaxed)) return;
        SurfaceFrame* frame = frame_for(surface);
        if (!frame) return;
        const float factor = onesteplite::window_corner_factor(std::hypot(xx, yx), std::hypot(xy, yy));
        if (factor == frame->factor) return;
        frame->factor = factor;
        has_radius = frame->has_radius;
        has_mi_radii = frame->has_mi_radii;
        rx = frame->rx * factor;
        ry = frame->ry * factor;
        if (has_mi_radii) mi_radii = scale_mi_radii(frame->mi_radii, factor);
    }
    // Some vendor paths stage radius before matrix. Correct it in the same
    // transaction after both properties are known.
    if (has_radius) original_radius(transaction, leash, rx, ry);
    if (has_mi_radii) original_mi_radius(transaction, leash, mi_radii.data());
}

void* symbol(void* library, const char* name) {
    void* value = library ? dlsym(library, name) : nullptr;
    return value ? value : dlsym(RTLD_DEFAULT, name);
}

template <class T> T resolve(void* library, const char* name) {
    return reinterpret_cast<T>(symbol(library, name));
}

bool bind_symbols(void* ui, void* gui, void* app) {
    native_surface = resolve<Pointer>(ui, "SurfaceControl_as_native_surface_control");
    layer_id = resolve<Integer>(gui ? gui : ui, "_ZNK7android14SurfaceControl10getLayerIdEv");
    surface_name = resolve<Name>(gui ? gui : ui, "_ZNK7android14SurfaceControl7getNameEv");
    window_config = resolve<Pointer>(ui, "RemoteAnimationTarget_window_configuration");
    target_mode = resolve<Integer>(ui, "RemoteAnimationTarget_mode");
    task_id = resolve<Integer>(ui, "RemoteAnimationTarget_task_id");
    activity_type = resolve<Integer>(app ? app : ui, "WindowConfiguration_get_activity_type");
    window_mode = resolve<Integer>(app ? app : ui, "WindowConfiguration_get_windowing_mode");
    screen_bounds = resolve<Bounds>(ui, "RemoteAnimationTarget_screen_space_bounds");
    change_mode = resolve<Integer>(ui, "Change_mode");
    change_display = resolve<Integer>(ui, "Change_end_display_id");
    change_container = resolve<Pointer>(ui, "Change_container");
    change_task_info = resolve<Pointer>(ui, "Change_task_info");
    change_start_bounds = resolve<Pointer>(ui, "Change_start_abs_bounds");
    change_end_bounds = resolve<Pointer>(ui, "Change_end_abs_bounds");
    return native_surface && layer_id && surface_name && window_config && target_mode && task_id
            && activity_type && window_mode && screen_bounds && change_mode && change_display
            && change_container && change_task_info && change_start_bounds && change_end_bounds;
}

bool install_hooks(void* ui, void* gui, void* app) {
    if (!hook || !unhook || !bind_symbols(ui, gui, app)) return false;
    void* targets[] = {symbol(ui, "SurfaceControlTransaction_set_corner_radius"),
                       symbol(ui, "SurfaceControlTransaction_set_matrix"),
                       symbol(ui, "RemoteAnimationTarget_leash"),
                       symbol(ui, "SurfaceControlTransaction_set_mi_corner_radii"),
                       symbol(ui, "Change_leash"),
                       symbol(ui, "SurfaceControlTransaction_start_sf_animation"),
                       symbol(ui, "SurfaceControlTransaction_adjust_sf_animation")};
    for (const void* target : targets) if (!target) return false;
    void* replacements[] = {reinterpret_cast<void*>(corner_radius),
                           reinterpret_cast<void*>(transform),
                           reinterpret_cast<void*>(animation_leash),
                           reinterpret_cast<void*>(mi_corner_radii),
                           reinterpret_cast<void*>(pre_startup_change_leash),
                           reinterpret_cast<void*>(start_sf_animation),
                           reinterpret_cast<void*>(adjust_sf_animation)};
    void** originals[] = {reinterpret_cast<void**>(&original_radius),
                          reinterpret_cast<void**>(&original_matrix),
                          reinterpret_cast<void**>(&original_leash),
                          reinterpret_cast<void**>(&original_mi_radius),
                          reinterpret_cast<void**>(&original_change_leash),
                          reinterpret_cast<void**>(&original_sf_start),
                          reinterpret_cast<void**>(&original_sf_adjust)};
    for (size_t i = 0; i < std::size(targets); ++i) {
        if (hook(targets[i], replacements[i], originals[i]) != 0) {
            while (i > 0) unhook(targets[--i]);
            return false;
        }
    }
    return true;
}

void configure(int width, int height) {
    if (display_width == width && display_height == height) return;
    frames = {};
    next_frame = 0;
    display_width = width;
    display_height = height;
    enabled.store(original_leash && width > 0 && height > 0, std::memory_order_release);
    __android_log_print(ANDROID_LOG_INFO, "OneStepLiteCorners",
            "workspace corner viewport %dx%d", width, height);
}

struct LibraryProfile {
    const char* suffix;
    const char* build_id;
    bool confirmed = false;
};

int match_profile(dl_phdr_info* image, size_t, void* argument) {
    auto* profiles = static_cast<LibraryProfile*>(argument);
    const char* file = std::strrchr(image->dlpi_name, '/');
    file = file ? file + 1 : image->dlpi_name;
    for (size_t i = 0; i < 3; ++i) {
        auto& profile = profiles[i];
        if (std::strcmp(file, profile.suffix) != 0) continue;
        for (size_t j = 0; j < image->dlpi_phnum; ++j) {
            const auto& header = image->dlpi_phdr[j];
            if (header.p_type != PT_NOTE || header.p_memsz < sizeof(Elf64_Nhdr)) continue;
            auto* note = reinterpret_cast<const uint8_t*>(image->dlpi_addr + header.p_vaddr);
            const uint8_t* end = note + header.p_memsz;
            while (static_cast<size_t>(end - note) >= sizeof(Elf64_Nhdr)) {
                Elf64_Nhdr fields;
                std::memcpy(&fields, note, sizeof(fields));
                note += sizeof(fields);
                const size_t name = (size_t{fields.n_namesz} + 3) & ~size_t{3};
                const size_t value = (size_t{fields.n_descsz} + 3) & ~size_t{3};
                if (name + value > static_cast<size_t>(end - note)) break;
                if (fields.n_type == NT_GNU_BUILD_ID && fields.n_namesz == 4
                        && std::memcmp(note, "GNU", 4) == 0 && fields.n_descsz == 16) {
                    char id[33]{};
                    for (size_t n = 0; n < 16; ++n) {
                        constexpr char hex[] = "0123456789abcdef";
                        id[n * 2] = hex[note[name + n] >> 4];
                        id[n * 2 + 1] = hex[note[name + n] & 15];
                    }
                    profile.confirmed = std::strcmp(id, profile.build_id) == 0;
                }
                note += name + value;
            }
        }
    }
    return 0;
}

void install_native_launcher() {
    std::lock_guard<std::mutex> lock(config_lock);
    if (attempts_done) return;
    LibraryProfile profiles[] = {
            {"libhyper_os_ui_public.so", "a6c7eeb5fec3383a58b89d43166852b8"},
            {"libgui.so", "f6dd399dd67ef40734d6a1444fea294a"},
            {"libhyper_os_app_public.so", "362e177117f501df68db9b5be84ae82e"}};
    dl_iterate_phdr(match_profile, profiles);
    for (const auto& profile : profiles) if (!profile.confirmed) return;
    void* handles[] = {ui_library.load(), gui_library.load(), app_library.load()};
    bool opened[3]{};
    for (size_t i = 0; i < 3; ++i) {
        if (!handles[i]) {
            handles[i] = dlopen(profiles[i].suffix, RTLD_NOW | RTLD_NOLOAD);
            opened[i] = handles[i] != nullptr;
        }
    }
    if (handles[0] && handles[1] && handles[2]) {
        attempts_done = true;
        const bool installed = install_hooks(handles[0], handles[1], handles[2]);
        if (!installed) original_leash = nullptr;
        native_workspace.store(installed, std::memory_order_release);
        __android_log_print(ANDROID_LOG_INFO, "OneStepLiteCorners",
                "native launcher corner hooks installed=%d", installed);
    }
    for (size_t i = 0; i < 3; ++i) if (opened[i]) dlclose(handles[i]);
}
}  // namespace

void launcher_corner_api(Hook install, Unhook remove) {
    hook = install;
    unhook = remove;
    install_native_launcher();
}

void launcher_corner_library_loaded(const char* name, void* handle) {
    if (!name || !handle) return;
    const char* slash = std::strrchr(name, '/');
    const char* file = slash ? slash + 1 : name;
    if (std::strcmp(file, "libhyper_os_ui_public.so") == 0) ui_library.store(handle);
    else if (std::strcmp(file, "libgui.so") == 0) gui_library.store(handle);
    else if (std::strcmp(file, "libhyper_os_app_public.so") == 0) app_library.store(handle);
    else if (std::strcmp(file, "libapp_launcher.so") != 0) return;
    install_native_launcher();
}

extern "C" JNIEXPORT jboolean JNICALL
Java_io_github_zerohomers0_onesteplite_LauncherCorners_configureNative(
        JNIEnv*, jclass, jint width, jint height) {
    std::lock_guard<std::mutex> lock(config_lock);
    if (native_workspace.load(std::memory_order_acquire)) return JNI_TRUE;
    if (!attempts_done && width > 0 && height > 0) {
        void* local_ui = dlopen("libhyper_os_ui_public.so", RTLD_NOW | RTLD_NOLOAD);
        void* local_gui = dlopen("libgui.so", RTLD_NOW | RTLD_NOLOAD);
        void* local_app = dlopen("libhyper_os_app_public.so", RTLD_NOW | RTLD_NOLOAD);
        if (!local_ui) local_ui = dlopen("/system_ext/lib64/libhyper_os_ui_public.so", RTLD_NOW | RTLD_NOLOAD);
        if (!local_gui) local_gui = dlopen("/system/lib64/libgui.so", RTLD_NOW | RTLD_NOLOAD);
        if (!local_app) local_app = dlopen("/system_ext/lib64/libhyper_os_app_public.so", RTLD_NOW | RTLD_NOLOAD);
        void* ui = local_ui ? local_ui : ui_library.load();
        void* gui = local_gui ? local_gui : gui_library.load();
        void* app = local_app ? local_app : app_library.load();
        attempts_done = ui != nullptr;
        const bool installed = ui && install_hooks(ui, gui, app);
        if (!installed) original_leash = nullptr;
        if (local_app) dlclose(local_app);
        if (local_gui) dlclose(local_gui);
        if (local_ui) dlclose(local_ui);
        if (attempts_done)
            __android_log_print(ANDROID_LOG_INFO, "OneStepLiteCorners",
                    "launcher corner hooks installed=%d", installed);
    }
    configure(width, height);
    return original_leash ? JNI_TRUE : JNI_FALSE;
}
