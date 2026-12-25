package app.dakbaksho;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * The only thing that ever leaves the phone: {"users":1,"letters":2}, meaning "one more person,
 * two more letters". No id, no name, no date, no text. Unsent counts wait for a connection.
 */
final class Count {
    private static boolean busy;

    static void letter(Context c) {
        SharedPreferences p = Ui.prefs(c);
        p.edit().putInt("letters", p.getInt("letters", 0) + 1).apply();
        send(c);
    }

    static synchronized void send(Context c) {
        if (BuildConfig.COUNT_URL.isEmpty() || busy) return;
        SharedPreferences p = Ui.prefs(c);
        int users = p.getInt("users", 1), letters = Math.min(20, p.getInt("letters", 0));
        if (users + letters == 0) return;
        busy = true;
        new Thread(() -> {
            try {
                HttpURLConnection h = (HttpURLConnection) new URL(BuildConfig.COUNT_URL).openConnection();
                h.setConnectTimeout(10000);
                h.setReadTimeout(10000);
                h.setDoOutput(true);
                h.setRequestProperty("Content-Type", "application/json");
                h.setRequestProperty("User-Agent", "dakbaksho");   // the default names the phone model
                try (OutputStream o = h.getOutputStream()) {
                    o.write(("{\"users\":" + users + ",\"letters\":" + letters + "}").getBytes());
                }
                if (h.getResponseCode() == 204) sent(p, letters);
                h.disconnect();
            } catch (Exception offline) {
                // Tried again the next time the app is opened.
            } finally {
                done();
            }
        }).start();
    }

    private static synchronized void sent(SharedPreferences p, int letters) {
        p.edit().putInt("users", 0).putInt("letters", p.getInt("letters", 0) - letters).apply();
    }

    private static synchronized void done() {
        busy = false;
    }
}
