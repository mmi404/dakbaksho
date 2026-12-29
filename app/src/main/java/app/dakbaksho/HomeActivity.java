package app.dakbaksho;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

/** The name, the letters that have arrived, and one button. Sealed letters are not shown. */
public final class HomeActivity extends Activity {
    private LinearLayout page;
    private SlotView slot;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setClipChildren(false);

        FrameLayout head = new FrameLayout(this);
        head.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xFFAE1614, 0xFFDA2825, Ui.BOX, 0xFFA31311}));
        TextView mark = Ui.text(this, getString(R.string.wordmark), 44, Ui.ENAMEL,
                Typeface.createFromAsset(getAssets(), "bn3.ttf"));
        mark.setIncludeFontPadding(false);
        mark.setGravity(Gravity.CENTER);
        mark.setPadding(0, dp(10), 0, dp(12));
        head.addView(mark);
        ImageView more = new ImageView(this);
        more.setImageResource(R.drawable.ic_more);
        more.setScaleType(ImageView.ScaleType.CENTER);
        more.setContentDescription(getString(R.string.more));
        more.setAccessibilityDelegate(Ui.BUTTON);
        more.setBackground(new RippleDrawable(ColorStateList.valueOf(0x40FFFFFF), null, null));
        more.setOnClickListener(v -> {
            PopupMenu m = new PopupMenu(this, more, Gravity.END);
            m.getMenu().add(R.string.move);
            m.setOnMenuItemClickListener(i -> {
                startActivity(new Intent(this, MoveActivity.class));
                return true;
            });
            m.show();
        });
        FrameLayout.LayoutParams mp = new FrameLayout.LayoutParams(dp(48), dp(48),
                Gravity.END | Gravity.CENTER_VERTICAL);
        mp.setMarginEnd(dp(4));
        head.addView(more, mp);
        root.addView(head);
        slot = new SlotView(this);
        root.addView(slot, new LinearLayout.LayoutParams(-1, dp(14)));

        ScrollView scroll = new ScrollView(this);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(20), dp(12), dp(20), dp(24));
        scroll.addView(page);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        FrameLayout bar = new FrameLayout(this);
        bar.setBackgroundColor(Ui.IRON);
        ImageView add = new ImageView(this);
        add.setImageResource(R.drawable.ic_add);
        add.setScaleType(ImageView.ScaleType.CENTER);
        add.setContentDescription(getString(R.string.write));
        add.setAccessibilityDelegate(Ui.BUTTON);
        GradientDrawable round = new GradientDrawable();
        round.setShape(GradientDrawable.OVAL);
        round.setColor(Ui.BOX);
        add.setBackground(new RippleDrawable(ColorStateList.valueOf(0x40FFFFFF), round, null));
        add.setOnClickListener(v -> startActivityForResult(new Intent(this, WriteActivity.class), 1));
        FrameLayout.LayoutParams ap = new FrameLayout.LayoutParams(dp(56), dp(56), Gravity.CENTER);
        ap.topMargin = ap.bottomMargin = dp(10);
        bar.addView(add, ap);
        root.addView(bar);

        setContentView(root);
        Ui.edgeToEdge(this, root, head, bar);
    }

    @Override
    protected void onResume() {
        super.onResume();
        Post.deliver(this, false);   // also re-arms the alarm if the phone dropped it
        Count.send(this);
        build();
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        if (result != RESULT_OK) return;
        slot.swallow();
        Toast.makeText(this, getString(R.string.sealed_until, data.getStringExtra("due")),
                Toast.LENGTH_LONG).show();
        page.postDelayed(() -> {
            if (isFinishing()) return;
            // Shown once by itself. After that, the strip on this screen leads there.
            if (SetupActivity.missing(this) == 0 || Ui.prefs(this).getBoolean("setupShown", false)) return;
            Ui.prefs(this).edit().putBoolean("setupShown", true).apply();
            startActivity(new Intent(this, SetupActivity.class));
        }, 1700);
    }

    private int dp(float v) {
        return Ui.dp(this, v);
    }

    private void build() {
        page.removeAllViews();
        List<Letter> letters = Letter.all(this);
        int missing = letters.isEmpty() ? 0 : SetupActivity.missing(this);
        if (missing > 0) reminder(missing);
        // Unopened first, and the latest on top.
        for (int state : new int[]{Letter.ARRIVED, Letter.OPENED})
            for (int i = letters.size() - 1; i >= 0; i--)
                if (letters.get(i).state == state) envelope(letters.get(i));
    }

    /** Only while something could keep a letter from popping up. */
    private void reminder(int missing) {
        TextView t = Ui.text(this, getResources().getQuantityString(R.plurals.setup_left, missing,
                String.format(getResources().getConfiguration().getLocales().get(0), "%d", missing)),
                16, Ui.BOX, Ui.MEDIUM);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setMinHeight(dp(48));
        t.setPadding(dp(16), dp(10), dp(16), dp(10));
        GradientDrawable edge = new GradientDrawable();
        edge.setCornerRadius(dp(4));
        edge.setStroke(dp(1.5f), Ui.BOX);
        t.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22CB1F1C), edge, null));
        t.setAccessibilityDelegate(Ui.BUTTON);
        t.setOnClickListener(v -> startActivity(new Intent(this, SetupActivity.class)));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(12);
        page.addView(t, p);
    }

    private void envelope(Letter l) {
        EnvelopeView e = new EnvelopeView(this, l, l.state == Letter.ARRIVED
                ? getString(R.string.arrived) : Ui.date(this, l.due));
        e.setAccessibilityDelegate(Ui.BUTTON);
        e.setOnClickListener(v -> startActivity(Post.open(this, l.id)));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(92));
        p.topMargin = dp(12);
        page.addView(e, p);
    }

    static void throwAway(Activity a, Letter l, Runnable then) {
        new AlertDialog.Builder(a).setTitle(R.string.throw_title).setMessage(R.string.throw_text)
                .setNegativeButton(R.string.keep, null)
                .setPositiveButton(R.string.throw_away, (d, w) -> {
                    l.delete(a);
                    then.run();
                }).show();
    }
}
