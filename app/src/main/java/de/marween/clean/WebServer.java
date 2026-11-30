package de.marween.clean;

import android.content.ContentResolver;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;

import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Tiny web server on the home WLAN: the Windows PC opens it in the browser and downloads the photos as ZIP. */
final class WebServer extends Thread {
    interface Status { void on(String msg); }

    private final Context c;
    private final String token;
    private final Status status;
    private ServerSocket ss;
    private final ExecutorService pool = Executors.newFixedThreadPool(6);
    int port;

    WebServer(Context c, String token, Status st) {
        super("web");
        this.c = c.getApplicationContext();
        this.token = token;
        this.status = st;
    }

    boolean open() {
        for (int p = 8080; p <= 8090; p++) {
            try {
                ss = new ServerSocket();
                ss.setReuseAddress(true);
                ss.bind(new InetSocketAddress(p));
                port = p;
                return true;
            } catch (IOException e) { try { ss.close(); } catch (Exception ignored) { } }
        }
        return false;
    }

    void shutdown() {
        try { ss.close(); } catch (Exception ignored) { }
        pool.shutdownNow();
    }

    @Override public void run() {
        while (!ss.isClosed()) {
            try {
                Socket s = ss.accept();
                pool.execute(() -> handle(s));
            } catch (IOException e) { break; }
        }
    }

    private void handle(Socket s) {
        try (Socket sock = s) {
            sock.setSoTimeout(30000);
            InputStream in = sock.getInputStream();
            String line = readHead(in);
            OutputStream out = new BufferedOutputStream(sock.getOutputStream(), 64 * 1024);
            if (line == null) return;
            String[] parts = line.split(" ");
            if (parts.length < 2 || !parts[0].equals("GET")) { send(out, 405, "text/plain", "Nur GET".getBytes()); return; }
            String full = parts[1], query = "";
            int q = full.indexOf('?');
            if (q >= 0) { query = full.substring(q + 1); full = full.substring(0, q); }
            String pre = "/" + token;
            if (!full.equals(pre) && !full.startsWith(pre + "/")) {
                send(out, 404, "text/html; charset=utf-8", page("<h1>Falsche Adresse</h1><p>Bitte die Adresse genau so eintippen, wie sie in Marv Clean auf dem Handy steht.</p>"));
                return;
            }
            String rest = full.substring(pre.length());
            if (rest.isEmpty() || rest.equals("/")) gallery(out);
            else if (rest.startsWith("/t/")) thumb(out, Long.parseLong(rest.substring(3)));
            else if (rest.startsWith("/f/")) file(out, Long.parseLong(rest.substring(3)));
            else if (rest.equals("/zip")) zip(out, query.contains("m=all") ? "all" : query.contains("m=new") ? "new" : "keep");
            else send(out, 404, "text/plain", "Nicht gefunden".getBytes());
        } catch (Exception ignored) { }
    }

    private static String readHead(InputStream in) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        int prev3 = 0, ch;
        while ((ch = in.read()) != -1) {
            b.write(ch);
            prev3 = ((prev3 << 8) | ch) & 0xFFFFFFFF;
            if (prev3 == 0x0D0A0D0A || b.size() > 16384) break;
        }
        String head = b.toString("ISO-8859-1");
        int e = head.indexOf("\r\n");
        return e > 0 ? head.substring(0, e) : (head.isEmpty() ? null : head);
    }

    private static void header(OutputStream out, int code, String type, long len, String extra) throws IOException {
        String msg = code == 200 ? "OK" : code == 404 ? "Not Found" : "Error";
        StringBuilder h = new StringBuilder("HTTP/1.1 " + code + " " + msg + "\r\nContent-Type: " + type + "\r\nConnection: close\r\nCache-Control: no-store\r\n");
        if (len >= 0) h.append("Content-Length: ").append(len).append("\r\n");
        if (extra != null) h.append(extra);
        h.append("\r\n");
        out.write(h.toString().getBytes(StandardCharsets.ISO_8859_1));
    }

    private static void send(OutputStream out, int code, String type, byte[] body) throws IOException {
        header(out, code, type, body.length, null);
        out.write(body);
        out.flush();
    }

    private List<Img> list(String mode) {
        List<Img> all = Classifier.load(c);
        long last = Classifier.prefs(c).getLong("lastExportAdded", 0);
        List<Img> out = new ArrayList<>();
        for (Img i : all) {
            if (mode.equals("all")) out.add(i);
            else if (i.cat == Classifier.KEEP && (mode.equals("keep") || i.added > last)) out.add(i);
        }
        return out;
    }

    private static long bytes(List<Img> l) { long b = 0; for (Img i : l) b += i.size; return b; }

    private static byte[] page(String body) {
        String html = "<!DOCTYPE html><html lang=de><head><meta charset=utf-8><meta name=viewport content='width=device-width,initial-scale=1'>"
                + "<title>Marv Clean</title><style>"
                + "body{margin:0;background:#0f1419;color:#eceff1;font-family:Segoe UI,Arial,sans-serif;padding:24px}"
                + "h1{margin:0 0 4px}p{color:#90a4ae}.btns{display:flex;flex-wrap:wrap;gap:12px;margin:20px 0}"
                + "a.b{display:inline-block;padding:14px 20px;border-radius:12px;text-decoration:none;color:#fff;font-weight:600;background:#243040}"
                + "a.b.main{background:#43a047}a.b small{display:block;font-weight:400;opacity:.8;margin-top:4px}"
                + ".g{display:grid;grid-template-columns:repeat(auto-fill,minmax(150px,1fr));gap:6px}"
                + ".g a{display:block;aspect-ratio:1;background:#1b232c;border-radius:6px;overflow:hidden}"
                + ".g img{width:100%;height:100%;object-fit:cover}</style></head><body>" + body + "</body></html>";
        return html.getBytes(StandardCharsets.UTF_8);
    }

    private void gallery(OutputStream out) throws IOException {
        List<Img> keep = list("keep"), neu = list("new"), all = list("all");
        StringBuilder b = new StringBuilder();
        b.append("<h1>✨ Marv Clean</h1><p>Deine aufgeräumten Fotos vom Handy. ")
                .append("Nach dem Herunterladen die ZIP-Datei mit Rechtsklick → <b>Alle extrahieren</b> entpacken.</p><div class=btns>");
        b.append("<a class='b main' href='/").append(token).append("/zip?m=keep'>⬇ Fotos & eigene Videos als ZIP<small>")
                .append(keep.size()).append(" Fotos · ").append(Ui.mb(bytes(keep))).append("</small></a>");
        b.append("<a class=b href='/").append(token).append("/zip?m=new'>⬇ Nur neue seit letztem Export<small>")
                .append(neu.size()).append(" Fotos · ").append(Ui.mb(bytes(neu))).append("</small></a>");
        b.append("<a class=b href='/").append(token).append("/zip?m=all'>⬇ Alles auf dem Handy<small>")
                .append(all.size()).append(" Bilder · ").append(Ui.mb(bytes(all))).append("</small></a></div>");
        if (keep.isEmpty()) b.append("<p>Noch keine Fotos – bitte zuerst in der App „Jetzt Bilder prüfen“ tippen.</p>");
        b.append("<div class=g>");
        for (Img i : keep)
            b.append("<a href='/").append(token).append("/f/").append(i.id).append("' target=_blank title='")
                    .append(esc(i.name)).append("'><img loading=lazy src='/").append(token).append("/t/").append(i.id).append("'></a>");
        b.append("</div>");
        send(out, 200, "text/html; charset=utf-8", page(b.toString()));
    }

    private static String esc(String s) {
        return s.replace("&", "&amp;").replace("'", "&#39;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private void thumb(OutputStream out, long id) throws IOException {
        boolean video = false;
        for (Img i : Db.get(c).all()) if (i.id == id) { video = i.video == 1; break; }
        Bitmap b = Thumbs.get(c, id, video, 300);
        if (b == null) { send(out, 404, "text/plain", new byte[0]); return; }
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        b.compress(Bitmap.CompressFormat.JPEG, 80, bo);
        send(out, 200, "image/jpeg", bo.toByteArray());
    }

    private void file(OutputStream out, long id) throws IOException {
        Img img = null;
        for (Img i : Db.get(c).all()) if (i.id == id) { img = i; break; }
        if (img == null) { send(out, 404, "text/plain", new byte[0]); return; }
        header(out, 200, img.mime.isEmpty() ? "application/octet-stream" : img.mime, -1,
                "Content-Disposition: inline; filename=\"" + img.name.replace("\"", "") + "\"\r\n");
        try (InputStream in = c.getContentResolver().openInputStream(Analyzer.uri(img))) { copy(in, out); }
        out.flush();
    }

    private void zip(OutputStream out, String mode) throws IOException {
        List<Img> l = list(mode);
        String day = new SimpleDateFormat("yyyy-MM-dd", Locale.GERMANY).format(new Date());
        String name = (mode.equals("all") ? "Alle_Bilder_" : mode.equals("new") ? "Neue_Fotos_" : "Fotos_") + day + ".zip";
        header(out, 200, "application/zip", -1, "Content-Disposition: attachment; filename=\"" + name + "\"\r\n");
        ContentResolver cr = c.getContentResolver();
        ZipOutputStream z = new ZipOutputStream(out);
        z.setLevel(Deflater.NO_COMPRESSION);   // photos are already compressed – this keeps it fast
        Set<String> used = new HashSet<>();
        int n = 0; long maxAdded = 0;
        for (Img i : l) {
            String entry = (i.path.isEmpty() ? "" : i.path + "/") + (i.name.isEmpty() ? i.id + ".jpg" : i.name);
            String base = entry; int k = 1;
            while (!used.add(entry.toLowerCase(Locale.ROOT))) {
                int dot = base.lastIndexOf('.');
                entry = dot > 0 ? base.substring(0, dot) + "_" + (k++) + base.substring(dot) : base + "_" + (k++);
            }
            try (InputStream in = cr.openInputStream(Analyzer.uri(i))) {
                if (in == null) continue;
                ZipEntry e = new ZipEntry(entry);
                if (i.modified > 0) e.setTime(i.modified * 1000);
                z.putNextEntry(e);
                copy(in, z);
                z.closeEntry();
            } catch (IOException ex) {
                if (ex.getMessage() != null && ex.getMessage().toLowerCase(Locale.ROOT).contains("broken pipe")) throw ex;
                continue;   // a single unreadable file must not break the whole download
            }
            n++;
            maxAdded = Math.max(maxAdded, i.added);
            if (n % 20 == 0 && status != null) status.on("Übertrage … " + n + " von " + l.size());
        }
        z.finish();
        out.flush();
        SharedPreferences p = Classifier.prefs(c);
        if (maxAdded > p.getLong("lastExportAdded", 0)) p.edit().putLong("lastExportAdded", maxAdded).apply();
        if (status != null) status.on("✓ Fertig: " + n + " Dateien an den PC übertragen.");
    }

    private static void copy(InputStream in, OutputStream out) throws IOException {
        byte[] buf = new byte[64 * 1024];
        int r;
        while ((r = in.read(buf)) > 0) out.write(buf, 0, r);
    }
}
