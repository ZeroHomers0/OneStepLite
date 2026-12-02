package io.github.zerohomers0.onesteplite;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.function.Function;

/** Pinned component order followed by the existing usage order, without duplicates. */
final class QuickAppOrder {
    static final int MAX_VISIBLE=20;
    private QuickAppOrder() {}

    static <T> List<T> visibleLimit(List<T> rows) {
        return rows.subList(0,Math.min(MAX_VISIBLE,rows.size()));
    }

    enum Mode { MANUAL, AUTOMATIC, PINNED }

    record Configuration(Mode mode, List<String> manual, List<String> pinned) {
        private static final String PREFIX = "order:";
        private static final String DIVIDER = "\n--\n";

        Configuration {
            manual = List.copyOf(manual);
            pinned = List.copyOf(pinned);
        }

        static boolean isEncoded(String saved) {
            return saved != null && saved.startsWith(PREFIX);
        }

        static Configuration read(String saved, String legacy, boolean applications) {
            if (isEncoded(saved)) {
                String[] parts = saved.split(DIVIDER, -1);
                if (parts.length == 3) {
                    try {
                        return new Configuration(Mode.valueOf(parts[0].substring(PREFIX.length())),
                                decode(parts[1]), decode(parts[2]));
                    } catch (IllegalArgumentException ignored) { /* Use the default order. */ }
                }
                return new Configuration(Mode.AUTOMATIC, List.of(), List.of());
            }
            List<String> keys = decode(saved == null ? legacy : saved);
            if (saved != null || legacy != null && !applications)
                return new Configuration(Mode.MANUAL, keys, List.of());
            return new Configuration(keys.isEmpty() ? Mode.AUTOMATIC : Mode.PINNED, List.of(), keys);
        }

        String encode() {
            return PREFIX + mode.name() + DIVIDER + QuickAppOrder.encode(manual)
                    + DIVIDER + QuickAppOrder.encode(pinned);
        }

        <T> List<T> apply(List<T> ranked, Function<T, String> key) {
            return switch (mode) {
                case AUTOMATIC -> ranked;
                case PINNED -> arrange(ranked, pinned, key);
                case MANUAL -> {
                    LinkedHashMap<String, T> available = new LinkedHashMap<>();
                    for (T item : ranked) available.putIfAbsent(key.apply(item), item);
                    List<T> selected = new ArrayList<>();
                    for (String id : manual) {
                        T item = available.remove(id);
                        if (item != null) selected.add(item);
                    }
                    yield selected;
                }
            };
        }
    }

    static List<String> decode(String saved) {
        LinkedHashSet<String> keys = new LinkedHashSet<>();
        if (saved != null) for (String key : saved.split("\n")) {
            if (!key.isEmpty()) keys.add(key);
        }
        return new ArrayList<>(keys);
    }

    static String encode(Iterable<String> keys) {
        LinkedHashSet<String> unique = new LinkedHashSet<>();
        for (String key : keys) if (key != null && !key.isEmpty() && !key.contains("\n")) unique.add(key);
        return String.join("\n", unique);
    }

    static List<String> move(List<String> order, String key, String target) {
        List<String> result=new ArrayList<>(order);
        int from=result.indexOf(key),to=result.indexOf(target);
        if(from<0 || to<0 || from==to)return result;
        result.remove(from);result.add(to,key);
        return result;
    }

    static <T> List<T> arrange(List<T> available, Iterable<String> pinned, Function<T, String> key) {
        LinkedHashMap<String, T> remaining = new LinkedHashMap<>();
        for (T app : available) remaining.putIfAbsent(key.apply(app), app);
        List<T> result = new ArrayList<>();
        for (String id : pinned) {
            T app = remaining.remove(id);
            if (app != null) result.add(app);
        }
        result.addAll(remaining.values());
        return result;
    }
}
