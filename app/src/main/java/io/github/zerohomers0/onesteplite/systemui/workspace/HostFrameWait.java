package io.github.zerohomers0.onesteplite;

import android.os.Handler;
import android.view.View;
import android.view.ViewTreeObserver;
import java.util.function.Consumer;

/** Waits for a hardware View frame on the caller's Handler. */
final class HostFrameWait {
    private HostFrameWait() {}

    static void await(View root, Handler handler, long timeoutMs, Runnable requestFrame,
            Runnable committed, Runnable timedOut, Consumer<Throwable> failed) {
        ViewTreeObserver observer = root.getViewTreeObserver();
        final class Wait implements View.OnAttachStateChangeListener {
            boolean finished;
            final Runnable frame = () -> handler.post(() -> finish(committed));
            final Runnable timeout = () -> finish(timedOut);

            void finish(Runnable completion) {
                if (finished) return;
                finished = true;
                handler.removeCallbacks(timeout);
                root.removeOnAttachStateChangeListener(this);
                if (observer.isAlive()) observer.unregisterFrameCommitCallback(frame);
                completion.run();
            }

            @Override public void onViewAttachedToWindow(View view) { }

            @Override public void onViewDetachedFromWindow(View view) {
                finish(() -> failed.accept(new IllegalStateException("Host detached before frame commit")));
            }
        }
        Wait wait = new Wait();
        try {
            root.addOnAttachStateChangeListener(wait);
            observer.registerFrameCommitCallback(wait.frame);
            handler.postDelayed(wait.timeout, timeoutMs);
            requestFrame.run();
        } catch (Throwable error) {
            wait.finish(() -> failed.accept(error));
        }
    }
}
