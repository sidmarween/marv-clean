package de.marween.clean;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.provider.MediaStore;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Goes through all pictures on the phone; only new or changed ones are analysed again. */
final class Scanner {
    static volatile boolean running, cancel, queued;

    static boolean busy() { return running || queued; }
    static volatile int done, total;

    interface Progress { void on(int done, int total); }

    static void run(Context ctx, Progress pr) {
        synchronized (Scanner.class) {
            queued = false;
            if (running) return;
            running = true; cancel = false; done = 0; total = 0;
        }
        Analyzer a = null;
        int errors = 0;
        String firstErr = null;
        android.content.SharedPreferences sp = Classifier.prefs(ctx);
        sp.edit().remove("scanError").apply();
        try {
            ContentResolver cr = ctx.getContentResolver();
            Db db = Db.get(ctx);
            String[] proj = {MediaStore.Images.Media._ID, MediaStore.Images.Media.DISPLAY_NAME,
                    MediaStore.Images.Media.RELATIVE_PATH, MediaStore.Images.Media.MIME_TYPE,
                    MediaStore.Images.Media.WIDTH, MediaStore.Images.Media.HEIGHT, MediaStore.Images.Media.SIZE,
                    MediaStore.Images.Media.DATE_MODIFIED, MediaStore.Images.Media.DATE_ADDED};
            String[] vproj = {MediaStore.Video.Media._ID, MediaStore.Video.Media.DISPLAY_NAME,
                    MediaStore.Video.Media.RELATIVE_PATH, MediaStore.Video.Media.MIME_TYPE,
                    MediaStore.Video.Media.WIDTH, MediaStore.Video.Media.HEIGHT, MediaStore.Video.Media.SIZE,
                    MediaStore.Video.Media.DATE_MODIFIED, MediaStore.Video.Media.DATE_ADDED, MediaStore.Video.Media.DURATION};
            List<Img> found = new ArrayList<>();
            for (int v = 0; v < 2; v++)
            try (Cursor c = cr.query(v == 0 ? Analyzer.COLL : Analyzer.VCOLL, v == 0 ? proj : vproj, null, null, MediaStore.MediaColumns.DATE_ADDED + " DESC")) {
                while (c != null && c.moveToNext()) {
                    Img i = new Img();
                    i.video = v;
                    if (v == 1) i.duration = c.getLong(9);
                    i.id = c.getLong(0);
                    i.name = nz(c.getString(1));
                    i.path = nz(c.getString(2));
                    if (i.path.endsWith("/")) i.path = i.path.substring(0, i.path.length() - 1);
                    i.mime = nz(c.getString(3));
                    i.w = c.getInt(4); i.h = c.getInt(5); i.size = c.getLong(6);
                    i.modified = c.getLong(7); i.added = c.getLong(8);
                    found.add(i);
                }
            }
            sp.edit().putInt("found", found.size()).apply();
            Map<Long, Long> known = db.modifiedMap();
            Set<Long> unknown = db.unknownIds();   // failed last time -> try again
            Set<Long> present = new HashSet<>();
            List<Img> todo = new ArrayList<>();
            for (Img i : found) {
                present.add(i.id);
                Long m = known.get(i.id);
                if (m == null || m != i.modified || unknown.contains(i.id)) todo.add(i);
            }
            List<Long> gone = new ArrayList<>();
            for (Long id : known.keySet()) if (!present.contains(id)) gone.add(id);
            if (!gone.isEmpty()) db.delete(gone);

            total = todo.size();
            if (pr != null) pr.on(0, total);
            if (todo.isEmpty()) return;
            a = new Analyzer(ctx);
            for (Img i : todo) {
                if (cancel) break;
                try { a.analyze(i); }
                catch (Throwable t) {   // unknown -> never suggested as "ohne Personen"
                    i.faces = -1; i.sharp = -1; errors++;
                    if (firstErr == null) firstErr = t.getClass().getSimpleName() + ": " + t.getMessage();
                }
                db.put(i);
                done++;
                if (pr != null && (done % 10 == 0 || done == total)) pr.on(done, total);
            }
        } catch (Throwable t) {
            sp.edit().putString("scanError", t.getClass().getSimpleName() + ": " + t.getMessage()).apply();
        } finally {
            sp.edit().putInt("errCount", errors).putString("lastError", firstErr).apply();
            if (a != null) a.close();
            if (!cancel) Classifier.prefs(ctx).edit().putLong("lastScan", System.currentTimeMillis()).apply();
            running = false;
        }
    }

    private static String nz(String s) { return s == null ? "" : s; }
}
