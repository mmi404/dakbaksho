package app.dakbaksho;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.NotificationManager;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Everything the phone has to allow for a letter to pop up by itself, with what is on and what isn't. */
public final class SetupActivity extends Activity {
    private static final int NOTIFY = 0, FULL = 1, OVER = 2, UNUSED = 3, BATTERY = 4, AUTOSTART = 5;
    private static final int[] TITLE = {R.string.allow_notify, R.string.allow_full, R.string.allow_over,
            R.string.allow_unused, R.string.allow_battery, R.string.allow_autostart};
    private static final int[] WHY = {R.string.why_notify, R.string.why_full, R.string.why_over,
            R.string.why_unused, R.string.why_battery, R.string.why_autostart};
    /** Autostart screens have no public address, so these are tried in turn. App info is the fallback. */
    private static final String[][] AUTOSTART_SCREENS = {
            {"com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"},
            {"com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"},
            {"com.coloros.safecenter", "com.coloros.safecenter.startupapp.StartupAppListActivity"},
            {"com.oppo.safe", "com.oppo.safe.permission.startup.StartupAppListActivity"},
            {"com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"},
            {"com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager"}};

    private LinearLayout rows;

    /** The ones that exist on this phone. */
    private static List<Integer> all() {
        List<Integer> out = new ArrayList<>();
        out.add(NOTIFY);
        if (Build.VERSION.SDK_INT >= 34) out.add(FULL);
        out.add(OVER);
        if (Build.VERSION.SDK_INT >= 30) out.add(UNUSED);
        out.add(BATTERY);
        // These makers stop apps in the background unless Autostart is on.
        if ("xiaomi redmi poco oppo realme vivo iqoo oneplus tecno infinix itel huawei honor"
                .contains(Build.MANUFACTURER.toLowerCase(Locale.ROOT))) out.add(AUTOSTART);
        return out;
    }

    static int missing(Context c) {
        int n = 0;
        for (int what : all()) if (!allowed(c, what)) n++;
        return n;
    }

    @SuppressLint("NewApi")   // all() leaves out what this Android version doesn't have
    private static boolean allowed(Context c, int what) {
        switch (what) {
            case NOTIFY: return c.getSystemService(NotificationManager.class).areNotificationsEnabled();
            case FULL: return c.getSystemService(NotificationManager.class).canUseFullScreenIntent();
            case OVER: return Settings.canDrawOverlays(c);
            case UNUSED: return c.getPackageManager().isAutoRevokeWhitelisted();
            case BATTERY: return c.getSystemService(PowerManager.class)
                    .isIgnoringBatteryOptimizations(c.getPackageName());
            // The phone doesn't tell apps whether this is on, only that the person has been there.
            default: return Ui.prefs(c).getBoolean("askedAutostart", false);
        }
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        ScrollView scroll = new ScrollView(this);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(20), dp(20), dp(20), dp(20));
        TextView title = Ui.text(this, getString(R.string.setup_title), 24, Ui.BLACK, Ui.MEDIUM);
        if (Build.VERSION.SDK_INT >= 28) title.setAccessibilityHeading(true);
        page.addView(title);
        TextView intro = Ui.text(this, getString(R.string.setup_intro), 16, Ui.MUTED, null);
        intro.setPadding(0, dp(6), 0, dp(10));
        page.addView(intro);
        rows = new LinearLayout(this);
        rows.setOrientation(LinearLayout.VERTICAL);
        page.addView(rows);
        scroll.addView(page);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout foot = new LinearLayout(this);
        foot.setPadding(dp(20), dp(8), dp(20), dp(12));
        foot.addView(Ui.button(this, R.string.setup_done, 0, Ui.BOX, this::finish),
                new LinearLayout.LayoutParams(-1, -2));
        root.addView(foot);
        setContentView(root);
        Ui.edgeToEdge(this, root, root, root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        build();
    }

    private int dp(float v) {
        return Ui.dp(this, v);
    }

    private void build() {
        rows.removeAllViews();
        for (int what : all()) {
            boolean on = allowed(this, what);
            View line = new View(this);
            line.setBackgroundColor(Ui.RULE);
            rows.addView(line, new LinearLayout.LayoutParams(-1, Math.max(1, dp(1))));

            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(14), 0, dp(14));
            LinearLayout words = new LinearLayout(this);
            words.setOrientation(LinearLayout.VERTICAL);
            words.setPadding(0, 0, dp(14), 0);
            words.addView(Ui.text(this, getString(TITLE[what]), 17, Ui.BLACK, Ui.MEDIUM));
            String why = getString(WHY[what]);
            if (what == OVER && !on && Build.VERSION.SDK_INT >= 33) why += "\n" + getString(R.string.setup_over_help);
            words.addView(Ui.text(this, why, 15, Ui.MUTED, null));
            row.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
            if (on) {
                TextView tick = Ui.text(this, getString(what == AUTOSTART ? R.string.opened : R.string.on),
                        16, 0xFF1E6B3A, Ui.MEDIUM);
                tick.setPadding(dp(12), dp(12), dp(4), dp(12));
                if (what == AUTOSTART) {   // can be visited again, since nobody can check it
                    tick.setAccessibilityDelegate(Ui.BUTTON);
                    tick.setOnClickListener(v -> autostart());
                }
                row.addView(tick);
            } else {
                TextView allow = Ui.button(this, R.string.allow, Ui.BOX, 0xFFFFFFFF, () -> ask(what));
                allow.setContentDescription(getString(R.string.allow) + ": " + getString(TITLE[what]));
                row.addView(allow);
            }
            rows.addView(row);
        }
    }

    @SuppressLint({"InlinedApi", "BatteryLife"})   // not on the Play Store, and a letter may wait for a year
    private void ask(int what) {
        Uri me = Uri.parse("package:" + getPackageName());
        switch (what) {
            case NOTIFY: notifications(); break;
            case FULL: go(new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, me)); break;
            case OVER: go(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, me)); break;
            case UNUSED: go(new Intent(Intent.ACTION_AUTO_REVOKE_PERMISSIONS, me)); break;
            case BATTERY: go(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, me)); break;
            default: autostart();
        }
    }

    private void notifications() {
        // Android shows its own question only until it has been refused twice. After that, only settings work.
        boolean asked = Ui.prefs(this).getBoolean("askedNotify", false);
        if (Build.VERSION.SDK_INT >= 33 && (!asked
                || shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS))) {
            Ui.prefs(this).edit().putBoolean("askedNotify", true).apply();
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        } else go(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        build();
    }

    private void autostart() {
        Ui.prefs(this).edit().putBoolean("askedAutostart", true).apply();
        for (String[] s : AUTOSTART_SCREENS) if (open(new Intent().setClassName(s[0], s[1]))) return;
        info();
    }

    private void go(Intent settings) {
        if (!open(settings)) info();
    }

    private void info() {
        open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())));
    }

    private boolean open(Intent i) {
        try {
            startActivity(i);
            return true;
        } catch (ActivityNotFoundException | SecurityException missing) {
            return false;
        }
    }
}
