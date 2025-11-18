import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

import javax.sound.sampled.*;
import java.awt.*;
import java.io.*;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * Web-based Pomodoro with simple HTML/CSS/JS UI and optional Spotify playlist or custom song links.
 *
 * How to run:
 *   javac -cp src src\\WebPomodoro.java
 *   java -cp src WebPomodoro
 * Opens http://localhost:8088/ in your default browser.
 */
public class WebPomodoro {
    public static void main(String[] args) throws Exception {
        int port = 8088;
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
        PomodoroEngine engine = new PomodoroEngine();
        MusicManager music = new MusicManager();
        Alarm alarm = new Alarm();

        // Static file handlers
        server.createContext("/", new StaticFileHandler("/index.html", "text/html"));
        server.createContext("/index.html", new StaticFileHandler("/index.html", "text/html"));
        server.createContext("/styles.css", new StaticFileHandler("/styles.css", "text/css"));
        server.createContext("/app.js", new StaticFileHandler("/app.js", "application/javascript"));

        // API handlers
        server.createContext("/api/status", exchange -> {
            try {
                if (!exchange.getRequestMethod().equalsIgnoreCase("GET")) {
                    sendText(exchange, 405, "Method Not Allowed");
                    return;
                }
                log("GET /api/status");
                String json = engine.statusJson(music);
                sendJson(exchange, 200, json);
            } catch (Exception e) {
                logErr("/api/status handler error", e);
                try { sendJson(exchange, 500, "{\"error\":\"internal error\"}"); } catch (IOException ignored) {}
            }
        });

        server.createContext("/api/start", exchange -> {
            try {
                if (!exchange.getRequestMethod().equalsIgnoreCase("POST")) { sendText(exchange, 405, "Method Not Allowed"); return; }
                String body = readBody(exchange);
                log("POST /api/start body=" + body);
                Integer focus = parseIntFromJson(body, "focusMinutes");
                Integer brk = parseIntFromJson(body, "breakMinutes");
                String auto = parseStringFromJson(body, "autoControl");
                boolean autoControl = "true".equalsIgnoreCase(Objects.toString(auto, "false"));
                String pref = parseStringFromJson(body, "preferSpotifyApp");
                boolean preferSpotifyApp = "true".equalsIgnoreCase(Objects.toString(pref, "false"));
                if (focus == null || brk == null || focus <= 0 || brk <= 0) {
                    logErr("Invalid durations: focus=" + focus + ", break=" + brk, null);
                    sendJson(exchange, 400, "{\"error\":\"Invalid durations\"}");
                    return;
                }
                music.setAutoControl(autoControl);
                music.setPreferSpotifyApp(preferSpotifyApp);
                log("Starting engine with focus=" + focus + " break=" + brk + ", autoControl=" + autoControl + ", preferSpotifyApp=" + preferSpotifyApp);
                engine.start(focus, brk, alarm::play, () -> {
                    // Open music for break and try toggling playback once the player is ready
                    music.openForBreak();
                    music.mediaPlayPauseBurstIfEnabled();
                }, music::mediaStopIfEnabled);
                sendJson(exchange, 200, "{\"ok\":true}");
            } catch (Exception e) {
                logErr("/api/start handler error", e);
                try { sendJson(exchange, 500, "{\"error\":\"internal error\"}"); } catch (IOException ignored) {}
            }
        });

        server.createContext("/api/setPlaylist", exchange -> {
            try {
                if (!exchange.getRequestMethod().equalsIgnoreCase("POST")) { sendText(exchange, 405, "Method Not Allowed"); return; }
                String body = readBody(exchange);
                log("POST /api/setPlaylist body=" + body);
                String url = parseStringFromJson(body, "url");
                if (url == null || url.isBlank()) { logErr("Missing url in setPlaylist", null); sendJson(exchange, 400, "{\"error\":\"Missing url\"}"); return; }
                url = url.trim();
                music.setPlaylist(url);
                log("Saved playlist url=" + url);
                sendJson(exchange, 200, "{\"ok\":true}");
            } catch (Exception e) {
                logErr("/api/setPlaylist handler error", e);
                try { sendJson(exchange, 500, "{\"error\":\"internal error\"}"); } catch (IOException ignored) {}
            }
        });

        server.createContext("/api/addSong", exchange -> {
            try {
                if (!exchange.getRequestMethod().equalsIgnoreCase("POST")) { sendText(exchange, 405, "Method Not Allowed"); return; }
                String body = readBody(exchange);
                log("POST /api/addSong body=" + body);
                String url = parseStringFromJson(body, "url");
                if (url == null || url.isBlank()) { logErr("Missing url in addSong", null); sendJson(exchange, 400, "{\"error\":\"Missing url\"}"); return; }
                url = url.trim();
                music.addSong(url);
                log("Added song url=" + url);
                sendJson(exchange, 200, "{\"ok\":true}");
            } catch (Exception e) {
                logErr("/api/addSong handler error", e);
                try { sendJson(exchange, 500, "{\"error\":\"internal error\"}"); } catch (IOException ignored) {}
            }
        });

        server.createContext("/api/clearQueue", exchange -> {
            try {
                if (!exchange.getRequestMethod().equalsIgnoreCase("POST")) { sendText(exchange, 405, "Method Not Allowed"); return; }
                log("POST /api/clearQueue");
                music.clearQueue();
                sendJson(exchange, 200, "{\"ok\":true}");
            } catch (Exception e) {
                logErr("/api/clearQueue handler error", e);
                try { sendJson(exchange, 500, "{\"error\":\"internal error\"}"); } catch (IOException ignored) {}
            }
        });

        // Stop endpoint (used by web UI)
        server.createContext("/api/stop", exchange -> {
            try {
                if (!exchange.getRequestMethod().equalsIgnoreCase("POST")) { sendText(exchange, 405, "Method Not Allowed"); return; }
                log("POST /api/stop");
                engine.stop();
                music.mediaStopIfEnabled();
                sendJson(exchange, 200, "{\"ok\":true}");
            } catch (Exception e) {
                logErr("/api/stop handler error", e);
                try { sendJson(exchange, 500, "{\"error\":\"internal error\"}"); } catch (IOException ignored) {}
            }
        });

        server.setExecutor(Executors.newCachedThreadPool());
        server.start();

        System.out.println("Web UI running at http://localhost:" + port + "/");
        // Open default browser
        try {
            if (Desktop.isDesktopSupported()) {
                Desktop.getDesktop().browse(new URI("http://localhost:" + port + "/"));
            }
        } catch (Exception ignored) {}
    }

    // ====== Utility: static files loaded from src/web resources ======
    static class StaticFileHandler implements HttpHandler {
        private final String resourcePath; // like /index.html
        private final String contentType;
        StaticFileHandler(String resourcePath, String contentType) {
            this.resourcePath = resourcePath;
            this.contentType = contentType;
        }
        @Override public void handle(HttpExchange exchange) throws IOException {
            if (!exchange.getRequestMethod().equalsIgnoreCase("GET")) { sendText(exchange, 405, "Method Not Allowed"); return; }
            byte[] data = loadResource(resourcePath);
            Headers h = exchange.getResponseHeaders();
            h.set("Content-Type", contentType + "; charset=UTF-8");
            exchange.sendResponseHeaders(200, data.length);
            try (OutputStream os = exchange.getResponseBody()) { os.write(data); }
        }
    }

    private static byte[] loadResource(String name) throws IOException {
        String cleanName = name.startsWith("/") ? name.substring(1) : name;

        // Canonical source: src/web/
        Path p = Path.of(System.getProperty("user.dir"), "src", "web", cleanName);
        if (Files.exists(p)) {
            return Files.readAllBytes(p);
        }

        // Fallback: classpath resource (for packaged runs)
        try (InputStream is = WebPomodoro.class.getResourceAsStream("/" + cleanName)) {
            if (is != null) {
                return is.readAllBytes();
            }
        }

        logErr("File not found: " + name + " (tried: " + p + " and classpath)", null);
        return ("Not found: " + name).getBytes(StandardCharsets.UTF_8);
    }

    private static void sendText(HttpExchange ex, int status, String text) throws IOException {
        byte[] b = text.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "text/plain; charset=UTF-8");
        ex.sendResponseHeaders(status, b.length);
        try (OutputStream os = ex.getResponseBody()) { os.write(b); }
    }
    private static void sendJson(HttpExchange ex, int status, String json) throws IOException {
        byte[] b = json.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        ex.sendResponseHeaders(status, b.length);
        try (OutputStream os = ex.getResponseBody()) { os.write(b); }
    }
    private static String readBody(HttpExchange ex) throws IOException {
        try (InputStream is = ex.getRequestBody()) {
            return new String(is.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    // ====== Logging helpers ======
    private static final boolean DEBUG = false; // set true to enable verbose logs
    private static void log(String msg) { if (DEBUG) System.out.println("[WebPomodoro] " + msg); }
    private static void logErr(String msg, Throwable t) {
        System.err.println("[WebPomodoro][ERROR] " + msg);
        if (t != null) t.printStackTrace(System.err);
    }

    private static Integer parseIntFromJson(String json, String key) {
        try {
            String v = extractJsonValue(json, key);
            if (v == null) return null;
            return Integer.parseInt(v);
        } catch (Exception e) {
            logErr("Failed to parse int for key='" + key + "' from json=" + json, e);
            return null;
        }
    }
    private static String parseStringFromJson(String json, String key) {
        try {
            return extractJsonValue(json, key);
        } catch (Exception e) {
            logErr("Failed to parse string for key='" + key + "' from json=" + json, e);
            return null;
        }
    }
    // super-minimal parser: expects "key":value or "key":"value"
    private static String extractJsonValue(String json, String key) {
        if (json == null) return null;
        int i = json.indexOf('"' + key + '"');
        if (i < 0) return null;
        int colon = json.indexOf(':', i);
        if (colon < 0) return null;
        int j = colon + 1;
        while (j < json.length() && Character.isWhitespace(json.charAt(j))) j++;
        if (j < json.length() && json.charAt(j) == '"') {
            // string value
            j++;
            int end = json.indexOf('"', j);
            if (end < 0) return null;
            return json.substring(j, end);
        } else {
            // number or literal until comma or end
            int end = j;
            while (end < json.length() && ",}\n\r".indexOf(json.charAt(end)) == -1) end++;
            return json.substring(j, end).trim();
        }
    }

    // ====== Core engine ======
    static class PomodoroEngine {
        enum Phase { FOCUS, BREAK, IDLE }
        private final ScheduledExecutorService ses = Executors.newSingleThreadScheduledExecutor();
        private ScheduledFuture<?> task;
        private volatile Phase phase = Phase.IDLE;
        private volatile int remainingSeconds = 0;
        private volatile int focusMinutes = 25;
        private volatile int breakMinutes = 5;

        synchronized void start(int focus, int brk, Runnable onPhaseEnd, Runnable onBreakStart, Runnable onFocusStart) {
            stop();
            this.focusMinutes = focus;
            this.breakMinutes = brk;
            this.phase = Phase.FOCUS;
            this.remainingSeconds = focus * 60;
            task = ses.scheduleAtFixedRate(() -> tick(onPhaseEnd, onBreakStart, onFocusStart), 0, 1, TimeUnit.SECONDS);
        }

        synchronized void stop() {
            if (task != null) task.cancel(false);
            phase = Phase.IDLE;

            remainingSeconds = 0;
        }

        private synchronized void tick(Runnable onPhaseEnd, Runnable onBreakStart, Runnable onFocusStart) {
            if (phase == Phase.IDLE) return;

            if (remainingSeconds <= 0) {
                // phase finished
                safeRun(onPhaseEnd);
                if (phase == Phase.FOCUS) {
                    phase = Phase.BREAK;
                    remainingSeconds = breakMinutes * 60;
                    safeRun(onBreakStart);
                } else if (phase == Phase.BREAK) {
                    phase = Phase.FOCUS;
                    remainingSeconds = focusMinutes * 60;
                    safeRun(onFocusStart);
                }
                return;
            }
            remainingSeconds--;
        }

        private void safeRun(Runnable r) { try { if (r != null) r.run(); } catch (Throwable ignored) {} }

        String statusJson(MusicManager music) {
            StringBuilder sb = new StringBuilder();
            sb.append('{');
            sb.append("\"running\":").append(phase != Phase.IDLE);
            sb.append(",\"phase\":\"").append(phase.name().toLowerCase(Locale.ROOT)).append("\"");
            sb.append(",\"remainingSeconds\":").append(Math.max(0, remainingSeconds));
            sb.append(",\"focusMinutes\":").append(focusMinutes);
            sb.append(",\"breakMinutes\":").append(breakMinutes);
            sb.append(",\"playlistUrl\":").append(music.playlistUrl == null ? "null" : quote(music.playlistUrl));
            sb.append(",\"autoControl\":").append(music.isAutoControlEnabled());
            sb.append(",\"preferSpotifyApp\":").append(music.isPreferSpotifyAppEnabled());
            sb.append(",\"queue\":[");
            for (int i = 0; i < music.queue.size(); i++) {
                if (i > 0) sb.append(',');
                sb.append(quote(music.queue.get(i)));
            }
            sb.append(']');
            sb.append('}');
            return sb.toString();
        }

        private String quote(String s) { return '"' + s.replace("\\", "\\\\").replace("\"", "\\\"") + '"'; }
    }

    // ====== Music manager ======
    static class MusicManager {
        private String playlistUrl; // if set, prefer opening playlist at every break
        private final List<String> queue = new ArrayList<>();
        private volatile boolean autoControl = false;
        private volatile boolean preferSpotifyApp = false;
        private Robot robot;

        synchronized void setPlaylist(String url) { this.playlistUrl = url; }
        synchronized void addSong(String url) { this.queue.add(url); }
        synchronized void clearQueue() { this.queue.clear(); }

        synchronized void setAutoControl(boolean enable) { this.autoControl = enable; }
        synchronized boolean isAutoControlEnabled() { return this.autoControl; }

        synchronized void setPreferSpotifyApp(boolean enable) { this.preferSpotifyApp = enable; }
        synchronized boolean isPreferSpotifyAppEnabled() { return this.preferSpotifyApp; }

        synchronized void openForBreak() {
            String urlToOpen = playlistUrl;
            if (urlToOpen == null && !queue.isEmpty()) {
                urlToOpen = queue.remove(0);
            }
            if (urlToOpen != null) {
                try {
                    String toOpen = urlToOpen;
                    if (preferSpotifyApp) {
                        String uri = toSpotifyUri(toOpen);
                        if (uri != null) {
                            toOpen = uri; // use spotify: URI to target desktop app
                        }
                    }
                    log("Opening break music: " + toOpen + (preferSpotifyApp ? " (preferSpotifyApp)" : ""));
                    if (Desktop.isDesktopSupported()) {
                        Desktop.getDesktop().browse(URI.create(toOpen));
                    } else {
                        logErr("Desktop browse not supported on this platform", null);
                    }
                } catch (Exception e) {
                    logErr("Failed to open URL: " + urlToOpen, e);
                }
            } else {
                log("No playlist or queued song to open for break.");
            }
        }

        // Attempt to convert https://open.spotify.com/playlist/{id} or track/album/show into spotify:{type}:{id}
        private String toSpotifyUri(String url) {
            try {
                String u = url.trim();
                String lower = u.toLowerCase(Locale.ROOT);
                if (!lower.contains("open.spotify.com")) return null;
                // Remove query string
                int q = u.indexOf('?');
                if (q >= 0) u = u.substring(0, q);
                // Extract path after domain
                int idx = u.indexOf("open.spotify.com");
                String tail = u.substring(idx + "open.spotify.com".length());
                // Ensure leading slash removed
                while (tail.startsWith("/")) tail = tail.substring(1);
                String[] parts = tail.split("/");
                if (parts.length >= 2) {
                    String type = parts[0];
                    String id = parts[1];
                    if (!id.isEmpty()) {
                        return "spotify:" + type + ":" + id;
                    }
                }
            } catch (Exception ignored) {}
            return null;
        }

        void mediaPlayPauseIfEnabled() {
            if (!autoControl) return;
            // Windows virtual key code for Play/Pause: 0xB3
            pressMediaKey(0xB3);
        }
        void mediaPlayPauseBurstIfEnabled() {
            if (!autoControl) return;
            // Fire a small burst after a short delay to allow the player to be ready
            new Thread(() -> {
                try {
                    Thread.sleep(1500);
                    pressMediaKey(0xB3);
                    Thread.sleep(350);
                    pressMediaKey(0xB3);
                } catch (InterruptedException ignored) {}
            }, "media-burst").start();
        }
        void mediaStopIfEnabled() {
            if (!autoControl) return;
            // Try STOP first, then a Play/Pause toggle if STOP is ignored by the target
            pressMediaKey(0xB2); // STOP
            try { Thread.sleep(200); } catch (InterruptedException ignored) {}
            pressMediaKey(0xB3); // Play/Pause to ensure pause
        }

        private synchronized void pressMediaKey(int keyCode) {
            try {
                if (GraphicsEnvironment.isHeadless()) {
                    logErr("Headless environment; media keys unsupported", null);
                    return;
                }
                if (robot == null) {
                    robot = new Robot();
                }
                robot.keyPress(keyCode);
                robot.keyRelease(keyCode);
                log("Sent media key VK=0x" + Integer.toHexString(keyCode).toUpperCase() + (autoControl ? " (autoControl on)" : ""));
            } catch (Exception e) {
                logErr("Failed to send media key: 0x" + Integer.toHexString(keyCode).toUpperCase(), e);
            }
        }
    }

    // ====== Alarm (reused approach) ======
    static class Alarm {
        private static final float SAMPLE_RATE = 8000f;

        void play() {
            try {
                int[] freqs = {880, 660, 1100, 880, 660, 1100};
                for (int f : freqs) {
                    tone(f, 220, 0.8);
                    Thread.sleep(40);
                }
                tone(1000, 600, 0.9);
            } catch (Exception e) {
                try { Toolkit.getDefaultToolkit().beep(); } catch (Throwable ignored) {}
            }
        }
        private void tone(int hz, int msecs, double volume) throws LineUnavailableException {
            byte[] buf = new byte[1];
            AudioFormat af = new AudioFormat(SAMPLE_RATE, 8, 1, true, false);
            DataLine.Info info = new DataLine.Info(SourceDataLine.class, af);
            try (SourceDataLine sdl = (SourceDataLine) AudioSystem.getLine(info)) {
                sdl.open(af);
                sdl.start();
                int len = (int) (msecs * SAMPLE_RATE / 1000);
                for (int i = 0; i < len; i++) {
                    double angle = i / (SAMPLE_RATE / hz) * 2.0 * Math.PI;
                    double val = Math.sin(angle) >= 0 ? 1.0 : -1.0;
                    int sample = (int) (val * 127 * volume);
                    buf[0] = (byte) sample;
                    sdl.write(buf, 0, 1);
                }
                sdl.drain();
            }
        }
    }
}
