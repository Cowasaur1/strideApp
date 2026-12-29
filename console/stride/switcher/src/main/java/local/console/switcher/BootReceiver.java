package local.console.switcher;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

/** Restore the shortcut and show the chooser once. Only the user can request a handoff. */
public final class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        if (!Intent.ACTION_BOOT_COMPLETED.equals(action)
                && !"android.intent.action.QUICKBOOT_POWERON".equals(action)
                && !"com.htc.intent.action.QUICKBOOT_POWERON".equals(action)) return;
        Log.i("SessionSwitcher", "Startup received: " + action);
        context.startService(new Intent(context, Shortcut.class).setAction(Shortcut.BOOT));
    }
}
