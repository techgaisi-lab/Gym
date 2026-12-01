package at.gymapp.tracker;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Fires when a rest is over. Posts one "Pause vorbei" notification that removes itself after a few minutes. */
public class RestReceiver extends BroadcastReceiver {
    static final String ACTION_REST_END = "at.gymapp.tracker.REST_END";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (!ACTION_REST_END.equals(intent.getAction())) return;
        Workout w = Workout.load(context);
        if (!w.active || w.restEnd == 0) return;
        // A rest that was extended or replaced has a later end time; its own alarm will fire then.
        if (w.restEnd > System.currentTimeMillis() + 1500) {
            Workout.scheduleRestAlarm(context, w.restEnd);
            return;
        }
        if (!MainActivity.isInForeground()) {
            Workout.postRestDone(context, w);
        }
        WorkoutService.restEnded(context);
    }
}
