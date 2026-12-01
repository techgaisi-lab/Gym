package at.gymapp.tracker;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Alarms are cleared on reboot and app updates; this re-arms the monthly recap and the morning push. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        String a = intent.getAction();
        if (Intent.ACTION_BOOT_COMPLETED.equals(a) || Intent.ACTION_MY_PACKAGE_REPLACED.equals(a)) {
            RecapReceiver.arm(context.getApplicationContext());
            MotivationReceiver.arm(context.getApplicationContext());
        }
    }
}
