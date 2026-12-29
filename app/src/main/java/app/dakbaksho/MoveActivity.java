package app.dakbaksho;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.io.InputStream;
import java.security.GeneralSecurityException;

/** Moving house: takes all the letters from the old phone to the new one, over Wi-Fi or as a locked file. */
public final class MoveActivity extends Activity implements Pair.Events {
    private static final int PICK = 1;

    private MoveView stage;
    private EditText digits;
    private ScrollView scroll;
    private LinearLayout words, foot;
    private Pair pair;
    private Bag bag;        // on the old phone
    private byte[] file;    // on the new phone, still locked
    private boolean sending, start, seeking, wifi = true, busy, askSetup, asked, end;
    private int turn;       // goes up with every screen, so late answers from other threads are dropped

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        scroll = new ScrollView(this);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);

        FrameLayout top = new FrameLayout(this);
        stage = new MoveView(this);
        top.addView(stage, new FrameLayout.LayoutParams(-1, -2));
        digits = new EditText(this);   // lies over the envelope, which draws what is typed
        digits.setBackground(null);
        digits.setTextColor(Color.TRANSPARENT);
        digits.setHintTextColor(Color.TRANSPARENT);
        digits.setHint(R.string.type_hint);
        digits.setCursorVisible(false);
        digits.setLongClickable(false);
        digits.setInputType(InputType.TYPE_CLASS_NUMBER);
        digits.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        digits.setFilters(new InputFilter[]{new InputFilter.LengthFilter(Bag.CODE)});
        digits.setVisibility(View.GONE);
        digits.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable s) {
                if (file == null || busy) return;
                stage.code(s.toString(), Bag.CODE);
                if (s.length() == Bag.CODE) unlock(s.toString());
            }
        });
        top.addView(digits, new FrameLayout.LayoutParams(-1, -1));
        page.addView(top);

        words = new LinearLayout(this);
        words.setOrientation(LinearLayout.VERTICAL);
        words.setPadding(dp(20), dp(20), dp(20), dp(16));
        page.addView(words);
        scroll.addView(page);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        foot = new LinearLayout(this);
        foot.setOrientation(LinearLayout.VERTICAL);
        LinearLayout base = new LinearLayout(this);
        base.setOrientation(LinearLayout.VERTICAL);
        foot.setPadding(dp(20), dp(4), dp(20), dp(12));
        base.addView(foot);
        root.addView(base);
        setContentView(root);
        Ui.edgeToEdge(this, root, stage, base);

        Uri given = Intent.ACTION_VIEW.equals(getIntent().getAction()) ? getIntent().getData() : null;
        if (given != null && state == null) open(given);
        else choose();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!askSetup) return;
        if (SetupActivity.missing(this) == 0) fresh(null);
        else if (!asked) after(2500, this::setup);   // looked away before it could open
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        hangUp();
        turn++;
    }

    @Override
    @SuppressLint("GestureBackNavigation")   // the manifest keeps this one on the classic way back
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (start) super.onBackPressed();
        else if (end) leave();
        else choose();
    }

    private int dp(float v) {
        return Ui.dp(this, v);
    }

    private void hangUp() {
        if (pair != null) pair.close();
        pair = null;
    }

    // ---- Building one screen ----

    private void screen(CharSequence title, CharSequence text) {
        turn++;
        start = seeking = busy = askSetup = asked = end = false;
        words.removeAllViews();
        foot.removeAllViews();
        digits.setVisibility(View.GONE);
        getSystemService(InputMethodManager.class).hideSoftInputFromWindow(digits.getWindowToken(), 0);
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        TextView t = Ui.text(this, title, 24, Ui.BLACK, Ui.MEDIUM);
        if (Build.VERSION.SDK_INT >= 28) t.setAccessibilityHeading(true);
        t.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        words.addView(t);
        if (text != null) note(text, 16);
        scroll.scrollTo(0, 0);
        words.setAlpha(0);
        words.setTranslationY(dp(10));
        words.animate().alpha(1).translationY(0).setDuration(260).start();
    }

    private TextView note(CharSequence text, int size) {
        TextView t = Ui.text(this, text, size, Ui.MUTED, null);
        t.setPadding(0, dp(8), 0, 0);
        words.addView(t);
        return t;
    }

    /** Numbered with little red stamps. */
    private void steps(int... lines) {
        for (int i = 0; i < lines.length; i++) {
            LinearLayout row = new LinearLayout(this);
            row.setBaselineAligned(false);
            TextView n = Ui.text(this, number(i + 1), 14, 0xFFFFFFFF, Ui.MEDIUM);
            n.setGravity(Gravity.CENTER);
            n.setIncludeFontPadding(false);
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(Ui.BOX);
            n.setBackground(g);
            row.addView(n, new LinearLayout.LayoutParams(dp(26), dp(26)));
            TextView t = Ui.text(this, getString(lines[i]), 16, Ui.BLACK, null);
            t.setPadding(dp(12), dp(2), 0, 0);
            row.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
            p.topMargin = dp(12);
            words.addView(row, p);
        }
    }

    private void button(int label, boolean main, Runnable tap) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(4);
        foot.addView(Ui.button(this, label, main ? Ui.BOX : 0, main ? 0xFFFFFFFF : Ui.BOX, tap), p);
    }

    /** A big button that says what it does, with the post box and which way the letters go. */
    private void card(int title, int why, boolean out, Runnable tap) {
        int ink = out ? 0xFFFFFFFF : Ui.BLACK;
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(84));
        row.setPadding(dp(14), dp(12), dp(16), dp(14));
        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.ic_box);
        icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        icon.setScaleX(1.3f);
        icon.setScaleY(1.3f);
        FrameLayout round = new FrameLayout(this);
        GradientDrawable disc = new GradientDrawable();
        disc.setShape(GradientDrawable.OVAL);
        disc.setColor(out ? 0xFFF8DE7E : 0xFFFBEBB0);
        round.setBackground(disc);
        round.setClipToOutline(true);
        round.addView(icon, new FrameLayout.LayoutParams(-1, -1));
        row.addView(round, new LinearLayout.LayoutParams(dp(54), dp(54)));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(14), 0, dp(10), 0);
        col.addView(Ui.text(this, getString(title), 18, ink, Ui.MEDIUM));
        TextView y = Ui.text(this, getString(why), 14, ink, null);
        y.setPadding(0, dp(2), 0, 0);
        col.addView(y);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        ImageView arrow = new ImageView(this);
        arrow.setImageResource(R.drawable.ic_arrow);
        arrow.setImageTintList(ColorStateList.valueOf(ink));
        if (!out) arrow.setRotation(90);   // down, into this phone
        row.addView(arrow);
        GradientDrawable dark = new GradientDrawable(), light = new GradientDrawable();
        dark.setColor(out ? 0xFF8E0F0D : Ui.ENVELOPE_DARK);
        light.setColor(out ? Ui.BOX : Ui.ENVELOPE);
        dark.setCornerRadius(dp(6));
        light.setCornerRadius(dp(6));
        LayerDrawable paper = new LayerDrawable(new android.graphics.drawable.Drawable[]{dark, light});
        paper.setLayerInset(1, 0, 0, 0, dp(3));
        row.setBackground(new RippleDrawable(ColorStateList.valueOf(out ? 0x40FFFFFF : 0x33CB1F1C), paper, null));
        row.setAccessibilityDelegate(Ui.BUTTON);
        row.setOnClickListener(v -> tap.run());
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(12);
        words.addView(row, p);
    }

    /** For screens where the picture says most of it. */
    private void centre() {
        for (int i = 0; i < words.getChildCount(); i++)
            if (words.getChildAt(i) instanceof TextView) ((TextView) words.getChildAt(i)).setGravity(Gravity.CENTER);
    }

    private String number(int n) {
        return String.format(getResources().getConfiguration().getLocales().get(0), "%d", n);
    }

    private void say(int what) {
        Toast.makeText(this, what, Toast.LENGTH_LONG).show();
    }

    private void awake() {
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    // ---- The screens ----

    private void choose() {
        hangUp();
        file = null;
        screen(getString(R.string.move_title), getString(R.string.move_which));
        start = true;
        stage.show(MoveView.CHOOSE);
        card(R.string.move_old, R.string.move_old_why, true, this::old);
        card(R.string.move_new, R.string.move_new_why, false, this::seek);
    }

    private void old() {
        bag = Bag.pack(this);
        if (bag.isEmpty()) {
            say(R.string.move_empty);
            return;
        }
        sending = true;
        hangUp();
        pair = new Pair(this, bag, this);
        waitForNew();
    }

    private void waitForNew() {
        screen(getString(R.string.wait_title), null);
        awake();
        stage.show(MoveView.WAIT);
        steps(R.string.wait_get, R.string.wait_open, R.string.wait_choose);
        note(getString(R.string.wait_wifi), 15).setPadding(0, dp(16), 0, 0);
        button(R.string.send_file, false, this::pack);
    }

    private void seek() {
        sending = false;
        wifi = true;
        hangUp();
        pair = new Pair(this, null, this);
        seeking();
    }

    private void seeking() {
        screen(getString(R.string.seek_title), null);
        awake();
        seeking = true;
        stage.show(MoveView.SEEK);
        steps(R.string.seek_open, R.string.seek_choose);
        TextView n = note(getString(wifi ? R.string.seek_wifi : R.string.seek_no_wifi), 15);
        n.setPadding(0, dp(16), 0, 0);
        if (!wifi) {
            n.setTextColor(Ui.BOX);
            button(R.string.wifi_settings, true, () -> startActivity(new Intent(Settings.ACTION_WIFI_SETTINGS)));
        }
        button(R.string.have_file, false, this::pick);
    }

    // ---- What the other phone does ----

    @Override
    public void wifi(boolean on) {
        if (wifi == on) return;
        wifi = on;
        if (seeking) seeking();
    }

    @Override
    public void number(String six) {
        screen(getString(R.string.same_title), getString(sending ? R.string.same_old : R.string.same_new));
        centre();
        awake();
        stage.code(six, 6);
        if (!sending) return;
        button(R.string.same_yes, true, () -> {
            if (pair != null) pair.answer(true);
        });
        button(R.string.same_no, false, () -> {
            if (pair != null) pair.answer(false);
            waitForNew();
        });
    }

    @Override
    public void moving() {
        screen(getString(R.string.moving_title), getString(R.string.moving_text));
        centre();
        awake();
        stage.show(MoveView.FLY);
    }

    @Override
    public void moved(Bag b) {
        if (!sending) {
            // Even a single letter deserves to be seen flying.
            after(1400, () -> arrived(b));
            return;
        }
        after(1400, () -> {
            hangUp();
            screen(title(b), getString(R.string.moved_old));
            centre();
            end = true;
            stage.done(count(b));
            button(R.string.keep_here, true, this::leave);
            button(R.string.remove_here, false, () -> new AlertDialog.Builder(this)
                    .setTitle(R.string.remove_title).setMessage(R.string.remove_text)
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(R.string.remove_here, (d, w) -> {
                        b.remove(this);
                        leave();
                    }).show());
        });
    }

    @Override
    public void lost() {
        say(R.string.move_lost);
        if (sending) waitForNew();
        else seeking();
    }

    @Override
    public void failed(int why) {
        say(why);
        choose();
    }

    private void after(int ms, Runnable r) {
        int mine = turn;
        stage.postDelayed(() -> { if (mine == turn) r.run(); }, ms);
    }

    private String title(Bag b) {
        int n = b.letters.size();
        return n == 0 ? getString(R.string.moved_draft) : getResources().getQuantityString(R.plurals.moved, n, number(n));
    }

    private String count(Bag b) {
        return b.letters.isEmpty() ? "" : number(b.letters.size());
    }

    private void arrived(Bag b) {
        hangUp();
        file = null;
        stage.done(count(b));
        fresh(b);
        if (askSetup) after(3500, this::setup);   // time to read it first
    }

    /** The last screen on the new phone. @param b null when coming back from the access screen */
    private void fresh(Bag b) {
        boolean missing = SetupActivity.missing(this) > 0;
        if (b == null) {   // same screen, but everything is allowed now
            foot.removeAllViews();
            words.removeViews(2, words.getChildCount() - 2);
            askSetup = false;
        } else screen(title(b), getString(R.string.moved_new));
        end = true;
        if (missing) {
            askSetup = true;
            note(getString(R.string.moved_setup), 16);
            button(R.string.next, true, () -> {
                asked = false;
                setup();
            });
        }
        button(R.string.setup_done, !missing, this::leave);
        centre();
    }

    private void setup() {
        if (!hasWindowFocus() || asked) return;
        asked = true;   // by itself only once
        Ui.prefs(this).edit().putBoolean("setupShown", true).apply();
        startActivity(new Intent(this, SetupActivity.class));
    }

    private void leave() {
        startActivity(new Intent(this, HomeActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP
                        | (isTaskRoot() ? Intent.FLAG_ACTIVITY_NEW_TASK : 0)));
        finish();
    }

    // ---- As a file ----

    private void pack() {
        hangUp();
        screen(getString(R.string.packing), null);
        String code = Bag.code(this);
        int mine = turn;
        new Thread(() -> {
            Uri at = null;
            try {
                at = BagFile.write(this, Bag.lock(bag.bytes(), code));
            } catch (IOException | GeneralSecurityException e) {
                // Told below.
            }
            Uri u = at;
            runOnUiThread(() -> {
                if (mine != turn) return;
                if (u == null) {
                    say(R.string.move_failed);
                    choose();
                } else packed(u, code);
            });
        }).start();
    }

    private void packed(Uri u, String code) {
        screen(getString(R.string.file_title), null);
        awake();
        stage.code(code, Bag.CODE);
        steps(R.string.file_send, R.string.file_open, R.string.file_type);
        button(R.string.file_button, true, () -> {
            Intent i = new Intent(Intent.ACTION_SEND).setType(BagFile.TYPE).putExtra(Intent.EXTRA_STREAM, u)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            i.setClipData(ClipData.newRawUri(BagFile.NAME, u));
            startActivity(Intent.createChooser(i, null));
        });
    }

    @SuppressWarnings("deprecation")   // the newer way comes from a library
    private void pick() {
        try {
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), PICK);
        } catch (ActivityNotFoundException e) {
            say(R.string.move_failed);
        }
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        if (request == PICK && result == RESULT_OK && data != null && data.getData() != null) open(data.getData());
    }

    private void open(Uri u) {
        hangUp();
        sending = false;
        screen(getString(R.string.unpacking), null);
        int mine = turn;
        new Thread(() -> {
            byte[] got = null;
            try (InputStream in = getContentResolver().openInputStream(u)) {
                byte[] b = Bag.read(in);
                Bag.check(b);
                got = b;
            } catch (Bag.Bad e) {
                runOnUiThread(() -> { if (mine == turn) failed(e.why); });
                return;
            } catch (IOException | RuntimeException e) {   // whatever the other app throws at us
                runOnUiThread(() -> { if (mine == turn) failed(R.string.move_damaged); });
                return;
            }
            byte[] b = got;
            runOnUiThread(() -> { if (mine == turn) type(b); });
        }).start();
    }

    private void type(byte[] locked) {
        screen(getString(R.string.type_title), getString(R.string.type_text));
        file = locked;
        digits.setText("");
        digits.setVisibility(View.VISIBLE);
        stage.code("", Bag.CODE);
        digits.requestFocus();
        digits.postDelayed(() -> getSystemService(InputMethodManager.class).showSoftInput(digits, 0), 250);
    }

    private void unlock(String code) {
        busy = true;
        byte[] locked = file;
        int mine = turn;
        new Thread(() -> {
            Bag b = null;
            int why = 0;
            try {
                b = Bag.unlock(locked, code);
                b.unpack(this);
            } catch (Bag.Bad e) {
                why = e.why;
            } catch (IOException e) {
                why = R.string.move_failed;
            }
            Bag got = b;
            int trouble = why;
            runOnUiThread(() -> {
                if (mine != turn) return;
                busy = false;
                if (trouble == 0) {
                    moving();
                    moved(got);
                } else if (trouble == R.string.move_wrong) {
                    say(trouble);
                    Ui.shake(stage);
                    digits.setText("");
                } else failed(trouble);
            });
        }).start();
    }
}
