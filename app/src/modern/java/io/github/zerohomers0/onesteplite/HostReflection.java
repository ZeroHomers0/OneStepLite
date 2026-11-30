package io.github.zerohomers0.onesteplite;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

final class HostReflection {
    private static final ClassValue<ConcurrentHashMap<String, Optional<Field>>> FIELDS = new ClassValue<>() {
        @Override protected ConcurrentHashMap<String, Optional<Field>> computeValue(Class<?> type) {
            return new ConcurrentHashMap<>();
        }
    };
    private static final Map<Object, Map<String, Object>> EXTRAS = new WeakHashMap<>();

    private HostReflection() {}

    static Class<?> findClass(String name, ClassLoader loader) {
        try {
            return Class.forName(name, false, loader);
        } catch (ClassNotFoundException error) {
            NoClassDefFoundError missing = new NoClassDefFoundError(name);
            missing.initCause(error);
            throw missing;
        }
    }

    static Class<?> findClassIfExists(String name, ClassLoader loader) {
        try { return findClass(name, loader); }
        catch (NoClassDefFoundError unavailable) { return null; }
    }

    static HookCallback.Unhook findAndHookMethod(String name, ClassLoader loader, String method, Object... spec) {
        return findAndHookMethod(findClass(name, loader), method, spec);
    }

    static HookCallback.Unhook findAndHookMethod(Class<?> owner, String name, Object... spec) {
        if (spec.length == 0 || !(spec[spec.length - 1] instanceof HookCallback callback)) {
            throw new IllegalArgumentException("Missing callback for " + name);
        }
        return ModernHooks.hookMethod(exactMethod(owner, name, spec, spec.length - 1), callback);
    }

    static Method findMethodExact(Class<?> owner, String name, Object... spec) {
        return exactMethod(owner, name, spec, spec.length);
    }

    private static Method exactMethod(Class<?> owner, String name, Object[] spec, int size) {
        Class<?>[] types = new Class<?>[size];
        for (int i = 0; i < size; i++) {
            types[i] = spec[i] instanceof Class<?> type ? type : findClass((String) spec[i], owner.getClassLoader());
        }
        try {
            Method method = owner.getDeclaredMethod(name, types);
            method.setAccessible(true);
            return method;
        } catch (NoSuchMethodException missing) {
            throw new NoSuchMethodError(owner.getName() + '#' + name);
        }
    }

    static Object callMethod(Object receiver, String name, Object... args) {
        return invoke(receiver, receiver.getClass(), name, args);
    }

    static Object callStaticMethod(Class<?> owner, String name, Object... args) {
        return invoke(null, owner, name, args);
    }

    private static Object invoke(Object receiver, Class<?> owner, String name, Object[] args) {
        Object[] values = args == null ? new Object[0] : args;
        try { return MethodLookup.method(owner, name, values).invoke(receiver, values); }
        catch (InvocationTargetException failure) { throw new InvocationError(failure.getCause()); }
        catch (IllegalAccessException failure) { throw new IllegalStateException(failure); }
    }

    static Object newInstance(Class<?> owner, Object... args) {
        Object[] values = args == null ? new Object[0] : args;
        try { return MethodLookup.constructor(owner, values).newInstance(values); }
        catch (InvocationTargetException failure) { throw new InvocationError(failure.getCause()); }
        catch (ReflectiveOperationException failure) { throw new IllegalStateException(failure); }
    }

    static final class InvocationError extends Error {
        InvocationError(Throwable cause) { super(cause); }
    }

    private static Field field(Class<?> owner, String name) {
        return FIELDS.get(owner).computeIfAbsent(name, key -> {
            for (Class<?> type = owner; type != null; type = type.getSuperclass()) {
                try {
                    Field match = type.getDeclaredField(key);
                    match.setAccessible(true);
                    return Optional.of(match);
                } catch (NoSuchFieldException missing) {
                    // Try the declaring superclass.
                }
            }
            return Optional.empty();
        }).orElseThrow(() -> new NoSuchFieldError(owner.getName() + '#' + name));
    }

    static Object getObjectField(Object receiver, String name) { return read(receiver.getClass(), receiver, name); }
    static Object getStaticObjectField(Class<?> owner, String name) { return read(owner, null, name); }
    static int getIntField(Object receiver, String name) { return getInt(receiver.getClass(), receiver, name); }
    static int getStaticIntField(Class<?> owner, String name) { return getInt(owner, null, name); }

    private static int getInt(Class<?> owner, Object receiver, String name) {
        try { return field(owner, name).getInt(receiver); }
        catch (IllegalAccessException failure) { throw new IllegalStateException(failure); }
    }

    static long getLongField(Object receiver, String name) {
        try { return field(receiver.getClass(), name).getLong(receiver); }
        catch (IllegalAccessException failure) { throw new IllegalStateException(failure); }
    }

    static float getFloatField(Object receiver, String name) {
        try { return field(receiver.getClass(), name).getFloat(receiver); }
        catch (IllegalAccessException failure) { throw new IllegalStateException(failure); }
    }

    static boolean getBooleanField(Object receiver, String name) {
        try { return field(receiver.getClass(), name).getBoolean(receiver); }
        catch (IllegalAccessException failure) { throw new IllegalStateException(failure); }
    }

    private static Object read(Class<?> owner, Object receiver, String name) {
        try { return field(owner, name).get(receiver); }
        catch (IllegalAccessException failure) { throw new IllegalStateException(failure); }
    }

    static void setObjectField(Object receiver, String name, Object value) { write(receiver.getClass(), receiver, name, value); }
    static void setStaticObjectField(Class<?> owner, String name, Object value) { write(owner, null, name, value); }
    static void setIntField(Object receiver, String name, int value) { setObjectField(receiver, name, value); }
    static void setLongField(Object receiver, String name, long value) { setObjectField(receiver, name, value); }
    static void setFloatField(Object receiver, String name, float value) { setObjectField(receiver, name, value); }
    static void setBooleanField(Object receiver, String name, boolean value) { setObjectField(receiver, name, value); }

    private static void write(Class<?> owner, Object receiver, String name, Object value) {
        try { field(owner, name).set(receiver, value); }
        catch (IllegalAccessException failure) { throw new IllegalStateException(failure); }
    }

    static synchronized Object getAdditionalInstanceField(Object receiver, String key) {
        Map<String, Object> values = EXTRAS.get(receiver);
        return values == null ? null : values.get(key);
    }

    static synchronized Object setAdditionalInstanceField(Object receiver, String key, Object value) {
        return EXTRAS.computeIfAbsent(receiver, ignored -> new HashMap<>()).put(key, value);
    }

    static synchronized Object removeAdditionalInstanceField(Object receiver, String key) {
        Map<String, Object> values = EXTRAS.get(receiver);
        return values == null ? null : values.remove(key);
    }
}
