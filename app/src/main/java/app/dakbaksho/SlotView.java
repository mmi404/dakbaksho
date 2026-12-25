package app.dakbaksho;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.animation.AccelerateInterpolator;

/** The black collar of the post box. A sealed letter slides up under it from the page below. */
final class SlotView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float drop = 1;

    SlotView(Context c) {
        super(c);
        setTranslationZ(1);   // the envelope passes in front of the page
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    void swallow() {
        ValueAnimator a = ValueAnimator.ofFloat(0, 1).setDuration(1100);
        a.setStartDelay(250);
        a.setInterpolator(new AccelerateInterpolator(1.4f));
        a.addUpdateListener(v -> {
            drop = (float) v.getAnimatedValue();
            if (drop == 1) performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            invalidate();
        });
        drop = 0;
        invalidate();
        a.start();
    }

    @Override
    protected void onDraw(Canvas c) {
        float d = getResources().getDisplayMetrics().density, w = getWidth(), h = getHeight();
        if (drop < 1) {
            float ew = Math.min(w * .7f, 300 * d), eh = ew * .55f, x = (w - ew) / 2;
            float top = h + (1 - drop) * 150 * d - drop * eh;
            c.save();
            c.clipRect(0, h, w, h + eh + 160 * d);
            paint.setColor(Ui.ENVELOPE);
            c.drawRect(x, top, x + ew, top + eh, paint);
            paint.setColor(Ui.ENAMEL);
            c.drawRect(x + ew - 42 * d, top + 10 * d, x + ew - 12 * d, top + 48 * d, paint);
            paint.setColor(Ui.BOX);
            c.drawRect(x + ew - 38 * d, top + 14 * d, x + ew - 16 * d, top + 44 * d, paint);
            paint.setColor(Ui.INK);
            c.drawRect(x + 18 * d, top + eh * .6f, x + ew * .5f, top + eh * .6f + 2 * d, paint);
            c.drawRect(x + 18 * d, top + eh * .75f, x + ew * .36f, top + eh * .75f + 2 * d, paint);
            c.restore();
        }
        paint.setColor(Ui.IRON);
        c.drawRect(0, 0, w, h, paint);
        paint.setColor(0x40FFFFFF);
        c.drawRect(0, 2 * d, w, 3 * d, paint);
    }
}
