package io.github.zerohomers0.onesteplite;

import java.util.Arrays;
import java.util.List;

public final class QuickAppOrderTest {
    private static int checks;
    private static void equal(Object actual, Object expected) {
        if (!expected.equals(actual)) throw new AssertionError(actual + " != " + expected);
        checks++;
    }
    public static void main(String[] args) {
        List<String> apps = List.of("recent/A", "often/B", "custom/C", "other/D");
        equal(QuickAppOrder.arrange(apps, List.of("custom/C", "often/B"), s -> s),
                List.of("custom/C", "often/B", "recent/A", "other/D"));
        equal(QuickAppOrder.arrange(apps, List.of("missing/Z", "custom/C", "custom/C"), s -> s),
                List.of("custom/C", "recent/A", "often/B", "other/D"));
        equal(QuickAppOrder.arrange(apps, List.of(), s -> s), apps);
        equal(QuickAppOrder.arrange(List.of("A", "A", "B"), List.of("B"), s -> s), List.of("B", "A"));
        equal(QuickAppOrder.decode(null), List.of());
        equal(QuickAppOrder.decode("A\nB\n\nA\n"), List.of("A", "B"));
        equal(QuickAppOrder.encode(Arrays.asList("A", null, "B", "", "A", "bad\nkey")), "A\nB");
        equal(QuickAppOrder.decode(QuickAppOrder.encode(List.of("custom/C", "often/B"))),
                List.of("custom/C", "often/B"));
        equal(QuickAppOrder.arrange(List.of("other/D", "often/B", "custom/C", "recent/A"),
                QuickAppOrder.decode("custom/C\noften/B"), s -> s),
                List.of("custom/C", "often/B", "other/D", "recent/A"));
        equal(apps, List.of("recent/A", "often/B", "custom/C", "other/D"));
        equal(QuickAppOrder.move(apps,"recent/A","other/D"),List.of("often/B","custom/C","other/D","recent/A"));
        equal(QuickAppOrder.move(apps,"other/D","recent/A"),List.of("other/D","recent/A","often/B","custom/C"));
        equal(QuickAppOrder.move(apps,"missing","recent/A"),apps);
        equal(QuickAppOrder.move(apps,"recent/A","missing"),apps);
        equal(QuickAppOrder.move(apps,"recent/A","recent/A"),apps);
        equal(QuickAppOrder.decode(QuickAppOrder.encode(QuickAppOrder.move(apps,"custom/C","often/B"))),
                List.of("recent/A","custom/C","often/B","other/D"));
        equal(apps,List.of("recent/A","often/B","custom/C","other/D"));
        var manual = new QuickAppOrder.Configuration(QuickAppOrder.Mode.MANUAL,List.of("custom/C","recent/A"),List.of("often/B"));
        equal(QuickAppOrder.Configuration.read(manual.encode(),null,true),manual);
        equal(manual.apply(apps,s->s),List.of("custom/C","recent/A"));
        var pinned = new QuickAppOrder.Configuration(QuickAppOrder.Mode.PINNED,manual.manual(),manual.pinned());
        equal(pinned.apply(apps,s->s),List.of("often/B","recent/A","custom/C","other/D"));
        var automatic = new QuickAppOrder.Configuration(QuickAppOrder.Mode.AUTOMATIC,manual.manual(),manual.pinned());
        equal(automatic.apply(apps,s->s),apps);
        equal(QuickAppOrder.Configuration.read("custom/C\nrecent/A",null,true).apply(apps,s->s),manual.manual());
        equal(QuickAppOrder.Configuration.read("",null,true).apply(apps,s->s),List.of());
        equal(QuickAppOrder.Configuration.read(null,"custom/C",true).apply(apps,s->s),
                List.of("custom/C","recent/A","often/B","other/D"));
        equal(QuickAppOrder.Configuration.read(null,"custom/C",false).apply(apps,s->s),List.of("custom/C"));
        System.out.println("QuickAppOrder: " + checks + " checks passed");
    }
}
