package com.fruitpos.desktop;

import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Modern Desktop Shell for Fruit Wholesale POS (Windows .jar — v1.1.2)
 * with left sidebar navigation, live clock, keyboard shortcuts (F1–F6, Ctrl+L),
 * Day/Night theme, bilingual Sinhala/English toggle, and PIN App Lock.
 */
public final class MainFrame extends JFrame {
    private static final DateTimeFormatter CLOCK_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd  HH:mm");
    private static final String[] CARD_KEYS = {"dashboard", "pos", "vendors", "customers", "reports", "settings"};

    private final DataStore store;
    private final CardLayout cardLayout = new CardLayout();
    private final JPanel cardHost = new JPanel(cardLayout);

    private final DashboardPanel dashboardPanel;
    private final PosBillingPanel posPanel;
    private final VendorsPanel vendorsPanel;
    private final CustomersPanel customersPanel;
    private final ReportsPanel reportsPanel;
    private final SettingsPanel settingsPanel;

    private int activeIndex = 0;
    private JPanel sidebar;
    private JPanel topBar;
    private JLabel logoLabel;
    private JLabel shopNameLabel;
    private JLabel planStatusLabel;
    private JLabel pageTitleLabel;
    private JLabel clockLabel;
    private final UiTheme.RoundedButton[] navButtons = new UiTheme.RoundedButton[6];
    private UiTheme.RoundedButton themeBtn;
    private UiTheme.RoundedButton langBtn;
    private UiTheme.RoundedButton lockBtn;
    private UiTheme.RoundedButton logsBtn;
    private UiTheme.RoundedButton updateBtn;
    private javax.swing.Timer autoRefreshTimer;

    public MainFrame(DataStore store) {
        super(store.strings().appTitle() + " — v" + Models.APP_VERSION);
        this.store = store;
        setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                confirmExit();
            }
        });
        setSize(1280, 800);
        setMinimumSize(new Dimension(1024, 660));
        setLocationRelativeTo(null);
        setLayout(new BorderLayout());
        try (java.io.InputStream is = MainFrame.class.getResourceAsStream("app_logo.png")) {
            if (is != null) {
                setIconImage(ImageIO.read(is));
            }
        } catch (Exception ignored) {}

        posPanel = new PosBillingPanel(store);
        dashboardPanel = new DashboardPanel(
                store,
                this::navigateTo,
                () -> {
                    navigateTo(1);
                    SwingUtilities.invokeLater(posPanel::openLaborPaymentDialog);
                },
                () -> {
                    navigateTo(1);
                    SwingUtilities.invokeLater(posPanel::openSettleCreditDialog);
                });
        vendorsPanel = new VendorsPanel(store, this::refreshAll);
        customersPanel = new CustomersPanel(store);
        reportsPanel = new ReportsPanel(store, this::refreshAll);
        settingsPanel = new SettingsPanel(store, this::refreshAll);

        cardHost.add(dashboardPanel, CARD_KEYS[0]);
        cardHost.add(posPanel, CARD_KEYS[1]);
        cardHost.add(vendorsPanel, CARD_KEYS[2]);
        cardHost.add(customersPanel, CARD_KEYS[3]);
        cardHost.add(reportsPanel, CARD_KEYS[4]);
        cardHost.add(settingsPanel, CARD_KEYS[5]);

        sidebar = buildSidebar();
        topBar = buildTopBar();

        JPanel rightShell = new JPanel(new BorderLayout());
        rightShell.add(topBar, BorderLayout.NORTH);
        rightShell.add(cardHost, BorderLayout.CENTER);

        add(sidebar, BorderLayout.WEST);
        add(rightShell, BorderLayout.CENTER);

        registerKeyboardShortcuts();

        // Live header clock timer (every 15 seconds)
        new javax.swing.Timer(15_000, e -> {
            if (clockLabel != null) clockLabel.setText(CLOCK_FMT.format(LocalDateTime.now()));
        }).start();

        store.addChangeListener(() -> SwingUtilities.invokeLater(this::refreshAll));
        refreshAll();
        scheduleStartupBackgroundChecks();
    }

    private void scheduleStartupBackgroundChecks() {
        Thread bg = new Thread(() -> {
            try {
                Thread.sleep(2000L);
                // 1. Quietly sync Firebase license status (auto-unlocks upgrades & enforces revocations)
                if (store.isPhoneSignedIn()) {
                    store.checkCloudLicenseSilently();
                }
                // 1b. Remind user if Full Access license expires within 3 days
                checkLicenseExpiryReminder();
                // 2. Quietly check GitHub Releases for a newer version
                AppUpdateService.ReleaseInfo rel = AppUpdateService.checkLatestRelease();
                if (AppUpdateService.isNewer(rel)) {
                    SwingUtilities.invokeLater(() -> {
                        if (isShowing()) {
                            AppUpdateService.showUpdateDialog(MainFrame.this, store, rel);
                        }
                    });
                }
            } catch (Exception ignored) {}
        }, "StartupCloudChecks");
        bg.setDaemon(true);
        bg.start();
    }

    private boolean licenseExpiryReminded = false;

    private void checkLicenseExpiryReminder() {
        if (licenseExpiryReminded) return;
        if (!store.isFullAccess()) return;
        long daysLeft = store.license.daysRemaining;
        if (daysLeft < 0 || daysLeft > 3) return;
        licenseExpiryReminded = true;
        String expText = store.license.expiryDate != null ? store.license.expiryDate.toString() : "";
        String msg = daysLeft == 0
                ? "Your Full Access license expires TODAY (" + expText + "). Please renew to avoid interruption."
                : "Your Full Access license expires in " + daysLeft + " day" + (daysLeft == 1 ? "" : "s")
                  + " (" + expText + "). Please renew soon.";
        AppLogger.get().warn("License", "License expiry reminder (" + daysLeft + "d left)", msg);
        AppLogger.notifyDesktop("License Expiring Soon", msg, true);
        SwingUtilities.invokeLater(() -> {
            if (isShowing()) {
                JOptionPane.showMessageDialog(
                        MainFrame.this,
                        msg,
                        "License Expiry Reminder",
                        JOptionPane.WARNING_MESSAGE);
            }
        });
    }

    private JPanel buildSidebar() {
        JPanel sb = new JPanel(new BorderLayout());
        sb.setPreferredSize(new Dimension(232, 0));
        sb.setBorder(new EmptyBorder(18, 14, 16, 14));

        // Brand Header
        JPanel brand = new JPanel();
        brand.setOpaque(false);
        brand.setLayout(new BoxLayout(brand, BoxLayout.Y_AXIS));

        logoLabel = new JLabel();
        logoLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        shopNameLabel = new JLabel();
        shopNameLabel.setFont(UiTheme.uiFont(Font.BOLD, 16));
        shopNameLabel.setForeground(Color.WHITE);
        shopNameLabel.setAlignmentX(Component.LEFT_ALIGNMENT);

        planStatusLabel = new JLabel();
        planStatusLabel.setFont(UiTheme.uiFont(Font.BOLD, 11));
        planStatusLabel.setForeground(new Color(0xFD, 0xE6, 0x8A));
        planStatusLabel.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        planStatusLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        planStatusLabel.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                new PhoneSignInDialog(MainFrame.this, store, true).setVisible(true);
                refreshAll();
            }
        });

        brand.add(logoLabel);
        brand.add(Box.createVerticalStrut(6));
        brand.add(shopNameLabel);
        brand.add(Box.createVerticalStrut(4));
        brand.add(planStatusLabel);
        brand.add(Box.createVerticalStrut(18));

        // Navigation Buttons
        JPanel navList = new JPanel();
        navList.setOpaque(false);
        navList.setLayout(new BoxLayout(navList, BoxLayout.Y_AXIS));

        for (int i = 0; i < 6; i++) {
            final int idx = i;
            UiTheme.RoundedButton btn = new UiTheme.RoundedButton(
                    "", new Color(0, 0, 0, 0), UiTheme.sidebarHover(false), Color.WHITE, null, -1);
            btn.setHorizontalAlignment(SwingConstants.LEFT);
            btn.setMaximumSize(new Dimension(Integer.MAX_VALUE, 42));
            btn.setAlignmentX(Component.LEFT_ALIGNMENT);
            btn.addActionListener(e -> navigateTo(idx));
            navButtons[i] = btn;
            navList.add(btn);
            navList.add(Box.createVerticalStrut(6));
        }

        // Bottom Footer (Check for Updates + Version + Shortcut Hint)
        JPanel foot = new JPanel();
        foot.setOpaque(false);
        foot.setLayout(new BoxLayout(foot, BoxLayout.Y_AXIS));

        updateBtn = new UiTheme.RoundedButton(
                "Check for Updates",
                UiTheme.sidebarHover(false),
                UiTheme.sidebarActive(false),
                Color.WHITE,
                null,
                -1);
        updateBtn.setFont(UiTheme.uiFont(Font.BOLD, 12));
        updateBtn.setMaximumSize(new Dimension(Integer.MAX_VALUE, 34));
        updateBtn.setAlignmentX(Component.LEFT_ALIGNMENT);
        updateBtn.addActionListener(e -> AppUpdateService.showUpdateDialog(MainFrame.this, store, null));

        JLabel ver = new JLabel("POS Desktop • v" + Models.APP_VERSION);
        ver.setFont(UiTheme.uiFont(Font.BOLD, 11));
        ver.setForeground(new Color(0xBB, 0xF7, 0xD0));
        ver.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel keys = new JLabel("Shortcuts: F1–F6, Ctrl+L");
        keys.setFont(UiTheme.uiFont(Font.PLAIN, 11));
        keys.setForeground(new Color(0x9C, 0xC9, 0xB1));
        keys.setAlignmentX(Component.LEFT_ALIGNMENT);
        foot.add(updateBtn);
        foot.add(Box.createVerticalStrut(10));
        foot.add(ver);
        foot.add(Box.createVerticalStrut(2));
        foot.add(keys);

        sb.add(brand, BorderLayout.NORTH);
        sb.add(navList, BorderLayout.CENTER);
        sb.add(foot, BorderLayout.SOUTH);
        return sb;
    }

    private JPanel buildTopBar() {
        JPanel bar = new JPanel(new BorderLayout(12, 0));
        bar.setBorder(new EmptyBorder(12, 18, 12, 18));

        JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        left.setOpaque(false);
        pageTitleLabel = new JLabel();
        pageTitleLabel.setFont(UiTheme.uiFont(Font.BOLD, 20));
        clockLabel = new JLabel(CLOCK_FMT.format(LocalDateTime.now()));
        clockLabel.setFont(UiTheme.monoFont(Font.PLAIN, 12));
        left.add(pageTitleLabel);
        left.add(Box.createHorizontalStrut(10));
        left.add(clockLabel);

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        right.setOpaque(false);

        logsBtn = (UiTheme.RoundedButton) UiTheme.secondaryButton("Logs");
        logsBtn.addActionListener(e -> new LogsDialog(this, store).setVisible(true));

        lockBtn = (UiTheme.RoundedButton) UiTheme.secondaryButton("Lock");
        lockBtn.addActionListener(e -> {
            if (store.isFullAccess() && store.settings.appLockEnabled && DataStore.isPinConfigured(store.settings.appLockPin)) {
                promptPinUnlock();
            } else {
                JOptionPane.showMessageDialog(this, "Enable 4-Digit PIN App Lock in Settings first (Full Access).");
            }
        });

        themeBtn = (UiTheme.RoundedButton) UiTheme.secondaryButton("Night");
        themeBtn.addActionListener(e -> {
            if (!store.isFullAccess()) {
                UiTheme.showFullAccessRequired(this, store, "Themes (Dark / AMOLED / Custom Colors)", this::refreshAll);
                return;
            }
            if (!store.settings.darkMode) {
                store.settings.darkMode = true;
                store.settings.amoledMode = false;
            } else if (!store.settings.amoledMode) {
                store.settings.darkMode = true;
                store.settings.amoledMode = true;
            } else {
                store.settings.darkMode = false;
                store.settings.amoledMode = false;
            }
            store.updateSettings(store.settings);
        });

        langBtn = (UiTheme.RoundedButton) UiTheme.secondaryButton("EN");
        langBtn.addActionListener(e -> {
            store.settings.language = "si".equals(store.settings.language) ? "en" : "si";
            store.updateSettings(store.settings);
        });

        right.add(logsBtn);
        right.add(lockBtn);
        right.add(themeBtn);
        right.add(langBtn);

        bar.add(left, BorderLayout.WEST);
        bar.add(right, BorderLayout.EAST);
        return bar;
    }

    private void registerKeyboardShortcuts() {
        JRootPane rp = getRootPane();
        int[] fKeys = {KeyEvent.VK_F1, KeyEvent.VK_F2, KeyEvent.VK_F3, KeyEvent.VK_F4, KeyEvent.VK_F5, KeyEvent.VK_F6};
        for (int i = 0; i < fKeys.length; i++) {
            final int idx = i;
            String act = "nav_" + i;
            rp.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(fKeys[i], 0), act);
            rp.getActionMap().put(act, new AbstractAction() {
                @Override public void actionPerformed(ActionEvent e) { navigateTo(idx); }
            });
        }
        rp.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
                .put(KeyStroke.getKeyStroke(KeyEvent.VK_L, InputEvent.CTRL_DOWN_MASK), "lock_app");
        rp.getActionMap().put("lock_app", new AbstractAction() {
            @Override public void actionPerformed(ActionEvent e) {
                if (store.isFullAccess() && store.settings.appLockEnabled && DataStore.isPinConfigured(store.settings.appLockPin)) {
                    promptPinUnlock();
                }
            }
        });
    }

    public void navigateTo(int idx) {
        if (idx < 0 || idx >= CARD_KEYS.length) return;
        activeIndex = idx;
        cardLayout.show(cardHost, CARD_KEYS[idx]);
        updateSidebarAndHeaderStyles();
    }

    private void updateSidebarAndHeaderStyles() {
        boolean dark = store.settings.darkMode;
        Strings s = store.strings();

        sidebar.setBackground(UiTheme.sidebarBg(dark));
        topBar.setBackground(UiTheme.card(dark));
        topBar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, UiTheme.border(dark)),
                new EmptyBorder(12, 18, 12, 18)));

        pageTitleLabel.setForeground(UiTheme.text(dark));
        clockLabel.setForeground(UiTheme.muted(dark));

        String[] labels = {
            "  F1   " + s.navDashboard(),
            "  F2   " + s.navPos(),
            "  F3   " + s.navVendors() + " & " + s.stocks(),
            "  F4   " + s.navCustomers(),
            "  F5   " + (store.isFreeTier() ? "[Pro] " : "") + s.navReports(),
            "  F6   " + s.navSettings()
        };
        String[] pageTitles = {
            s.navDashboard(), s.navPos(), s.navVendors() + " & " + s.stocks(),
            s.navCustomers(), s.navReports(), s.navSettings()
        };

        pageTitleLabel.setText(pageTitles[activeIndex]);
        for (int i = 0; i < navButtons.length; i++) {
            navButtons[i].setText(labels[i]);
            boolean active = (i == activeIndex);
            navButtons[i].setPalette(
                    active ? UiTheme.sidebarActive(dark) : new Color(0, 0, 0, 0),
                    active ? UiTheme.sidebarActive(dark) : UiTheme.sidebarHover(dark),
                    active ? Color.WHITE : new Color(0xDC, 0xED, 0xE3),
                    null
            );
        }

        Color secFill = UiTheme.secondaryFill(dark);
        Color secHov = UiTheme.secondaryHover(dark);
        Color secFg = UiTheme.text(dark);
        Color secBrd = UiTheme.border(dark);
        for (UiTheme.RoundedButton b : new UiTheme.RoundedButton[]{logsBtn, lockBtn, themeBtn, langBtn}) {
            b.setPalette(secFill, secHov, secFg, secBrd);
        }
        if (updateBtn != null) {
            updateBtn.setPalette(UiTheme.sidebarHover(dark), UiTheme.sidebarActive(dark), Color.WHITE, null);
        }
        sidebar.repaint();
        logsBtn.setText(s.navLogs());
        themeBtn.setText(!store.isFullAccess()
                ? "[Pro] Theme"
                : (!dark
                        ? s.t("රාත්‍රී (Dark)", "Dark Mode")
                        : (!store.settings.amoledMode ? "AMOLED" : s.t("දිවා (Day)", "Day Mode"))));
        langBtn.setText("si".equals(store.settings.language) ? "EN" : "සිංහල");
        lockBtn.setVisible(store.isFullAccess() && store.settings.appLockEnabled);
    }

    private void refreshAll() {
        Strings s = store.strings();
        setTitle(store.settings.activeShopName() + " — " + s.appTitle() + " v" + Models.APP_VERSION);
        shopNameLabel.setText(store.settings.activeShopName());
        planStatusLabel.setText(store.isFullAccess()
                ? "[PRO] " + s.fullAccess() + " (" + store.license.daysRemaining + "d left)"
                : s.freeTier() + " — Click to Upgrade");

        // Update shop logo thumbnail in sidebar (custom logo or bundled app_logo.png)
        logoLabel.setIcon(null);
        logoLabel.setText("FRUIT POS");
        logoLabel.setFont(UiTheme.uiFont(Font.BOLD, 12));
        logoLabel.setForeground(new Color(0x86, 0xEF, 0xAC));
        boolean loadedCustom = false;
        if (store.settings.companyLogoPath != null && !store.settings.companyLogoPath.trim().isEmpty()) {
            try {
                File f = new File(store.settings.companyLogoPath);
                if (f.exists()) {
                    BufferedImage raw = ImageIO.read(f);
                    if (raw != null) {
                        Image scaled = raw.getScaledInstance(48, 48, Image.SCALE_SMOOTH);
                        logoLabel.setIcon(new ImageIcon(scaled));
                        logoLabel.setText("");
                        loadedCustom = true;
                    }
                }
            } catch (Exception ignored) {}
        }
        if (!loadedCustom) {
            try (java.io.InputStream is = MainFrame.class.getResourceAsStream("app_logo.png")) {
                if (is != null) {
                    BufferedImage raw = ImageIO.read(is);
                    if (raw != null) {
                        Image scaled = raw.getScaledInstance(48, 48, Image.SCALE_SMOOTH);
                        logoLabel.setIcon(new ImageIcon(scaled));
                        logoLabel.setText("");
                    }
                }
            } catch (Exception ignored) {}
        }

        updateSidebarAndHeaderStyles();
        dashboardPanel.rebuild();
        posPanel.rebuild();
        vendorsPanel.rebuild();
        customersPanel.rebuild();
        reportsPanel.rebuild();
        settingsPanel.rebuild();
        configureAutoRefresh();
    }

    private void configureAutoRefresh() {
        if (autoRefreshTimer != null) {
            autoRefreshTimer.stop();
            autoRefreshTimer = null;
        }
        if (store.isFullAccess() && store.settings.autoRefreshSeconds > 0) {
            autoRefreshTimer = new javax.swing.Timer(store.settings.autoRefreshSeconds * 1000, e -> refreshAll());
            autoRefreshTimer.start();
        }
    }

    private void promptPinUnlock() {
        int failedAttempts = 0;
        long lockoutUntilMs = 0L;
        while (true) {
            long now = System.currentTimeMillis();
            if (now < lockoutUntilMs) {
                long secs = ((lockoutUntilMs - now) / 1000L) + 1L;
                JOptionPane.showMessageDialog(this,
                        "Too many incorrect PIN attempts. Please wait " + secs + " seconds.",
                        "Temporarily Locked", JOptionPane.WARNING_MESSAGE);
                try { Thread.sleep(1000L); } catch (InterruptedException ignored) {}
                continue;
            }
            JPasswordField pf = new JPasswordField();
            int ok = JOptionPane.showConfirmDialog(this, pf, "App Locked — Enter 4-Digit PIN",
                    JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
            if (ok != JOptionPane.OK_OPTION) System.exit(0);
            String entered = new String(pf.getPassword()).trim();
            if (store.verifyAppLockPin(entered)) return;
            failedAttempts++;
            if (failedAttempts >= 5) {
                lockoutUntilMs = System.currentTimeMillis() + 30_000L;
                failedAttempts = 0;
                JOptionPane.showMessageDialog(this,
                        "Too many wrong attempts. Locked for 30 seconds.",
                        "Locked", JOptionPane.ERROR_MESSAGE);
            } else {
                JOptionPane.showMessageDialog(this,
                        "Incorrect PIN (" + (5 - failedAttempts) + " attempts left).",
                        "Locked", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private void confirmExit() {
        Strings s = store.strings();
        Object[] options = {
            s.t("Backup කර පිටවන්න", "Backup & Exit"),
            s.t("පිටවන්න", "Exit"),
            s.cancel()
        };
        int choice = JOptionPane.showOptionDialog(
                this,
                s.t(
                    "පිටවීමට පෙර ඔබේ වෙළඳසැල් දත්ත Backup කිරීමට කැමතිද?",
                    "Would you like to back up your shop data before exiting?"
                ),
                s.t("ඇප් එකෙන් පිටවන්නද?", "Exit Fruit Wholesale POS?"),
                JOptionPane.YES_NO_CANCEL_OPTION,
                JOptionPane.QUESTION_MESSAGE,
                null,
                options,
                options[0]
        );
        if (choice == 0) {
            openBackupBeforeExitDialog();
        } else if (choice == 1) {
            dispose();
            System.exit(0);
        }
    }

    private void openBackupBeforeExitDialog() {
        Strings s = store.strings();
        boolean dark = store.settings.darkMode;
        JDialog dlg = new JDialog(this,
                s.t("පිටවීමට පෙර Backup කරන්න", "Backup Before Exit"),
                Dialog.ModalityType.APPLICATION_MODAL);
        dlg.setSize(480, 360);
        dlg.setLocationRelativeTo(this);

        JPanel root = new JPanel(new BorderLayout(10, 12));
        root.setBackground(UiTheme.bg(dark));
        root.setBorder(new EmptyBorder(16, 18, 14, 18));

        JPanel header = new JPanel();
        header.setOpaque(false);
        header.setLayout(new BoxLayout(header, BoxLayout.Y_AXIS));
        JLabel titleLbl = new JLabel(s.t("පිටවීමට පෙර Backup ක්‍රමය තෝරන්න", "Choose Backup Option Before Exiting"));
        titleLbl.setFont(UiTheme.uiFont(Font.BOLD, 16));
        titleLbl.setForeground(UiTheme.text(dark));
        JLabel statusLbl = new JLabel(s.t(
                "Google Drive, Local හෝ Firebase වෙත Backup කර පසුව පිටවන්න.",
                "Back up to Google Drive, Local PC, or Firebase Cloud, then exit safely."));
        statusLbl.setFont(UiTheme.uiFont(Font.PLAIN, 12));
        statusLbl.setForeground(UiTheme.muted(dark));
        header.add(titleLbl);
        header.add(Box.createVerticalStrut(4));
        header.add(statusLbl);
        root.add(header, BorderLayout.NORTH);

        JPanel btnGrid = new JPanel(new GridLayout(3, 1, 0, 10));
        btnGrid.setOpaque(false);

        JButton driveBtn = UiTheme.accentButton(
                s.t("Google Drive වෙත Backup (Backup to Drive)", "Backup to Drive"),
                UiTheme.ACCENT_BLUE);
        driveBtn.setFont(UiTheme.uiFont(Font.BOLD, 14));
        driveBtn.addActionListener(e -> {
            String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));
            String fileName = "fruit_pos_backup_" + stamp + ".json";
            // Auto-detect Google Drive for Desktop synced folder if available
            File[] driveCandidates = {
                new File("G:\\My Drive"),
                new File(System.getProperty("user.home"), "Google Drive"),
                new File(System.getProperty("user.home"), "My Drive")
            };
            File driveRoot = null;
            for (File c : driveCandidates) {
                if (c.exists() && c.isDirectory()) { driveRoot = c; break; }
            }
            try {
                if (driveRoot != null) {
                    File folder = new File(driveRoot, "Fruit Wholesale POS Backups");
                    if (!folder.exists()) folder.mkdirs();
                    File target = new File(folder, fileName);
                    store.exportBackupToFile(target.toPath());
                    statusLbl.setForeground(UiTheme.PRIMARY);
                    statusLbl.setText("Saved to Google Drive folder: " + target.getName());
                    JOptionPane.showMessageDialog(dlg,
                            s.t("Google Drive ෆෝල්ඩරයට Backup සුරකින ලදී:\n", "Backup saved to Google Drive folder:\n")
                                    + target.getAbsolutePath());
                } else {
                    File backupDir = store.dataDir.resolve("backups").toFile();
                    if (!backupDir.exists()) backupDir.mkdirs();
                    File target = new File(backupDir, fileName);
                    store.exportBackupToFile(target.toPath());
                    statusLbl.setForeground(UiTheme.PRIMARY);
                    statusLbl.setText("Backup exported: " + target.getName());
                    int openWeb = JOptionPane.showConfirmDialog(dlg,
                            s.t("Backup ගොනුව සාදන ලදී:\n", "Backup file created at:\n")
                                    + target.getAbsolutePath()
                                    + s.t("\n\nGoogle Drive වෙබ් අඩවිය සහ ගොනු ෆෝල්ඩරය විවෘත කරන්නද?",
                                          "\n\nOpen Google Drive in browser and open the backup folder to upload?"),
                            "Backup to Drive", JOptionPane.YES_NO_OPTION);
                    if (openWeb == JOptionPane.YES_OPTION && Desktop.isDesktopSupported()) {
                        Desktop.getDesktop().open(backupDir);
                        Desktop.getDesktop().browse(new java.net.URI("https://drive.google.com/drive/my-drive"));
                    }
                }
            } catch (Exception ex) {
                statusLbl.setForeground(UiTheme.ACCENT_RED);
                statusLbl.setText("Drive backup error: " + ex.getMessage());
                JOptionPane.showMessageDialog(dlg, "Backup to Drive failed: " + ex.getMessage(),
                        "Error", JOptionPane.ERROR_MESSAGE);
            }
        });

        JButton localBtn = UiTheme.primaryButton(
                s.t("පරිගණකයට Backup (Backup to Local)", "Backup to Local"));
        localBtn.setFont(UiTheme.uiFont(Font.BOLD, 14));
        localBtn.addActionListener(e -> {
            JFileChooser fc = new JFileChooser();
            String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));
            fc.setSelectedFile(new File("fruit_pos_backup_" + stamp + ".json"));
            if (fc.showSaveDialog(dlg) == JFileChooser.APPROVE_OPTION) {
                try {
                    store.exportBackupToFile(fc.getSelectedFile().toPath());
                    statusLbl.setForeground(UiTheme.PRIMARY);
                    statusLbl.setText("Local backup saved: " + fc.getSelectedFile().getName());
                    JOptionPane.showMessageDialog(dlg,
                            s.t("Backup සාර්ථකව සුරකින ලදී:\n", "Backup saved successfully:\n")
                                    + fc.getSelectedFile().getAbsolutePath());
                } catch (Exception ex) {
                    statusLbl.setForeground(UiTheme.ACCENT_RED);
                    statusLbl.setText("Local backup failed: " + ex.getMessage());
                    JOptionPane.showMessageDialog(dlg, "Local backup failed: " + ex.getMessage(),
                            "Error", JOptionPane.ERROR_MESSAGE);
                }
            }
        });

        JButton fbBtn = UiTheme.accentButton(
                (store.isFreeTier() ? "[Pro] " : "") + s.t("Firebase වෙත Sync (Sync Firebase)", "Sync Firebase"),
                UiTheme.ACCENT_INDIGO);
        fbBtn.setFont(UiTheme.uiFont(Font.BOLD, 14));
        fbBtn.addActionListener(e -> {
            if (store.isFreeTier()) {
                UiTheme.showFullAccessRequired(dlg, store, "Firebase Cloud Sync", this::refreshAll);
                return;
            }
            if (!store.firebase.isSignedIn()) {
                JOptionPane.showMessageDialog(dlg,
                        s.t("Firebase Sync සඳහා පළමුව Settings තුළින් Firebase වෙත Sign-In වන්න.",
                            "Please sign in to Firebase under Settings first to use Sync Firebase."));
                return;
            }
            fbBtn.setEnabled(false);
            statusLbl.setForeground(UiTheme.ACCENT_BLUE);
            statusLbl.setText(s.t("Firebase වෙත Sync වෙමින් පවතී...", "Syncing to Firebase Cloud..."));
            new SwingWorker<String, Void>() {
                @Override protected String doInBackground() throws Exception {
                    String ts = store.firebase.syncToFirebase(store);
                    if (store.settings.crossDeviceSyncEnabled) {
                        try { store.firebase.pushCrossDeviceSnapshot(store, store.settings.isMainDevice); } catch (Exception ignored) {}
                    }
                    return ts;
                }
                @Override protected void done() {
                    fbBtn.setEnabled(true);
                    try {
                        String ts = get();
                        statusLbl.setForeground(UiTheme.PRIMARY);
                        statusLbl.setText("Firebase synced: " + ts);
                        JOptionPane.showMessageDialog(dlg,
                                s.t("Firebase Sync සම්පූර්ණයි!\n", "Synced to Firebase successfully!\n") + ts);
                    } catch (Exception ex) {
                        Throwable c = ex.getCause() != null ? ex.getCause() : ex;
                        statusLbl.setForeground(UiTheme.ACCENT_RED);
                        statusLbl.setText("Firebase sync failed: " + c.getMessage());
                        JOptionPane.showMessageDialog(dlg, "Firebase sync failed: " + c.getMessage(),
                                "Error", JOptionPane.ERROR_MESSAGE);
                    }
                }
            }.execute();
        });

        btnGrid.add(driveBtn);
        btnGrid.add(localBtn);
        btnGrid.add(fbBtn);
        root.add(btnGrid, BorderLayout.CENTER);

        JPanel foot = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        foot.setOpaque(false);
        JButton cancelBtn = UiTheme.secondaryButton(s.cancel(), dark);
        cancelBtn.addActionListener(e -> dlg.dispose());
        JButton exitNowBtn = UiTheme.dangerButton(s.t("දැන් පිටවන්න", "Exit App Now"));
        exitNowBtn.addActionListener(e -> {
            dlg.dispose();
            dispose();
            System.exit(0);
        });
        foot.add(cancelBtn);
        foot.add(exitNowBtn);
        root.add(foot, BorderLayout.SOUTH);

        dlg.setContentPane(root);
        dlg.setVisible(true);
    }

    public static void main(String[] args) {
        System.setProperty("awt.useSystemAAFontSettings", "on");
        System.setProperty("swing.aatext", "true");
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {}

        SwingUtilities.invokeLater(() -> {
            DataStore store = new DataStore(DataStore.defaultDataDir());
            if (!store.settings.userAgreementAccepted) {
                UserAgreementDialog agreement = new UserAgreementDialog(null, store, false);
                agreement.setVisible(true);
                if (!agreement.isAccepted()) System.exit(0);
            }
            MainFrame frame = new MainFrame(store);
            if (!store.isPhoneSignedIn()) {
                PhoneSignInDialog signIn = new PhoneSignInDialog(null, store, false);
                signIn.setVisible(true);
                if (!signIn.isCompleted()) System.exit(0);
                frame.refreshAll();
            }
            frame.setVisible(true);
            if (store.isFullAccess() && store.settings.appLockEnabled && DataStore.isPinConfigured(store.settings.appLockPin)) {
                frame.promptPinUnlock();
            }
        });
    }
}
