package at.gymapp.tracker;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

/**
 * Foreground service that keeps a started workout alive, also after the app was swiped away
 * from the recent apps. It shows the running workout as an ongoing notification with a live timer.
 */
public class WorkoutService extends Service {

    private static volatile WorkoutService instance;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable restOver = this::refresh;

    /** Starts, updates or stops the service so it matches the stored workout state. */
    static void apply(Context c) {
        Context app = c.getApplicationContext();
        Workout w = Workout.load(app);
        if (!w.active) {
            Workout.cancelRestAlarm(app);
            Workout.cancelRestDone(app);
            WorkoutService s = instance;
            if (s != null) s.main.post(s::finish);
            else app.stopService(new Intent(app, WorkoutService.class));
            return;
        }
        Workout.scheduleRestAlarm(app, w.restEnd);
        if (w.resting()) Workout.cancelRestDone(app);
        WorkoutService s = instance;
        if (s != null) {
            s.main.post(s::refresh);
            return;
        }
        try {
            app.startForegroundService(new Intent(app, WorkoutService.class));
        } catch (Exception ignored) {
            // Starting from the background can be refused; the next sync from the open app retries.
        }
    }

    /** Called when a rest is over so the timer in the ongoing notification switches back to the workout time. */
    static void restEnded(Context c) {
        WorkoutService s = instance;
        if (s != null) s.main.post(s::refresh);
        else apply(c);
    }

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        Workout.ensureChannels(this);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        Workout w = Workout.load(this);
        Notification n = w.buildOngoing(this);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(Workout.ID_ONGOING, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            } else {
                startForeground(Workout.ID_ONGOING, n);
            }
        } catch (Exception e) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (!w.active) {
            finish();
            return START_NOT_STICKY;
        }
        scheduleLocalRefresh(w);
        return START_STICKY;
    }

    private void refresh() {
        Workout w = Workout.load(this);
        if (!w.active) {
            finish();
            return;
        }
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null) nm.notify(Workout.ID_ONGOING, w.buildOngoing(this));
        scheduleLocalRefresh(w);
    }

    /** While the app process is awake this flips the notification from countdown to workout time without waiting for the alarm. */
    private void scheduleLocalRefresh(Workout w) {
        main.removeCallbacks(restOver);
        if (w.resting()) main.postDelayed(restOver, w.restEnd - System.currentTimeMillis() + 250);
    }

    private void finish() {
        main.removeCallbacks(restOver);
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        // Keep running: the workout continues when the app is swiped away from recent apps.
        super.onTaskRemoved(rootIntent);
    }

    @Override
    public void onDestroy() {
        main.removeCallbacks(restOver);
        if (instance == this) instance = null;
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
