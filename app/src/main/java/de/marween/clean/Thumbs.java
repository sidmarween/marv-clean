package de.marween.clean;

import android.content.Context;
import android.graphics.Bitmap;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.util.Size;
import android.widget.ImageView;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class Thumbs {
    private static final LruCache<Long, Bitmap> cache = new LruCache<Long, Bitmap>(
            (int) (Runtime.getRuntime().maxMemory() / 8)) {
        @Override protected int sizeOf(Long k, Bitmap b) { return b.getByteCount(); }
    };
    private static final ExecutorService ex = Executors.newFixedThreadPool(3);
    private static final Handler main = new Handler(Looper.getMainLooper());

    static Bitmap get(Context c, long id, int px) { return get(c, id, false, px); }

    static Bitmap get(Context c, long id, boolean video, int px) {
        Bitmap b = cache.get(id);
        if (b != null) return b;
        try {
            b = c.getContentResolver().loadThumbnail(Analyzer.uri(id, video), new Size(px, px), null);
            cache.put(id, b);
            return b;
        } catch (Exception e) { return null; }
    }

    static void load(Context c, long id, ImageView iv, int px) { load(c, id, false, iv, px); }

    static void load(Context c, long id, boolean video, ImageView iv, int px) {
        iv.setTag(id);
        Bitmap b = cache.get(id);
        if (b != null) { iv.setImageBitmap(b); return; }
        iv.setImageDrawable(null);
        Context app = c.getApplicationContext();
        ex.execute(() -> {
            Object t = iv.getTag();
            if (!(t instanceof Long) || (Long) t != id) return;   // view was recycled meanwhile
            Bitmap bm = get(app, id, video, px);
            if (bm == null) return;
            main.post(() -> {
                Object t2 = iv.getTag();
                if (t2 instanceof Long && (Long) t2 == id) iv.setImageBitmap(bm);
            });
        });
    }
}
