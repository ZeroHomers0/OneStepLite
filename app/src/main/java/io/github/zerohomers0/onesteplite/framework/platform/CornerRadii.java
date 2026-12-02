package io.github.zerohomers0.onesteplite;

/** Scales the radius arguments of native surface transactions. */
final class CornerRadii {
    private CornerRadii() {}

    static void scaleRadii(Object[] args, float factor) {
        for (int i = 1; i < args.length; i++) {
            if (args[i] instanceof Float value && value >= 0f) {
                args[i] = value * factor;
            } else if (args[i] instanceof float[] source) {
                float[] radii = source.clone();
                for (int j = 0; j < radii.length; j++) {
                    if (radii[j] >= 0f) radii[j] *= factor;
                }
                args[i] = radii;
            }
        }
    }
}
