package de.marween.clean;

import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.IBinder;

/** Foreground service so a long first scan keeps running when the app is in the background. */
public class ScanService extends Service {
    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        Notif.channels(this);
        startForeground(1, Notif.progress(this, 0, 0), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
        NotificationManager nm = getSystemService(NotificationManager.class);
        new Thread(() -> {
            try {
                Scanner.run(getApplicationContext(), (d, t) -> {
                    try { nm.notify(1, Notif.progress(this, d, t)); } catch (SecurityException ignored) { }
                });
            } finally {
                stopForeground(STOP_FOREGROUND_REMOVE);
                stopSelf();
            }
        }, "scan").start();
        return START_NOT_STICKY;
    }
}
