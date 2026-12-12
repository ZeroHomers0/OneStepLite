package io.github.zerohomers0.onesteplite;

import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** Main-thread snapshots survive Activity replacement. At most one commit is in flight. */
final class SettingsWrites {
    private final Executor worker, main;
    private final Predicate<WorkspaceOptions> store;
    private final Consumer<WorkspaceOptions> rollback;
    private WorkspaceOptions committed, current;
    private boolean writing;

    SettingsWrites(WorkspaceOptions initial, Executor worker, Executor main,
            Predicate<WorkspaceOptions> store, Consumer<WorkspaceOptions> rollback) {
        current = committed = initial;
        this.worker = worker;
        this.main = main;
        this.store = store;
        this.rollback = rollback;
    }

    WorkspaceOptions current() { return current; }

    void save(WorkspaceOptions options) {
        current = options;
        if (!writing) submit(options, committed);
    }

    private void submit(WorkspaceOptions next, WorkspaceOptions previous) {
        writing = true;
        worker.execute(() -> {
            boolean saved = write(next);
            // SharedPreferences changes its in-memory map even if commit fails.
            if (!saved) write(previous);
            main.execute(() -> {
                if (saved) committed = next;
                if (current != next) {
                    submit(current, committed);
                    return;
                }
                writing = false;
                if (!saved) {
                    current = committed;
                    rollback.accept(committed);
                }
            });
        });
    }

    private boolean write(WorkspaceOptions options) {
        try { return store.test(options); }
        catch (RuntimeException unavailable) { return false; }
    }
}
