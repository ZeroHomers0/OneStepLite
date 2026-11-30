package io.github.zerohomers0.onesteplite;

import java.lang.reflect.Member;
import java.util.HashMap;
import java.util.Map;

/** Before/after callback contract used by existing host hooks. */
abstract class HookCallback {
    final int priority;

    HookCallback() { this(50); }
    HookCallback(int priority) { this.priority = priority; }

    protected void beforeHookedMethod(MethodHookParam param) throws Throwable {}
    protected void afterHookedMethod(MethodHookParam param) throws Throwable {}

    interface Unhook {
        void unhook();
    }

    static final class MethodHookParam {
        Object thisObject;
        Object[] args;
        Member method;
        boolean early;
        private Object result;
        private Throwable throwable;
        private Map<String, Object> extras;

        Object getResult() { return result; }
        Throwable getThrowable() { return throwable; }
        boolean hasThrowable() { return throwable != null; }

        void setResult(Object value) {
            complete(value, null);
            early = true;
        }

        void setThrowable(Throwable failure) {
            complete(null, failure);
            early = true;
        }

        void complete(Object value, Throwable failure) {
            result = value;
            throwable = failure;
        }

        Object getObjectExtra(String key) {
            return extras == null ? null : extras.get(key);
        }

        void setObjectExtra(String key, Object value) {
            if (extras == null) extras = new HashMap<>();
            extras.put(key, value);
        }
    }
}
