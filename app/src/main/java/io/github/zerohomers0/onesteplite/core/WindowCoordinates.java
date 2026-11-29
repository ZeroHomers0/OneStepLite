package io.github.zerohomers0.onesteplite;

/** Converts one axis between window-local coordinate spaces using screen origins. */
final class WindowCoordinates {
    private WindowCoordinates() {}

    static float translate(float coordinate, int sourceOrigin, int targetOrigin) {
        return coordinate + sourceOrigin - targetOrigin;
    }
}
