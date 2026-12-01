package at.gymapp.tracker;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

/** Monthly recap: shows "Dein …-Rückblick ist da" on the 1st of the month and re-arms itself after a reboot. */
public class RecapReceiver extends BroadcastReceiver {
    static final String ACTION_RECAP = "at.gymapp.tracker.RECAP";
    private static final String CH_RECAP = "recap";
    private static final int ID_RECAP = 3;
    private static final String PREFS = "recap";

    static void schedule(Context c, long at, String title, String text) {
        Context app = c.getApplicationContext();
        prefs(app).edit().putLong("at", at).putString("title", title).putString("text", text).apply();
        arm(app);
    }

    static void arm(Context c) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        if (am == null) return;
        PendingIntent pi = alarmIntent(c);
        long at = prefs(c).getLong("at", 0L);
        if (at <= System.currentTimeMillis()) {
            am.cancel(pi);
            return;
        }
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
    }

    private static PendingIntent alarmIntent(Context c) {
        Intent i = new Intent(c, RecapReceiver.class).setAction(ACTION_RECAP);
        return PendingIntent.getBroadcast(c, 1, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        if (!ACTION_RECAP.equals(intent.getAction())) return;
        SharedPreferences p = prefs(context);
        String title = p.getString("title", "Dein Monatsrückblick ist da");
        String text = p.getString("text", "Schau dir an, was du diesen Monat geschafft hast.");
        p.edit().putLong("at", 0L).apply();

        NotificationManager nm = context.getSystemService(NotificationManager.class);
        if (nm == null || !nm.areNotificationsEnabled()) return;
        NotificationChannel ch = new NotificationChannel(CH_RECAP, "Monatsrückblick", NotificationManager.IMPORTANCE_DEFAULT);
        ch.setDescription("Erinnert dich am Monatsanfang an deinen neuen Rückblick.");
        nm.createNotificationChannel(ch);
        Notification n = new Notification.Builder(context, CH_RECAP)
                .setSmallIcon(R.drawable.ic_stat_workout)
                .setColor(Workout.ACCENT)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setAutoCancel(true)
                .setContentIntent(Workout.openApp(context))
                .build();
        nm.notify(ID_RECAP, n);
    }
}
