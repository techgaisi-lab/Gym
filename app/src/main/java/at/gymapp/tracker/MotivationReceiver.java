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
import android.os.Build;

import org.json.JSONArray;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

/** Daily morning push with the quote of the day (same quote the app shows on the start screen). */
public class MotivationReceiver extends BroadcastReceiver {
    static final String ACTION_MORNING = "at.gymapp.tracker.MORNING";
    private static final String CH = "motivation";
    private static final int ID = 4;
    private static final String PREFS = "motivation";

    static void setQuotes(Context c, String json) {
        prefs(c).edit().putString("quotes", json).apply();
    }

    static void configure(Context c, boolean on, int hour) {
        prefs(c).edit().putBoolean("on", on).putInt("hour", Math.max(0, Math.min(23, hour))).apply();
        arm(c);
    }

    static void arm(Context c) {
        Context app = c.getApplicationContext();
        AlarmManager am = app.getSystemService(AlarmManager.class);
        if (am == null) return;
        PendingIntent pi = alarmIntent(app);
        SharedPreferences p = prefs(app);
        if (!p.getBoolean("on", true) || p.getString("quotes", "").isEmpty()) {
            am.cancel(pi);
            return;
        }
        int hour = p.getInt("hour", 6);
        LocalDateTime next = LocalDate.now().atTime(hour, 0);
        if (!next.isAfter(LocalDateTime.now())) next = next.plusDays(1);
        long at = next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        boolean exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms();
        try {
            if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
        } catch (SecurityException e) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
        }
    }

    private static PendingIntent alarmIntent(Context c) {
        Intent i = new Intent(c, MotivationReceiver.class).setAction(ACTION_MORNING);
        return PendingIntent.getBroadcast(c, 2, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        if (!ACTION_MORNING.equals(intent.getAction())) return;
        try {
            post(context);
        } finally {
            arm(context); // next morning
        }
    }

    private static void post(Context c) {
        SharedPreferences p = prefs(c);
        if (!p.getBoolean("on", true)) return;
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null || !nm.areNotificationsEnabled()) return;
        String text, author;
        try {
            JSONArray q = new JSONArray(p.getString("quotes", "[]"));
            if (q.length() == 0) return;
            int idx = (int) Math.floorMod(LocalDate.now().toEpochDay(), (long) q.length());
            JSONArray item = q.getJSONArray(idx);
            text = item.optString(0, "");
            author = item.optString(1, "");
        } catch (Exception e) {
            return;
        }
        NotificationChannel ch = new NotificationChannel(CH, "Morgen-Motivation", NotificationManager.IMPORTANCE_DEFAULT);
        ch.setDescription("Jeden Morgen das Zitat des Tages.");
        nm.createNotificationChannel(ch);
        String body = "“" + text + "”" + (author.isEmpty() ? "" : "\n" + author);
        Notification n = new Notification.Builder(c, CH)
                .setSmallIcon(R.drawable.ic_stat_workout)
                .setColor(Workout.ACCENT)
                .setContentTitle("Dein Push für heute")
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(body))
                .setAutoCancel(true)
                .setContentIntent(Workout.openApp(c))
                .build();
        nm.notify(ID, n);
    }
}
