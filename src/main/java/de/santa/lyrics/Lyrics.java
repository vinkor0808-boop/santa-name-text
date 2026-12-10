package de.santa.lyrics;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/** Laedt zeitlich synchronisierte Lyrics von lrclib.net (ohne Account/Key). */
public final class Lyrics {
    private Lyrics() {}

    public record Line(double time, String text) {}

    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(6)).build();
    private static final Pattern TS = Pattern.compile("\\[(\\d+):(\\d+(?:[.,]\\d+)?)]");

    public static volatile List<Line> lines = List.of();
    public static volatile String status = "";
    private static String loadedKey = "";
    private static volatile long generation;

    public static void update() {
        String key = Media.artist + "\u0000" + Media.title;
        if (Media.title.isEmpty()) { lines = List.of(); status = ""; loadedKey = ""; return; }
        if (key.equals(loadedKey)) return;
        loadedKey = key;
        lines = List.of();
        status = "Lade Lyrics ...";
        final long gen = ++generation;
        final String title = Media.title, artist = Media.artist;
        final double dur = Media.duration;
        Thread t = new Thread(() -> {
            List<Line> res = fetch(title, artist, dur);
            if (gen != generation) return;
            lines = res;
            status = res.isEmpty() ? "Keine Lyrics gefunden" : "";
        }, "SkyLyrics-Fetch");
        t.setDaemon(true);
        t.start();
    }

    private static List<Line> fetch(String title, String artist, double dur) {
        try {
            String url = "https://lrclib.net/api/get?track_name=" + enc(title) + "&artist_name=" + enc(artist)
                    + (dur > 0 ? "&duration=" + Math.round(dur) : "");
            String body = get(url);
            if (body != null) {
                List<Line> l = fromObject(JsonParser.parseString(body).getAsJsonObject());
                if (!l.isEmpty()) return l;
            }
            body = get("https://lrclib.net/api/search?q=" + enc(artist + " " + title));
            if (body != null) {
                JsonArray arr = JsonParser.parseString(body).getAsJsonArray();
                for (JsonElement e : arr) {
                    List<Line> l = fromObject(e.getAsJsonObject());
                    if (!l.isEmpty()) return l;
                }
            }
        } catch (Throwable t) {
            SkyLyrics.LOGGER.warn("Lyrics-Abfrage fehlgeschlagen", t);
        }
        return List.of();
    }

    private static String get(String url) throws Exception {
        HttpRequest rq = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(8))
                .header("User-Agent", "SkyLyrics/1.0 (Fabric mod)").GET().build();
        HttpResponse<String> rs = HTTP.send(rq, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        return rs.statusCode() == 200 ? rs.body() : null;
    }

    private static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }

    private static List<Line> fromObject(JsonObject o) {
        JsonElement s = o.get("syncedLyrics");
        if (s == null || s.isJsonNull()) return List.of();
        List<Line> out = new ArrayList<>();
        for (String raw : s.getAsString().split("\n")) {
            Matcher m = TS.matcher(raw);
            int end = 0;
            double time = -1;
            while (m.find()) {
                time = Integer.parseInt(m.group(1)) * 60 + Double.parseDouble(m.group(2).replace(',', '.'));
                end = m.end();
            }
            if (time < 0) continue;
            out.add(new Line(time, raw.substring(end).trim()));
        }
        out.sort((a, b) -> Double.compare(a.time(), b.time()));
        return out;
    }

    /** Index der aktuellen Zeile fuer die gegebene Zeit, -1 vor der ersten. */
    public static int indexAt(double t) {
        List<Line> l = lines;
        int lo = 0, hi = l.size() - 1, ans = -1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            if (l.get(mid).time() <= t) { ans = mid; lo = mid + 1; } else hi = mid - 1;
        }
        return ans;
    }
}
