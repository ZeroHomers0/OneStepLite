package io.github.zerohomers0.onesteplite;

import java.util.LinkedHashSet;

/** Requests one fullscreen exit after a player that was fullscreen is moved into TOP. */
final class FullscreenExitPolicy {
    private final LinkedHashSet<TopTaskState.Key> fullscreenEpisodes = new LinkedHashSet<>();
    private final LinkedHashSet<TopTaskState.Key> requested = new LinkedHashSet<>();

    boolean observe(TopTaskState.Key key, boolean landscape, boolean fullscreen, int windowMode) {
        if (key == null) return false;
        if (windowMode == 1 && landscape && fullscreen) {
            if (fullscreenEpisodes.add(key)) requested.remove(key);
            trim();
            return false;
        }
        if (windowMode == 6 && landscape && fullscreen
                && fullscreenEpisodes.contains(key) && requested.add(key)) {
            trim();
            return true;
        }
        if (windowMode == 1 && (!landscape || !fullscreen)) {
            fullscreenEpisodes.remove(key);
            requested.remove(key);
        }
        return false;
    }

    boolean requested(TopTaskState.Key key) {
        return key != null && requested.contains(key);
    }

    void clear() {
        fullscreenEpisodes.clear();
        requested.clear();
    }

    private void trim() {
        while (fullscreenEpisodes.size() > 64) fullscreenEpisodes.remove(fullscreenEpisodes.iterator().next());
        while (requested.size() > 64) requested.remove(requested.iterator().next());
    }
}