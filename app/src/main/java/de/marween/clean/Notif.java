package de.marween.clean;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

final class Notif {
    static final String CH_SCAN = "scan", CH_RESULT = "result";

    static void channels(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CH_SCAN, "Prüfung läuft", NotificationManager.IMPORTANCE_LOW));
        nm.createNotificationChannel(new NotificationChannel(CH_RESULT, "Aufräum-Hinweise", NotificationManager.IMPORTANCE_DEFAULT));
    }

    static PendingIntent open(Context c) {
        Intent i = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(c, 0, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    static Notification progress(Context c, int done, int total) {
        Notification.Builder b = new Notification.Builder(c, CH_SCAN)
                .setSmallIcon(android.R.drawable.ic_menu_gallery)
                .setContentTitle("Marv Clean prüft deine Bilder")
                .setContentText(total > 0 ? done + " von " + total : "Bilder werden gezählt …")
                .setOngoing(true).setOnlyAlertOnce(true)
                .setContentIntent(open(c));
        if (total > 0) b.setProgress(total, done, false); else b.setProgress(0, 0, true);
        return b.build();
    }

    static void result(Context c, int junk, long bytes) {
        if (junk <= 0) return;
        Notification n = new Notification.Builder(c, CH_RESULT)
                .setSmallIcon(android.R.drawable.ic_menu_delete)
                .setContentTitle(junk + " Bilder zum Aufräumen gefunden")
                .setContentText("Antippen zum Durchsehen – " + Ui.mb(bytes) + " frei machbar")
                .setAutoCancel(true)
                .setContentIntent(open(c)).build();
        try { c.getSystemService(NotificationManager.class).notify(2, n); } catch (SecurityException ignored) { }
    }
}
