package at.gymapp.tracker;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.os.Build;

import org.json.JSONObject;

/** Shared state and notification helpers for a running workout. */
final class Workout {
    static final String CH_WORKOUT = "workout";
    static final String CH_REST = "rest_done";
    static final int ID_ONGOING = 1;
    static final int ID_REST = 2;
    static final long REST_NOTIFICATION_TIMEOUT_MS = 3 * 60 * 1000L;
    static final int ACCENT = 0xFF2F6FE4;

    private static final String PREFS = "workout";
    private static final String KEY_PAYLOAD = "payload";

    final boolean active;
    final String name;
    final long start;
    final long restEnd;
    final String exercise;
    final int no;
    final int total;

    private Workout(JSONObject o) {
        active = o.optBoolean("active", false);
        name = o.optString("name", "Training");
        start = o.optLong("start", System.currentTimeMillis());
        restEnd = o.optLong("restEnd", 0L);
        exercise = o.optString("exercise", "");
        no = o.optInt("no", 1);
        total = o.optInt("total", 1);
    }

    static Workout parse(String json) {
        try {
            return new Workout(new JSONObject(json == null ? "{}" : json));
        } catch (Exception e) {
            return new Workout(new JSONObject());
        }
    }

    static void save(Context c, String json) {
        prefs(c).edit().putString(KEY_PAYLOAD, json).apply();
    }

    static Workout load(Context c) {
        return parse(prefs(c).getString(KEY_PAYLOAD, "{}"));
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    boolean resting() {
        return active && restEnd > System.currentTimeMillis();
    }

    // ---------- channels ----------

    static void ensureChannels(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null) return;

        NotificationChannel ongoing = new NotificationChannel(CH_WORKOUT,
                c.getString(R.string.channel_workout), NotificationManager.IMPORTANCE_LOW);
        ongoing.setDescription(c.getString(R.string.channel_workout_desc));
        ongoing.setShowBadge(false);
        ongoing.enableVibration(false);
        ongoing.setSound(null, null);
        nm.createNotificationChannel(ongoing);

        NotificationChannel rest = new NotificationChannel(CH_REST,
                c.getString(R.string.channel_rest), NotificationManager.IMPORTANCE_HIGH);
        rest.setDescription(c.getString(R.string.channel_rest_desc));
        rest.enableVibration(true);
        rest.setVibrationPattern(new long[]{0, 300, 150, 300});
        rest.enableLights(true);
        rest.setLightColor(Color.BLUE);
        rest.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build());
        nm.createNotificationChannel(rest);
    }

    static PendingIntent openApp(Context c) {
        Intent i = new Intent(c, MainActivity.class)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(c, 0, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    // ---------- notifications ----------

    Notification buildOngoing(Context c) {
        Notification.Builder b = new Notification.Builder(c, CH_WORKOUT)
                .setSmallIcon(R.drawable.ic_stat_workout)
                .setColor(ACCENT)
                .setContentTitle(name)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setCategory(Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ? Notification.CATEGORY_STOPWATCH : Notification.CATEGORY_PROGRESS)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setContentIntent(openApp(c));
        if (resting()) {
            b.setWhen(restEnd)
                    .setChronometerCountDown(true)
                    .setSubText("Pause")
                    .setContentText("Pause läuft · danach " + exercise);
        } else {
            b.setWhen(start)
                    .setChronometerCountDown(false)
                    .setSubText("Übung " + no + " von " + total)
                    .setContentText(exercise);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        }
        return b.build();
    }

    static void postRestDone(Context c, Workout w) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !nm.areNotificationsEnabled()) return;
        Notification n = new Notification.Builder(c, CH_REST)
                .setSmallIcon(R.drawable.ic_stat_workout)
                .setColor(ACCENT)
                .setContentTitle("Pause vorbei")
                .setContentText(w.exercise.isEmpty() ? "Zeit für den nächsten Satz." : "Weiter mit " + w.exercise)
                .setCategory(Notification.CATEGORY_REMINDER)
                .setAutoCancel(true)
                .setTimeoutAfter(REST_NOTIFICATION_TIMEOUT_MS)
                .setContentIntent(openApp(c))
                .build();
        nm.notify(ID_REST, n);
    }

    static void cancelRestDone(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm != null) nm.cancel(ID_REST);
    }

    // ---------- alarm for the end of a rest ----------

    private static PendingIntent alarmIntent(Context c) {
        Intent i = new Intent(c, RestReceiver.class).setAction(RestReceiver.ACTION_REST_END);
        return PendingIntent.getBroadcast(c, 0, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static void scheduleRestAlarm(Context c, long restEnd) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        if (am == null) return;
        PendingIntent pi = alarmIntent(c);
        if (restEnd <= System.currentTimeMillis()) {
            am.cancel(pi);
            return;
        }
        boolean exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms();
        try {
            if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, restEnd, pi);
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, restEnd, pi);
        } catch (SecurityException e) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, restEnd, pi);
        }
    }

    static void cancelRestAlarm(Context c) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        if (am != null) am.cancel(alarmIntent(c));
    }
}
