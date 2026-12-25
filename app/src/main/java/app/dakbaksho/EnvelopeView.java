package app.dakbaksho;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;

/** The yellow post-office envelope. Front: name, date, stamp. Back: a flap that opens. */
final class EnvelopeView extends View {
    private final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final String title, note;
    private final Typeface hand;
    private float open;

    EnvelopeView(Context c, Letter l, String note) {
        super(c);
        this.title = l.name;
        this.note = note;
        hand = Fonts.pair(c, l.latin, l.bangla, l.name);
        setContentDescription(c.getString(R.string.from_name, l.name) + ". " + note);
    }

    /** 0 = lying face up, 1 = turned over, flap open and paper sliding out. */
    public void setOpen(float v) {
        open = v;
        float turn = Math.min(1, v / .35f);
        setCameraDistance(getResources().getDisplayMetrics().density * 9000);
        setRotationY(turn < .5f ? turn * 180 : (turn - 1) * 180);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        if (open < .175f) front(c);
        else back(c, clamp((open - .35f) / .25f), clamp((open - .6f) / .4f));
    }

    private static float clamp(float v) {
        return Math.max(0, Math.min(1, v));
    }

    private void front(Canvas c) {
        float w = getWidth(), h = getHeight(), d = getResources().getDisplayMetrics().density;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Ui.ENVELOPE);
        c.drawRect(0, 0, w, h, paint);
        paint.setColor(Ui.ENVELOPE_DARK);
        c.drawRect(0, h - 2 * d, w, h, paint);

        // Stamp: a post box on white paper with a perforated edge.
        float sh = Math.min(h - 20 * d, 62 * d), sw = sh * .78f, sx = w - sw - 12 * d, sy = 10 * d;
        paint.setColor(Ui.ENAMEL);
        c.drawRect(sx, sy, sx + sw, sy + sh, paint);
        paint.setColor(Ui.ENVELOPE);
        float r = sh / 26;
        for (float i = 0; i <= 9; i++) {
            c.drawCircle(sx + sw * i / 9, sy, r, paint);
            c.drawCircle(sx + sw * i / 9, sy + sh, r, paint);
            c.drawCircle(sx, sy + sh * i / 9, r, paint);
            c.drawCircle(sx + sw, sy + sh * i / 9, r, paint);
        }
        float bl = sx + sw * .3f, br = sx + sw * .7f, neck = sy + sh * .34f, foot = sy + sh * .84f;
        paint.setColor(Ui.BOX);
        c.drawArc(bl, sy + sh * .16f, br, neck + sh * .18f, 180, 180, true, paint);
        c.drawRect(bl, neck, br, foot, paint);
        paint.setColor(Ui.IRON);
        c.drawRect(bl - sw * .05f, neck - sh * .02f, br + sw * .05f, neck + sh * .02f, paint);
        c.drawRect(bl - sw * .07f, foot - sh * .03f, br + sw * .07f, foot + sh * .03f, paint);
        c.drawRect(bl + sw * .07f, sy + sh * .45f, br - sw * .07f, sy + sh * .5f, paint);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.4f * d);
        paint.setColor(0xB02B1B12);
        float px = sx - sw * .05f, py = sy + sh * .62f;
        c.drawCircle(px, py, sh * .34f, paint);
        c.drawCircle(px, py, sh * .24f, paint);
        for (int i = 0; i < 3; i++) {
            float ly = py + (i - 1) * sh * .15f;
            path.rewind();
            path.moveTo(px - sh * .34f, ly);
            path.rQuadTo(-sh * .14f, -sh * .09f, -sh * .28f, 0);
            path.rQuadTo(-sh * .14f, sh * .09f, -sh * .28f, 0);
            c.drawPath(path, paint);
        }
        paint.setStyle(Paint.Style.FILL);

        float scale = getResources().getDisplayMetrics().scaledDensity;
        float left = 16 * d, room = sx - left - sh * .95f;
        text.setTypeface(hand);
        text.setTextSize((h > 120 * d ? 34 : 26) * scale);
        text.setColor(Ui.INK);
        c.drawText(TextUtils.ellipsize(title, text, room, TextUtils.TruncateAt.END).toString(),
                left, h > 120 * d ? h * .6f : h * .48f, text);
        text.setTypeface(Typeface.DEFAULT);
        text.setTextSize(13 * scale);
        text.setColor(Ui.BLACK);
        c.drawText(TextUtils.ellipsize(note, text, sx - left - 6 * d + (h > 120 * d ? sw : 0),
                TextUtils.TruncateAt.END).toString(), left, h - 16 * d, text);
    }

    private void back(Canvas c, float flap, float rise) {
        float w = getWidth(), h = getHeight(), d = getResources().getDisplayMetrics().density;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Ui.ENVELOPE_DARK);
        c.drawRect(0, 0, w, h, paint);
        float tip = h * .58f;
        if (flap > .5f) flap(c, w, -tip * (flap - .5f) * 2, 0xFFE9B63C);   // open flap stands behind the paper
        if (flap > 0) {
            float top = h * .1f - rise * h * .75f;
            paint.setColor(Ui.PAPER);
            c.drawRect(14 * d, top, w - 14 * d, h, paint);
            paint.setColor(Ui.RULE);
            for (float y = top + 22 * d; y < h; y += 18 * d) c.drawRect(14 * d, y, w - 14 * d, y + d, paint);
        }
        paint.setColor(Ui.ENVELOPE);   // the pocket
        path.rewind();
        path.moveTo(0, 0);
        path.lineTo(w / 2, h * .55f);
        path.lineTo(w, 0);
        path.lineTo(w, h);
        path.lineTo(0, h);
        path.close();
        c.drawPath(path, paint);
        paint.setColor(0x33000000);
        paint.setStrokeWidth(d);
        c.drawLine(0, h, w / 2, h * .5f, paint);
        c.drawLine(w, h, w / 2, h * .5f, paint);
        if (flap <= .5f) flap(c, w, tip * (1 - flap * 2), 0xFFF6CD66);
    }

    private void flap(Canvas c, float w, float tip, int color) {
        path.rewind();
        path.moveTo(0, 0);
        path.lineTo(w / 2, tip);
        path.lineTo(w, 0);
        path.close();
        paint.setColor(color);
        c.drawPath(path, paint);
    }
}
