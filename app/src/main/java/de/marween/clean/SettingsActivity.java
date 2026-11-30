package de.marween.clean;

import android.app.Activity;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.Executors;

public class SettingsActivity extends Activity {
    private SharedPreferences p;
    private LinearLayout root;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        p = Classifier.prefs(this);
        getWindow().setStatusBarColor(Ui.BG);
        getWindow().setNavigationBarColor(Ui.BG);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Ui.BG);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        sv.addView(root);
        Ui.insets(root, 16);
        setContentView(sv);

        root.addView(Ui.text(this, "⚙️ Einstellungen", 24, Ui.TEXT, true));

        LinearLayout c1 = section("Was aussortiert wird");
        sw(c1, "Fotos ohne Personen aussortieren", "Nur Bilder mit erkanntem Gesicht bleiben übrig", "noPeople", true, null);
        sw(c1, "WhatsApp- & Meme-Videos einbeziehen", "Zugeschickte Videos prüfen; eigene Kamera-Videos bleiben immer", "videos", true, null);
        c1.addView(Ui.text(this, "Mindestgröße (kürzere Bildseite)", 15, Ui.TEXT, true), Ui.mw(this, 14));
        radio(c1, "minShort", 720, new String[]{"Aus", "480 px", "720 px", "1080 px"}, new int[]{0, 480, 720, 1080});
        c1.addView(Ui.text(this, "Unschärfe-Erkennung", 15, Ui.TEXT, true), Ui.mw(this, 14));
        radio(c1, "blur", 35, new String[]{"Aus", "Locker", "Normal", "Streng"}, new int[]{0, 15, 35, 70});

        LinearLayout c2 = section("Löschen & Automatik");
        sw(c2, "Direkt endgültig löschen", "Aus: Bilder kommen erst 30 Tage in den Papierkorb (sicherer)", "direct", false, null);
        sw(c2, "Wöchentlich automatisch prüfen", "Beim Laden; du bekommst eine Benachrichtigung, gelöscht wird nichts ohne dich",
                "weekly", true, on -> ScanJob.schedule(this, on));
        Button reset = Ui.button(this, "„Behalten“-Markierungen zurücksetzen", Ui.CARD2);
        reset.setTextSize(14);
        reset.setOnClickListener(v -> {
            Db.get(this).unpinAll();
            Toast.makeText(this, "Zurückgesetzt.", Toast.LENGTH_SHORT).show();
        });
        c2.addView(reset, Ui.mw(this, 12));

        LinearLayout c3 = section("Geschützte Ordner");
        c3.addView(Ui.text(this, "Bilder in angehakten Ordnern werden nie vorgeschlagen.", 13, Ui.SUB, false));
        LinearLayout folders = new LinearLayout(this);
        folders.setOrientation(LinearLayout.VERTICAL);
        c3.addView(folders);
        Handler h = new Handler(Looper.getMainLooper());
        Executors.newSingleThreadExecutor().execute(() -> {
            List<Img> all = Db.get(this).all();
            TreeMap<String, Integer> count = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
            for (Img i : all) count.merge(i.path.isEmpty() ? "(Hauptordner)" : i.path, 1, Integer::sum);
            h.post(() -> {
                Set<String> prot = Classifier.protectedFolders(this);
                if (count.isEmpty()) folders.addView(Ui.text(this, "Erst Bilder prüfen, dann erscheinen hier die Ordner.", 13, Ui.SUB, false));
                for (String f : count.keySet()) {
                    String key = f.equals("(Hauptordner)") ? "" : f;
                    CheckBox cb = new CheckBox(this);
                    cb.setText(f + "  (" + count.get(f) + ")");
                    cb.setTextColor(Ui.TEXT);
                    cb.setButtonTintList(ColorStateList.valueOf(Ui.ACCENT));
                    cb.setChecked(prot.contains(key));
                    cb.setOnCheckedChangeListener((x, on) -> {
                        Set<String> s = new HashSet<>(Classifier.protectedFolders(this));
                        if (on) s.add(key); else s.remove(key);
                        p.edit().putStringSet("protected", s).apply();
                    });
                    folders.addView(cb);
                }
            });
        });
        root.addView(Ui.center(Ui.text(this, "Marv Clean " + version() + " · © marween", 12, Ui.SUB, false)), Ui.mw(this, 20));
    }

    private String version() {
        try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; }
        catch (Exception e) { return ""; }
    }

    private LinearLayout section(String title) {
        root.addView(Ui.text(this, title, 14, Ui.ACCENT, true), Ui.mw(this, 22));
        LinearLayout c = Ui.card(this);
        root.addView(c, Ui.mw(this, 8));
        return c;
    }

    interface OnBool { void on(boolean v); }

    private void sw(LinearLayout parent, String title, String sub, String key, boolean def, OnBool cb) {
        Switch s = new Switch(this);
        s.setText(title);
        s.setTextColor(Ui.TEXT);
        s.setTextSize(15);
        s.setChecked(p.getBoolean(key, def));
        s.setOnCheckedChangeListener((x, on) -> {
            p.edit().putBoolean(key, on).apply();
            if (cb != null) cb.on(on);
        });
        parent.addView(s, Ui.mw(this, 8));
        TextView t = Ui.text(this, sub, 12, Ui.SUB, false);
        parent.addView(t);
    }

    private void radio(LinearLayout parent, String key, int def, String[] labels, int[] values) {
        RadioGroup g = new RadioGroup(this);
        g.setOrientation(RadioGroup.HORIZONTAL);
        int cur = p.getInt(key, def);
        for (int k = 0; k < labels.length; k++) {
            RadioButton r = new RadioButton(this);
            r.setText(labels[k]);
            r.setTextColor(Ui.TEXT);
            r.setButtonTintList(ColorStateList.valueOf(Ui.ACCENT));
            r.setId(1000 + k);
            int val = values[k];
            r.setChecked(val == cur);
            r.setOnClickListener(v -> p.edit().putInt(key, val).apply());
            g.addView(r, new RadioGroup.LayoutParams(0, RadioGroup.LayoutParams.WRAP_CONTENT, 1));
        }
        parent.addView(g, Ui.mw(this, 4));
    }
}
