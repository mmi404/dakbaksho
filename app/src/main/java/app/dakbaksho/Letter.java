package app.dakbaksho;

import android.content.Context;
import android.util.AtomicFile;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** One letter, kept as one private file on this phone. */
final class Letter {
    static final int SEALED = 0, ARRIVED = 1, OPENED = 2;
    /** Letters come with the morning post. */
    private static final LocalTime DELIVERY = LocalTime.of(9, 0);

    int id;
    String name, body;
    int latin, bangla;
    LocalDate written, due;
    int state = SEALED;

    /** Worked out from the calendar date each time, so it stays 9 am if the time zone changes. */
    long dueMillis() {
        return due.atTime(DELIVERY).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }

    boolean opensWith(String typed) {
        return key(typed).equals(key(name));
    }

    /** Ignores case, spacing and the different ways keyboards encode the same Bangla letter. */
    private static String key(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFC)
                .replaceAll("[\\u200B-\\u200D\\uFEFF]", "")
                .replaceAll("[\\s\\u00A0]+", " ").trim().toLowerCase(Locale.ROOT);
    }

    private static File dir(Context c) {
        File d = new File(c.getFilesDir(), "letters");
        d.mkdirs();
        return d;
    }

    /** All letters, soonest first. */
    static List<Letter> all(Context c) {
        List<Letter> out = new ArrayList<>();
        String[] names = dir(c).list();
        if (names != null) for (String n : names) {
            // AtomicFile may leave "7.bak" or "7.new" beside "7"; both belong to letter 7.
            String id = n.contains(".") ? n.substring(0, n.indexOf('.')) : n;
            if (!id.equals(n) && new File(dir(c), id).exists()) continue;
            Letter l = get(c, Integer.parseInt(id));
            if (l != null) out.add(l);
        }
        out.sort((a, b) -> a.due.equals(b.due) ? a.id - b.id : a.due.compareTo(b.due));
        return out;
    }

    static Letter get(Context c, int id) {
        try {
            Letter l = from(new JSONObject(new String(
                    new AtomicFile(new File(dir(c), "" + id)).readFully(), StandardCharsets.UTF_8)));
            l.id = id;
            return l;
        } catch (IOException | JSONException e) {
            return null;
        }
    }

    static Letter from(JSONObject o) throws JSONException {
        Letter l = new Letter();
        l.name = o.getString("name");
        l.body = o.getString("body");
        l.latin = o.getInt("latin");
        l.bangla = o.getInt("bangla");
        l.written = LocalDate.parse(o.getString("written"));
        l.due = LocalDate.parse(o.getString("due"));
        l.state = o.getInt("state");
        return l;
    }

    JSONObject json() throws JSONException {
        return new JSONObject().put("name", name).put("body", body)
                .put("latin", latin).put("bangla", bangla)
                .put("written", written.toString()).put("due", due.toString())
                .put("state", state);
    }

    boolean sameAs(Letter o) {
        return name.equals(o.name) && body.equals(o.body) && written.equals(o.written) && due.equals(o.due);
    }

    void save(Context c) throws IOException {
        if (id == 0) {
            id = Ui.prefs(c).getInt("lastId", 0) + 1;
            Ui.prefs(c).edit().putInt("lastId", id).commit();
        }
        AtomicFile f = new AtomicFile(new File(dir(c), "" + id));
        FileOutputStream out = f.startWrite();
        try {
            out.write(json().toString().getBytes(StandardCharsets.UTF_8));
            f.finishWrite(out);
        } catch (IOException | JSONException e) {
            f.failWrite(out);
            throw new IOException(e);
        }
    }

    void setState(Context c, int s) {
        int before = state;
        state = s;
        try {
            save(c);
        } catch (IOException e) {
            state = before;   // Disk full: it simply stays as it was and is tried again later.
        }
    }

    void delete(Context c) {
        new AtomicFile(new File(dir(c), "" + id)).delete();
        Post.cancel(c, id);
        Post.schedule(c);
    }
}
