package com.fruitpos.desktop;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.io.*;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;

/**
 * Pure Java 17 GitHub Releases Auto-Updater & Installer for Fruit Wholesale POS (Windows .jar).
 * Checks `Kadiya99/Fruit-Wholesale-POS-Windows`, downloads the latest `.jar` with live progress,
 * and launches a clean Windows update script to install & restart automatically.
 */
public final class AppUpdateService {
    public static final String GITHUB_REPO = "Kadiya99/Fruit-Wholesale-POS-Windows";
    public static volatile ReleaseInfo latestAvailable = null;

    public static final class ReleaseInfo {
        public final String version;
        public final String tagName;
        public final String releaseNotes;
        public final String htmlUrl;
        public final String jarDownloadUrl;
        public final String jarFileName;
        public final long jarSizeBytes;

        public ReleaseInfo(String version, String tagName, String releaseNotes, String htmlUrl,
                           String jarDownloadUrl, String jarFileName, long jarSizeBytes) {
            this.version = version;
            this.tagName = tagName;
            this.releaseNotes = releaseNotes;
            this.htmlUrl = htmlUrl;
            this.jarDownloadUrl = jarDownloadUrl;
            this.jarFileName = jarFileName;
            this.jarSizeBytes = jarSizeBytes;
        }
    }

    private AppUpdateService() {}

    public static int compareVersions(String a, String b) {
        int[] pa = parseParts(a);
        int[] pb = parseParts(b);
        for (int i = 0; i < 4; i++) {
            if (pa[i] != pb[i]) return Integer.compare(pa[i], pb[i]);
        }
        return 0;
    }

    private static int[] parseParts(String raw) {
        int[] out = {0, 0, 0, 0};
        if (raw == null) return out;
        String clean = raw.trim().replaceFirst("^[vV]", "");
        int plus = clean.indexOf('+');
        if (plus >= 0) clean = clean.substring(0, plus);
        java.util.regex.Matcher pm = java.util.regex.Pattern
                .compile("(?i)[_-]?patch[_-]?(\\d+)$")
                .matcher(clean);
        if (pm.find()) {
            try { out[3] = Integer.parseInt(pm.group(1)); } catch (Exception ignored) {}
            clean = clean.substring(0, pm.start());
        }
        int cut = clean.indexOf('-');
        if (cut >= 0) clean = clean.substring(0, cut);
        cut = clean.indexOf('_');
        if (cut >= 0) clean = clean.substring(0, cut);
        String[] segs = clean.split("\\.");
        for (int i = 0; i < Math.min(3, segs.length); i++) {
            String digits = segs[i].replaceAll("\\D", "");
            if (!digits.isEmpty()) {
                try { out[i] = Integer.parseInt(digits); } catch (Exception ignored) {}
            }
        }
        return out;
    }

    public static boolean isTrustedDownloadUrl(String rawUrl) {
        if (rawUrl == null || rawUrl.trim().isEmpty()) return false;
        try {
            URI uri = URI.create(rawUrl.trim());
            if (!"https".equalsIgnoreCase(uri.getScheme())) return false;
            String host = uri.getHost();
            if (host == null) return false;
            String h = host.toLowerCase(Locale.ROOT);
            return h.equals("github.com")
                    || h.endsWith(".github.com")
                    || h.equals("githubusercontent.com")
                    || h.endsWith(".githubusercontent.com");
        } catch (Exception e) {
            return false;
        }
    }

    public static String sanitizeUpdateFileName(String rawName, String version) {
        String safeVer = (version == null ? "latest" : version).replaceAll("[^A-Za-z0-9._-]", "_");
        String fallback = "FruitWholesalePOS-v" + safeVer + ".jar";
        if (rawName == null || rawName.trim().isEmpty()) return fallback;
        String base = Paths.get(rawName.trim()).getFileName().toString();
        String cleaned = base.replaceAll("[^A-Za-z0-9._-]", "_");
        String low = cleaned.toLowerCase(Locale.ROOT);
        if (cleaned.isEmpty() || cleaned.contains("..") || (!low.endsWith(".exe") && !low.endsWith(".jar"))) {
            return fallback;
        }
        return cleaned;
    }

    private static boolean hasUnsafeBatchChars(String path) {
        if (path == null || path.isEmpty()) return true;
        return path.matches(".*[&|<>%^!\"';\\r\\n].*");
    }

    public static boolean isNewer(ReleaseInfo info) {
        return info != null && info.version != null && compareVersions(info.version, Models.APP_VERSION) > 0;
    }

    @SuppressWarnings("unchecked")
    public static ReleaseInfo checkLatestRelease() throws Exception {
        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
        HttpRequest req = HttpRequest.newBuilder(
                        URI.create("https://api.github.com/repos/" + GITHUB_REPO + "/releases?per_page=15"))
                .timeout(Duration.ofSeconds(10))
                .header("Accept", "application/vnd.github+json")
                .header("Cache-Control", "no-cache")
                .header("User-Agent", "FruitWholesalePOS-Windows/" + Models.APP_VERSION)
                .GET()
                .build();
        HttpResponse<String> res = client.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (res.statusCode() == 404) return null;
        if (res.statusCode() >= 400) {
            throw new IOException("GitHub API returned HTTP " + res.statusCode());
        }
        Object parsed = MiniJson.parse(res.body());
        java.util.List<Map<String, Object>> candidates = new ArrayList<>();
        if (parsed instanceof Collection<?>) {
            for (Object item : (Collection<?>) parsed) {
                if (item instanceof Map<?, ?>) {
                    Map<String, Object> m = (Map<String, Object>) item;
                    if (MiniJson.bool(m, "draft", false)) continue;
                    String tag = MiniJson.str(m, "tag_name", "").trim();
                    if (!tag.isEmpty()) candidates.add(m);
                }
            }
        } else if (parsed instanceof Map<?, ?>) {
            candidates.add((Map<String, Object>) parsed);
        }

        ReleaseInfo best = null;
        for (Map<String, Object> root : candidates) {
            ReleaseInfo info = parseReleaseMap(root);
            if (info == null) continue;
            if (best == null || compareVersions(info.version, best.version) > 0) {
                best = info;
            }
        }
        if (isNewer(best)) latestAvailable = best;
        return best;
    }

    @SuppressWarnings("unchecked")
    private static ReleaseInfo parseReleaseMap(Map<String, Object> root) {
        String tag = MiniJson.str(root, "tag_name", "").trim();
        if (tag.isEmpty()) return null;
        String ver = tag.replaceFirst("^[vV]", "");
        String notes = MiniJson.str(root, "body", "").trim();
        String htmlUrl = MiniJson.str(root, "html_url", "https://github.com/" + GITHUB_REPO + "/releases");

        String jarUrl = "";
        String jarName = "";
        long jarSize = 0L;
        Object assetsObj = root.get("assets");
        if (assetsObj instanceof Collection<?>) {
            for (Object a : (Collection<?>) assetsObj) {
                if (a instanceof Map<?, ?>) {
                    Map<String, Object> am = (Map<String, Object>) a;
                    String name = MiniJson.str(am, "name", "");
                    String low = name.toLowerCase();
                    if (low.endsWith(".exe") || low.endsWith(".jar")) {
                        jarUrl = MiniJson.str(am, "browser_download_url", "");
                        jarName = name;
                        Object sz = am.get("size");
                        if (sz instanceof Number) jarSize = ((Number) sz).longValue();
                        if (low.endsWith(".exe")) break; // prefer native .exe if available
                    }
                }
            }
        }
        return new ReleaseInfo(ver.isEmpty() ? tag : ver, tag, notes, htmlUrl, jarUrl, jarName, jarSize);
    }

    public static void showUpdateDialog(Window owner, DataStore store, ReleaseInfo preloaded) {
        boolean dark = store.settings.darkMode;
        JDialog dlg = new JDialog(owner, "Check for Updates — Fruit Wholesale POS", Dialog.ModalityType.APPLICATION_MODAL);
        dlg.setSize(520, 400);
        dlg.setLocationRelativeTo(owner);

        JPanel root = new JPanel(new BorderLayout(10, 10));
        root.setBackground(UiTheme.bg(dark));
        root.setBorder(new EmptyBorder(16, 18, 14, 18));

        JLabel titleLbl = new JLabel("Checking for updates...");
        titleLbl.setFont(UiTheme.uiFont(Font.BOLD, 17));
        titleLbl.setForeground(UiTheme.text(dark));

        JLabel curLbl = new JLabel("Current version: v" + Models.APP_VERSION);
        curLbl.setFont(UiTheme.uiFont(Font.PLAIN, 12));
        curLbl.setForeground(UiTheme.muted(dark));

        JPanel head = new JPanel();
        head.setOpaque(false);
        head.setLayout(new BoxLayout(head, BoxLayout.Y_AXIS));
        head.add(titleLbl);
        head.add(Box.createVerticalStrut(4));
        head.add(curLbl);
        root.add(head, BorderLayout.NORTH);

        JTextArea notesArea = new JTextArea("Contacting GitHub Releases...");
        notesArea.setEditable(false);
        notesArea.setLineWrap(true);
        notesArea.setWrapStyleWord(true);
        notesArea.setFont(UiTheme.uiFont(Font.PLAIN, 13));
        notesArea.setBackground(UiTheme.card(dark));
        notesArea.setForeground(UiTheme.text(dark));
        notesArea.setBorder(new EmptyBorder(10, 12, 10, 12));

        JProgressBar progress = new JProgressBar(0, 100);
        progress.setStringPainted(true);
        progress.setVisible(false);

        JPanel center = new JPanel(new BorderLayout(0, 10));
        center.setOpaque(false);
        center.add(UiTheme.styledScroll(notesArea, dark), BorderLayout.CENTER);
        center.add(progress, BorderLayout.SOUTH);
        root.add(center, BorderLayout.CENTER);

        JButton installBtn = UiTheme.primaryButton("Update & Install Now");
        installBtn.setVisible(false);
        JButton githubBtn = UiTheme.secondaryButton("Open GitHub Releases", dark);
        JButton closeBtn = UiTheme.secondaryButton("Close", dark);
        closeBtn.addActionListener(e -> dlg.dispose());

        JPanel foot = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        foot.setOpaque(false);
        foot.add(githubBtn);
        foot.add(installBtn);
        foot.add(closeBtn);
        root.add(foot, BorderLayout.SOUTH);
        dlg.setContentPane(root);

        final ReleaseInfo[] foundHolder = {preloaded};
        githubBtn.addActionListener(e -> {
            String url = (foundHolder[0] != null && foundHolder[0].htmlUrl != null && !foundHolder[0].htmlUrl.isEmpty())
                    ? foundHolder[0].htmlUrl
                    : ("https://github.com/" + GITHUB_REPO + "/releases");
            try {
                Desktop.getDesktop().browse(URI.create(url));
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(dlg, "Open in browser:\n" + url);
            }
        });

        Runnable renderRelease = () -> {
            ReleaseInfo info = foundHolder[0];
            if (isNewer(info)) {
                titleLbl.setText("Update Available: v" + info.version);
                titleLbl.setForeground(UiTheme.PRIMARY);
                notesArea.setText(info.releaseNotes.isEmpty()
                        ? ("A newer version (v" + info.version + ") is ready to download and install.")
                        : info.releaseNotes);
                notesArea.setCaretPosition(0);
                installBtn.setVisible(true);
            } else {
                titleLbl.setText("You're Up to Date!");
                titleLbl.setForeground(UiTheme.PRIMARY);
                notesArea.setText("You are already running the latest version (v" + Models.APP_VERSION + ").");
            }
        };

        installBtn.addActionListener(e -> {
            ReleaseInfo rel = foundHolder[0];
            if (rel == null) return;
            if (rel.jarDownloadUrl == null || rel.jarDownloadUrl.isEmpty()) {
                try { Desktop.getDesktop().browse(URI.create(rel.htmlUrl)); } catch (Exception ignored) {}
                return;
            }
            installBtn.setEnabled(false);
            closeBtn.setEnabled(false);
            progress.setVisible(true);
            progress.setValue(0);
            progress.setString("Downloading " + rel.jarFileName + "...");

            new SwingWorker<Path, Integer>() {
                @Override protected Path doInBackground() throws Exception {
                    if (!isTrustedDownloadUrl(rel.jarDownloadUrl)) {
                        throw new SecurityException("Refused untrusted update download URL.");
                    }
                    Path updatesDir = store.dataDir.resolve("updates").normalize();
                    Files.createDirectories(updatesDir);
                    String name = sanitizeUpdateFileName(rel.jarFileName, rel.version);
                    Path dest = updatesDir.resolve(name).normalize();
                    if (!dest.startsWith(updatesDir)) {
                        throw new SecurityException("Unsafe update destination path.");
                    }

                    HttpClient client = HttpClient.newBuilder()
                            .followRedirects(HttpClient.Redirect.ALWAYS)
                            .connectTimeout(Duration.ofSeconds(15))
                            .build();
                    HttpRequest req = HttpRequest.newBuilder(URI.create(rel.jarDownloadUrl))
                            .header("User-Agent", "FruitWholesalePOS-Windows/" + Models.APP_VERSION)
                            .GET()
                            .build();
                    HttpResponse<InputStream> res = client.send(req, HttpResponse.BodyHandlers.ofInputStream());
                    if (!isTrustedDownloadUrl(res.uri().toString())) {
                        throw new SecurityException("Redirected to untrusted download host: " + res.uri().getHost());
                    }
                    if (res.statusCode() >= 400) {
                        throw new IOException("Download failed (HTTP " + res.statusCode() + ")");
                    }
                    long total = res.headers().firstValueAsLong("Content-Length").orElse(rel.jarSizeBytes);
                    try (InputStream in = res.body(); OutputStream out = Files.newOutputStream(dest)) {
                        byte[] buf = new byte[8192];
                        long readTotal = 0;
                        int n;
                        while ((n = in.read(buf)) >= 0) {
                            out.write(buf, 0, n);
                            readTotal += n;
                            if (total > 0) {
                                publish((int) Math.min(100, (readTotal * 100) / total));
                            }
                        }
                    }
                    return dest;
                }

                @Override protected void process(java.util.List<Integer> chunks) {
                    int pct = chunks.get(chunks.size() - 1);
                    progress.setValue(pct);
                    progress.setString("Downloading... " + pct + "%");
                }

                @Override protected void done() {
                    closeBtn.setEnabled(true);
                    try {
                        Path downloadedJar = get();
                        progress.setValue(100);
                        progress.setString("Download complete!");
                        installAndRestart(dlg, downloadedJar);
                    } catch (Exception ex) {
                        installBtn.setEnabled(true);
                        Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
                        JOptionPane.showMessageDialog(dlg, "Update failed: " + cause.getMessage(),
                                "Error", JOptionPane.ERROR_MESSAGE);
                    }
                }
            }.execute();
        });

        if (preloaded != null) {
            renderRelease.run();
        } else {
            new SwingWorker<ReleaseInfo, Void>() {
                @Override protected ReleaseInfo doInBackground() throws Exception {
                    return checkLatestRelease();
                }
                @Override protected void done() {
                    try {
                        foundHolder[0] = get();
                        renderRelease.run();
                    } catch (Exception ex) {
                        Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
                        titleLbl.setText("Update Check Failed");
                        titleLbl.setForeground(UiTheme.ACCENT_RED);
                        notesArea.setText("Could not reach GitHub Releases:\n" + cause.getMessage());
                    }
                }
            }.execute();
        }

        dlg.setVisible(true);
    }

    private static void installAndRestart(JDialog dlg, Path downloadedFile) {
        try {
            if (downloadedFile.toString().toLowerCase().endsWith(".exe")) {
                JOptionPane.showMessageDialog(dlg,
                        "Launching the Fruit Wholesale POS Update Installer.\n"
                                + "Your shop data in %USERPROFILE%\\.fruit_wholesale_pos is preserved automatically.\n\n"
                                + "Note: If upgrading from v1.2.4 or earlier and Windows says the folder already exists,\n"
                                + "uninstall the old version once (your data stays safe) — from v1.2.5 onward updates replace automatically.",
                        "Updating Fruit Wholesale POS", JOptionPane.INFORMATION_MESSAGE);
                new ProcessBuilder(downloadedFile.toAbsolutePath().toString()).start();
                AppLogger.get().info("Updater", "Launching Windows EXE installer", downloadedFile.toString());
                System.exit(0);
                return;
            }
            Path running = Paths.get(AppUpdateService.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            if (Files.isRegularFile(running) && running.toString().toLowerCase().endsWith(".jar")) {
                Path targetDir = running.getParent().normalize();
                String safeJarName = sanitizeUpdateFileName(downloadedFile.getFileName().toString(), Models.APP_VERSION);
                Path finalJar = targetDir.resolve(safeJarName).normalize();
                if (!finalJar.startsWith(targetDir)) {
                    throw new SecurityException("Unsafe target JAR path.");
                }
                Path runBat = targetDir.resolve("Run-POS.bat").normalize();
                String dlPath = downloadedFile.toAbsolutePath().normalize().toString();
                String finalPath = finalJar.toAbsolutePath().normalize().toString();
                String runBatPath = runBat.toAbsolutePath().normalize().toString();
                if (hasUnsafeBatchChars(dlPath) || hasUnsafeBatchChars(finalPath) || hasUnsafeBatchChars(runBatPath)) {
                    throw new SecurityException("Installation folder contains characters unsafe for auto-restart script. Please copy the downloaded update manually.");
                }
                Path bat = Files.createTempFile("update_fruit_pos_", ".bat");
                String script = "@echo off\r\n"
                        + "timeout /t 2 /nobreak >nul\r\n"
                        + "copy /Y \"" + dlPath + "\" \"" + finalPath + "\" >nul\r\n"
                        + "if exist \"" + runBatPath + "\" (\r\n"
                        + "  > \"" + runBatPath + "\" echo @echo off\r\n"
                        + "  >> \"" + runBatPath + "\" echo start \"\" javaw -jar \"%%~dp0" + safeJarName + "\"\r\n"
                        + ")\r\n"
                        + "start \"\" javaw -Dfile.encoding=UTF-8 -jar \"" + finalPath + "\"\r\n"
                        + "del \"%~f0\"\r\n";
                Files.writeString(bat, script, StandardCharsets.UTF_8);
                new ProcessBuilder("cmd", "/c", "start", "", "/min", bat.toAbsolutePath().toString()).start();
                AppLogger.get().info("Updater", "Launching update installer", finalJar.toString());
                System.exit(0);
            } else {
                JOptionPane.showMessageDialog(dlg,
                        "Update downloaded to:\n" + downloadedFile.toAbsolutePath()
                                + "\n\nRun this file to use the new version.");
                Desktop.getDesktop().open(downloadedFile.getParent().toFile());
            }
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(dlg,
                    "Update downloaded to:\n" + downloadedFile.toAbsolutePath()
                            + "\n\nPlease launch it manually. (" + ex.getMessage() + ")");
        }
    }
}
