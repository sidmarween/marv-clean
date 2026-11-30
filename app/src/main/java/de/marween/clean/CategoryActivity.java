package de.marween.clean;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Executors;

public class CategoryActivity extends Activity {
    private static final int REQ_TRASH = 1;
    private final Handler h = new Handler(Looper.getMainLooper());
    private int cat;
    private List<Img> items = new ArrayList<>();
    private final Set<Long> sel = new HashSet<>();
    private final Set<Long> pending = new HashSet<>();
    private TextView info;
    private Button trashBtn, keepBtn, allBtn;
    private GridView grid;
    private Adapter adapter;
    private int thumbPx;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        cat = getIntent().getIntExtra("cat", -1);
        getWindow().setStatusBarColor(Ui.BG);
        getWindow().setNavigationBarColor(Ui.BG);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BG);
        Ui.insets(root, 12);
        setContentView(root);

        String title = cat < 0 ? "🧹 Alles zum Aufräumen" : Classifier.ICONS[cat] + " " + Classifier.NAMES[cat];
        root.addView(Ui.text(this, title, 22, Ui.TEXT, true));
        info = Ui.text(this, "Lädt …", 14, Ui.SUB, false);
        root.addView(info, Ui.mw(this, 4));

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.END);
        allBtn = Ui.button(this, "Alle abwählen", Ui.CARD2);
        allBtn.setTextSize(14);
        allBtn.setOnClickListener(v -> toggleAll());
        top.addView(allBtn);
        root.addView(top, Ui.mw(this, 8));

        thumbPx = getResources().getDisplayMetrics().widthPixels / 3;
        grid = new GridView(this);
        grid.setNumColumns(3);
        grid.setHorizontalSpacing(Ui.dp(this, 4));
        grid.setVerticalSpacing(Ui.dp(this, 4));
        adapter = new Adapter();
        grid.setAdapter(adapter);
        grid.setOnItemClickListener((p, v, pos, id) -> {
            long iid = items.get(pos).id;
            if (!sel.remove(iid)) sel.add(iid);
            adapter.notifyDataSetChanged();
            updateButtons();
        });
        grid.setOnItemLongClickListener((p, v, pos, id) -> {
            startActivity(new Intent(this, ViewerActivity.class).putExtra("id", items.get(pos).id));
            return true;
        });
        root.addView(grid, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));

        TextView hint = Ui.text(this, "Antippen = auswählen · Lange drücken = ansehen / abspielen", 12, Ui.SUB, false);
        root.addView(Ui.center(hint), Ui.mw(this, 6));

        LinearLayout bottom = new LinearLayout(this);
        keepBtn = Ui.button(this, "Behalten", Ui.GREEN);
        keepBtn.setOnClickListener(v -> keep());
        trashBtn = Ui.button(this, "Löschen", Ui.RED);
        trashBtn.setOnClickListener(v -> trash());
        LinearLayout.LayoutParams l1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        LinearLayout.LayoutParams l2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.4f);
        l2.leftMargin = Ui.dp(this, 10);
        bottom.addView(keepBtn, l1);
        bottom.addView(trashBtn, l2);
        root.addView(bottom, Ui.mw(this, 8));
        load(true);
    }

    @Override protected void onRestart() { super.onRestart(); load(false); }

    private void load(boolean first) {
        Executors.newSingleThreadExecutor().execute(() -> {
            List<Img> list = Classifier.filter(Classifier.load(this), cat);
            h.post(() -> {
                Set<Long> ids = new HashSet<>();
                for (Img i : list) ids.add(i.id);
                if (first) { sel.clear(); if (cat < 0 || Classifier.junk(cat)) sel.addAll(ids); }
                else sel.retainAll(ids);
                items = list;
                adapter.notifyDataSetChanged();
                updateButtons();
            });
        });
    }

    private void updateButtons() {
        long bytes = 0;
        for (Img i : items) if (sel.contains(i.id)) bytes += i.size;
        info.setText(items.size() + " Bilder · " + sel.size() + " ausgewählt (" + Ui.mb(bytes) + ")");
        boolean any = !sel.isEmpty();
        trashBtn.setEnabled(any); trashBtn.setAlpha(any ? 1f : 0.4f);
        keepBtn.setEnabled(any); keepBtn.setAlpha(any ? 1f : 0.4f);
        boolean direct = Classifier.prefs(this).getBoolean("direct", false);
        trashBtn.setText((direct ? "🗑 Endgültig löschen (" : "🗑 In Papierkorb (") + sel.size() + ")");
        keepBtn.setText("✓ Behalten (" + sel.size() + ")");
        allBtn.setText(sel.size() == items.size() && !items.isEmpty() ? "Alle abwählen" : "Alle auswählen");
        allBtn.setVisibility(items.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void toggleAll() {
        if (sel.size() == items.size()) sel.clear();
        else for (Img i : items) sel.add(i.id);
        adapter.notifyDataSetChanged();
        updateButtons();
    }

    private void keep() {
        Set<Long> ids = new HashSet<>(sel);
        Db.get(this).pin(ids, true);
        Toast.makeText(this, ids.size() + " Bilder werden ab jetzt nie mehr vorgeschlagen.", Toast.LENGTH_SHORT).show();
        load(false);
    }

    private void trash() {
        if (sel.isEmpty()) return;
        pending.clear();
        pending.addAll(sel);
        List<Img> chosen = new ArrayList<>();
        for (Img i : items) if (pending.contains(i.id)) chosen.add(i);
        boolean direct = Classifier.prefs(this).getBoolean("direct", false);
        trashBtn.setEnabled(false);
        Executors.newSingleThreadExecutor().execute(() -> {
            List<Uri> uris = new ArrayList<>();
            List<Long> missing = new ArrayList<>();
            Trash.resolve(this, chosen, uris, missing);
            PendingIntent pi = null;
            String err = null;
            try { pi = Trash.request(this, uris, direct); }
            catch (Exception e) {
                // one bad entry makes Android reject the whole list -> keep only the ones it accepts
                List<Uri> ok = new ArrayList<>();
                for (Uri u : uris) {
                    try { Trash.request(this, java.util.Collections.singletonList(u), direct); ok.add(u); }
                    catch (Exception ignored) { }
                }
                try { if (!ok.isEmpty()) pi = Trash.request(this, ok, direct); }
                catch (Exception e2) { err = e2.getMessage(); }
                if (pi == null && err == null) err = e.getMessage();
            }
            if (!missing.isEmpty()) Db.get(this).delete(missing);
            PendingIntent fpi = pi; String ferr = err; int gone = missing.size();
            h.post(() -> {
                trashBtn.setEnabled(true);
                if (fpi == null) {
                    pending.clear();
                    Toast.makeText(this, gone > 0 ? "Diese Bilder gibt es nicht mehr – Liste aktualisiert."
                            : "Löschen nicht möglich: " + ferr, Toast.LENGTH_LONG).show();
                    load(false);
                    return;
                }
                try { startIntentSenderForResult(fpi.getIntentSender(), REQ_TRASH, null, 0, 0, 0); }
                catch (Exception e) { Toast.makeText(this, "Löschen nicht möglich: " + e.getMessage(), Toast.LENGTH_LONG).show(); }
            });
        });
    }

    @Override protected void onActivityResult(int rc, int res, Intent data) {
        if (rc != REQ_TRASH) return;
        if (res == RESULT_OK) {
            Db.get(this).delete(pending);
            boolean direct = Classifier.prefs(this).getBoolean("direct", false);
            Toast.makeText(this, pending.size() + (direct ? " Bilder gelöscht." :
                    " Bilder im Papierkorb (30 Tage wiederherstellbar)."), Toast.LENGTH_LONG).show();
            sel.removeAll(pending);
            pending.clear();
            load(false);
        } else pending.clear();
    }

    private class Adapter extends BaseAdapter {
        @Override public int getCount() { return items.size(); }
        @Override public Object getItem(int p) { return items.get(p); }
        @Override public long getItemId(int p) { return items.get(p).id; }

        @Override public View getView(int pos, View v, ViewGroup parent) {
            Cell c = v instanceof Cell ? (Cell) v : new Cell(CategoryActivity.this);
            c.label.setTextSize(13);
            Img i = items.get(pos);
            Thumbs.load(CategoryActivity.this, i.id, i.video == 1, c.img, Math.min(thumbPx, 384));
            boolean on = sel.contains(i.id);
            c.check.setText(on ? "✓" : "");
            c.check.setBackground(Ui.round(on ? Ui.RED : 0x66000000, Ui.dp(CategoryActivity.this, 14)));
            c.img.setAlpha(on ? 0.75f : 1f);
            String lab = (cat < 0 ? Classifier.ICONS[i.cat] + " " : "") + (i.video == 1 ? "▶ " + Classifier.dur(i.duration) : "");
            c.label.setVisibility(lab.trim().isEmpty() ? View.GONE : View.VISIBLE);
            c.label.setText(lab.trim());
            c.label.setBackground(Ui.round(0x99000000, Ui.dp(CategoryActivity.this, 8)));
            c.label.setPadding(Ui.dp(CategoryActivity.this, 6), Ui.dp(CategoryActivity.this, 2), Ui.dp(CategoryActivity.this, 6), Ui.dp(CategoryActivity.this, 2));
            return c;
        }
    }

    /** Square grid cell with thumbnail, check mark and category badge. */
    private static class Cell extends FrameLayout {
        final ImageView img; final TextView check, label;

        Cell(Context c) {
            super(c);
            setBackgroundColor(Ui.CARD);
            img = new ImageView(c);
            img.setScaleType(ImageView.ScaleType.CENTER_CROP);
            addView(img, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
            int s = Ui.dp(c, 28), m = Ui.dp(c, 6);
            check = Ui.center(Ui.text(c, "", 16, 0xFFFFFFFF, true));
            LayoutParams lp = new LayoutParams(s, s, Gravity.TOP | Gravity.END);
            lp.setMargins(m, m, m, m);
            addView(check, lp);
            label = Ui.text(c, "", 16, 0xFFFFFFFF, false);
            LayoutParams lb = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.START);
            lb.setMargins(m, m, m, m);
            addView(label, lb);
        }

        @Override protected void onMeasure(int w, int h) { super.onMeasure(w, w); }
    }
}
