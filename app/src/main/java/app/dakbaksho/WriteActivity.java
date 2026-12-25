package app.dakbaksho;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.time.LocalDate;
import java.time.ZoneId;

/** A sheet of paper, a signature and a choice of handwriting. Sealing it asks for the day. */
public final class WriteActivity extends Activity {
    private EditText body, name;
    private LinearLayout hands;
    private LocalDate due;
    private int latin, bangla;
    private boolean sealed;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        SharedPreferences p = Ui.prefs(this);
        latin = p.getInt("latin", 0);
        bangla = p.getInt("bangla", 0);
        LocalDate tomorrow = LocalDate.now().plusDays(1);
        String kept = p.getString("draftDue", null);
        due = kept == null ? LocalDate.of(LocalDate.now().getYear() + 1, 1, 1) : LocalDate.parse(kept);
        if (due.isBefore(tomorrow)) due = tomorrow;

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        LinearLayout top = row();
        top.setPadding(dp(16), dp(6), dp(12), dp(6));
        top.addView(Ui.text(this, getString(R.string.write), 18, Ui.BLACK, Ui.MEDIUM),
                new LinearLayout.LayoutParams(0, -2, 1));
        top.addView(Ui.button(this, R.string.seal, Ui.BOX, 0xFFFFFFFF, this::seal));
        root.addView(top);
        root.addView(rule());

        body = new Ruled.Edit(this);
        body.setHint(R.string.hint_body);
        body.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_TEXT_FLAG_AUTO_CORRECT);
        body.setImeOptions(EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        body.setVerticalScrollBarEnabled(true);
        body.setText(p.getString("draftBody", ""));
        root.addView(body, new LinearLayout.LayoutParams(-1, 0, 1));
        root.addView(rule());

        LinearLayout sign = row();
        sign.setPadding(dp(16), 0, dp(16), 0);
        sign.addView(Ui.text(this, getString(R.string.from), 15, Ui.MUTED, null));
        name = new EditText(this);
        name.setBackground(null);
        name.setHint(R.string.hint_name);
        name.setTextSize(24);
        name.setTextColor(Ui.INK);
        name.setHintTextColor(0x801C2E70);
        name.setMinHeight(dp(52));
        name.setPadding(dp(12), 0, 0, 0);
        name.setSingleLine();
        name.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        name.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        name.setFilters(new InputFilter[]{new InputFilter.LengthFilter(40)});
        name.setText(p.getString("draftName", p.getString("name", "")));
        sign.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(sign);
        root.addView(rule());

        hands = row();
        hands.setPadding(dp(8), 0, dp(8), 0);
        HorizontalScrollView strip = new HorizontalScrollView(this);
        strip.setHorizontalScrollBarEnabled(false);
        strip.addView(hands);
        root.addView(strip);

        setContentView(root);
        Ui.edgeToEdge(this, root, root, root);
        boolean bn = Ui.bangla(this);
        for (int i = 0; i < Fonts.COUNT * 2; i++) addHand(i < Fonts.COUNT == bn, i % Fonts.COUNT);
        refresh();
        body.setSelection(body.length());
        body.requestFocus();
        if (body.length() == 0) getWindow().setSoftInputMode(
                android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE
                        | android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
    }

    private int dp(float v) {
        return Ui.dp(this, v);
    }

    private LinearLayout row() {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        return r;
    }

    private View rule() {
        View v = new View(this);
        v.setBackgroundColor(Ui.RULE);
        v.setLayoutParams(new LinearLayout.LayoutParams(-1, Math.max(1, dp(1))));
        return v;
    }

    private void addHand(boolean isBangla, int i) {
        String sample = getString(isBangla ? R.string.sample_bangla : R.string.sample_latin);
        TextView t = Ui.text(this, sample, 19, Ui.INK,
                Fonts.pair(this, isBangla ? latin : i, isBangla ? i : bangla, sample));
        t.setIncludeFontPadding(false);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(52));
        t.setPadding(dp(10), 0, dp(10), 0);
        t.setContentDescription(sample + ", " + getString(R.string.hand, i + 1));
        t.setTag(isBangla ? Fonts.COUNT + i : i);
        t.setOnClickListener(v -> {
            if (isBangla) bangla = i;
            else latin = i;
            refresh();
        });
        hands.addView(t);
    }

    private void refresh() {
        body.setTypeface(Fonts.pair(this, latin, bangla, body.getText()));
        Typeface sign = Fonts.pair(this, latin, bangla, name.getText());
        name.setTypeface(sign);
        for (int i = 0; i < hands.getChildCount(); i++) {
            View v = hands.getChildAt(i);
            int tag = (int) v.getTag();
            boolean on = tag == latin || tag == Fonts.COUNT + bangla;
            v.setSelected(on);
            GradientDrawable g = new GradientDrawable();
            g.setColor(on ? 0xFFDCE8F6 : 0);
            v.setBackground(g);
        }
    }

    private void pickDate(Runnable then) {
        DatePickerDialog d = new DatePickerDialog(this, (v, y, m, day) -> {
            due = LocalDate.of(y, m + 1, day);
            then.run();
        }, due.getYear(), due.getMonthValue() - 1, due.getDayOfMonth());
        d.getDatePicker().setMinDate(LocalDate.now().plusDays(1)
                .atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli());
        d.show();
    }

    private void seal() {
        if (body.getText().toString().trim().isEmpty()) {
            nudge(body, R.string.need_body);
            return;
        }
        String who = name.getText().toString().trim();
        if (who.isEmpty()) {
            nudge(name, R.string.need_name);
            return;
        }
        askDay(who);
    }

    /** The last step: which day the letter opens. */
    private void askDay(String who) {
        LocalDate today = LocalDate.now();
        // The draft may have been left open past midnight.
        if (!due.isAfter(today)) due = today.plusDays(1);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(12), dp(12), dp(12), 0);
        LinearLayout days = new LinearLayout(this);
        days.setOrientation(LinearLayout.VERTICAL);
        col.addView(days);
        TextView note = Ui.text(this, "", 15, Ui.MUTED, null);
        note.setPadding(dp(12), dp(12), dp(12), dp(4));
        note.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        col.addView(note);

        int[] names = {R.string.day_new_year, R.string.day_month, R.string.day_half, R.string.day_year};
        LocalDate[] dates = {LocalDate.of(today.getYear() + 1, 1, 1),
                today.plusMonths(1), today.plusMonths(6), today.plusYears(1)};
        Runnable[] show = new Runnable[1];
        show[0] = () -> {
            days.removeAllViews();
            boolean listed = false;
            for (int i = 0; i < names.length; i++) {
                LocalDate d = dates[i];
                boolean on = !listed && d.equals(due);
                listed |= on;
                days.addView(day(names[i], Ui.date(this, d), on, () -> {
                    due = d;
                    show[0].run();
                }));
            }
            days.addView(day(R.string.day_other, listed ? getString(R.string.calendar) : Ui.date(this, due),
                    !listed, () -> pickDate(show[0])));
            note.setText(getString(R.string.seal_text, Ui.date(this, due), who));
        };
        show[0].run();

        ScrollView scroll = new ScrollView(this);
        scroll.addView(col);
        new AlertDialog.Builder(this).setTitle(R.string.seal_title).setView(scroll)
                .setNegativeButton(R.string.keep_writing, null)
                .setPositiveButton(R.string.seal, (d, w) -> {
                    if (due.isAfter(LocalDate.now())) post(who);
                    else askDay(who);
                }).show();
    }

    private View day(int label, String when, boolean on, Runnable tap) {
        LinearLayout r = row();
        r.setMinimumHeight(dp(52));
        r.setPadding(dp(12), dp(6), dp(12), dp(6));
        r.addView(Ui.text(this, getString(label), 16, Ui.BLACK, on ? Ui.MEDIUM : null),
                new LinearLayout.LayoutParams(0, -2, 1));
        r.addView(Ui.text(this, when, 15, on ? Ui.BOX : Ui.MUTED, on ? Ui.MEDIUM : null));
        GradientDrawable g = new GradientDrawable();
        g.setColor(on ? 0xFFDCE8F6 : 0);
        g.setCornerRadius(dp(4));
        r.setBackground(g);
        r.setSelected(on);
        r.setAccessibilityDelegate(Ui.BUTTON);
        r.setOnClickListener(v -> tap.run());
        return r;
    }

    private void nudge(EditText field, int why) {
        field.requestFocus();
        Ui.shake(field);
        Toast.makeText(this, why, Toast.LENGTH_LONG).show();
    }

    private void post(String who) {
        if (sealed) return;
        Letter l = new Letter();
        l.name = who;
        l.body = body.getText().toString().trim();
        l.latin = latin;
        l.bangla = bangla;
        l.written = LocalDate.now();
        l.due = due;
        try {
            l.save(this);
        } catch (IOException e) {
            Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show();
            return;   // still on the page, nothing lost
        }
        sealed = true;
        Ui.prefs(this).edit().remove("draftBody").remove("draftName").remove("draftDue")
                .putString("name", who).putInt("latin", latin).putInt("bangla", bangla).apply();
        Post.schedule(this);
        Count.letter(this);
        setResult(RESULT_OK, new Intent().putExtra("due", Ui.date(this, due)));
        finish();
    }

    /** Unfinished letters are kept. */
    @Override
    protected void onPause() {
        super.onPause();
        if (!sealed) Ui.prefs(this).edit().putString("draftBody", body.getText().toString())
                .putString("draftName", name.getText().toString()).putString("draftDue", due.toString())
                .putInt("latin", latin).putInt("bangla", bangla).apply();
    }
}
