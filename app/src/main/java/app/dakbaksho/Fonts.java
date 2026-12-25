package app.dakbaksho;

import android.annotation.TargetApi;
import android.content.Context;
import android.content.res.AssetManager;
import android.graphics.Typeface;
import android.graphics.fonts.Font;
import android.graphics.fonts.FontFamily;
import android.os.Build;
import android.util.SparseArray;

import java.io.IOException;

/** Four English and four Bangla hands. A letter uses one of each, so mixed writing looks right. */
final class Fonts {
    static final int COUNT = 4;
    private static final SparseArray<Typeface> cache = new SparseArray<>();

    /** @param text only matters before Android 10, where one font has to serve the whole letter. */
    static Typeface pair(Context c, int latin, int bangla, CharSequence text) {
        AssetManager a = c.getAssets();
        boolean modern = Build.VERSION.SDK_INT >= 29;
        boolean bn = !modern && hasBangla(text);
        int key = modern ? latin * COUNT + bangla : bn ? 100 + bangla : 200 + latin;
        Typeface t = cache.get(key);
        if (t != null) return t;
        if (modern) try {
            t = Modern.pair(a, latin, bangla);
        } catch (IOException e) {
            throw new IllegalStateException(e);   // our own asset is missing
        }
        else t = Typeface.createFromAsset(a, (bn ? "bn" + bangla : "en" + latin) + ".ttf");
        cache.put(key, t);
        return t;
    }

    @TargetApi(29)
    private static final class Modern {
        static Typeface pair(AssetManager a, int latin, int bangla) throws IOException {
            return new Typeface.CustomFallbackBuilder(family(a, "en" + latin))
                    .addCustomFallback(family(a, "bn" + bangla))
                    .setSystemFallback("sans-serif").build();
        }

        private static FontFamily family(AssetManager a, String name) throws IOException {
            return new FontFamily.Builder(new Font.Builder(a, name + ".ttf").build()).build();
        }
    }

    private static boolean hasBangla(CharSequence s) {
        for (int i = 0; i < s.length(); i++) if (s.charAt(i) >= 0x980 && s.charAt(i) <= 0x9FF) return true;
        return false;
    }
}
