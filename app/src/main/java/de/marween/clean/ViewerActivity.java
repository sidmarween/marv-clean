package de.marween.clean;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.ImageDecoder;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.Executors;

public class ViewerActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        long id = getIntent().getLongExtra("id", -1);
        getWindow().setStatusBarColor(0xFF000000);
        getWindow().setNavigationBarColor(0xFF000000);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF000000);
        Ui.insets(root, 10);
        setContentView(root);
        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        root.addView(iv, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));
        TextView cat = Ui.text(this, "", 16, Ui.YELLOW, true);
        root.addView(cat, Ui.mw(this, 8));
        TextView info = Ui.text(this, "", 13, Ui.SUB, false);
        root.addView(info, Ui.mw(this, 4));
        Button keep = Ui.button(this, "✓ Dieses Bild immer behalten", Ui.GREEN);
        keep.setOnClickListener(v -> {
            Db.get(this).pin(Collections.singletonList(id), true);
            Toast.makeText(this, "Wird nicht mehr vorgeschlagen.", Toast.LENGTH_SHORT).show();
            finish();
        });
        root.addView(keep, Ui.mw(this, 10));
        Button play = Ui.button(this, "▶ Video abspielen", Ui.ACCENT);
        play.setVisibility(android.view.View.GONE);
        root.addView(play, Ui.mw(this, 8));

        Handler h = new Handler(Looper.getMainLooper());
        int max = Math.max(getResources().getDisplayMetrics().widthPixels, getResources().getDisplayMetrics().heightPixels);
        Executors.newSingleThreadExecutor().execute(() -> {
            Img found = null;
            List<Img> all = Classifier.load(this);
            for (Img i : all) if (i.id == id) { found = i; break; }
            Bitmap bm = null;
            if (found != null && found.video == 1) {
                try { bm = getContentResolver().loadThumbnail(Analyzer.uri(found), new android.util.Size(max, max), null); }
                catch (Exception ignored) { }
            } else try {
                bm = ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(), Analyzer.uri(id)), (dec, inf, src) -> {
                    int w = inf.getSize().getWidth(), hh = inf.getSize().getHeight();
                    float s = Math.min(1f, max / (float) Math.max(w, hh));
                    dec.setTargetSize(Math.max(1, Math.round(w * s)), Math.max(1, Math.round(hh * s)));
                });
            } catch (Exception ignored) { }
            Img f = found; Bitmap fb = bm;
            h.post(() -> {
                if (fb != null) iv.setImageBitmap(fb);
                if (f != null) {
                    cat.setText(Classifier.ICONS[f.cat] + " " + Classifier.NAMES[f.cat]);
                    info.setText(f.name + "\n" + Classifier.reason(f));
                    if (f.video == 1) {
                        play.setVisibility(android.view.View.VISIBLE);
                        play.setOnClickListener(v -> {
                            try {
                                startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW)
                                        .setDataAndType(Analyzer.uri(f), f.mime.isEmpty() ? "video/*" : f.mime)
                                        .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION));
                            } catch (Exception e) {
                                Toast.makeText(this, "Kein Videoplayer gefunden.", Toast.LENGTH_SHORT).show();
                            }
                        });
                    }
                }
            });
        });
    }
}
