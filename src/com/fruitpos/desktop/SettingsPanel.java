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
 * Includes Company Logo picker (shown in the sidebar), Thermal Header Image picker,
 * live contrast label, Android-compatible Offline JSON Backup/Restore, and sticky Save footer.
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
        setBackground(UiTheme.bg(dark));

        JPanel content = new JPanel();
        content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
        content.setBackground(UiTheme.bg(dark));
        content.setBorder(new EmptyBorder(14, 18, 18, 18));

        // 1. Account & License Card
        JPanel licCard = UiTheme.accentCardPanel(dark, full ? UiTheme.PRIMARY : UiTheme.ACCENT_AMBER);
        licCard.setLayout(new BoxLayout(licCard, BoxLayout.Y_AXIS));
        licCard.setAlignmentX(Component.LEFT_ALIGNMENT);

        JPanel licTop = new JPanel(new BorderLayout(8, 0));
        licTop.setOpaque(false);
        licTop.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel licHdr = sectionHeader("Account & License", dark);
        JLabel planPill = full
                ? UiTheme.pillBadge("FULL ACCESS", dark ? new Color(0x1B, 0x3A, 0x29) : UiTheme.PRIMARY_SOFT, UiTheme.PRIMARY)
                : UiTheme.pillBadge("FREE TIER", new Color(0xFE, 0xF3, 0xC7), new Color(0x92, 0x40, 0x0E));
        licTop.add(licHdr, BorderLayout.WEST);
        licTop.add(planPill, BorderLayout.EAST);

        JLabel phoneInfo = styledLabel("Signed-in Phone: " + (cfg.signedInPhone.isEmpty() ? "-" : cfg.signedInPhone), dark);
        phoneInfo.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel idInfo = styledLabel("Device ID: " + store.deviceId + (store.license.expiryDate != null
                ? "   |   Valid until: " + store.license.expiryDate + " (" + store.license.daysRemaining + " days left)" : ""), dark);
        idInfo.setFont(UiTheme.monoFont(Font.BOLD, 12));
        idInfo.setAlignmentX(Component.LEFT_ALIGNMENT);

        JPanel licBtns = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        licBtns.setOpaque(false);
        licBtns.setAlignmentX(Component.LEFT_ALIGNMENT);
        JButton copyIdBtn = UiTheme.secondaryButton("Copy Device ID", dark);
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

        licCard.add(licTop);
        licCard.add(Box.createVerticalStrut(8));
        licCard.add(phoneInfo);
        licCard.add(Box.createVerticalStrut(4));
        licCard.add(idInfo);
        licCard.add(Box.createVerticalStrut(10));
        licCard.add(licBtns);
        content.add(licCard);
        content.add(Box.createVerticalStrut(12));

        // 2. Shop Profile & Branding (Single phone in Free Tier; Multiple phones in Full Access)
        JPanel shopCard = UiTheme.cardPanel(dark);
        shopCard.setLayout(new BorderLayout(0, 10));
        shopCard.setAlignmentX(Component.LEFT_ALIGNMENT);
        shopCard.add(sectionHeader("Shop Profile & Sidebar Logo", dark), BorderLayout.NORTH);

        JPanel shopGrid = new JPanel(new GridLayout(0, 2, 12, 8));
        shopGrid.setOpaque(false);

        JTextField shopSiF = new JTextField(cfg.shopNameSi);
        UiTheme.styleField(shopSiF, dark);
        JTextField shopEnF = new JTextField(cfg.shopNameEn);
        UiTheme.styleField(shopEnF, dark);
        JTextField addrF = new JTextField(cfg.address);
        UiTheme.styleField(addrF, dark);
        JTextField phonesF = new JTextField(full
                ? String.join(", ", cfg.phones)
                : (cfg.phones.isEmpty() ? "" : cfg.phones.get(0)));
        UiTheme.styleField(phonesF, dark);
        JTextField commF = new JTextField(String.format("%.1f", cfg.commissionPercent));
        UiTheme.styleField(commF, dark);
        JTextField logoPathF = new JTextField(cfg.companyLogoPath);
        UiTheme.styleField(logoPathF, dark);
        JButton browseLogoBtn = UiTheme.secondaryButton("Browse...", dark);
        browseLogoBtn.addActionListener(e -> {
            JFileChooser fc = new JFileChooser();
            if (fc.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
                logoPathF.setText(fc.getSelectedFile().getAbsolutePath());
            }
        });
        JPanel logoRow = new JPanel(new BorderLayout(6, 0));
        logoRow.setOpaque(false);
        logoRow.add(logoPathF, BorderLayout.CENTER);
        logoRow.add(browseLogoBtn, BorderLayout.EAST);

        JCheckBox showDetailsCb = new JCheckBox("Show Shop Details on Bill", cfg.showShopDetailsOnBill);
        showDetailsCb.setOpaque(false);
        showDetailsCb.setFont(UiTheme.uiFont(Font.BOLD, 13));
        showDetailsCb.setForeground(UiTheme.text(dark));

        shopGrid.add(styledLabel("Shop Name (Sinhala):", dark)); shopGrid.add(shopSiF);
        shopGrid.add(styledLabel("Shop Name (English):", dark)); shopGrid.add(shopEnF);
        shopGrid.add(styledLabel("Address:", dark)); shopGrid.add(addrF);
        shopGrid.add(styledLabel(full ? "Phone Numbers (comma-separated):" : "Phone Number (Free Tier: single only):", dark));
        shopGrid.add(phonesF);
        shopGrid.add(styledLabel("Commission Rate (%):", dark)); shopGrid.add(commF);
        shopGrid.add(styledLabel("Company Logo Image (Sidebar):", dark)); shopGrid.add(logoRow);
        shopGrid.add(new JLabel()); shopGrid.add(showDetailsCb);
        shopCard.add(shopGrid, BorderLayout.CENTER);
        content.add(shopCard);
        content.add(Box.createVerticalStrut(12));

        // 3. Full Access Settings: Receipt Footer, Bill Logo Size, Auto-Refresh, App Lock
        JTextField footerSiF = new JTextField(cfg.receiptFooterSi);
        UiTheme.styleField(footerSiF, dark);
        JTextField footerEnF = new JTextField(cfg.receiptFooterEn);
        UiTheme.styleField(footerEnF, dark);
        JComboBox<Integer> logoScaleCb = new JComboBox<>(new Integer[]{50, 75, 100});
        UiTheme.styleCombo(logoScaleCb, dark);
        logoScaleCb.setSelectedItem(cfg.thermalLogoScale);
        JComboBox<String> refreshCb = new JComboBox<>(new String[]{"Off (0s)", "15s", "30s", "60s", "300s"});
        UiTheme.styleCombo(refreshCb, dark);
        int[] refreshVals = {0, 15, 30, 60, 300};
        for (int i = 0; i < refreshVals.length; i++) if (refreshVals[i] == cfg.autoRefreshSeconds) refreshCb.setSelectedIndex(i);
        JCheckBox appLockCb = new JCheckBox("Enable 4-Digit PIN App Lock", cfg.appLockEnabled);
        appLockCb.setOpaque(false);
        appLockCb.setFont(UiTheme.uiFont(Font.BOLD, 13));
        appLockCb.setForeground(UiTheme.text(dark));
        JPasswordField pinF = new JPasswordField(cfg.appLockPin);
        UiTheme.styleField(pinF, dark);

        JPanel proCard = UiTheme.cardPanel(dark);
        proCard.setLayout(new BorderLayout(0, 10));
        proCard.setAlignmentX(Component.LEFT_ALIGNMENT);
        proCard.add(sectionHeader("Pro Features & Security", dark), BorderLayout.NORTH);

        JPanel proGrid = new JPanel(new GridLayout(0, 2, 12, 8));
        proGrid.setOpaque(false);
        if (!full) {
            proGrid.add(styledLabel("Auto-Refresh, Receipt Footer, Bill Logo Size & PIN App Lock:", dark));
            JButton unlockPro = UiTheme.accentButton("[Pro] Unlock Full Access", UiTheme.ACCENT_AMBER);
            unlockPro.addActionListener(e -> UiTheme.showFullAccessRequired(this, store, "Advanced Settings", onRefreshApp));
            proGrid.add(unlockPro);
        } else {
            proGrid.add(styledLabel("Receipt Footer (Sinhala):", dark)); proGrid.add(footerSiF);
            proGrid.add(styledLabel("Receipt Footer (English):", dark)); proGrid.add(footerEnF);
            proGrid.add(styledLabel("Bill Logo Size (%):", dark)); proGrid.add(logoScaleCb);
            proGrid.add(styledLabel("Auto-Refresh Interval:", dark)); proGrid.add(refreshCb);
            proGrid.add(appLockCb); proGrid.add(pinF);
        }
        proCard.add(proGrid, BorderLayout.CENTER);
        content.add(proCard);
        content.add(Box.createVerticalStrut(12));

        // 4. Thermal Printer Settings (USB RAW ESC/POS, Wi-Fi ESC/POS, or Windows GDI Printer)
        JPanel prCard = UiTheme.cardPanel(dark);
        prCard.setLayout(new BorderLayout(0, 10));
        prCard.setAlignmentX(Component.LEFT_ALIGNMENT);
        prCard.add(sectionHeader("Thermal Printer (USB / Wi-Fi / Windows) & Receipt Header", dark), BorderLayout.NORTH);

        JPanel prGrid = new JPanel(new GridLayout(0, 2, 12, 8));
        prGrid.setOpaque(false);

        JComboBox<String> prTypeCb = new JComboBox<>(new String[]{
                "USB Thermal Printer (RAW ESC/POS)",
                "Wi-Fi ESC/POS (TCP/IP)",
                "Windows System Printer (GDI)"
        });
        UiTheme.styleCombo(prTypeCb, dark);
        if ("usb".equals(cfg.printerType)) prTypeCb.setSelectedIndex(0);
        else if ("windows".equals(cfg.printerType)) prTypeCb.setSelectedIndex(2);
        else prTypeCb.setSelectedIndex(1);

        JComboBox<String> usbPrCb = new JComboBox<>();
        UiTheme.styleCombo(usbPrCb, dark);
        JComboBox<String> winPrCb = new JComboBox<>();
        UiTheme.styleCombo(winPrCb, dark);
        Runnable populatePrinters = () -> {
            Object curUsb = usbPrCb.getSelectedItem();
            Object curWin = winPrCb.getSelectedItem();
            usbPrCb.removeAllItems();
            winPrCb.removeAllItems();
            usbPrCb.addItem("");
            winPrCb.addItem("");
            for (String wp : ReceiptPrinter.listWindowsPrinters()) {
                usbPrCb.addItem(wp);
                winPrCb.addItem(wp);
            }
            usbPrCb.setSelectedItem(curUsb != null && !String.valueOf(curUsb).isEmpty() ? curUsb : cfg.usbPrinterName);
            winPrCb.setSelectedItem(curWin != null && !String.valueOf(curWin).isEmpty() ? curWin : cfg.windowsPrinterName);
        };
        populatePrinters.run();

        JButton refreshPrBtn = UiTheme.secondaryButton("Refresh", dark);
        refreshPrBtn.addActionListener(e -> populatePrinters.run());
        JPanel usbRow = new JPanel(new BorderLayout(6, 0));
        usbRow.setOpaque(false);
        usbRow.add(usbPrCb, BorderLayout.CENTER);
        usbRow.add(refreshPrBtn, BorderLayout.EAST);

        JTextField usbPortF = new JTextField(cfg.usbPortPath);
        UiTheme.styleField(usbPortF, dark);
        usbPortF.setToolTipText("Optional: e.g. COM3 or \\\\localhost\\POS80 (leave empty to use the selected USB printer queue above)");

        JTextField ipF = new JTextField(cfg.printerIp);
        UiTheme.styleField(ipF, dark);
        JTextField portF = new JTextField(String.valueOf(cfg.printerPort));
        UiTheme.styleField(portF, dark);
        JComboBox<String> paperCb = new JComboBox<>(new String[]{"80mm (576px)", "58mm (384px)"});
        UiTheme.styleCombo(paperCb, dark);
        paperCb.setSelectedIndex(cfg.paperWidthMm == 58 ? 1 : 0);

        JLabel contrastLbl = styledLabel("Print Contrast (" + cfg.printContrast + "%):", dark);
        JSlider contrastSl = new JSlider(0, 100, cfg.printContrast);
        contrastSl.setOpaque(false);
        contrastSl.addChangeListener(e -> contrastLbl.setText("Print Contrast (" + contrastSl.getValue() + "%):"));

        JTextField headerImgF = new JTextField(cfg.thermalHeaderPath);
        UiTheme.styleField(headerImgF, dark);
        JButton pickHeaderBtn = UiTheme.secondaryButton("Browse...", dark);
        pickHeaderBtn.addActionListener(e -> {
            JFileChooser fc = new JFileChooser();
            if (fc.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
                headerImgF.setText(fc.getSelectedFile().getAbsolutePath());
            }
        });
        JPanel headerRow = new JPanel(new BorderLayout(6, 0));
        headerRow.setOpaque(false);
        headerRow.add(headerImgF, BorderLayout.CENTER);
        headerRow.add(pickHeaderBtn, BorderLayout.EAST);

        JButton testPrintBtn = UiTheme.accentButton("Test Print Preview", UiTheme.ACCENT_TEAL);
        testPrintBtn.addActionListener(e -> ReceiptPrinter.showPreviewDialog(
                this, store, ReceiptPrinter.renderTestPrint(store.settings, s), "Test_Print"));

        prGrid.add(styledLabel("Printer Type:", dark)); prGrid.add(prTypeCb);
        prGrid.add(styledLabel("USB Thermal Printer (RAW ESC/POS):", dark)); prGrid.add(usbRow);
        prGrid.add(styledLabel("Direct USB / COM Port (Optional, e.g. COM3):", dark)); prGrid.add(usbPortF);
        prGrid.add(styledLabel("Wi-Fi Printer IP:", dark)); prGrid.add(ipF);
        prGrid.add(styledLabel("Wi-Fi Printer Port:", dark)); prGrid.add(portF);
        prGrid.add(styledLabel("Windows System Printer (GDI):", dark)); prGrid.add(winPrCb);
        prGrid.add(styledLabel("Paper Width:", dark)); prGrid.add(paperCb);
        prGrid.add(contrastLbl); prGrid.add(contrastSl);
        prGrid.add(styledLabel("Thermal Header Image Path:", dark)); prGrid.add(headerRow);
        prGrid.add(new JLabel()); prGrid.add(testPrintBtn);
        prCard.add(prGrid, BorderLayout.CENTER);
        content.add(prCard);
        content.add(Box.createVerticalStrut(12));

        // 5. Offline JSON Backup & Restore (Compatible with Android POS JSON!) + Logs
        JPanel bkCard = UiTheme.cardPanel(dark);
        bkCard.setLayout(new BorderLayout(0, 10));
        bkCard.setAlignmentX(Component.LEFT_ALIGNMENT);
        bkCard.add(sectionHeader("Offline JSON Backup (Android Compatible) & Diagnostics", dark), BorderLayout.NORTH);

        JPanel bkBtns = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 2));
        bkBtns.setOpaque(false);

        JButton exportJsonBtn = UiTheme.secondaryButton("Export Offline JSON Backup", dark);
        exportJsonBtn.addActionListener(e -> {
            JFileChooser fc = new JFileChooser();
            String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));
            fc.setSelectedFile(new File("fruit_pos_backup_" + stamp + ".json"));
            if (fc.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
                try {
                    store.exportBackupToFile(fc.getSelectedFile().toPath());
                    JOptionPane.showMessageDialog(this, "Backup saved:\n" + fc.getSelectedFile().getAbsolutePath());
                } catch (Exception ex) {
                    JOptionPane.showMessageDialog(this, ex.getMessage(), "Backup Error", JOptionPane.ERROR_MESSAGE);
                }
            }
        });

        JButton importJsonBtn = UiTheme.secondaryButton("Restore Offline JSON Backup", dark);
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

        JButton logsBtn = UiTheme.secondaryButton(s.navLogs() + " & Diagnostics", dark);
        logsBtn.addActionListener(e -> new LogsDialog(SwingUtilities.getWindowAncestor(this), store).setVisible(true));

        bkBtns.add(exportJsonBtn);
        bkBtns.add(importJsonBtn);
        bkBtns.add(logsBtn);
        bkCard.add(bkBtns, BorderLayout.CENTER);
        content.add(bkCard);

        JScrollPane sc = UiTheme.styledScroll(content, dark);
        sc.setBorder(null);
        add(sc, BorderLayout.CENTER);

        // Sticky Save Footer Bar
        JPanel footer = new JPanel(new BorderLayout(10, 0));
        footer.setBackground(UiTheme.card(dark));
        footer.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, UiTheme.border(dark)),
                new EmptyBorder(10, 18, 10, 18)));

        JLabel meta = new JLabel("Fruit Wholesale POS Desktop v" + Models.APP_VERSION + "  •  Data: " + store.dataDir);
        meta.setFont(UiTheme.uiFont(Font.PLAIN, 12));
        meta.setForeground(UiTheme.muted(dark));
        footer.add(meta, BorderLayout.WEST);

        JButton saveBtn = UiTheme.primaryButton(s.save() + " Settings");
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
            next.companyLogoPath = logoPathF.getText().trim();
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
            int pIdx = prTypeCb.getSelectedIndex();
            next.printerType = pIdx == 0 ? "usb" : (pIdx == 2 ? "windows" : "wifi");
            next.usbPrinterName = usbPrCb.getSelectedItem() == null ? "" : String.valueOf(usbPrCb.getSelectedItem());
            next.usbPortPath = usbPortF.getText().trim();
            next.printerIp = ipF.getText().trim();
            try { next.printerPort = Integer.parseInt(portF.getText().trim()); } catch (Exception ignored) {}
            next.windowsPrinterName = winPrCb.getSelectedItem() == null ? "" : String.valueOf(winPrCb.getSelectedItem());
            next.paperWidthMm = paperCb.getSelectedIndex() == 1 ? 58 : 80;
            next.printContrast = contrastSl.getValue();
            next.thermalHeaderPath = headerImgF.getText().trim();

            store.updateSettings(next);
            JOptionPane.showMessageDialog(this, "Settings saved!");
            onRefreshApp.run();
        });
        footer.add(saveBtn, BorderLayout.EAST);
        add(footer, BorderLayout.SOUTH);

        revalidate();
        repaint();
    }

    private static JLabel sectionHeader(String text, boolean dark) {
        JLabel l = new JLabel(text);
        l.setFont(UiTheme.uiFont(Font.BOLD, 15));
        l.setForeground(UiTheme.text(dark));
        return l;
    }

    private static JLabel styledLabel(String text, boolean dark) {
        JLabel l = new JLabel(text);
        l.setFont(UiTheme.uiFont(Font.PLAIN, 13));
        l.setForeground(UiTheme.text(dark));
        return l;
    }
}
