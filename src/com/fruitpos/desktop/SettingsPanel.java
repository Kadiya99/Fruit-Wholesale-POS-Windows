package com.fruitpos.desktop;

import com.fruitpos.desktop.Models.*;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.datatransfer.StringSelection;
import java.io.File;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.List;

/**
 * Settings & Branding panel enforcing Free Tier vs Full Access rules identically to Android POS v1.1.2.
 */
public final class SettingsPanel extends JPanel {
    private final DataStore store;
    private final Runnable onRefreshApp;

    public SettingsPanel(DataStore store, Runnable onRefreshApp) {
        this.store = store;
        this.onRefreshApp = onRefreshApp;
        setLayout(new BorderLayout());
        rebuild();
    }

    public void rebuild() {
        removeAll();
        boolean dark = store.settings.darkMode;
        boolean full = store.isFullAccess();
        Strings s = store.strings();
        ShopSettings cfg = store.settings;

        JPanel content = new JPanel();
        content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
        content.setBackground(UiTheme.bg(dark));
        content.setBorder(new EmptyBorder(14, 18, 18, 18));

        // 1. Account & License Card
        JPanel licCard = UiTheme.cardPanel(dark);
        licCard.setLayout(new GridLayout(0, 1, 4, 6));
        licCard.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel licHdr = new JLabel("Account & License  [" + (full ? "FULL ACCESS" : "FREE TIER") + "]");
        licHdr.setFont(UiTheme.uiFont(Font.BOLD, 15));
        licHdr.setForeground(full ? UiTheme.PRIMARY : UiTheme.ACCENT_AMBER);
        licCard.add(licHdr);
        licCard.add(styledLabel("Signed-in Phone: " + cfg.signedInPhone, dark));
        licCard.add(styledLabel("Device ID: " + store.deviceId + (store.license.expiryDate != null
                ? "  |  Valid until: " + store.license.expiryDate + " (" + store.license.daysRemaining + " days left)" : ""), dark));
        JPanel licBtns = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        licBtns.setOpaque(false);
        JButton copyIdBtn = UiTheme.secondaryButton("Copy Device ID");
        copyIdBtn.addActionListener(e -> {
            Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(store.deviceId), null);
            JOptionPane.showMessageDialog(this, "Copied Device ID: " + store.deviceId);
        });
        JButton activateBtn = UiTheme.primaryButton("Activate / Update License Key");
        activateBtn.addActionListener(e -> {
            new PhoneSignInDialog(SwingUtilities.getWindowAncestor(this), store, true).setVisible(true);
            onRefreshApp.run();
        });
        licBtns.add(copyIdBtn);
        licBtns.add(activateBtn);
        licCard.add(licBtns);
        content.add(licCard);
        content.add(Box.createVerticalStrut(12));

        // 2. Shop Profile & Phones (Single phone in Free Tier; Multiple phones in Full Access)
        JPanel shopCard = UiTheme.cardPanel(dark);
        shopCard.setLayout(new GridLayout(0, 2, 10, 8));
        shopCard.setAlignmentX(Component.LEFT_ALIGNMENT);

        JTextField shopSiF = new JTextField(cfg.shopNameSi);
        JTextField shopEnF = new JTextField(cfg.shopNameEn);
        JTextField addrF = new JTextField(cfg.address);
        JTextField phonesF = new JTextField(full
                ? String.join(", ", cfg.phones)
                : (cfg.phones.isEmpty() ? "" : cfg.phones.get(0)));
        JTextField commF = new JTextField(String.format("%.1f", cfg.commissionPercent));
        JCheckBox showDetailsCb = new JCheckBox("Show Shop Details on Bill", cfg.showShopDetailsOnBill);
        showDetailsCb.setOpaque(false);
        showDetailsCb.setForeground(UiTheme.text(dark));

        shopCard.add(styledLabel("Shop Name (Sinhala):", dark)); shopCard.add(shopSiF);
        shopCard.add(styledLabel("Shop Name (English):", dark)); shopCard.add(shopEnF);
        shopCard.add(styledLabel("Address:", dark)); shopCard.add(addrF);
        shopCard.add(styledLabel(full ? "Phone Numbers (comma-separated):" : "Phone Number (Free Tier: single only):", dark));
        shopCard.add(phonesF);
        shopCard.add(styledLabel("Commission Rate (%):", dark)); shopCard.add(commF);
        shopCard.add(new JLabel()); shopCard.add(showDetailsCb);
        content.add(shopCard);
        content.add(Box.createVerticalStrut(12));

        // 3. Full Access Settings: Receipt Footer, Bill Logo Size, Auto-Refresh, App Lock
        JTextField footerSiF = new JTextField(cfg.receiptFooterSi);
        JTextField footerEnF = new JTextField(cfg.receiptFooterEn);
        JComboBox<Integer> logoScaleCb = new JComboBox<>(new Integer[]{50, 75, 100});
        logoScaleCb.setSelectedItem(cfg.thermalLogoScale);
        JComboBox<String> refreshCb = new JComboBox<>(new String[]{"Off (0s)", "15s", "30s", "60s", "300s"});
        int[] refreshVals = {0, 15, 30, 60, 300};
        for (int i = 0; i < refreshVals.length; i++) if (refreshVals[i] == cfg.autoRefreshSeconds) refreshCb.setSelectedIndex(i);
        JCheckBox appLockCb = new JCheckBox("Enable 4-Digit PIN App Lock", cfg.appLockEnabled);
        appLockCb.setOpaque(false);
        appLockCb.setForeground(UiTheme.text(dark));
        JPasswordField pinF = new JPasswordField(cfg.appLockPin);

        JPanel proCard = UiTheme.cardPanel(dark);
        proCard.setLayout(new GridLayout(0, 2, 10, 8));
        proCard.setAlignmentX(Component.LEFT_ALIGNMENT);
        if (!full) {
            proCard.add(styledLabel("Auto-Refresh, Receipt Footer, Bill Logo Size & PIN App Lock:", dark));
            JButton unlockPro = UiTheme.primaryButton("[Pro] Unlock Full Access");
            unlockPro.addActionListener(e -> UiTheme.showFullAccessRequired(this, store, "Advanced Settings", onRefreshApp));
            proCard.add(unlockPro);
        } else {
            proCard.add(styledLabel("Receipt Footer (Sinhala):", dark)); proCard.add(footerSiF);
            proCard.add(styledLabel("Receipt Footer (English):", dark)); proCard.add(footerEnF);
            proCard.add(styledLabel("Bill Logo Size (%):", dark)); proCard.add(logoScaleCb);
            proCard.add(styledLabel("Auto-Refresh Interval:", dark)); proCard.add(refreshCb);
            proCard.add(appLockCb); proCard.add(pinF);
        }
        content.add(proCard);
        content.add(Box.createVerticalStrut(12));

        // 4. Thermal Printer Settings (Wi-Fi ESC/POS or Windows System Printer)
        JPanel prCard = UiTheme.cardPanel(dark);
        prCard.setLayout(new GridLayout(0, 2, 10, 8));
        prCard.setAlignmentX(Component.LEFT_ALIGNMENT);

        JComboBox<String> prTypeCb = new JComboBox<>(new String[]{"Wi-Fi ESC/POS (TCP/IP)", "Windows System Printer"});
        prTypeCb.setSelectedIndex("windows".equals(cfg.printerType) ? 1 : 0);
        JTextField ipF = new JTextField(cfg.printerIp);
        JTextField portF = new JTextField(String.valueOf(cfg.printerPort));
        JComboBox<String> winPrCb = new JComboBox<>();
        winPrCb.addItem("");
        for (String wp : ReceiptPrinter.listWindowsPrinters()) winPrCb.addItem(wp);
        winPrCb.setSelectedItem(cfg.windowsPrinterName);
        JComboBox<String> paperCb = new JComboBox<>(new String[]{"80mm (576px)", "58mm (384px)"});
        paperCb.setSelectedIndex(cfg.paperWidthMm == 58 ? 1 : 0);
        JSlider contrastSl = new JSlider(0, 100, cfg.printContrast);
        JTextField headerImgF = new JTextField(cfg.thermalHeaderPath);
        JButton pickHeaderBtn = UiTheme.secondaryButton("Browse Thermal Header Image");
        pickHeaderBtn.addActionListener(e -> {
            JFileChooser fc = new JFileChooser();
            if (fc.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
                headerImgF.setText(fc.getSelectedFile().getAbsolutePath());
            }
        });

        prCard.add(styledLabel("Printer Type:", dark)); prCard.add(prTypeCb);
        prCard.add(styledLabel("Wi-Fi Printer IP:", dark)); prCard.add(ipF);
        prCard.add(styledLabel("Wi-Fi Printer Port:", dark)); prCard.add(portF);
        prCard.add(styledLabel("Windows Printer:", dark)); prCard.add(winPrCb);
        prCard.add(styledLabel("Paper Width:", dark)); prCard.add(paperCb);
        prCard.add(styledLabel("Print Contrast (" + cfg.printContrast + "%):", dark)); prCard.add(contrastSl);
        prCard.add(styledLabel("Thermal Header Image Path:", dark)); prCard.add(headerImgF);
        prCard.add(pickHeaderBtn);
        JButton testPrintBtn = UiTheme.secondaryButton("Test Print Preview");
        testPrintBtn.addActionListener(e -> ReceiptPrinter.showPreviewDialog(
                this, store, ReceiptPrinter.renderTestPrint(store.settings, s), "Test_Print"));
        prCard.add(testPrintBtn);
        content.add(prCard);
        content.add(Box.createVerticalStrut(12));

        // 5. Offline JSON Backup & Restore (Compatible with Android POS JSON!) + Logs
        JPanel bkCard = UiTheme.cardPanel(dark);
        bkCard.setLayout(new FlowLayout(FlowLayout.LEFT, 10, 6));
        bkCard.setAlignmentX(Component.LEFT_ALIGNMENT);

        JButton exportJsonBtn = UiTheme.secondaryButton("Export Offline JSON Backup");
        exportJsonBtn.addActionListener(e -> {
            JFileChooser fc = new JFileChooser();
            String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));
            fc.setSelectedFile(new File("fruit_pos_backup_" + stamp + ".json"));
            if (fc.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
                try {
                    store.exportBackupToFile(fc.getSelectedFile().toPath());
                    JOptionPane.showMessageDialog(this, "Backup saved: " + fc.getSelectedFile().getAbsolutePath());
                } catch (Exception ex) {
                    JOptionPane.showMessageDialog(this, ex.getMessage(), "Backup Error", JOptionPane.ERROR_MESSAGE);
                }
            }
        });

        JButton importJsonBtn = UiTheme.secondaryButton("Restore Offline JSON Backup");
        importJsonBtn.addActionListener(e -> {
            int ok = JOptionPane.showConfirmDialog(this,
                    "This replaces current local records with the selected POS JSON backup (compatible with Android backups). Continue?",
                    "Restore Backup", JOptionPane.YES_NO_OPTION);
            if (ok != JOptionPane.YES_OPTION) return;
            JFileChooser fc = new JFileChooser();
            if (fc.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
                try {
                    store.importBackupFromFile(fc.getSelectedFile().toPath());
                    JOptionPane.showMessageDialog(this, "Backup restored successfully!");
                    onRefreshApp.run();
                } catch (Exception ex) {
                    JOptionPane.showMessageDialog(this, ex.getMessage(), "Restore Error", JOptionPane.ERROR_MESSAGE);
                }
            }
        });

        JButton logsBtn = UiTheme.secondaryButton(s.navLogs() + " & Diagnostics");
        logsBtn.addActionListener(e -> new LogsDialog(SwingUtilities.getWindowAncestor(this), store).setVisible(true));

        bkCard.add(exportJsonBtn);
        bkCard.add(importJsonBtn);
        bkCard.add(logsBtn);
        content.add(bkCard);
        content.add(Box.createVerticalStrut(14));

        // Save Settings Button
        JButton saveBtn = UiTheme.primaryButton(s.save() + " Settings");
        saveBtn.setAlignmentX(Component.LEFT_ALIGNMENT);
        saveBtn.addActionListener(e -> {
            ShopSettings next = ShopSettings.fromMap(store.settings.toMap());
            next.shopNameSi = shopSiF.getText().trim();
            next.shopNameEn = shopEnF.getText().trim();
            next.address = addrF.getText().trim();
            List<String> ph = new ArrayList<>();
            for (String part : phonesF.getText().split(",")) {
                if (!part.trim().isEmpty()) ph.add(part.trim());
            }
            if (ph.isEmpty()) ph.add("077 123 4567");
            next.phones = full ? ph : new ArrayList<>(Collections.singletonList(ph.get(0)));
            try { next.commissionPercent = Math.max(0, Math.min(100, Double.parseDouble(commF.getText().trim()))); } catch (Exception ignored) {}
            next.showShopDetailsOnBill = showDetailsCb.isSelected();

            if (full) {
                next.receiptFooterSi = footerSiF.getText().trim();
                next.receiptFooterEn = footerEnF.getText().trim();
                next.thermalLogoScale = (Integer) logoScaleCb.getSelectedItem();
                next.autoRefreshSeconds = refreshVals[Math.max(0, refreshCb.getSelectedIndex())];
                next.appLockEnabled = appLockCb.isSelected();
                next.appLockPin = new String(pinF.getPassword()).trim();
                if (next.appLockEnabled && next.appLockPin.length() != 4) {
                    JOptionPane.showMessageDialog(this, "Enter a 4-digit PIN to enable App Lock.");
                    return;
                }
            }
            next.printerType = prTypeCb.getSelectedIndex() == 1 ? "windows" : "wifi";
            next.printerIp = ipF.getText().trim();
            try { next.printerPort = Integer.parseInt(portF.getText().trim()); } catch (Exception ignored) {}
            next.windowsPrinterName = String.valueOf(winPrCb.getSelectedItem());
            next.paperWidthMm = paperCb.getSelectedIndex() == 1 ? 58 : 80;
            next.printContrast = contrastSl.getValue();
            next.thermalHeaderPath = headerImgF.getText().trim();

            store.updateSettings(next);
            JOptionPane.showMessageDialog(this, "Settings saved!");
            onRefreshApp.run();
        });
        content.add(saveBtn);
        content.add(Box.createVerticalStrut(10));
        content.add(styledLabel("Fruit Wholesale POS (Windows Desktop .jar) • v" + Models.APP_VERSION
                + "  |  Data folder: " + store.dataDir, dark));

        add(new JScrollPane(content), BorderLayout.CENTER);
        revalidate();
        repaint();
    }

    private static JLabel styledLabel(String text, boolean dark) {
        JLabel l = new JLabel(text);
        l.setFont(UiTheme.uiFont(Font.PLAIN, 13));
        l.setForeground(UiTheme.text(dark));
        return l;
    }
}
