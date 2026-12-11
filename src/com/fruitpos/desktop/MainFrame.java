package com.fruitpos.desktop;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;

/**
 * Main executable entry point for Fruit Wholesale POS (Windows Desktop .jar — v1.1.2).
 */
public final class MainFrame extends JFrame {
    private final DataStore store;
    private final JTabbedPane tabs;
    private final DashboardPanel dashboardPanel;
    private final PosBillingPanel posPanel;
    private final VendorsPanel vendorsPanel;
    private final CustomersPanel customersPanel;
    private final ReportsPanel reportsPanel;
    private final SettingsPanel settingsPanel;

    private JLabel shopTitleLabel;
    private JLabel planBadgeLabel;
    private JButton langBtn;
    private JButton themeBtn;
    private javax.swing.Timer autoRefreshTimer;

    public MainFrame(DataStore store) {
        super(store.strings().appTitle() + " — v" + Models.APP_VERSION);
        this.store = store;
        setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
        setSize(1220, 780);
        setMinimumSize(new Dimension(980, 640));
        setLocationRelativeTo(null);
        setLayout(new BorderLayout());

        tabs = new JTabbedPane(JTabbedPane.TOP);
        tabs.setFont(UiTheme.uiFont(Font.BOLD, 14));

        dashboardPanel = new DashboardPanel(store, idx -> tabs.setSelectedIndex(idx));
        posPanel = new PosBillingPanel(store);
        vendorsPanel = new VendorsPanel(store, this::refreshAll);
        customersPanel = new CustomersPanel(store);
        reportsPanel = new ReportsPanel(store, this::refreshAll);
        settingsPanel = new SettingsPanel(store, this::refreshAll);

        add(buildHeaderBar(), BorderLayout.NORTH);

        tabs.addTab("Dashboard", dashboardPanel);
        tabs.addTab("POS Billing", posPanel);
        tabs.addTab("Vendors", vendorsPanel);
        tabs.addTab("Customers", customersPanel);
        tabs.addTab("Reports", reportsPanel);
        tabs.addTab("Settings", settingsPanel);
        add(tabs, BorderLayout.CENTER);

        store.addChangeListener(() -> SwingUtilities.invokeLater(this::refreshAll));
        refreshAll();
    }

    private JPanel buildHeaderBar() {
        JPanel bar = new JPanel(new BorderLayout(12, 0));
        bar.setBackground(UiTheme.PRIMARY);
        bar.setBorder(new EmptyBorder(10, 16, 10, 16));

        JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        left.setOpaque(false);
        shopTitleLabel = new JLabel();
        shopTitleLabel.setFont(UiTheme.uiFont(Font.BOLD, 18));
        shopTitleLabel.setForeground(Color.WHITE);
        planBadgeLabel = new JLabel();
        planBadgeLabel.setFont(UiTheme.uiFont(Font.BOLD, 12));
        planBadgeLabel.setForeground(new Color(0xFE, 0xF0, 0x8A));
        left.add(shopTitleLabel);
        left.add(planBadgeLabel);

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        right.setOpaque(false);

        JButton logsBtn = UiTheme.secondaryButton("Logs");
        logsBtn.addActionListener(e -> new LogsDialog(this, store).setVisible(true));

        themeBtn = UiTheme.secondaryButton("Dark");
        themeBtn.addActionListener(e -> {
            store.settings.darkMode = !store.settings.darkMode;
            store.updateSettings(store.settings);
        });

        langBtn = UiTheme.secondaryButton("සිං / EN");
        langBtn.addActionListener(e -> {
            store.settings.language = "si".equals(store.settings.language) ? "en" : "si";
            store.updateSettings(store.settings);
        });

        JButton lockBtn = UiTheme.secondaryButton("Lock");
        lockBtn.addActionListener(e -> {
            if (store.isFullAccess() && store.settings.appLockEnabled && !store.settings.appLockPin.isEmpty()) {
                promptPinUnlock();
            } else {
                JOptionPane.showMessageDialog(this, "Enable 4-Digit PIN App Lock in Settings first (Full Access).");
            }
        });

        right.add(logsBtn);
        right.add(lockBtn);
        right.add(themeBtn);
        right.add(langBtn);

        bar.add(left, BorderLayout.WEST);
        bar.add(right, BorderLayout.EAST);
        return bar;
    }

    private void refreshAll() {
        Strings s = store.strings();
        setTitle(store.settings.activeShopName() + " — " + s.appTitle() + " v" + Models.APP_VERSION);
        shopTitleLabel.setText(store.settings.activeShopName());
        planBadgeLabel.setText("  [" + (store.isFullAccess() ? s.fullAccess() : s.freeTier()) + " • v" + Models.APP_VERSION + "]");
        langBtn.setText("si".equals(store.settings.language) ? "EN" : "සිං");
        themeBtn.setText(store.settings.darkMode ? "Day" : "Night");

        tabs.setTitleAt(0, s.navDashboard());
        tabs.setTitleAt(1, s.navPos());
        tabs.setTitleAt(2, s.navVendors());
        tabs.setTitleAt(3, s.navCustomers());
        tabs.setTitleAt(4, (store.isFreeTier() ? "[Pro] " : "") + s.navReports());
        tabs.setTitleAt(5, s.navSettings());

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
        while (true) {
            JPasswordField pf = new JPasswordField();
            int ok = JOptionPane.showConfirmDialog(this, pf, "App Locked — Enter 4-Digit PIN",
                    JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
            if (ok != JOptionPane.OK_OPTION) {
                System.exit(0);
            }
            if (store.settings.appLockPin.equals(new String(pf.getPassword()).trim())) {
                return;
            }
            JOptionPane.showMessageDialog(this, "Incorrect PIN. Try again.", "Locked", JOptionPane.ERROR_MESSAGE);
        }
    }

    public static void main(String[] args) {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {}

        SwingUtilities.invokeLater(() -> {
            DataStore store = new DataStore(DataStore.defaultDataDir());
            MainFrame frame = new MainFrame(store);
            if (!store.isPhoneSignedIn()) {
                PhoneSignInDialog signIn = new PhoneSignInDialog(null, store, false);
                signIn.setVisible(true);
                if (!signIn.isCompleted()) System.exit(0);
                frame.refreshAll();
            }
            frame.setVisible(true);
            if (store.isFullAccess() && store.settings.appLockEnabled && !store.settings.appLockPin.isEmpty()) {
                frame.promptPinUnlock();
            }
        });
    }
}
