package app.dakbaksho;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/**
 * The stage of the moving screen: the old and the new post box, with the letters flying between them.
 * The number to compare, or to type, is written in the postcode boxes of an airmail envelope.
 */
final class MoveView extends View {
    static final int CHOOSE = 0, WAIT = 1, SEEK = 2, CODE = 3, FLY = 4, DONE = 5;
    private static final int SKY = 0xFFF8DE7E, GROUND_LIGHT = 0xFFFBEBB0, BLUE = 0xFF2C4C9C;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final PostBox box = new PostBox();
    private final Path path = new Path();
    private final RectF cellBox = new RectF();
    private final float d = getResources().getDisplayMetrics().density;
    private final boolean still = !ValueAnimator.areAnimatorsEnabled();
    private final String oldPlate, newPlate, dear;
    private final Typeface hand, bold;
    private int mode = CHOOSE, places = 6;
    private String digits = "", count = "";
    private float boxHeight;
    private long before, doneAt;
    private boolean thumped;
    // Where things are now. Every frame they move a little towards where the mode wants them.
    private float oldX = .24f, oldInk = 1, newX = .76f, newInk = 1, letter = 0, trail = 1, clock, share = .44f;
    private ValueAnimator sizing;

    MoveView(Context c) {
        super(c);
        oldPlate = c.getString(R.string.plate_old);
        newPlate = c.getString(R.string.plate_new);
        dear = c.getString(Ui.bangla(c) ? R.string.sample_bangla : R.string.sample_latin);
        hand = Fonts.pair(c, 0, 0, dear);
        bold = Ui.bangla(c) ? Typeface.createFromAsset(c.getAssets(), "bn3.ttf") : Typeface.DEFAULT_BOLD;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    void show(int mode) {
        this.mode = mode;
        // More of the picture where there is little to read.
        size(mode == FLY ? .56f : mode == DONE || mode == CODE && places == 6 ? .48f
                : mode == CHOOSE ? .44f : .38f);
        if (mode != CODE) {
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            setContentDescription(null);
        }
        before = 0;
        invalidate();
    }

    private void size(float to) {
        if (sizing != null) sizing.cancel();
        if (still || !isLaidOut()) {
            share = to;
            requestLayout();
            return;
        }
        if (share == to) return;
        sizing = ValueAnimator.ofFloat(share, to).setDuration(420);
        sizing.setInterpolator(new DecelerateInterpolator(2));
        sizing.addUpdateListener(a -> {
            share = (float) a.getAnimatedValue();
            requestLayout();
        });
        sizing.start();
    }

    /** @param places 6 to compare, 12 for a file */
    void code(String digits, int places) {
        this.digits = digits;
        this.places = places;
        show(CODE);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        setContentDescription(digits.replaceAll("(?<=.)(?=.)", " "));
    }

    void done(String count) {
        this.count = count;
        doneAt = 0;   // starts when it is first seen
        thumped = false;
        show(DONE);
    }

    private float glide(float now, float to, float step) {
        return still || Math.abs(to - now) < .001f ? to : now + (to - now) * step;
    }

    @Override
    protected void onMeasure(int w, int h) {
        float high = getResources().getDisplayMetrics().heightPixels;
        int tall = Math.round(Math.max(210 * d, Math.min(460 * d, high * share)));
        super.onMeasure(w, MeasureSpec.makeMeasureSpec(tall + getPaddingTop(), MeasureSpec.EXACTLY));
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        boxHeight = Math.min((h - getPaddingTop()) * .66f, (w * .24f - 10 * d) / .363f);
    }

    @Override
    protected void onDraw(Canvas c) {
        long now = SystemClock.uptimeMillis();
        float dt = before == 0 ? .016f : Math.min(.05f, (now - before) / 1000f);
        before = now;
        clock += dt;
        if (mode == DONE && doneAt == 0) doneAt = now;
        float step = 1 - (float) Math.exp(-dt * 6);
        oldX = glide(oldX, mode == CODE || mode == DONE ? -.4f : .24f, step);
        newX = glide(newX, mode == CODE ? 1.4f : mode == DONE ? .39f : .76f, step);
        oldInk = glide(oldInk, mode == SEEK ? .22f : 1, step);
        newInk = glide(newInk, mode == WAIT ? .22f : 1, step);
        letter = glide(letter, mode == CODE ? 1 : 0, step);
        trail = glide(trail, mode == CHOOSE || mode == FLY ? 1 : 0, step);

        float w = getWidth(), ground = getHeight() - 14 * d;
        paint.setStyle(Paint.Style.FILL);
        c.drawColor(SKY);
        paint.setColor(GROUND_LIGHT);   // a low winter sun behind the boxes
        c.drawCircle(w / 2, ground, Math.min(w * .42f, ground * .72f), paint);

        float drift = still ? 0 : clock * 5 * d, span = w + 160 * d, sky = getPaddingTop();
        cloud(c, (w * .12f + drift) % span - 80 * d, sky + 34 * d, d * .8f);
        cloud(c, (w * .95f + drift * .7f) % span - 80 * d, sky + 74 * d, d * .6f);

        if (mode == WAIT) rings(c, w * oldX, ground - boxHeight * .92f);
        if (mode == SEEK) rings(c, w * newX, ground - boxHeight * .92f);
        if (trail > .02f) flight(c, w, ground);
        postBox(c, w * oldX, ground, oldInk, oldPlate, true);
        postBox(c, w * newX, ground, newInk, newPlate, false);
        if (mode == DONE) postmark(c, w * newX, ground, now);

        paint.setColor(Ui.IRON);
        c.drawRect(0, ground, w, getHeight(), paint);
        paint.setColor(0x40FFFFFF);
        c.drawRect(0, ground + 2 * d, w, ground + 3 * d, paint);
        if (letter > .01f) airmail(c, w, ground);

        if (!still) postInvalidateOnAnimation();
    }

    private void rings(Canvas c, float x, float y) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(3 * d);
        for (int i = 0; i < 3; i++) {
            float t = still ? (i + 1) / 4f : (clock / 2.7f + i / 3f) % 1;
            paint.setColor(Ui.BOX);
            paint.setAlpha((int) (150 * (1 - t) * Math.min(1, t * 6)));
            c.drawCircle(x, y, 26 * d + t * getWidth() * .62f, paint);
        }
        paint.setAlpha(255);
        paint.setStyle(Paint.Style.FILL);
    }

    /** The way from slot to slot, in airmail dashes, with letters on it. */
    private void flight(Canvas c, float w, float ground) {
        float ax = w * oldX, bx = w * newX, y = ground - boxHeight * .6f;
        float peak = getPaddingTop() + 30 * d, mx = (ax + bx) / 2, my = 2 * peak - y;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(3 * d);
        paint.setStrokeCap(Paint.Cap.ROUND);
        int n = 22;
        for (int i = 0; i < n; i++) {
            float t = (i + .15f) / n, u = (i + .6f) / n;
            paint.setColor(i % 2 == 0 ? Ui.BOX : BLUE);
            paint.setAlpha((int) (215 * trail));
            c.drawLine(at(ax, mx, bx, t), at(y, my, y, t), at(ax, mx, bx, u), at(y, my, y, u), paint);
        }
        paint.setStrokeCap(Paint.Cap.BUTT);
        paint.setStyle(Paint.Style.FILL);
        int letters = mode == FLY ? 5 : 2;
        float lap = mode == FLY ? 1.7f : 5.2f;
        for (int i = 0; i < letters; i++) {
            float t = still ? (i + 1f) / (letters + 1) : (clock / lap + (float) i / letters) % 1;
            float ends = Math.min(1, Math.min(t, 1 - t) * 6);
            float dx = 2 * (1 - t) * (mx - ax) + 2 * t * (bx - mx), dy = 2 * (1 - t) * (my - y) + 2 * t * (y - my);
            c.save();
            c.translate(at(ax, mx, bx, t), at(y, my, y, t));
            c.rotate((float) Math.toDegrees(Math.atan2(dy, dx)) * .45f);
            c.scale(trail * (.35f + .65f * ends), trail * (.35f + .65f * ends));
            smallLetter(c);
            c.restore();
        }
    }

    private static float at(float a, float m, float b, float t) {
        return (1 - t) * (1 - t) * a + 2 * t * (1 - t) * m + t * t * b;
    }

    /** White, with the red and blue edge of airmail and a stamp. */
    private void smallLetter(Canvas c) {
        float hw = 27 * d, hh = 18 * d, edge = 3.2f * d;
        paint.setColor(0x26000000);
        c.drawRect(-hw + 2 * d, -hh + 3 * d, hw + 2 * d, hh + 3 * d, paint);
        paint.setColor(Ui.PAPER);
        c.drawRect(-hw, -hh, hw, hh, paint);
        c.save();
        c.clipRect(-hw, -hh, hw, hh);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(4 * d);
        int i = 0;
        for (float x = -hw - 2 * hh; x < hw + hh; x += 9 * d) {
            paint.setColor(i++ % 2 == 0 ? Ui.BOX : BLUE);
            c.drawLine(x, hh, x + hh * 1.4f, -hh, paint);
        }
        paint.setStyle(Paint.Style.FILL);
        c.restore();
        paint.setColor(Ui.PAPER);
        c.drawRect(-hw + edge, -hh + edge, hw - edge, hh - edge, paint);
        paint.setColor(SKY);
        c.drawRect(hw - 16 * d, -hh + 5.5f * d, hw - 6 * d, -hh + 18.5f * d, paint);
        box.small(c, hw - 11 * d, -hh + 17.2f * d, 10.5f * d);
        paint.setColor(Ui.INK);
        c.drawRect(-hw + 8 * d, 1 * d, 4 * d, 2.6f * d, paint);
        c.drawRect(-hw + 8 * d, 6.5f * d, -4 * d, 8.1f * d, paint);
    }

    private void postBox(Canvas c, float x, float ground, float ink, String sign, boolean worn) {
        float wide = boxHeight * .5f;
        if (x < -wide || x > getWidth() + wide) return;
        if (ink < .99f) c.saveLayerAlpha(x - wide, ground - boxHeight * 1.05f, x + wide, ground + 3 * d, (int) (255 * ink));
        // While letters fly, one goes in or comes out all the time.
        float post = mode != FLY || still ? 1 : .55f + .45f * (float) Math.sin(clock * 18.5f + (worn ? 0 : 2));
        box.large(c, x, ground, boxHeight, sign, bold, post, worn);
        if (ink < .99f) c.restore();
        if (!worn && ink > .9f) {
            twinkle(c, x - boxHeight * .36f, ground - boxHeight * .86f, 0);
            twinkle(c, x + boxHeight * .38f, ground - boxHeight * .5f, .4f);
            if (mode != DONE) twinkle(c, x + boxHeight * .3f, ground - boxHeight * 1.0f, .7f);
        }
    }

    private void twinkle(Canvas c, float x, float y, float late) {
        float t = still ? .5f : (clock / 2.2f + late) % 1, r = 8 * d * (float) Math.sin(Math.PI * t);
        path.rewind();
        path.moveTo(x, y - r);
        path.quadTo(x, y, x + r, y);
        path.quadTo(x, y, x, y + r);
        path.quadTo(x, y, x - r, y);
        path.quadTo(x, y, x, y - r);
        paint.setColor(0xFFFFFFFF);
        c.drawPath(path, paint);
    }

    private void cloud(Canvas c, float x, float y, float s) {
        paint.setColor(0xB3FFF6D6);
        c.drawCircle(x, y, 15 * s, paint);
        c.drawCircle(x + 19 * s, y - 8 * s, 20 * s, paint);
        c.drawCircle(x + 42 * s, y, 15 * s, paint);
        c.drawRect(x, y - 2 * s, x + 42 * s, y + 15 * s, paint);
    }

    /** An airmail envelope with one box for every digit, in threes. */
    private void airmail(Canvas c, float w, float ground) {
        int rows = places / 6;
        float ew = Math.min(w - 32 * d, 420 * d), top = getPaddingTop() + 14 * d;
        float eh = Math.min(ground - top - 14 * d, ew * .66f);
        float cy = (top + ground - 14 * d) / 2 + (1 - letter) * getHeight();
        float edge = 9 * d, gap = 5 * d, middle = 14 * d;
        float cell = Math.min((ew - 2 * edge - 28 * d - 4 * gap - middle) / 6, 50 * d);
        c.save();
        c.translate(w / 2, cy);
        c.rotate(-1.5f - (1 - letter) * 8);
        paint.setColor(0x30000000);
        c.drawRect(-ew / 2 + 3 * d, -eh / 2 + 5 * d, ew / 2 + 3 * d, eh / 2 + 5 * d, paint);
        paint.setColor(Ui.PAPER);
        c.drawRect(-ew / 2, -eh / 2, ew / 2, eh / 2, paint);

        c.save();   // striped border
        path.rewind();
        path.setFillType(Path.FillType.EVEN_ODD);
        path.addRect(-ew / 2, -eh / 2, ew / 2, eh / 2, Path.Direction.CW);
        path.addRect(-ew / 2 + edge, -eh / 2 + edge, ew / 2 - edge, eh / 2 - edge, Path.Direction.CW);
        c.clipPath(path);
        path.setFillType(Path.FillType.WINDING);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(10 * d);
        int i = 0;
        for (float x = -ew / 2 - eh; x < ew / 2 + eh; x += 22 * d) {
            paint.setColor(i++ % 2 == 0 ? Ui.BOX : BLUE);
            c.drawLine(x, eh / 2, x + eh * .7f, -eh / 2, paint);
        }
        paint.setStyle(Paint.Style.FILL);
        c.restore();

        float all = 6 * cell + 4 * gap + middle, high = rows * cell * 1.16f + (rows - 1) * 8 * d;
        float bottom = eh / 2 - edge - 16 * d, y = bottom - high;
        float sh = Math.min(y + eh / 2 - edge - 18 * d, 74 * d);
        if (sh > 30 * d) EnvelopeView.stamp(c, paint, path, ew / 2 - edge - 12 * d - sh * .78f,
                -eh / 2 + edge + 9 * d, sh, d, SKY, Ui.PAPER);
        else y = -high / 2;
        if (places == 6 && sh > 30 * d) {
            paint.setColor(Ui.INK);
            paint.setTypeface(hand);
            paint.setTextAlign(Paint.Align.LEFT);
            paint.setTextSize(30 * d);
            c.drawText(dear, -all / 2, y - 26 * d, paint);
        }
        paint.setTypeface(Ui.MEDIUM);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(cell * .74f);
        float drop = -(paint.ascent() + paint.descent()) / 2;
        for (int n = 0; n < places; n++) {
            int col = n % 6;
            float x = -all / 2 + col * (cell + gap) + (col > 2 ? middle - gap : 0);
            float cellTop = y + n / 6 * (cell * 1.16f + 8 * d);
            cellBox.set(x, cellTop, x + cell, cellTop + cell * 1.16f);
            boolean next = n == digits.length();
            paint.setColor(next ? 0xFFDCE8F6 : 0xFFFFFFFF);
            c.drawRoundRect(cellBox, 2 * d, 2 * d, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth((next ? 2.5f : 1.6f) * d);
            paint.setColor(Ui.BOX);
            c.drawRoundRect(cellBox, 2 * d, 2 * d, paint);
            paint.setStyle(Paint.Style.FILL);
            if (n >= digits.length()) continue;
            paint.setColor(Ui.INK);
            c.drawText(digits, n, n + 1, cellBox.centerX(), cellBox.centerY() + drop, paint);
        }
        c.restore();
    }

    /** Stamped down beside the new box: how many letters came. */
    private void postmark(Canvas c, float x, float ground, long now) {
        float t = still ? 1 : Math.max(0, Math.min(1, (now - doneAt - 650) / 220f));
        if (t == 0) return;
        if (t == 1 && !thumped) {
            thumped = true;
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        }
        float r = boxHeight * .23f;
        c.save();
        c.translate(x + boxHeight * .42f, ground - boxHeight * .8f);
        c.rotate(-12);
        c.scale(2.4f - 1.4f * t, 2.4f - 1.4f * t);
        paint.setColor(0xFFFBEBB0);
        paint.setAlpha((int) (255 * t));
        c.drawCircle(0, 0, r, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setColor(Ui.INK);
        paint.setAlpha((int) (255 * t));
        paint.setStrokeWidth(3 * d);
        c.drawCircle(0, 0, r, paint);
        paint.setStrokeWidth(1.5f * d);
        c.drawCircle(0, 0, r * .8f, paint);
        paint.setStrokeWidth(2 * d);
        for (int i = -1; i <= 1; i++) {
            path.rewind();
            path.moveTo(r * 1.06f, i * r * .36f);
            path.rQuadTo(r * .18f, -r * .18f, r * .36f, 0);
            path.rQuadTo(r * .18f, r * .18f, r * .36f, 0);
            c.drawPath(path, paint);
        }
        paint.setStyle(Paint.Style.FILL);
        if (count.isEmpty()) {   // only a draft came: a tick
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(5 * d);
            path.rewind();
            path.moveTo(-r * .36f, 0);
            path.lineTo(-r * .08f, r * .28f);
            path.lineTo(r * .4f, -r * .3f);
            c.drawPath(path, paint);
            paint.setStyle(Paint.Style.FILL);
        } else {
            paint.setTypeface(Typeface.DEFAULT_BOLD);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(r * .95f);
            paint.setTextSize(paint.getTextSize() * Math.min(1, r * 1.3f / paint.measureText(count)));
            c.drawText(count, 0, -(paint.ascent() + paint.descent()) / 2, paint);
        }
        paint.setAlpha(255);
        c.restore();
    }
}
