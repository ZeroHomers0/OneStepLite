package io.github.zerohomers0.onesteplite;

import java.lang.reflect.Constructor;
import java.lang.reflect.Executable;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

final class MethodLookup {
    private static final Map<Class<?>, Class<?>> UNBOXED = Map.of(
            Boolean.class, boolean.class, Byte.class, byte.class, Character.class, char.class,
            Short.class, short.class, Integer.class, int.class, Long.class, long.class,
            Float.class, float.class, Double.class, double.class);
    private static final List<Class<?>> NUMERIC = List.of(
            byte.class, short.class, char.class, int.class, long.class, float.class, double.class);

    private record Signature(String name, List<Class<?>> types) {}

    private static final ClassValue<ConcurrentHashMap<Signature, Optional<Executable>>> CACHE = new ClassValue<>() {
        @Override protected ConcurrentHashMap<Signature, Optional<Executable>> computeValue(Class<?> owner) {
            return new ConcurrentHashMap<>();
        }
    };

    private MethodLookup() {}

    static Method method(Class<?> owner, String name, Object[] args) {
        return (Method) lookup(owner, name, args);
    }

    static Constructor<?> constructor(Class<?> owner, Object[] args) {
        return (Constructor<?>) lookup(owner, "<init>", args);
    }

    private static Executable lookup(Class<?> owner, String name, Object[] args) {
        Class<?>[] types = new Class<?>[args.length];
        for (int i = 0; i < args.length; i++) {
            types[i] = args[i] == null ? null : args[i].getClass();
        }
        Signature signature = new Signature(name, Arrays.asList(types));
        return CACHE.get(owner).computeIfAbsent(signature, ignored ->
                Optional.ofNullable(resolve(owner, name, types))).orElseThrow(
                        () -> new NoSuchMethodError(owner.getName() + '#' + name));
    }

    private static Executable resolve(Class<?> owner, String name, Class<?>[] args) {
        if ("<init>".equals(name)) return best(owner.getDeclaredConstructors(), name, args, true);
        try {
            Method exact = owner.getDeclaredMethod(name, args);
            exact.setAccessible(true);
            return exact;
        } catch (NoSuchMethodException | NullPointerException missing) {
            // Null arguments and boxed primitives require assignability matching.
        }
        Executable match = null;
        double score = Double.POSITIVE_INFINITY;
        for (Class<?> type = owner; type != null; type = type.getSuperclass()) {
            Executable candidate = best(type.getDeclaredMethods(), name, args, type == owner);
            if (candidate == null) continue;
            double cost = cost(candidate.getParameterTypes(), args);
            if (cost < score) {
                match = candidate;
                score = cost;
            }
        }
        return match;
    }

    private static Executable best(Executable[] members, String name, Class<?>[] args, boolean allowPrivate) {
        Executable match = null;
        double score = Double.POSITIVE_INFINITY;
        for (Executable member : members) {
            if (member instanceof Method && !name.equals(member.getName())) continue;
            if (!allowPrivate && Modifier.isPrivate(member.getModifiers())) continue;
            double cost = cost(member.getParameterTypes(), args);
            if (cost < score) {
                match = member;
                score = cost;
            }
        }
        if (match != null) match.setAccessible(true);
        return match;
    }

    private static double cost(Class<?>[] parameters, Class<?>[] arguments) {
        if (parameters.length != arguments.length) return Double.POSITIVE_INFINITY;
        double cost = 0;
        for (int i = 0; i < arguments.length; i++) {
            cost += cost(parameters[i], arguments[i]);
        }
        return cost;
    }

    private static double cost(Class<?> target, Class<?> source) {
        if (source == target) return 0;
        if (source == null) return target.isPrimitive() ? Double.POSITIVE_INFINITY : 1.5;
        if (target.isPrimitive()) return primitiveCost(target, source);
        if (!target.isAssignableFrom(source)) return Double.POSITIVE_INFINITY;
        if (target.isInterface()) return 0.25;
        int distance = 0;
        for (Class<?> type = source; type != null && type != target; type = type.getSuperclass()) {
            distance++;
        }
        return distance;
    }

    private static double primitiveCost(Class<?> target, Class<?> source) {
        Class<?> primitive = UNBOXED.get(source);
        if (primitive == null) return Double.POSITIVE_INFINITY;
        if (primitive == target) return 0.1;
        int from = NUMERIC.indexOf(primitive);
        int to = NUMERIC.indexOf(target);
        if (from < 0 || to <= from || target == char.class) return Double.POSITIVE_INFINITY;
        return (to - from + 1) * 0.1;
    }
}
