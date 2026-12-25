package app.dakbaksho;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.provider.Settings;

/** The post office: one alarm for the next due letter, and the delivery when it rings. */
public final class Post extends BroadcastReceiver {
    private static final String NEW = "new", WAITING = "waiting";

    @Override
    public void onReceive(Context c, Intent intent) {
        // Notifications don't survive a restart, so put back the ones for unopened letters.
        if (Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction()))
            for (Letter l : Letter.all(c)) if (l.state == Letter.ARRIVED) announce(c, l, false);
        deliver(c, true);
    }

    /** Hands over every letter whose time has come, then sets the alarm for the next one. */
    static void deliver(Context c, boolean popUp) {
        boolean first = true;
        for (Letter l : Letter.all(c)) {
            if (l.state != Letter.SEALED || l.dueMillis() > System.currentTimeMillis()) continue;
            l.setState(c, Letter.ARRIVED);
            announce(c, l, popUp && first);
            if (popUp && first && Settings.canDrawOverlays(c)) c.startActivity(open(c, l.id));
            first = false;
        }
        schedule(c);
    }

    static void schedule(Context c) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        PendingIntent ring = PendingIntent.getBroadcast(c, 0, new Intent(c, Post.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        am.cancel(ring);
        for (Letter l : Letter.all(c)) {
            if (l.state != Letter.SEALED) continue;
            if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms())
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, l.dueMillis(), ring);
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, l.dueMillis(), ring);
            return;   // sorted by date, so the first sealed one is next
        }
    }

    /** Loud: pops up, over the lock screen if the phone is asleep. Quiet: just waits in the shade. */
    static void announce(Context c, Letter l, boolean loud) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(NEW,
                c.getString(R.string.channel_new), NotificationManager.IMPORTANCE_HIGH));
        nm.createNotificationChannel(new NotificationChannel(WAITING,
                c.getString(R.string.channel_waiting), NotificationManager.IMPORTANCE_LOW));
        PendingIntent tap = PendingIntent.getActivity(c, l.id, open(c, l.id),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = new Notification.Builder(c, loud ? NEW : WAITING)
                .setSmallIcon(R.drawable.ic_letter)
                .setColor(c.getColor(R.color.box))
                .setContentTitle(c.getString(R.string.you_have_letter))
                .setContentText(c.getString(R.string.from_name, l.name))
                .setContentIntent(tap)
                .setOngoing(true);
        if (loud) b.setCategory(Notification.CATEGORY_REMINDER).setFullScreenIntent(tap, true);
        nm.notify(l.id, b.build());
    }

    static void cancel(Context c, int id) {
        c.getSystemService(NotificationManager.class).cancel(id);
    }

    static Intent open(Context c, int id) {
        return new Intent(c, LetterActivity.class).putExtra("id", id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }
}
