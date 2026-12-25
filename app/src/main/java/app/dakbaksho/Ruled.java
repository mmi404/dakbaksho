package app.dakbaksho;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.Build;
import android.text.Layout;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.TextView;

/** Exercise-book paper: blue rules under every line of writing and a red margin. */
final class Ruled {
    private static final Paint PAINT = new Paint();

    static void style(TextView t) {
        Context c = t.getContext();
        t.setBackground(null);
        t.setIncludeFontPadding(false);
        if (Build.VERSION.SDK_INT >= 28) t.setFallbackLineSpacing(false);
        t.setTextSize(24);
        t.setTextColor(Ui.INK);
        t.setHintTextColor(0x801C2E70);
        t.setGravity(Gravity.TOP | Gravity.START);
        t.setPadding(Ui.dp(c, 44), Ui.dp(c, 10), Ui.dp(c, 18), Ui.dp(c, 24));
        t.setLineSpacing(t.getTextSize() * .25f, 1);   // tools/fonts.py gives every font the same height
    }

    static void draw(TextView t, Canvas canvas) {
        Layout l = t.getLayout();
        if (l == null) return;
        Context c = t.getContext();
        int top = t.getScrollY(), bottom = top + t.getHeight(), drop = Ui.dp(c, 5);
        PAINT.setStrokeWidth(Math.max(1, Ui.dp(c, 1)));
        PAINT.setColor(Ui.RULE);
        int y = 0, n = l.getLineCount();
        for (int i = 0; i < n; i++) {
            y = l.getLineBaseline(i) + t.getTotalPaddingTop() + drop;
            if (y >= top && y <= bottom) canvas.drawLine(0, y, t.getWidth(), y, PAINT);
        }
        float pitch = t.getLineHeight();
        for (float e = y + pitch; e < bottom; e += pitch) canvas.drawLine(0, e, t.getWidth(), e, PAINT);
        PAINT.setColor(Ui.MARGIN);
        int x = Ui.dp(c, 34);
        canvas.drawLine(x, top, x, bottom, PAINT);
    }

    static final class Text extends TextView {
        Text(Context c) { super(c); style(this); }
        @Override protected void onDraw(Canvas canvas) { Ruled.draw(this, canvas); super.onDraw(canvas); }
    }

    static final class Edit extends EditText {
        Edit(Context c) { super(c); style(this); }
        @Override protected void onDraw(Canvas canvas) { Ruled.draw(this, canvas); super.onDraw(canvas); }
    }
}
