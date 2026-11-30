#pragma once

#include <algorithm>
#include <cmath>

namespace onesteplite {

inline float window_corner_factor(float scale_x, float scale_y) {
    if (!std::isfinite(scale_x) || !std::isfinite(scale_y) || scale_x <= 0 || scale_y <= 0)
        return 1.f;
    // Native card scale is about 0.70. Preserve the card until it starts to
    // fill the main viewport, then reach zero before the native leash retires.
    constexpr float card = .74f, main = .99f;
    const float t = std::clamp((std::min(scale_x, scale_y) - card) / (main - card), 0.f, 1.f);
    return 1.f - t * t * (3.f - 2.f * t);
}

}  // namespace onesteplite
