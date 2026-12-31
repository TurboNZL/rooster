package nz.turbo.rooster;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;

import java.util.function.Consumer;

/** Hears from Android's installer. Not exported: only the system, answering our own request, can reach it. */
public class Installed extends BroadcastReceiver {
    static Consumer<String> failed;

    @Override public void onReceive(Context context, Intent i) {
        int status = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) { // Android asks the person before it installs
            Intent ask = i.getParcelableExtra(Intent.EXTRA_INTENT);
            if (ask != null) context.startActivity(ask.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } else if (status != PackageInstaller.STATUS_SUCCESS && failed != null) {
            failed.accept(status == PackageInstaller.STATUS_FAILURE_ABORTED ? "The update was cancelled." : "Android didn't install the update.");
        }
    }
}
