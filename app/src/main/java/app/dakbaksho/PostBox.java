package app.dakbaksho;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;

/** The post box of the app icon, 62 units high, with its foot at 0,0. Used on stamps and on the moving screen. */
final class PostBox {
    static final float HEIGHT = 62;
    private static final int DARK = 0xFF8E0F0D;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG), body = new Paint(Paint.ANTI_ALIAS_FLAG),
            hood = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path shell = new Path(), shade = new Path(), roof = new Path(), chip = new Path();
    private final RectF r = new RectF();

    PostBox() {
        shell.moveTo(-17, -3);
        shell.lineTo(-17, -45);
        shell.arcTo(new RectF(-17, -62, 17, -28), 180, 180);
        shell.lineTo(17, -3);
        shell.close();
        shade.moveTo(0, -62);
        shade.arcTo(new RectF(-17, -62, 17, -28), 270, 90);
        shade.lineTo(17, -3);
        shade.lineTo(10, -3);
        shade.lineTo(10, -45);
        shade.rCubicTo(0, -9, -4, -15, -10, -17);
        shade.close();
        roof.moveTo(-11, -38);
        roof.rQuadTo(11, -3, 22, 0);
        roof.rLineTo(2, 6);
        roof.rQuadTo(-13, -1.6f, -26, 0);
        roof.close();
        body.setShader(new LinearGradient(-17, 0, 17, 0,
                new int[]{0xFFB01715, 0xFFE8403B, 0xFFD42623, Ui.BOX, 0xFFB51917},
                new float[]{0, .26f, .5f, .75f, 1}, Shader.TileMode.CLAMP));
        hood.setShader(new LinearGradient(0, -39.5f, 0, -31, 0xFF4A4341, 0xFF0E0B0A, Shader.TileMode.CLAMP));
    }

    /** As small as on a stamp, only the shapes of the icon can be seen. */
    void small(Canvas c, float x, float foot, float height) {
        c.save();
        c.translate(x, foot);
        c.scale(height / HEIGHT, height / HEIGHT);
        fill(Ui.BOX);
        c.drawPath(shell, paint);
        fill(0xFFA31512);
        c.drawPath(shade, paint);
        fill(Ui.IRON);
        c.drawRect(-20, -48, 20, -43, paint);
        c.drawRect(-22, -6, 22, 0, paint);
        c.drawPath(roof, paint);
        c.drawRect(-12, -24, 12, -13, paint);
        fill(Ui.ENAMEL);
        c.drawRect(-8, -21.1f, 8, -19.3f, paint);
        c.drawRect(-8, -17.5f, 2, -15.7f, paint);
        fill(Ui.ENVELOPE);
        c.drawRect(-9, -32.4f, 9, -27, paint);
        c.restore();
    }

    /**
     * @param sign what the notice board says
     * @param post how far the letter sticks out of the mouth, 0 to 1
     */
    void large(Canvas c, float x, float foot, float height, String sign, Typeface face, float post, boolean worn) {
        c.save();
        c.translate(x, foot);
        c.scale(height / HEIGHT, height / HEIGHT);
        fill(0x2A3A2400);
        c.drawOval(-29, -2.2f, 29, 2.6f, paint);

        c.drawPath(shell, body);
        fill(0x4D8E0F0D);
        c.drawPath(shade, paint);
        if (worn) weather(c);

        // Light on the dome and down the left side.
        line(worn ? 0x40FFFFFF : 0x99FFFFFF, 1.7f);
        r.set(-13.2f, -58.2f, 13.2f, -31.8f);
        c.drawArc(r, 200, 46, false, paint);
        if (!worn) c.drawLine(-13.4f, -40, -13.4f, -10, paint);

        band(c, -40.6f);
        band(c, -26.2f);
        band(c, -8.6f);

        // The iron rim under the dome, and the foot.
        fill(0x33000000);
        c.drawRect(-17, -43, 17, -41.8f, paint);
        iron(c, -20, -48, 20, -43);
        iron(c, -19.5f, -7, 19.5f, -4.4f);
        iron(c, -22.5f, -4.8f, 22.5f, 0);

        // Mouth: dark slot, a letter in it, and the hood that keeps the rain out.
        fill(Ui.SLOT);
        c.drawRect(-11.5f, -34, 11.5f, -31.6f, paint);
        float low = -31 + 5 * post;
        if (post > 0) {
            fill(0x33000000);
            c.drawRect(-8.4f, -31, 9.8f, low + .9f, paint);
            fill(Ui.ENVELOPE);
            c.drawRect(-9, -33, 9, low, paint);
            line(Ui.ENVELOPE_DARK, .5f);
            c.drawLine(-9, low - .25f, 9, low - .25f, paint);
            c.drawLine(-6, low - 2.2f, 2, low - 2.2f, paint);
        }
        fill(0x40000000);
        c.save();
        c.translate(0, .9f);
        c.drawPath(roof, paint);
        c.restore();
        c.drawPath(roof, hood);
        line(0x66FFFFFF, .5f);
        c.drawLine(-9.5f, -38.5f, 5, -39.2f, paint);

        // Notice board, where the opening hours are painted on a real one.
        fill(DARK);
        round(c, -13.6f, -24.4f, 13.6f, -11.6f, 1);
        fill(Ui.IRON);
        round(c, -13, -23.8f, 13, -12.2f, .8f);
        line(0x99F7F4EC, .35f);
        r.set(-12.2f, -23, 12.2f, -13);
        c.drawRoundRect(r, .5f, .5f, paint);
        fill(Ui.ENAMEL);
        paint.setTypeface(face);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(8);
        paint.setTextSize(8 * Math.min(1, 21 / paint.measureText(sign)));
        c.drawText(sign, 0, -18 - (paint.ascent() + paint.descent()) / 2, paint);
        if (worn) grass(c);
        c.restore();
    }

    private void band(Canvas c, float y) {
        fill(0x668E0F0D);
        c.drawRect(-17, y, 17, y + .7f, paint);
        fill(0x40FFFFFF);
        c.drawRect(-17, y + .7f, 17, y + 1.1f, paint);
    }

    private void iron(Canvas c, float l, float t, float right, float b) {
        fill(Ui.IRON);
        round(c, l, t, right, b, 1.1f);
        line(0x55FFFFFF, .5f);
        c.drawLine(l + 1.4f, t + .9f, right - 8, t + .9f, paint);
    }

    /** Years of sun and rain: faded paint, and rust where it came off. */
    private void weather(Canvas c) {
        c.save();
        c.clipPath(shell);
        fill(0x26F8DE7E);
        c.drawPath(shell, paint);
        float[][] at = {{-16.6f, -10, .8f}, {15, -36.5f, .7f}, {-16.2f, -30, .55f}, {9.5f, -53, .5f}, {15.2f, -28, .45f}};
        for (float[] p : at) {
            chip.rewind();
            chip.moveTo(p[0] - 1.6f * p[2], p[1]);
            chip.rLineTo(1.1f * p[2], -1.5f * p[2]);
            chip.rLineTo(1.7f * p[2], .5f * p[2]);
            chip.rLineTo(.6f * p[2], 1.6f * p[2]);
            chip.rLineTo(-1.5f * p[2], 1.3f * p[2]);
            chip.close();
            fill(0xFFF0A48F);
            c.drawPath(chip, paint);
            c.save();
            c.translate(.35f, .35f);
            fill(0xFF7C3A22);
            c.drawPath(chip, paint);
            c.restore();
        }
        c.restore();
    }

    private void grass(Canvas c) {
        float[] blades = {-26, -3.2f, -24.6f, 1.4f, -23.4f, -.6f, -21.8f, 1.8f, 21.6f, -1.2f, 23, .8f, 24.4f, 2.6f};
        for (int i = 0; i < blades.length; i += 2) {
            line(i % 4 == 0 ? 0xFF5E7F35 : 0xFF7FA047, 1);
            chip.rewind();
            chip.moveTo(blades[i], 0);
            chip.rQuadTo(0, -3, blades[i + 1], -5 - (i % 3));
            c.drawPath(chip, paint);
        }
    }

    private void round(Canvas c, float l, float t, float right, float b, float corner) {
        r.set(l, t, right, b);
        c.drawRoundRect(r, corner, corner, paint);
    }

    private void fill(int color) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
    }

    private void line(int color, float width) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(width);
        paint.setColor(color);
    }
}
