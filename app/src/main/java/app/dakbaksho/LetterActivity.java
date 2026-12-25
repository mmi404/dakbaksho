package app.dakbaksho;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ObjectAnimator;
import android.app.Activity;
import android.app.KeyguardManager;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.WindowManager;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** The letter arriving: an envelope over whatever is on screen, then the sheet inside it. */
public final class LetterActivity extends Activity {
    private FrameLayout root;
    private Letter letter;
    private EnvelopeView envelope;
    private EditText input;
    private TextView head;
    private boolean opening;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        root = new FrameLayout(this);
        setContentView(root);
        Ui.edgeToEdge(this, root, root, root);
        show(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (letter != null && intent.getIntExtra("id", 0) == letter.id) return;
        setIntent(intent);
        show(intent);
    }

    private void show(Intent intent) {
        letter = Letter.get(this, intent.getIntExtra("id", 0));
        opening = false;
        envelope = null;
        root.removeAllViews();
        if (letter == null || letter.state == Letter.SEALED) finish();
        else if (letter.state == Letter.OPENED) sheet(false);
        else arrive();
    }

    @SuppressWarnings("deprecation")
    private void overLockScreen(boolean on) {
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(on);
            setTurnScreenOn(on);
        } else if (on) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                    | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED);
        }
    }

    private int dp(float v) {
        return Ui.dp(this, v);
    }

    private void arrive() {
        overLockScreen(true);
        root.setBackgroundColor(0xF02A0705);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipChildren(false);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER);
        col.setPadding(dp(24), dp(16), dp(24), dp(16));
        col.setClipChildren(false);
        col.setClipToPadding(false);
        scroll.addView(col);
        root.addView(scroll);

        head = Ui.text(this, getString(R.string.you_have_letter), 24, Ui.ENAMEL, Ui.MEDIUM);
        head.setGravity(Gravity.CENTER);
        col.addView(head);

        envelope = new EnvelopeView(this, letter, getString(R.string.written_on, Ui.date(this, letter.written)));
        int width = Math.min(getResources().getDisplayMetrics().widthPixels - dp(48), dp(400));
        LinearLayout.LayoutParams ep = new LinearLayout.LayoutParams(width, Math.round(width * .56f));
        ep.topMargin = dp(20);
        ep.bottomMargin = dp(20);
        col.addView(envelope, ep);

        input = new EditText(this);
        input.setHint(R.string.write_name);
        input.setTextSize(24);
        input.setTextColor(Ui.ENAMEL);
        input.setHintTextColor(0xB3F7F4EC);
        input.setBackgroundTintList(ColorStateList.valueOf(Ui.ENVELOPE));
        input.setGravity(Gravity.CENTER);
        input.setSingleLine();
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        input.setTypeface(Fonts.pair(this, letter.latin, letter.bangla, letter.name));
        col.addView(input, new LinearLayout.LayoutParams(width, -2));
        TextView wrong = Ui.text(this, "", 15, Ui.ENVELOPE, null);
        wrong.setGravity(Gravity.CENTER);
        wrong.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        col.addView(wrong);

        Runnable tryOpen = () -> {
            if (letter.opensWith(input.getText().toString())) unlock();
        };
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable s) {
                // Opens by itself a moment after the last letter of the name is written.
                wrong.setText("");
                input.removeCallbacks(tryOpen);
                input.postDelayed(tryOpen, 600);
            }
        });
        input.setOnEditorActionListener((v, action, event) -> {
            if (letter.opensWith(input.getText().toString())) unlock();
            else {
                wrong.setText(R.string.wrong_name);
                Ui.shake(envelope);
            }
            return true;
        });

        envelope.setTranslationY(-getResources().getDisplayMetrics().heightPixels * .6f);
        envelope.setRotation(-7);
        envelope.animate().translationY(0).rotation(-1.5f).setDuration(750)
                .setInterpolator(new DecelerateInterpolator(2)).start();
        envelope.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
    }

    /** What is inside is private, so a locked phone has to be unlocked first. */
    private void unlock() {
        if (opening) return;
        KeyguardManager k = getSystemService(KeyguardManager.class);
        if (!k.isKeyguardLocked()) {
            open();
            return;
        }
        k.requestDismissKeyguard(this, new KeyguardManager.KeyguardDismissCallback() {
            @Override public void onDismissSucceeded() { open(); }
        });
    }

    private void open() {
        if (opening) return;
        opening = true;
        letter.setState(this, Letter.OPENED);
        Post.cancel(this, letter.id);
        overLockScreen(false);
        getSystemService(InputMethodManager.class).hideSoftInputFromWindow(input.getWindowToken(), 0);
        input.setEnabled(false);
        input.animate().alpha(0).setDuration(200).start();
        head.animate().alpha(0).setDuration(200).start();
        envelope.animate().cancel();
        envelope.setTranslationY(0);
        envelope.setRotation(0);
        ObjectAnimator a = ObjectAnimator.ofFloat(envelope, "open", 0, 1).setDuration(2100);
        a.setInterpolator(new AccelerateDecelerateInterpolator());
        a.setStartDelay(200);
        a.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator animation) {
                if (!isDestroyed()) sheet(true);
            }
        });
        a.start();
    }

    private void sheet(boolean rise) {
        overLockScreen(false);
        root.removeAllViews();
        envelope = null;
        root.setBackgroundColor(Ui.PAPER);
        root.setSystemUiVisibility(root.getSystemUiVisibility()
                | View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        Ruled.Text t = new Ruled.Text(this);
        t.setTypeface(Fonts.pair(this, letter.latin, letter.bangla, letter.body));
        t.setText(Ui.date(this, letter.written) + "\n\n" + letter.body
                + "\n\n" + getString(R.string.from) + "\n" + letter.name);
        t.setTextIsSelectable(true);
        scroll.addView(t);
        col.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout foot = new LinearLayout(this);
        foot.setPadding(dp(12), dp(8), dp(12), dp(8));
        foot.addView(Ui.button(this, R.string.throw_away, 0, Ui.MUTED,
                () -> HomeActivity.throwAway(this, letter, this::finish)), new LinearLayout.LayoutParams(0, -2, 1));
        foot.addView(Ui.button(this, R.string.put_away, Ui.BOX, 0xFFFFFFFF, this::finish),
                new LinearLayout.LayoutParams(0, -2, 1));
        col.addView(foot);
        root.addView(col);

        if (rise) {
            col.setTranslationY(getResources().getDisplayMetrics().heightPixels * .5f);
            col.setAlpha(0);
            col.animate().translationY(0).alpha(1).setDuration(600)
                    .setInterpolator(new DecelerateInterpolator(2)).start();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (letter != null) Post.cancel(this, letter.id);   // it's on screen now
    }

    /** Closed without opening it: leave a quiet reminder. */
    @Override
    protected void onStop() {
        super.onStop();
        if (letter != null && letter.state == Letter.ARRIVED && Letter.get(this, letter.id) != null)
            Post.announce(this, letter, false);
    }
}
