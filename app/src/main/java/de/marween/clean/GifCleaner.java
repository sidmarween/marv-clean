package de.marween.clean;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;

/**
 * WhatsApp keeps a ".nomedia" file in some media folders, so Android's media index (and thus the normal scan)
 * never sees those GIFs. This reads the folder directly – needs "Zugriff auf alle Dateien".
 */
final class GifCleaner {
    private static final String[] DIRS = {
            "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Animated Gifs",
            "Android/media/com.whatsapp.w4b/WhatsApp Business/Media/WhatsApp Business Animated Gifs",
            "WhatsApp/Media/WhatsApp Animated Gifs"};

    static void start(Activity a) {
        if (!Environment.isExternalStorageManager()) {
            new AlertDialog.Builder(a)
                    .setTitle("Zugriff nötig")
                    .setMessage("WhatsApp versteckt den GIF-Ordner vor der normalen Fotosuche. Damit Marv Clean ihn leeren kann, "
                            + "erlaube im nächsten Fenster „Zugriff auf alle Dateien“ und komm dann zurück.")
                    .setPositiveButton("Weiter", (d, w) -> {
                        try {
                            a.startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                    Uri.parse("package:" + a.getPackageName())));
                        } catch (Exception e) {
                            a.startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
                        }
                    })
                    .setNegativeButton("Abbrechen", null).show();
            return;
        }
        Handler h = new Handler(Looper.getMainLooper());
        Executors.newSingleThreadExecutor().execute(() -> {
            List<File> files = new ArrayList<>();
            File root = Environment.getExternalStorageDirectory();
            for (String d : DIRS) collect(new File(root, d), files);
            long bytes = 0;
            for (File f : files) bytes += f.length();
            long b = bytes;
            h.post(() -> {
                if (files.isEmpty()) {
                    Toast.makeText(a, "Der WhatsApp-GIF-Ordner ist schon leer.", Toast.LENGTH_LONG).show();
                    return;
                }
                new AlertDialog.Builder(a)
                        .setTitle(files.size() + " WhatsApp-GIFs gefunden")
                        .setMessage("Zusammen " + Ui.mb(b) + ".\n\nSie werden endgültig gelöscht (kein Papierkorb). "
                                + "In WhatsApp-Chats erscheinen sie danach nur noch zum erneuten Herunterladen.")
                        .setPositiveButton("Endgültig löschen", (d, w) -> delete(a, files))
                        .setNegativeButton("Abbrechen", null).show();
            });
        });
    }

    private static void collect(File dir, List<File> out) {
        File[] list = dir.listFiles();
        if (list == null) return;
        for (File f : list) {
            if (f.isDirectory()) collect(f, out);          // includes the "Sent" subfolder
            else if (!f.getName().equals(".nomedia")) out.add(f);
        }
    }

    private static void delete(Activity a, List<File> files) {
        Handler h = new Handler(Looper.getMainLooper());
        Executors.newSingleThreadExecutor().execute(() -> {
            int n = 0;
            List<String> gone = new ArrayList<>();
            for (File f : files) if (f.delete()) { n++; gone.add(f.getAbsolutePath()); }
            if (!gone.isEmpty()) MediaScannerConnection.scanFile(a.getApplicationContext(), gone.toArray(new String[0]), null, null);
            int done = n;
            h.post(() -> Toast.makeText(a, done + " GIFs gelöscht.", Toast.LENGTH_LONG).show());
        });
    }
}
