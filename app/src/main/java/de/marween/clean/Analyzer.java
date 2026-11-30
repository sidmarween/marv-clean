package de.marween.clean;

import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Rect;
import android.media.ExifInterface;
import android.net.Uri;
import android.provider.MediaStore;
import android.view.WindowManager;

import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.face.Face;
import com.google.mlkit.vision.face.FaceDetection;
import com.google.mlkit.vision.face.FaceDetector;
import com.google.mlkit.vision.face.FaceDetectorOptions;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import java.io.InputStream;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** Looks at one picture: size, camera EXIF, sharpness, faces and text. Runs on a background thread. */
final class Analyzer {
    static final Uri COLL = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL);
    static final Uri VCOLL = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL);

    private final ContentResolver cr;
    private final Context ctx;
    private final FaceDetector faces;
    private final TextRecognizer text;
    private int scrW, scrH;

    Analyzer(Context c) {
        cr = c.getContentResolver();
        ctx = c.getApplicationContext();
        faces = FaceDetection.getClient(new FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                .setMinFaceSize(0.06f)
                .build());
        text = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        try {
            WindowManager wm = c.getSystemService(WindowManager.class);
            Rect r = wm.getMaximumWindowMetrics().getBounds();
            scrW = r.width(); scrH = r.height();
        } catch (Throwable ignored) { }
    }

    static Uri uri(long id) { return ContentUris.withAppendedId(COLL, id); }
    static Uri uri(long id, boolean video) { return ContentUris.withAppendedId(video ? VCOLL : COLL, id); }
    static Uri uri(Img i) { return uri(i.id, i.video == 1); }

    /** Videos: looks at 3 frames for faces and text overlays (typical for meme clips). */
    void analyzeVideo(Img i) throws Exception {
        android.media.MediaMetadataRetriever r = new android.media.MediaMetadataRetriever();
        try {
            r.setDataSource(ctx, uri(i));
            String loc = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_LOCATION);
            i.camera = (loc != null && !loc.isEmpty()) ? 1 : 0;
            String d = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION);
            if (d != null) i.duration = Long.parseLong(d);
            String ww = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH);
            String hh = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT);
            if (ww != null && hh != null) { i.w = Integer.parseInt(ww); i.h = Integer.parseInt(hh); }
            int maxFaces = 0; float maxArea = 0; int maxChars = 0; boolean any = false;
            long us = Math.max(1, i.duration) * 1000;
            for (double pos : new double[]{0.15, 0.5, 0.85}) {
                Bitmap b = r.getScaledFrameAtTime((long) (us * pos),
                        android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 960, 960);
                if (b == null) continue;
                any = true;
                try {
                    InputImage img = InputImage.fromBitmap(b, 0);
                    maxFaces = Math.max(maxFaces, Tasks.await(faces.process(img), 20, TimeUnit.SECONDS).size());
                    Text t = Tasks.await(text.process(img), 20, TimeUnit.SECONDS);
                    long area = 0; int chars = 0;
                    for (Text.TextBlock bl : t.getTextBlocks()) {
                        Rect rc = bl.getBoundingBox();
                        if (rc != null) area += (long) rc.width() * rc.height();
                        chars += bl.getText().replaceAll("\\s", "").length();
                    }
                    maxArea = Math.max(maxArea, Math.min(1f, area / (float) ((long) b.getWidth() * b.getHeight())));
                    maxChars = Math.max(maxChars, chars);
                } finally { b.recycle(); }
            }
            i.faces = any ? maxFaces : -1;
            i.textArea = maxArea; i.textChars = maxChars;
            i.sharp = -1;
        } finally {
            try { r.release(); } catch (Exception ignored) { }
        }
    }

    void analyze(Img i) throws Exception {
        if (i.video == 1) { analyzeVideo(i); return; }
        Uri u = uri(i.id);
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        try (InputStream in = cr.openInputStream(u)) { BitmapFactory.decodeStream(in, null, o); }
        if (o.outWidth > 0) { i.w = o.outWidth; i.h = o.outHeight; }

        int rot = 0;
        i.camera = 0;
        try (InputStream in = cr.openInputStream(u)) {
            ExifInterface ex = new ExifInterface(in);
            String make = ex.getAttribute(ExifInterface.TAG_MAKE);
            String model = ex.getAttribute(ExifInterface.TAG_MODEL);
            if ((make != null && !make.trim().isEmpty()) || (model != null && !model.trim().isEmpty())
                    || ex.getAttribute(ExifInterface.TAG_EXPOSURE_TIME) != null
                    || ex.getAttribute(ExifInterface.TAG_F_NUMBER) != null) i.camera = 1;
            int or = ex.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
            if (or == ExifInterface.ORIENTATION_ROTATE_90) rot = 90;
            else if (or == ExifInterface.ORIENTATION_ROTATE_180) rot = 180;
            else if (or == ExifInterface.ORIENTATION_ROTATE_270) rot = 270;
        } catch (Throwable ignored) { }

        i.screen = (scrW > 0 && ((i.w == scrW && i.h == scrH) || (i.w == scrH && i.h == scrW))) ? 1 : 0;

        int sample = 1;
        while (Math.max(i.w, i.h) / (sample * 2) >= 1024) sample *= 2;
        BitmapFactory.Options d = new BitmapFactory.Options();
        d.inSampleSize = sample;
        Bitmap b;
        try (InputStream in = cr.openInputStream(u)) { b = BitmapFactory.decodeStream(in, null, d); }
        if (b == null) { i.faces = -1; i.sharp = -1; return; }
        try {
            i.sharp = sharpness(b);
            InputImage img = InputImage.fromBitmap(b, rot);
            List<Face> f = Tasks.await(faces.process(img), 20, TimeUnit.SECONDS);
            i.faces = f.size();
            i.textArea = 0; i.textChars = 0;
            if (i.camera == 0) {   // text only matters for pictures that were not taken with the camera
                Text t = Tasks.await(text.process(img), 20, TimeUnit.SECONDS);
                long area = 0; int chars = 0;
                for (Text.TextBlock bl : t.getTextBlocks()) {
                    Rect r = bl.getBoundingBox();
                    if (r != null) area += (long) r.width() * r.height();
                    chars += bl.getText().replaceAll("\\s", "").length();
                }
                i.textArea = Math.min(1f, area / (float) ((long) b.getWidth() * b.getHeight()));
                i.textChars = chars;
            }
        } finally { b.recycle(); }
    }

    /** Laplacian variance per tile (4×4), returns the sharpest tile – so a sharp face in front of a blurred background counts as sharp. */
    static float sharpness(Bitmap src) {
        int max = 512;
        float sc = Math.min(1f, max / (float) Math.max(src.getWidth(), src.getHeight()));
        int w = Math.max(8, Math.round(src.getWidth() * sc)), h = Math.max(8, Math.round(src.getHeight() * sc));
        Bitmap b = (sc < 1f) ? Bitmap.createScaledBitmap(src, w, h, true) : src;
        w = b.getWidth(); h = b.getHeight();
        int[] px = new int[w * h];
        b.getPixels(px, 0, w, 0, 0, w, h);
        if (b != src) b.recycle();
        float[] g = new float[w * h];
        for (int k = 0; k < px.length; k++) {
            int p = px[k];
            g[k] = 0.299f * ((p >> 16) & 255) + 0.587f * ((p >> 8) & 255) + 0.114f * (p & 255);
        }
        int T = 4;
        double[] sum = new double[T * T], sq = new double[T * T];
        int[] n = new int[T * T];
        for (int y = 1; y < h - 1; y++) {
            int ty = Math.min(T - 1, y * T / h);
            for (int x = 1; x < w - 1; x++) {
                int k = y * w + x;
                float lap = 4 * g[k] - g[k - 1] - g[k + 1] - g[k - w] - g[k + w];
                int t = ty * T + Math.min(T - 1, x * T / w);
                sum[t] += lap; sq[t] += lap * lap; n[t]++;
            }
        }
        double best = 0;
        for (int t = 0; t < T * T; t++) {
            if (n[t] == 0) continue;
            double m = sum[t] / n[t];
            best = Math.max(best, sq[t] / n[t] - m * m);
        }
        return (float) best;
    }

    void close() {
        try { faces.close(); } catch (Throwable ignored) { }
        try { text.close(); } catch (Throwable ignored) { }
    }
}
