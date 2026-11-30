package de.marween.clean;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

final class Classifier {
    static final int KEEP = 0, SCREENSHOT = 1, MEME = 2, SMALL = 3, BLURRY = 4, NOPEOPLE = 5,
            VIDEO_MEME = 6, VIDEO_CHECK = 7, FOLDER = 8, CARTOON = 9;
    static final int COUNT = 10;
    static final String[] NAMES = {"Fotos & Videos mit Personen", "Screenshots", "Memes & Witzbilder",
            "Zu klein / schlechte Auflösung", "Unscharf / verwackelt", "Ohne Personen",
            "Meme-Videos & GIFs", "Weitere WhatsApp-Videos", "Aus deinen Aufräum-Ordnern", "Cartoons & Zeichnungen"};
    static final String[] ICONS = {"👨‍👩‍👧", "📱", "😂", "🔍", "🌫️", "🏞️", "🎬", "📹", "🗂️", "🎨"};
    static final String[] DESC = {"Bleiben auf dem Handy",
            "Bildschirmfotos aus allen Ordnern",
            "Bilder mit viel Text, Sticker, GIFs, Weitergeleitetes",
            "Zu kleine Bilder und Vorschaubilder",
            "Kein Bereich im Bild ist scharf",
            "Kein Gesicht erkannt (Landschaft, Essen, Dokumente …)",
            "GIFs, KI- und Cartoon-Clips, kurze Clips und Videos mit Text-Einblendungen oder ohne Personen",
            "Zugeschickt, mit Personen – bitte selbst prüfen",
            "Alles aus Ordnern, die du in den Einstellungen auf „Aufräumen“ gestellt hast",
            "Gezeichnete Bilder, Comics, Grüße & Cliparts"};

    /** Categories that are suggested for deletion and pre-selected. VIDEO_CHECK is only shown, never pre-selected. */
    static boolean junk(int cat) { return cat != KEEP && cat != VIDEO_CHECK; }

    static final String[] MESSENGER = {"whatsapp", "telegram", "instagram", "pinterest", "reddit", "9gag",
            "twitter", "facebook", "messenger", "snapchat", "signal", "tiktok", "download", "discord"};

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("clean", Context.MODE_PRIVATE); }

    static Set<String> protectedFolders(Context c) {
        return new HashSet<>(prefs(c).getStringSet("protected", new HashSet<>()));
    }

    static Set<String> cleanFolders(Context c) {
        return new HashSet<>(prefs(c).getStringSet("cleanFolders", new HashSet<>()));
    }

    /** true if path is one of the folders or lies inside one of them (e.g. "WhatsApp Images/Sent"). */
    static boolean inFolder(String path, Set<String> folders) {
        for (String f : folders) {
            if (f.isEmpty() ? path.isEmpty() : (path.equalsIgnoreCase(f) || path.toLowerCase(Locale.ROOT).startsWith(f.toLowerCase(Locale.ROOT) + "/")))
                return true;
        }
        return false;
    }

    static int classify(Img i, SharedPreferences p, Set<String> prot, Set<String> clean) {
        if (i.pinned == 1 || inFolder(i.path, prot)) return KEEP;
        int c = classifyContent(i, p);
        if ((c == KEEP || c == VIDEO_CHECK) && inFolder(i.path, clean)) return FOLDER;
        return c;
    }

    private static int classifyContent(Img i, SharedPreferences p) {
        String pl = (i.path + "/" + i.name).toLowerCase(Locale.ROOT);
        boolean camera = i.camera == 1 || pl.startsWith("dcim/camera") || pl.startsWith("dcim/100");
        boolean messenger = false;
        for (String m : MESSENGER) if (pl.contains(m)) { messenger = true; break; }

        if (i.video == 1) {
            // WhatsApp stores GIFs as short MP4 videos in "WhatsApp Animated Gifs"
            if (pl.contains("animated gif") || pl.contains("animated_gif") || i.mime.contains("gif")) return VIDEO_MEME;
            if (!p.getBoolean("videos", true) || camera || !messenger) return KEEP;
            if (i.mark == 1) return VIDEO_MEME;
            if (p.getBoolean("cartoons", true)
                    && (i.cartoon >= 0.5f || (i.cartoon >= 0.3f && i.colors > 0 && i.colors <= 64))) return VIDEO_MEME;   // cartoon clips
            int shortClip = p.getInt("shortClip", 10);       // AI clips are typically 5–10 seconds long
            if (shortClip > 0 && i.duration > 0 && i.duration <= shortClip * 1000L) return VIDEO_MEME;            // TikTok/Instagram watermark or @username
            if (i.tframes >= 3) return VIDEO_MEME;         // text visible through most of the clip = caption overlay
            boolean text = i.faces > 0 ? i.textArea >= 0.12f : (i.textArea >= 0.04f || i.textChars >= 20);
            if (text || i.faces == 0) return VIDEO_MEME;
            return VIDEO_CHECK;
        }

        if (pl.contains("screenshot") || pl.contains("bildschirmfoto") || pl.contains("screen_shot")
                || pl.contains("screencapture") || (i.screen == 1 && !camera)) return SCREENSHOT;

        if (i.mime.contains("gif") || pl.contains("sticker")) return MEME;

        int minShort = p.getInt("minShort", 720);
        // Photos with people stay even in low resolution (old phone pictures) – only tiny thumbnails go.
        int limit = i.faces > 0 ? Math.min(minShort, 320) : minShort;
        if (limit > 0 && i.w > 0 && i.h > 0 && Math.min(i.w, i.h) < limit) return SMALL;

        // Signs, banners or posters in a real photo must not turn it into a meme:
        // with people in the picture only large caption text counts, without people it needs clearly more text.
        boolean meme;
        if (i.faces > 0) meme = i.textArea >= 0.20f && i.textChars >= 40;
        else meme = i.textArea >= 0.12f || i.textChars >= 120 || (messenger && i.textArea >= 0.07f && i.textChars >= 40);
        if (!camera && meme) return MEME;

        if (!camera && p.getBoolean("cartoons", true)
                && (i.cartoon >= 0.55f || (i.cartoon >= 0.35f && i.colors > 0 && i.colors <= 64))) return CARTOON;

        int blur = p.getInt("blur", 35);
        if (blur > 0 && i.sharp >= 0 && i.sharp < blur) return BLURRY;

        if (p.getBoolean("noPeople", true) && i.faces == 0) return NOPEOPLE;
        return KEEP;
    }

    static String reason(Img i) {
        StringBuilder b = new StringBuilder();
        if (i.video == 1) b.append("Video ").append(dur(i.duration)).append(" · ");
        b.append(i.w).append(" × ").append(i.h).append(" Pixel · ")
                .append(String.format(Locale.GERMANY, "%.1f MB", i.size / 1048576.0)).append("\n");
        b.append("Gesichter: ").append(i.faces < 0 ? "?" : String.valueOf(i.faces));
        b.append(" · Text: ").append(Math.round(i.textArea * 100)).append(" %");
        b.append(" · Schärfe: ").append(i.sharp < 0 ? "?" : String.valueOf(Math.round(i.sharp)));
        if (i.video == 1) b.append("\nText in ").append(Math.max(0, i.tframes)).append(" von 5 Bildern · Wasserzeichen: ")
                .append(i.mark == 1 ? "ja" : "nein");
        b.append(" · Cartoon: ").append(Math.round(Math.max(0, i.cartoon) * 100)).append(" %")
                .append(" · Farben: ").append(i.colors);
        b.append("\nKamerafoto: ").append(i.camera == 1 ? "ja" : "nein");
        b.append(" · Ordner: ").append(i.path.isEmpty() ? "–" : i.path);
        if (i.pinned == 1) b.append("\n✓ Von dir behalten");
        return b.toString();
    }

    static String dur(long ms) {
        long s = ms / 1000;
        return s >= 3600 ? String.format(Locale.GERMANY, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60)
                : String.format(Locale.GERMANY, "%d:%02d", s / 60, s % 60);
    }

    /** All analysed images with their category filled in. */
    static List<Img> load(Context c) {
        List<Img> list = Db.get(c).all();
        SharedPreferences p = prefs(c);
        Set<String> prot = protectedFolders(c), clean = cleanFolders(c);
        for (Img i : list) i.cat = classify(i, p, prot, clean);
        return list;
    }

    static List<Img> filter(List<Img> all, int cat) {
        List<Img> out = new ArrayList<>();
        for (Img i : all) if (cat < 0 ? junk(i.cat) : i.cat == cat) out.add(i);
        return out;
    }
}
