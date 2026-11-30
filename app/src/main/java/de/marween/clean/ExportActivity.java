package de.marween.clean;

import android.app.Activity;
import android.os.Bundle;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.security.SecureRandom;
import java.util.Collections;

public class ExportActivity extends Activity {
    private WebServer server;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setStatusBarColor(Ui.BG);
        getWindow().setNavigationBarColor(Ui.BG);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Ui.BG);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        sv.addView(root);
        Ui.insets(root, 16);
        setContentView(sv);

        root.addView(Ui.text(this, "💻 Auf Windows-PC übertragen", 24, Ui.TEXT, true));
        root.addView(Ui.text(this, "Ohne Kabel und ohne Programm auf dem PC – nur der Browser.", 14, Ui.SUB, false), Ui.mw(this, 4));

        String ip = wifiIp();
        String token = token();
        server = new WebServer(this, token, msg -> runOnUiThread(() -> statusView.setText(msg)));
        boolean ok = ip != null && server.open();

        LinearLayout card = Ui.card(this);
        root.addView(card, Ui.mw(this, 18));
        if (!ok) {
            card.addView(Ui.text(this, ip == null ? "⚠️ Kein WLAN gefunden. Verbinde das Handy mit deinem WLAN und öffne diese Seite erneut."
                    : "⚠️ Der Übertragungs-Server konnte nicht starten.", 16, Ui.YELLOW, true));
            statusView = Ui.text(this, "", 14, Ui.SUB, false);
            return;
        }
        server.start();
        String url = "http://" + ip + ":" + server.port + "/" + token;
        card.addView(Ui.text(this, "1. PC und Handy im selben WLAN", 16, Ui.TEXT, false));
        card.addView(Ui.text(this, "2. Am PC im Browser (Edge/Chrome) oben in die Adresszeile eintippen:", 16, Ui.TEXT, false), Ui.mw(this, 10));
        TextView u = Ui.center(Ui.text(this, url, 22, Ui.ACCENT, true));
        u.setTextIsSelectable(true);
        u.setBackground(Ui.round(Ui.CARD2, Ui.dp(this, 12)));
        u.setPadding(Ui.dp(this, 10), Ui.dp(this, 16), Ui.dp(this, 10), Ui.dp(this, 16));
        card.addView(u, Ui.mw(this, 10));
        card.addView(Ui.text(this, "3. Auf „Fotos & eigene Videos als ZIP“ klicken", 16, Ui.TEXT, false), Ui.mw(this, 10));
        card.addView(Ui.text(this, "4. ZIP am PC mit Rechtsklick → „Alle extrahieren“ entpacken", 16, Ui.TEXT, false), Ui.mw(this, 10));

        statusView = Ui.text(this, "Bereit – lass diese Seite offen, bis der Download fertig ist.", 15, Ui.GREEN, true);
        root.addView(statusView, Ui.mw(this, 18));
        root.addView(Ui.text(this, "Tipp: Zuerst aufräumen, dann übertragen. Über „Nur neue seit letztem Export“ holst du beim nächsten Mal nur die neuen Fotos.\n\nDie Adresse enthält einen Geheimcode, damit niemand anderes im WLAN deine Fotos sieht. Beim Schließen dieser Seite stoppt die Übertragung.",
                13, Ui.SUB, false), Ui.mw(this, 14));
    }

    private TextView statusView;

    @Override protected void onDestroy() {
        super.onDestroy();
        if (server != null) server.shutdown();
    }

    private static String token() {
        String a = "abcdefghkmnpqrstuvwxyz23456789";
        SecureRandom r = new SecureRandom();
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 5; i++) b.append(a.charAt(r.nextInt(a.length())));
        return b.toString();
    }

    private static String wifiIp() {
        String fallback = null;
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback()) continue;
                for (InetAddress a : Collections.list(ni.getInetAddresses())) {
                    if (!(a instanceof Inet4Address) || !a.isSiteLocalAddress()) continue;
                    String n = ni.getName().toLowerCase();
                    if (n.startsWith("wlan") || n.startsWith("swlan") || n.startsWith("ap")) return a.getHostAddress();
                    if (fallback == null && !n.startsWith("rmnet") && !n.startsWith("ccmni")) fallback = a.getHostAddress();
                }
            }
        } catch (Exception ignored) { }
        return fallback;
    }
}
