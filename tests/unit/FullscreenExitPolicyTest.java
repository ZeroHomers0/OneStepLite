package io.github.zerohomers0.onesteplite;

public final class FullscreenExitPolicyTest {
    private static int checks;

    public static void main(String[] args) {
        TopTaskState.Key key = new TopTaskState.Key(7, 0, "token");
        TopTaskState.Key clone = new TopTaskState.Key(7, 999, "token");
        FullscreenExitPolicy policy = new FullscreenExitPolicy();
        check(!policy.observe(null, true, true, 1), "missing key is ignored");
        check(!policy.observe(key, true, true, 1), "fullscreen main starts an episode without exit");
        check(policy.observe(key, true, true, 6), "moving that episode into TOP requests one exit");
        check(policy.requested(key), "requested episode is recorded");
        check(!policy.observe(key, true, true, 6), "a second mode6 signal does not repeat the exit");
        check(!policy.observe(clone, true, true, 6), "clone user has an independent episode");
        check(!policy.observe(clone, true, true, 1), "clone can start its own fullscreen episode");
        check(policy.observe(clone, true, true, 6), "clone episode gets its own exit request");
        check(!policy.observe(key, false, false, 1), "leaving fullscreen clears the episode");
        check(!policy.requested(key), "cleared episode is no longer requested");
        check(!policy.observe(key, true, true, 6), "mode6 without a prior episode is ignored");
        check(!policy.observe(key, true, true, 1), "fresh fullscreen episode starts again");
        check(policy.observe(key, true, true, 6), "fresh episode can request again");
        policy.clear();
        check(!policy.requested(key) && !policy.requested(clone), "clear drops every request");
        System.out.println("FullscreenExitPolicy checks=" + checks + " passed");
    }

    private static void check(boolean value, String message) {
        checks++;
        if (!value) throw new AssertionError(message);
    }
}