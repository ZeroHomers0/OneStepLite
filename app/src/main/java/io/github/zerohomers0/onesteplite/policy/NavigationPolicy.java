package io.github.zerohomers0.onesteplite;

final class NavigationPolicy {
    private NavigationPolicy() {}

    static boolean shouldSuspend(String reason) {
        // Recents is also the native freeform entry. Keep the existing workspace
        // while choosing a floating task, as for gesture navigation.
        return "homekey".equals(reason);
    }

    /** Only a gesture which began on the empty main Home may become overview. */
    static final class EmptyMainGesture {
        private long epoch, started;
        private boolean pending, beganOnHome;
        private long followUpAt;
        private boolean retainingFollowUp;
        private long retainedEpoch = Long.MIN_VALUE;

        void resumed(long sceneEpoch, boolean retained) {
            pending = retainingFollowUp = false;
            retainedEpoch = retained ? sceneEpoch : Long.MIN_VALUE;
        }

        boolean restoredTasks(long sceneEpoch) { return retainedEpoch == sceneEpoch; }

        void begin(long sceneEpoch, long now, boolean emptyHome) {
            epoch = sceneEpoch;
            started = now;
            pending = true;
            beganOnHome = emptyHome;
            retainingFollowUp = false;
        }

        boolean consume(long sceneEpoch, long now) {
            boolean matches = pending && epoch == sceneEpoch
                    && now >= started && now - started <= 2000L;
            pending = false;
            return matches;
        }

        boolean beganOnHome() { return beganOnHome; }

        void retainFollowUp(long sceneEpoch, long now) {
            epoch = sceneEpoch;
            pending = false;
            followUpAt = now;
            retainingFollowUp = true;
        }

        boolean duplicateHome(long sceneEpoch, long now) {
            return retainingFollowUp && epoch == sceneEpoch
                    && now >= followUpAt && now - followUpAt <= 750L;
        }
    }
}
