package de.marween.clean;

import android.app.PendingIntent;
import android.content.ContentUris;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.MediaStore;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class Trash {
    /**
     * Turns the chosen entries into URIs Android accepts: only items that still exist (not already deleted or
     * in the trash), each with its real storage volume (internal memory or SD card).
     */
    static void resolve(Context c, List<Img> chosen, List<Uri> uris, List<Long> missing) {
        for (int v = 0; v < 2; v++) {
            List<Long> ids = new ArrayList<>();
            for (Img i : chosen) if (i.video == v) ids.add(i.id);
            Map<Long, String> found = new HashMap<>();
            for (int k = 0; k < ids.size(); k += 500) {
                List<Long> part = ids.subList(k, Math.min(ids.size(), k + 500));
                StringBuilder sel = new StringBuilder(MediaStore.MediaColumns._ID + " IN (");
                for (int j = 0; j < part.size(); j++) sel.append(j == 0 ? "" : ",").append(part.get(j));
                sel.append(")");
                try (Cursor cur = c.getContentResolver().query(v == 0 ? Analyzer.COLL : Analyzer.VCOLL,
                        new String[]{MediaStore.MediaColumns._ID, MediaStore.MediaColumns.VOLUME_NAME}, sel.toString(), null, null)) {
                    while (cur != null && cur.moveToNext()) found.put(cur.getLong(0), cur.getString(1));
                }
            }
            for (Long id : ids) {
                String vol = found.get(id);
                if (vol == null) { missing.add(id); continue; }
                Uri coll = v == 0 ? MediaStore.Images.Media.getContentUri(vol) : MediaStore.Video.Media.getContentUri(vol);
                uris.add(ContentUris.withAppendedId(coll, id));
            }
        }
    }

    static PendingIntent request(Context c, Collection<Uri> uris, boolean direct) {
        return direct ? MediaStore.createDeleteRequest(c.getContentResolver(), uris)
                : MediaStore.createTrashRequest(c.getContentResolver(), uris, true);
    }
}
