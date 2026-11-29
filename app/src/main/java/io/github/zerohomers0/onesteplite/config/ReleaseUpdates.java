package io.github.zerohomers0.onesteplite;

import java.io.IOException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONObject;

/** Checks the public repository's latest formal release. */
final class ReleaseUpdates {
    static final String REPOSITORY = "https://github.com/ZeroHomers0/OneStepLite";
    private static final String API = "https://api.github.com/repos/ZeroHomers0/OneStepLite/releases/latest";
    private static final Pattern VERSION = Pattern.compile("v?([0-9]{1,9})\\.([0-9]{1,9})\\.([0-9]{1,9})");

    private ReleaseUpdates() {}

    static String fetchTag() throws Exception {
        HttpsURLConnection connection = (HttpsURLConnection) new URL(API).openConnection();
        try {
            connection.setConnectTimeout(5000);
            connection.setReadTimeout(5000);
            connection.setInstanceFollowRedirects(false);
            connection.setRequestProperty("Accept", "application/vnd.github+json");
            if (connection.getResponseCode() != 200) throw new IOException("Release unavailable");
            try (var body = connection.getInputStream()) {
                byte[] bytes = body.readNBytes(256 * 1024 + 1);
                if (bytes.length > 256 * 1024) throw new IOException("Release response too large");
                JSONObject release = new JSONObject(new String(bytes, StandardCharsets.UTF_8));
                String tag = release.getString("tag_name");
                if (release.getBoolean("draft") || release.getBoolean("prerelease")
                        || !VERSION.matcher(tag).matches()) throw new IOException("Unexpected release");
                return tag;
            }
        } finally {
            connection.disconnect();
        }
    }

    static boolean newer(String tag, String installed) {
        var latest = VERSION.matcher(tag);
        var current = VERSION.matcher(installed);
        if (!latest.matches() || !current.matches()) return false;
        for (int i = 1; i <= 3; i++) {
            int order = Integer.compare(Integer.parseInt(latest.group(i)), Integer.parseInt(current.group(i)));
            if (order != 0) return order > 0;
        }
        return false;
    }

    static String page(String tag) {
        return REPOSITORY + "/releases/tag/" + tag;
    }
}
