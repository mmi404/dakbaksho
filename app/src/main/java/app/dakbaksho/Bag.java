package app.dakbaksho;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/** The mail bag: every letter and the unfinished draft, on their way to another phone. */
final class Bag {
    static final int MAX = 32 << 20, CODE = 12;
    private static final byte[] MARK = {'D', 'A', 'K', 'B', 1};
    private static final int VERSION = 1, SALT = 16, IV = 12, SUM = 32, ROUNDS = 150000;

    /** Why a bag can't be used, as a message for the screen. */
    static final class Bad extends Exception {
        final int why;

        Bad(int why) {
            this.why = why;
        }
    }

    final List<Letter> letters = new ArrayList<>();
    private String draftBody = "", draftName = "", draftDue = "", name = "";
    private int latin, bangla;

    static Bag pack(Context c) {
        SharedPreferences p = Ui.prefs(c);
        Bag b = new Bag();
        b.letters.addAll(Letter.all(c));
        b.draftBody = p.getString("draftBody", "");
        b.draftName = p.getString("draftName", "");
        b.draftDue = p.getString("draftDue", "");
        b.name = p.getString("name", "");
        b.latin = p.getInt("latin", 0);
        b.bangla = p.getInt("bangla", 0);
        return b;
    }

    boolean isEmpty() {
        return letters.isEmpty() && draftBody.trim().isEmpty();
    }

    byte[] bytes() throws IOException {
        try {
            JSONArray all = new JSONArray();
            for (Letter l : letters) all.put(l.json());
            JSONObject o = new JSONObject().put("v", VERSION).put("letters", all)
                    .put("draftBody", draftBody).put("draftName", draftName).put("draftDue", draftDue)
                    .put("name", name).put("latin", latin).put("bangla", bangla);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (GZIPOutputStream z = new GZIPOutputStream(out)) {
                z.write(o.toString().getBytes(StandardCharsets.UTF_8));
            }
            return out.toByteArray();
        } catch (JSONException e) {
            throw new IOException(e);
        }
    }

    /** Checks everything before anything is saved. */
    static Bag from(byte[] bytes) throws Bad {
        try {
            JSONObject o = new JSONObject(new String(
                    read(new GZIPInputStream(new ByteArrayInputStream(bytes))), StandardCharsets.UTF_8));
            if (o.getInt("v") > VERSION) throw new Bad(R.string.move_update);
            Bag b = new Bag();
            JSONArray all = o.getJSONArray("letters");
            for (int i = 0; i < all.length(); i++) {
                Letter l = Letter.from(all.getJSONObject(i));
                if (l.name.trim().isEmpty() || !hand(l.latin) || !hand(l.bangla)
                        || l.state < Letter.SEALED || l.state > Letter.OPENED) throw new Bad(R.string.move_damaged);
                b.letters.add(l);
            }
            b.draftBody = o.getString("draftBody");
            b.draftName = o.getString("draftName");
            b.draftDue = o.getString("draftDue");
            if (!b.draftDue.isEmpty()) LocalDate.parse(b.draftDue);
            b.name = o.getString("name");
            b.latin = o.getInt("latin");
            b.bangla = o.getInt("bangla");
            if (!hand(b.latin) || !hand(b.bangla)) throw new Bad(R.string.move_damaged);
            return b;
        } catch (IOException | JSONException | DateTimeParseException e) {
            throw new Bad(R.string.move_damaged);
        }
    }

    private static boolean hand(int i) {
        return i >= 0 && i < Fonts.COUNT;
    }

    /** Adds the letters to this phone. Ones it already has are not doubled. All of them or none. */
    synchronized void unpack(Context c) throws IOException {
        List<Letter> here = Letter.all(c), added = new ArrayList<>();
        try {
            for (Letter l : letters) {
                Letter twin = null;
                for (Letter h : here) if (h.sameAs(l)) twin = h;
                if (twin == null) {
                    l.save(c);
                    added.add(l);
                    here.add(l);
                } else if (l.state > twin.state) {   // opened on one phone is opened on both
                    twin.setState(c, l.state);
                    if (l.state == Letter.OPENED) Post.cancel(c, twin.id);
                }
            }
        } catch (IOException e) {
            for (Letter l : added) l.delete(c);
            throw e;
        }
        SharedPreferences p = Ui.prefs(c);
        SharedPreferences.Editor e = p.edit();
        if (!p.contains("name") && !name.isEmpty())
            e.putString("name", name).putInt("latin", latin).putInt("bangla", bangla);
        if (p.getString("draftBody", "").trim().isEmpty() && !draftBody.trim().isEmpty()) {
            e.putString("draftBody", draftBody).putString("draftName", draftName)
                    .putInt("latin", latin).putInt("bangla", bangla);
            if (!draftDue.isEmpty()) e.putString("draftDue", draftDue);
        }
        e.apply();
        // A letter whose day passed during the move, or that was waiting unopened, is delivered here.
        for (Letter l : added) if (l.state == Letter.ARRIVED) Post.announce(c, l, false);
        Post.deliver(c, false);
    }

    /** Takes what was moved off this phone. */
    void remove(Context c) {
        for (Letter l : letters) l.delete(c);
        Ui.prefs(c).edit().remove("draftBody").remove("draftName").remove("draftDue").apply();
    }

    // ---- The same bag as a file, locked with a number ----

    /** One number per phone, so an older file still opens with what this phone shows. */
    static String code(Context c) {
        String code = Ui.prefs(c).getString("moveCode", null);
        if (code == null) {
            StringBuilder s = new StringBuilder();
            SecureRandom r = new SecureRandom();
            while (s.length() < CODE) s.append(r.nextInt(10));
            code = s.toString();
            Ui.prefs(c).edit().putString("moveCode", code).commit();
        }
        return code;
    }

    /** Mark, salt, iv, checksum, then the encrypted bag. */
    static byte[] lock(byte[] plain, String code) throws GeneralSecurityException, IOException {
        byte[] salt = new byte[SALT], iv = new byte[IV];
        SecureRandom r = new SecureRandom();
        r.nextBytes(salt);
        r.nextBytes(iv);
        byte[] body = cipher(Cipher.ENCRYPT_MODE, code, salt, iv).doFinal(plain);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(MARK);
        out.write(salt);
        out.write(iv);
        out.write(sum(salt, iv, body));
        out.write(body);
        return out.toByteArray();
    }

    /** The checksum tells a damaged file from a wrong number. */
    static void check(byte[] file) throws Bad {
        int at = MARK.length + SALT + IV;
        if (file.length <= at + SUM || !Arrays.equals(Arrays.copyOf(file, 4), Arrays.copyOf(MARK, 4)))
            throw new Bad(R.string.move_damaged);
        if (file[4] > MARK[4]) throw new Bad(R.string.move_update);
        try {
            if (!Arrays.equals(Arrays.copyOfRange(file, at, at + SUM), sum(
                    Arrays.copyOfRange(file, MARK.length, MARK.length + SALT),
                    Arrays.copyOfRange(file, MARK.length + SALT, at),
                    Arrays.copyOfRange(file, at + SUM, file.length)))) throw new Bad(R.string.move_damaged);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    static Bag unlock(byte[] file, String code) throws Bad {
        check(file);
        int at = MARK.length + SALT + IV;
        try {
            return from(cipher(Cipher.DECRYPT_MODE, code,
                    Arrays.copyOfRange(file, MARK.length, MARK.length + SALT),
                    Arrays.copyOfRange(file, MARK.length + SALT, at))
                    .doFinal(file, at + SUM, file.length - at - SUM));
        } catch (AEADBadTagException e) {
            throw new Bad(R.string.move_wrong);
        } catch (GeneralSecurityException e) {
            throw new Bad(R.string.move_damaged);
        }
    }

    private static Cipher cipher(int mode, String code, byte[] salt, byte[] iv) throws GeneralSecurityException {
        byte[] key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(new PBEKeySpec(code.toCharArray(), salt, ROUNDS, 256)).getEncoded();
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(mode, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
        return c;
    }

    private static byte[] sum(byte[]... parts) throws GeneralSecurityException {
        MessageDigest d = MessageDigest.getInstance("SHA-256");
        for (byte[] p : parts) d.update(p);
        return d.digest();
    }

    static byte[] read(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] part = new byte[16384];
        for (int n; (n = in.read(part)) > 0; ) {
            out.write(part, 0, n);
            if (out.size() > MAX) throw new IOException("too large");
        }
        return out.toByteArray();
    }
}
