package com.fruitpos.desktop;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.Image;
import java.awt.SystemTray;
import java.awt.TrayIcon;
import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Persistent rolling in-app diagnostic logger for Fruit Wholesale POS (Windows).
 */
public final class AppLogger {
    public enum Level { INFO, WARN, ERROR }

    public static final class Entry {
        public final LocalDateTime timestamp;
        public final Level level;
        public final String category;
        public final String message;
        public final String details;

        public Entry(LocalDateTime timestamp, Level level, String category, String message, String details) {
            this.timestamp = timestamp;
            this.level = level;
            this.category = category;
            this.message = message;
            this.details = details == null ? "" : details;
        }

        public String formatLine() {
            String base = "[" + TS_FMT.format(timestamp) + "] [" + level.name() + "] [" + category + "] " + message;
            return details.isEmpty() ? base : base + "\n  " + details;
        }
    }

    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final int MAX_ENTRIES = 500;
    private static final AppLogger INSTANCE = new AppLogger();

    private final List<Entry> entries = new ArrayList<>();
    private final List<Runnable> listeners = new ArrayList<>();
    private Path logFile;

    private AppLogger() {}

    public static AppLogger get() { return INSTANCE; }

    public synchronized void init(Path dataDir) {
        try {
            Path dir = dataDir.resolve("logs");
            Files.createDirectories(dir);
            logFile = dir.resolve("pos_windows_logs.jsonl");
            if (Files.exists(logFile)) {
                List<String> lines = Files.readAllLines(logFile, StandardCharsets.UTF_8);
                List<Entry> loaded = new ArrayList<>();
                for (String line : lines) {
                    if (line.trim().isEmpty()) continue;
                    try {
                        Map<String, Object> m = MiniJson.parseObject(line);
                        LocalDateTime ts = LocalDateTime.parse(MiniJson.str(m, "ts", LocalDateTime.now().toString()));
                        Level lv = Level.valueOf(MiniJson.str(m, "level", "INFO"));
                        loaded.add(new Entry(ts, lv, MiniJson.str(m, "cat", "System"),
                                MiniJson.str(m, "msg", ""), MiniJson.str(m, "details", "")));
                    } catch (Exception ignored) {}
                }
                Collections.reverse(loaded);
                entries.clear();
                for (int i = 0; i < Math.min(loaded.size(), MAX_ENTRIES); i++) {
                    entries.add(loaded.get(i));
                }
            }
        } catch (Exception ignored) {}
    }

    public synchronized void addListener(Runnable r) { listeners.add(r); }
    public synchronized void removeListener(Runnable r) { listeners.remove(r); }

    public void info(String category, String message) { add(Level.INFO, category, message, ""); }
    public void info(String category, String message, String details) { add(Level.INFO, category, message, details); }
    public void warn(String category, String message, String details) { add(Level.WARN, category, message, details); }
    public void error(String category, String message, Throwable t) {
        String det = t == null ? "" : (t.getClass().getSimpleName() + ": " + t.getMessage());
        add(Level.ERROR, category, message, det);
    }

    private void add(Level level, String category, String message, String details) {
        Entry e = new Entry(LocalDateTime.now(), level, category, message, details);
        List<Runnable> copy;
        synchronized (this) {
            entries.add(0, e);
            if (entries.size() > MAX_ENTRIES) {
                entries.subList(MAX_ENTRIES, entries.size()).clear();
            }
            if (logFile != null) {
                try {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("ts", e.timestamp.toString());
                    m.put("level", e.level.name());
                    m.put("cat", e.category);
                    m.put("msg", e.message);
                    if (!e.details.isEmpty()) m.put("details", e.details);
                    Files.writeString(logFile, MiniJson.stringify(m, false) + "\n",
                            StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
                } catch (Exception ignored) {}
            }
            copy = new ArrayList<>(listeners);
        }
        for (Runnable r : copy) {
            try { r.run(); } catch (Exception ignored) {}
        }
    }

    public synchronized List<Entry> filter(Level levelFilter, String query) {
        String q = query == null ? "" : query.trim().toLowerCase();
        List<Entry> out = new ArrayList<>();
        for (Entry e : entries) {
            if (levelFilter != null && e.level != levelFilter) continue;
            if (!q.isEmpty()) {
                boolean match = e.category.toLowerCase().contains(q)
                        || e.message.toLowerCase().contains(q)
                        || e.details.toLowerCase().contains(q);
                if (!match) continue;
            }
            out.add(e);
        }
        return out;
    }

    public synchronized String exportText(Level levelFilter, String query) {
        List<Entry> list = filter(levelFilter, query);
        if (list.isEmpty()) return "No logs recorded.";
        StringBuilder sb = new StringBuilder();
        for (Entry e : list) {
            if (sb.length() > 0) sb.append("\n\n");
            sb.append(e.formatLine());
        }
        return sb.toString();
    }

    public synchronized void clear() {
        entries.clear();
        if (logFile != null) {
            try { Files.writeString(logFile, "", StandardCharsets.UTF_8); } catch (Exception ignored) {}
        }
        for (Runnable r : new ArrayList<>(listeners)) {
            try { r.run(); } catch (Exception ignored) {}
        }
    }

    // -------------------- WINDOWS DESKTOP NOTIFICATIONS --------------------
    public static volatile boolean desktopNotificationsEnabled = true;
    private static TrayIcon sharedTrayIcon;
    private static boolean trayInitAttempted = false;

    /**
     * Shows a native Windows system-tray notification (gracefully no-ops in headless/test runs).
     */
    public static void notifyDesktop(String title, String body, boolean warning) {
        if (!desktopNotificationsEnabled || GraphicsEnvironment.isHeadless()) return;
        try {
            if (!SystemTray.isSupported()) return;
            synchronized (AppLogger.class) {
                if (!trayInitAttempted) {
                    trayInitAttempted = true;
                    Image img = null;
                    try (java.io.InputStream is = AppLogger.class.getResourceAsStream("app_logo.png")) {
                        if (is != null) img = ImageIO.read(is);
                    } catch (Exception ignored) {}
                    if (img == null) {
                        BufferedImage bi = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
                        Graphics2D g2 = bi.createGraphics();
                        g2.setColor(new Color(0x1B, 0x7F, 0x4B));
                        g2.fillOval(1, 1, 14, 14);
                        g2.dispose();
                        img = bi;
                    }
                    sharedTrayIcon = new TrayIcon(img, "Fruit Wholesale POS");
                    sharedTrayIcon.setImageAutoSize(true);
                    SystemTray.getSystemTray().add(sharedTrayIcon);
                }
                if (sharedTrayIcon != null) {
                    sharedTrayIcon.displayMessage(
                            title,
                            body,
                            warning ? TrayIcon.MessageType.WARNING : TrayIcon.MessageType.INFO);
                }
            }
        } catch (Throwable ignored) {}
    }
}
