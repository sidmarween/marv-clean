package de.marween.clean;

import android.Manifest;
import android.app.Activity;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.text.format.DateUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private static final int REQ_PERM = 1, REQ_EMPTY = 2;
    private static final java.util.concurrent.ExecutorService BG = Executors.newSingleThreadExecutor();
    private final Handler h = new Handler(Looper.getMainLooper());
    private LinearLayout root, cats;
    private TextView status, summary;
    private ProgressBar bar;
    private Button scanBtn, cleanAll;
    private boolean polling;
    private int[] stats = {0, 0};

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Notif.channels(this);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Ui.BG);
        sv.setFillViewport(true);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        sv.addView(root);
        Ui.insets(root, 16);
        setContentView(sv);
        getWindow().setStatusBarColor(Ui.BG);
        getWindow().setNavigationBarColor(Ui.BG);

        root.addView(Ui.text(this, "✨ Marv Clean", 28, Ui.TEXT, true));
        root.addView(Ui.text(this, "Nur Fotos mit echten Personen behalten", 15, Ui.SUB, false));

        LinearLayout sc = Ui.card(this);
        status = Ui.text(this, "", 15, Ui.TEXT, false);
        sc.addView(status);
        bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setVisibility(View.GONE);
        sc.addView(bar, Ui.mw(this, 8));
        scanBtn = Ui.button(this, "🔎 Jetzt Bilder prüfen", Ui.ACCENT);
        scanBtn.setOnClickListener(v -> startScan());
        sc.addView(scanBtn, Ui.mw(this, 12));
        root.addView(sc, Ui.mw(this, 16));

        summary = Ui.text(this, "", 17, Ui.TEXT, true);
        root.addView(summary, Ui.mw(this, 20));
        cleanAll = Ui.button(this, "🧹 Alles Unnötige durchsehen", Ui.RED);
        cleanAll.setOnClickListener(v -> openCat(-1));
        root.addView(cleanAll, Ui.mw(this, 10));

        cats = new LinearLayout(this);
        cats.setOrientation(LinearLayout.VERTICAL);
        root.addView(cats, Ui.mw(this, 6));

        Button pc = Ui.button(this, "💻 Fotos auf Windows-PC übertragen", Ui.GREEN);
        pc.setOnClickListener(v -> startActivity(new Intent(this, ExportActivity.class)));
        root.addView(pc, Ui.mw(this, 20));
        Button gifs = Ui.button(this, "🎞 WhatsApp-GIF-Ordner leeren", Ui.CARD2);
        gifs.setOnClickListener(v -> GifCleaner.start(this));
        root.addView(gifs, Ui.mw(this, 10));
        Button trash = Ui.button(this, "🗑 Papierkorb jetzt leeren (Speicher sofort frei)", Ui.CARD2);
        trash.setOnClickListener(v -> emptyTrash());
        root.addView(trash, Ui.mw(this, 10));
        Button set = Ui.button(this, "⚙️ Einstellungen", Ui.CARD2);
        set.setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));
        root.addView(set, Ui.mw(this, 10));
        TextView foot = Ui.center(Ui.text(this, "© marween", 12, Ui.SUB, false));
        root.addView(foot, Ui.mw(this, 24));

        askPermissions();
        ScanJob.schedule(this, Classifier.prefs(this).getBoolean("weekly", true));
    }

    private boolean hasMedia() {
        String p = Build.VERSION.SDK_INT >= 33 ? Manifest.permission.READ_MEDIA_IMAGES : Manifest.permission.READ_EXTERNAL_STORAGE;
        return checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED;
    }

    private void askPermissions() {
        List<String> want = new ArrayList<>();
        if (!hasMedia()) want.add(Build.VERSION.SDK_INT >= 33 ? Manifest.permission.READ_MEDIA_IMAGES : Manifest.permission.READ_EXTERNAL_STORAGE);
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            want.add(Manifest.permission.POST_NOTIFICATIONS);
        if (!want.isEmpty()) requestPermissions(want.toArray(new String[0]), REQ_PERM);
    }

    @Override public void onRequestPermissionsResult(int rc, String[] p, int[] r) {
        refresh();
        if (hasMedia() && Classifier.prefs(this).getLong("lastScan", 0) == 0) startScan();
    }

    @Override protected void onResume() { super.onResume(); refresh(); }

    private void startScan() {
        if (!hasMedia()) {
            Toast.makeText(this, "Bitte erlaube den Zugriff auf „Alle Fotos“.", Toast.LENGTH_LONG).show();
            askPermissions();
            return;
        }
        if (!Scanner.running) {
            Scanner.queued = true;   // shows progress immediately, the service takes over
            startForegroundService(new Intent(this, ScanService.class));
        }
        poll();
    }

    private void poll() {
        if (polling) return;
        polling = true;
        h.post(new Runnable() {
            @Override public void run() {
                showStatus();
                if (Scanner.busy()) h.postDelayed(this, 700);
                else { polling = false; refresh(); }
            }
        });
    }

    private void showStatus() {
        if (Scanner.busy()) {
            bar.setVisibility(View.VISIBLE);
            scanBtn.setEnabled(false);
            scanBtn.setAlpha(0.5f);
            if (Scanner.total > 0) {
                bar.setIndeterminate(false);
                bar.setMax(Scanner.total);
                bar.setProgress(Scanner.done);
                status.setText("Prüfe Bilder … " + Scanner.done + " von " + Scanner.total
                        + "\nDu kannst die App dabei verlassen.");
            } else {
                bar.setIndeterminate(true);
                status.setText("Bilder werden gezählt …");
            }
        } else {
            bar.setVisibility(View.GONE);
            scanBtn.setEnabled(true);
            scanBtn.setAlpha(1f);
            long last = Classifier.prefs(this).getLong("lastScan", 0);
            if (!hasMedia()) status.setText("Marv Clean braucht Zugriff auf deine Fotos. Wähle „Alle zulassen“, nicht nur ausgewählte.");
            else if (last == 0) status.setText("Noch nicht geprüft.");
            else {
                android.content.SharedPreferences sp = Classifier.prefs(this);
                StringBuilder t = new StringBuilder("Zuletzt geprüft: ")
                        .append(DateUtils.getRelativeTimeSpanString(last, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS))
                        .append("\nBilder & Videos auf dem Handy: ").append(sp.getInt("found", 0))
                        .append(" · analysiert: ").append(stats[0] - stats[1]);
                if (stats[1] > 0) t.append("\n⚠️ ").append(stats[1]).append(" Bilder konnten nicht analysiert werden");
                String le = sp.getString("lastError", null);
                if (le != null && stats[1] > 0) t.append(":\n").append(le);
                String se = sp.getString("scanError", null);
                if (se != null) t.append("\n⚠️ Prüfung abgebrochen: ").append(se);
                status.setText(t);
            }
        }
    }

    private void refresh() {
        showStatus();
        if (Scanner.busy()) poll();
        BG.execute(() -> {
            List<Img> all = Classifier.load(this);
            int[] st = Db.get(this).stats();
            int[] n = new int[Classifier.COUNT];
            long[] sz = new long[Classifier.COUNT];
            for (Img i : all) { n[i.cat]++; sz[i.cat] += i.size; }
            h.post(() -> { stats = st; showStatus(); render(all.size(), n, sz); });
        });
    }

    private void render(int total, int[] n, long[] sz) {
        int junk = 0; long bytes = 0;
        for (int c = 1; c < Classifier.COUNT; c++) if (Classifier.junk(c)) { junk += n[c]; bytes += sz[c]; }
        if (total == 0) {
            summary.setText("");
            cleanAll.setVisibility(View.GONE);
        } else {
            summary.setText(junk == 0 ? "🎉 Alles sauber – nichts zum Aufräumen." :
                    junk + " Bilder zum Aufräumen · " + Ui.mb(bytes) + " frei machbar");
            cleanAll.setVisibility(junk == 0 ? View.GONE : View.VISIBLE);
            cleanAll.setText("🧹 Alle " + junk + " durchsehen & löschen");
        }
        cats.removeAllViews();
        if (total == 0) return;
        int[] order = {Classifier.VIDEO_MEME, Classifier.SCREENSHOT, Classifier.MEME, Classifier.CARTOON, Classifier.SMALL, Classifier.BLURRY,
                Classifier.NOPEOPLE, Classifier.FOLDER, Classifier.VIDEO_CHECK, Classifier.KEEP};
        for (int c : order) {
            if (c == Classifier.NOPEOPLE && !Classifier.prefs(this).getBoolean("noPeople", true)) continue;
            if (c == Classifier.CARTOON && !Classifier.prefs(this).getBoolean("cartoons", true)) continue;
            if ((c == Classifier.VIDEO_MEME || c == Classifier.VIDEO_CHECK || c == Classifier.FOLDER) && n[c] == 0) continue;
            LinearLayout row = Ui.card(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            if (c == Classifier.KEEP) row.setBackground(Ui.round(0xFF1B3324, Ui.dp(this, 16)));
            TextView ic = Ui.text(this, Classifier.ICONS[c], 26, Ui.TEXT, false);
            row.addView(ic);
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setPadding(Ui.dp(this, 14), 0, 0, 0);
            col.addView(Ui.text(this, Classifier.NAMES[c], 16, Ui.TEXT, true));
            col.addView(Ui.text(this, Classifier.DESC[c], 13, Ui.SUB, false));
            row.addView(col, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
            LinearLayout num = new LinearLayout(this);
            num.setOrientation(LinearLayout.VERTICAL);
            num.setGravity(Gravity.END);
            num.addView(Ui.text(this, String.valueOf(n[c]), 20, c == Classifier.KEEP ? Ui.GREEN : c == Classifier.VIDEO_CHECK ? Ui.SUB : Ui.YELLOW, true));
            num.addView(Ui.text(this, Ui.mb(sz[c]), 12, Ui.SUB, false));
            row.addView(num);
            final int cat = c;
            row.setOnClickListener(v -> openCat(cat));
            cats.addView(row, Ui.mw(this, 10));
        }
    }

    private void openCat(int c) {
        startActivity(new Intent(this, CategoryActivity.class).putExtra("cat", c));
    }

    private void emptyTrash() {
        List<Uri> uris = new ArrayList<>();
        Bundle q = new Bundle();
        q.putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_ONLY);
        for (int v = 0; v < 2; v++)
        try (Cursor c = getContentResolver().query(v == 0 ? Analyzer.COLL : Analyzer.VCOLL,
                new String[]{MediaStore.MediaColumns._ID, MediaStore.MediaColumns.VOLUME_NAME}, q, null)) {
            while (c != null && c.moveToNext()) {
                String vol = c.getString(1) == null ? MediaStore.VOLUME_EXTERNAL : c.getString(1);
                Uri coll = v == 0 ? MediaStore.Images.Media.getContentUri(vol) : MediaStore.Video.Media.getContentUri(vol);
                uris.add(android.content.ContentUris.withAppendedId(coll, c.getLong(0)));
            }
        }
        if (uris.isEmpty()) { Toast.makeText(this, "Der Papierkorb ist schon leer.", Toast.LENGTH_SHORT).show(); return; }
        try {
            PendingIntent pi = MediaStore.createDeleteRequest(getContentResolver(), uris);
            startIntentSenderForResult(pi.getIntentSender(), REQ_EMPTY, null, 0, 0, 0);
        } catch (Exception e) {
            Toast.makeText(this, "Konnte den Papierkorb nicht leeren: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    @Override protected void onActivityResult(int rc, int res, Intent data) {
        if (rc == REQ_EMPTY && res == RESULT_OK)
            Toast.makeText(this, "Papierkorb geleert – Speicher ist frei.", Toast.LENGTH_LONG).show();
    }
}
