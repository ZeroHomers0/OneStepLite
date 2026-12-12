package io.github.zerohomers0.onesteplite;

import java.util.ArrayDeque;
import java.util.ArrayList;

import static io.github.zerohomers0.onesteplite.SettingsNavigation.*;

public final class SettingsFlowTest {
    private static int checks;
    private static void check(boolean ok) {
        checks++;
        if (!ok) throw new AssertionError("settings flow " + checks);
    }

    public static void main(String[] args) {
        var nav = new SettingsNavigation(-1);
        check(nav.parent(CONTACTS)==SHORTCUTS && nav.parent(SHORTCUTS)==HOME);
        nav.entering(CONTACTS, SHARE);
        check(new SettingsNavigation(nav.origin()).parent(SHARE)==CONTACTS);
        nav.entering(SHARING, SHARE);
        check(nav.parent(SHARE)==SHARING);
        nav.entering(SHORTCUTS, APPS);
        check(nav.parent(APPS)==SHORTCUTS && nav.parent(LANDSCAPE)==WINDOWS);
        var main = new ArrayDeque<Runnable>();
        var worker = new ArrayDeque<Runnable>();
        var writes = new ArrayList<WorkspaceOptions>();
        var failures = new ArrayList<WorkspaceOptions>();
        var initial = WorkspaceOptions.DEFAULT;
        var first = initial.withShowTime(false);
        var second = first.withShowDate(false);
        var last = second.withKeepOnLock(true);
        var queue = new SettingsWrites(initial,worker::add,main::add,options -> {
            writes.add(options);
            return options != second;
        },failures::add);
        queue.save(first);
        queue.save(second);
        queue.save(last);
        check(writes.isEmpty() && worker.size()==1 && queue.current()==last);
        worker.remove().run();
        main.remove().run();
        check(worker.size()==1 && writes.get(0)==first && failures.isEmpty());
        worker.remove().run();
        main.remove().run();
        check(writes.size()==2 && writes.get(1)==last && !last.showDate && !last.showTime && last.keepOnLock);
        queue.save(second);
        worker.remove().run();
        main.remove().run();
        check(queue.current()==last && failures.get(0)==last && writes.get(3)==last);
        queue.save(second);
        queue.save(first);
        worker.remove().run();
        main.remove().run();
        check(queue.current()==first && failures.size()==1);
        worker.remove().run();
        main.remove().run();
        check(writes.get(writes.size()-1)==first && worker.isEmpty() && main.isEmpty());
        System.out.println("Settings navigation and serial saves checks="+checks+" passed");
    }
}
