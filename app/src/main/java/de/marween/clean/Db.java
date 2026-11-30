package de.marween.clean;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class Db extends SQLiteOpenHelper {
    private static Db inst;

    static synchronized Db get(Context c) {
        if (inst == null) inst = new Db(c.getApplicationContext());
        return inst;
    }

    private Db(Context c) { super(c, "clean.db", null, 5); }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE img(id INTEGER PRIMARY KEY, name TEXT, path TEXT, mime TEXT, w INTEGER, h INTEGER," +
                " size INTEGER, modified INTEGER, added INTEGER, camera INTEGER, faces INTEGER, textArea REAL," +
                " textChars INTEGER, sharp REAL, screen INTEGER, pinned INTEGER DEFAULT 0, video INTEGER DEFAULT 0, duration INTEGER DEFAULT 0,"
                + " cartoon REAL DEFAULT -1, flat REAL DEFAULT 0, colors INTEGER DEFAULT 0,"
                + " tframes INTEGER DEFAULT -1, mark INTEGER DEFAULT 0)");
    }

    @Override public void onUpgrade(SQLiteDatabase db, int o, int n) {
        if (o < 2) {
            db.execSQL("ALTER TABLE img ADD COLUMN video INTEGER DEFAULT 0");
            db.execSQL("ALTER TABLE img ADD COLUMN duration INTEGER DEFAULT 0");
        }
        if (o < 3) {
            db.execSQL("ALTER TABLE img ADD COLUMN cartoon REAL DEFAULT -1");
            db.execSQL("ALTER TABLE img ADD COLUMN flat REAL DEFAULT 0");
            db.execSQL("ALTER TABLE img ADD COLUMN colors INTEGER DEFAULT 0");
        }
        if (o < 4) {
            db.execSQL("ALTER TABLE img ADD COLUMN tframes INTEGER DEFAULT -1");
            db.execSQL("ALTER TABLE img ADD COLUMN mark INTEGER DEFAULT 0");
        }
        if (o < 5) db.execSQL("UPDATE img SET tframes = -1 WHERE video = 1");   // re-check videos for AI watermarks
    }

    synchronized List<Img> all() {
        List<Img> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT id,name,path,mime,w,h,size,modified,added,camera,faces,textArea,textChars,sharp,screen,pinned,video,duration,cartoon,flat,colors,tframes,mark FROM img ORDER BY added DESC", null)) {
            while (c.moveToNext()) {
                Img i = new Img();
                i.id = c.getLong(0); i.name = s(c.getString(1)); i.path = s(c.getString(2)); i.mime = s(c.getString(3));
                i.w = c.getInt(4); i.h = c.getInt(5); i.size = c.getLong(6); i.modified = c.getLong(7); i.added = c.getLong(8);
                i.camera = c.getInt(9); i.faces = c.getInt(10); i.textArea = c.getFloat(11); i.textChars = c.getInt(12);
                i.sharp = c.getFloat(13); i.screen = c.getInt(14); i.pinned = c.getInt(15);
                i.video = c.getInt(16); i.duration = c.getLong(17);
                i.cartoon = c.getFloat(18); i.flat = c.getFloat(19); i.colors = c.getInt(20);
                i.tframes = c.getInt(21); i.mark = c.getInt(22);
                out.add(i);
            }
        }
        return out;
    }

    private static String s(String v) { return v == null ? "" : v; }

    synchronized Map<Long, Long> modifiedMap() {
        Map<Long, Long> m = new HashMap<>();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT id, modified FROM img", null)) {
            while (c.moveToNext()) m.put(c.getLong(0), c.getLong(1));
        }
        return m;
    }

    synchronized java.util.Set<Long> unknownIds() {
        java.util.Set<Long> out = new java.util.HashSet<>();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT id FROM img WHERE faces < 0 OR (cartoon < 0 AND video = 0) OR (tframes < 0 AND video = 1)", null)) {
            while (c.moveToNext()) out.add(c.getLong(0));
        }
        return out;
    }

    synchronized int[] stats() {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT COUNT(*), SUM(CASE WHEN faces < 0 THEN 1 ELSE 0 END) FROM img", null)) {
            if (c.moveToFirst()) return new int[]{c.getInt(0), c.getInt(1)};
        }
        return new int[]{0, 0};
    }

    synchronized void put(Img i) {
        ContentValues v = new ContentValues();
        v.put("id", i.id); v.put("name", i.name); v.put("path", i.path); v.put("mime", i.mime);
        v.put("w", i.w); v.put("h", i.h); v.put("size", i.size); v.put("modified", i.modified); v.put("added", i.added);
        v.put("camera", i.camera); v.put("faces", i.faces); v.put("textArea", i.textArea); v.put("textChars", i.textChars);
        v.put("sharp", i.sharp); v.put("screen", i.screen); v.put("pinned", i.pinned);
        v.put("video", i.video); v.put("duration", i.duration);
        v.put("cartoon", i.cartoon); v.put("flat", i.flat); v.put("colors", i.colors);
        v.put("tframes", i.tframes); v.put("mark", i.mark);
        getWritableDatabase().insertWithOnConflict("img", null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }

    synchronized void delete(Collection<Long> ids) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            for (Long id : ids) db.delete("img", "id=?", new String[]{String.valueOf(id)});
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }

    synchronized void pin(Collection<Long> ids, boolean on) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            ContentValues v = new ContentValues();
            v.put("pinned", on ? 1 : 0);
            for (Long id : ids) db.update("img", v, "id=?", new String[]{String.valueOf(id)});
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }

    synchronized void unpinAll() {
        ContentValues v = new ContentValues();
        v.put("pinned", 0);
        getWritableDatabase().update("img", v, null, null);
    }
}
