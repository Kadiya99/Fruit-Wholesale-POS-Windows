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

        // 1B. Themes (Day / Dark / AMOLED, Theme Colors & Button Shape — Full Access Only)
        JTextField themeHexF = new JTextField(cfg.themeColorHex, 8);
        UiTheme.styleField(themeHexF, dark);
        JComboBox<String> themeModeCb = new JComboBox<>(new String[]{
            "Day Mode (Light)", "Dark Mode", "AMOLED (Pure Black)"
        });
        UiTheme.styleCombo(themeModeCb, dark);
        themeModeCb.setSelectedIndex(!cfg.darkMode ? 0 : (cfg.amoledMode ? 2 : 1));
        int[] shapeRadii = {2, 10, 16, 24};
        JComboBox<String> btnShapeCb = new JComboBox<>(new String[]{
            "Square (2px)", "Soft (10px)", "Rounded (16px)", "Pill (24px)"
        });
        UiTheme.styleCombo(btnShapeCb, dark);
        int shapeIdx = 1;
        for (int i = 0; i < shapeRadii.length; i++) {
            if (shapeRadii[i] == cfg.buttonRadius) shapeIdx = i;
        }
        btnShapeCb.setSelectedIndex(shapeIdx);

        JPanel themeCard = UiTheme.accentCardPanel(dark, full ? UiTheme.PRIMARY : UiTheme.ACCENT_AMBER);
        themeCard.setLayout(new BoxLayout(themeCard, BoxLayout.Y_AXIS));
        themeCard.setAlignmentX(Component.LEFT_ALIGNMENT);

        if (!full) {
            JPanel lockThemeRow = new JPanel(new BorderLayout(10, 0));
            lockThemeRow.setOpaque(false);
            lockThemeRow.setAlignmentX(Component.LEFT_ALIGNMENT);
            lockThemeRow.add(sectionHeader("Themes (Dark / AMOLED / Custom Colors / Button Shape)", dark), BorderLayout.WEST);
            JButton unlockTh = UiTheme.accentButton("[Pro] Unlock Full Access", UiTheme.ACCENT_AMBER);
            unlockTh.addActionListener(e -> UiTheme.showFullAccessRequired(this, store, "Custom Themes & AMOLED Mode", onRefreshApp));
            lockThemeRow.add(unlockTh, BorderLayout.EAST);
            themeCard.add(lockThemeRow);
        } else {
            JLabel themeHdr = sectionHeader(s.t("තේමා වර්ණ, AMOLED සහ බොත්තම් හැඩය",
                    "Themes — Day / Dark / AMOLED, Colors & Button Shape"), dark);
            themeHdr.setAlignmentX(Component.LEFT_ALIGNMENT);
            themeCard.add(themeHdr);
            themeCard.add(Box.createVerticalStrut(8));

            String[][] colorPresets = {
                {"#167A48", "Green"}, {"#0D6EFD", "Blue"}, {"#0F766E", "Teal"}, {"#6D28D9", "Purple"},
                {"#C2410C", "Orange"}, {"#BE123C", "Crimson"}, {"#B45309", "Amber"}, {"#334155", "Slate"}
            };
            JPanel swatchRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
            swatchRow.setOpaque(false);
            swatchRow.setAlignmentX(Component.LEFT_ALIGNMENT);
            swatchRow.add(styledLabel("Theme Color:", dark));
            for (String[] preset : colorPresets) {
                Color c = UiTheme.parseHexColor(preset[0], UiTheme.PRIMARY);
                boolean active = preset[0].equalsIgnoreCase(cfg.themeColorHex);
                JButton sw = new UiTheme.RoundedButton(
                        active ? "[ON] " + preset[1] : preset[1], c, c.darker(), Color.WHITE,
                        active ? UiTheme.text(dark) : null, -1);
                sw.setFont(UiTheme.uiFont(Font.BOLD, 11));
                sw.setBorder(new EmptyBorder(5, 10, 5, 10));
                sw.addActionListener(e -> {
                    ShopSettings next = ShopSettings.fromMap(store.settings.toMap());
                    next.themeColorHex = preset[0];
                    store.updateSettings(next);
                    onRefreshApp.run();
                });
                swatchRow.add(sw);
            }
            JButton customColorBtn = UiTheme.secondaryButton("Custom Color...", dark);
            customColorBtn.addActionListener(e -> {
                Color chosen = JColorChooser.showDialog(this, "Choose Theme Color",
                        UiTheme.parseHexColor(store.settings.themeColorHex, UiTheme.PRIMARY));
                if (chosen != null) {
                    String hex = UiTheme.toHexColor(chosen);
                    themeHexF.setText(hex);
                    ShopSettings next = ShopSettings.fromMap(store.settings.toMap());
                    next.themeColorHex = hex;
                    store.updateSettings(next);
                    onRefreshApp.run();
                }
            });
            swatchRow.add(customColorBtn);
            themeCard.add(swatchRow);
            themeCard.add(Box.createVerticalStrut(8));

            themeModeCb.addActionListener(e -> {
                int idx = themeModeCb.getSelectedIndex();
                boolean nextDark = idx != 0;
                boolean nextAmoled = idx == 2;
                if (nextDark != store.settings.darkMode || nextAmoled != store.settings.amoledMode) {
                    ShopSettings next = ShopSettings.fromMap(store.settings.toMap());
                    next.darkMode = nextDark;
                    next.amoledMode = nextAmoled;
                    store.updateSettings(next);
                    onRefreshApp.run();
                }
            });
            btnShapeCb.addActionListener(e -> {
                int chosenRadius = shapeRadii[Math.max(0, btnShapeCb.getSelectedIndex())];
                if (chosenRadius != store.settings.buttonRadius) {
                    ShopSettings next = ShopSettings.fromMap(store.settings.toMap());
                    next.buttonRadius = chosenRadius;
                    store.updateSettings(next);
                    onRefreshApp.run();
                }
            });

            JPanel themeGrid = new JPanel(new GridLayout(0, 2, 12, 8));
            themeGrid.setOpaque(false);
            themeGrid.setAlignmentX(Component.LEFT_ALIGNMENT);
            themeGrid.add(styledLabel("Theme Mode:", dark)); themeGrid.add(themeModeCb);
            themeGrid.add(styledLabel("Button Shape:", dark)); themeGrid.add(btnShapeCb);
            themeCard.add(themeGrid);
        }
        content.add(themeCard);
        content.add(Box.createVerticalStrut(12));

        // 1C. Dashboard Layout — Recent Bills Limit & Quick Actions Edit Mode
        JPanel dashCfgCard = UiTheme.cardPanel(dark);
        dashCfgCard.setLayout(new BoxLayout(dashCfgCard, BoxLayout.Y_AXIS));
        dashCfgCard.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel dashHdr = sectionHeader("Dashboard — Recent Bills & Quick Actions Edit Mode", dark);
        dashHdr.setAlignmentX(Component.LEFT_ALIGNMENT);
        dashCfgCard.add(dashHdr);
        dashCfgCard.add(Box.createVerticalStrut(8));

        int[] recentOpts = {5, 10, 20, 0};
        JComboBox<String> recentLimitCb = new JComboBox<>(new String[]{
            "5 bills (Default)", "10 bills", "20 bills", "Today's Full Bills (All today)"
        });
        UiTheme.styleCombo(recentLimitCb, dark);
        int recentIdx = 0;
        for (int i = 0; i < recentOpts.length; i++) {
            if (recentOpts[i] == cfg.recentBillsLimit) recentIdx = i;
        }
        recentLimitCb.setSelectedIndex(recentIdx);
        recentLimitCb.addActionListener(e -> {
            int chosenLimit = recentOpts[Math.max(0, recentLimitCb.getSelectedIndex())];
            if (chosenLimit != store.settings.recentBillsLimit) {
                ShopSettings next = ShopSettings.fromMap(store.settings.toMap());
                next.recentBillsLimit = chosenLimit;
                store.updateSettings(next);
                onRefreshApp.run();
            }
        });
        JPanel recRow = new JPanel(new GridLayout(0, 2, 12, 8));
        recRow.setOpaque(false);
        recRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        recRow.add(styledLabel("Recent Bills Displayed (Dashboard):", dark));
        recRow.add(recentLimitCb);
        dashCfgCard.add(recRow);
        dashCfgCard.add(Box.createVerticalStrut(8));

        JLabel qaLbl = styledLabel("Quick Action Buttons on Dashboard (Check to show):", dark);
        qaLbl.setAlignmentX(Component.LEFT_ALIGNMENT);
        dashCfgCard.add(qaLbl);
        dashCfgCard.add(Box.createVerticalStrut(4));

        String[][] qaItems = {
            {"new_sale", s.newSale()},
            {"non_stock_bill", s.t("තොග රහිත බිල", "Non-Stock Bill")},
            {"stock_in", s.stockIn()},
            {"settle_credit", s.settleCredit()},
            {"other_payments", s.laborPayment()},
            {"vendor_settlement", s.vendorSettlement()},
            {"return_item", s.returnItem()},
            {"add_vendor", s.t("වෙන්ඩර් එක් කරන්න", "Add Vendor")},
            {"add_customer", s.t("ගැනුම්කරු එක් කරන්න", "Add Customer")},
            {"reports", s.navReports()},
            {"settings", s.navSettings()},
            {"sync_now", s.t("දැන් Sync", "Sync Now")}
        };
        JPanel qaChecksPanel = new JPanel(new GridLayout(0, 3, 10, 4));
        qaChecksPanel.setOpaque(false);
        qaChecksPanel.setAlignmentX(Component.LEFT_ALIGNMENT);
        for (String[] item : qaItems) {
            final String key = item[0];
            JCheckBox cb = new JCheckBox(item[1], cfg.quickActions.contains(key));
            cb.setOpaque(false);
            cb.setFont(UiTheme.uiFont(Font.BOLD, 12));
            cb.setForeground(UiTheme.text(dark));
            cb.addActionListener(e -> {
                ShopSettings next = ShopSettings.fromMap(store.settings.toMap());
                if (cb.isSelected()) {
                    if (!next.quickActions.contains(key)) next.quickActions.add(key);
                } else {
                    next.quickActions.remove(key);
                }
                store.updateSettings(next);
                onRefreshApp.run();
            });
            qaChecksPanel.add(cb);
        }
        dashCfgCard.add(qaChecksPanel);
        content.add(dashCfgCard);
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

        // 3. Full Access Settings: Receipt Footer, App Branding Footer, Bank Details, Bill Logo Size, Auto-Refresh, App Lock
        JTextField footerSiF = new JTextField(cfg.receiptFooterSi);
        UiTheme.styleField(footerSiF, dark);
        JTextField footerEnF = new JTextField(cfg.receiptFooterEn);
        UiTheme.styleField(footerEnF, dark);
        JCheckBox brandingFooterCb = new JCheckBox(
                "Show App Branding Footer (Fruit Wholesale POS by Harshana / +94750750651)",
                cfg.showBrandingFooter);
        brandingFooterCb.setOpaque(false);
        brandingFooterCb.setFont(UiTheme.uiFont(Font.BOLD, 12));
        brandingFooterCb.setForeground(UiTheme.text(dark));

        JTextField bankNameF = new JTextField(cfg.bankName);
        UiTheme.styleField(bankNameF, dark);
        JTextField bankAccNameF = new JTextField(cfg.bankAccountName);
        UiTheme.styleField(bankAccNameF, dark);
        JTextField bankAccNumF = new JTextField(cfg.bankAccountNumber);
        UiTheme.styleField(bankAccNumF, dark);
        JTextField bankBranchF = new JTextField(cfg.bankBranch);
        UiTheme.styleField(bankBranchF, dark);
        JCheckBox showBankOnBillCb = new JCheckBox("Always Print Bank Details on All Bills (Auto-printed on Bank bills)", cfg.showBankDetailsOnBill);
        showBankOnBillCb.setOpaque(false);
        showBankOnBillCb.setFont(UiTheme.uiFont(Font.BOLD, 12));
        showBankOnBillCb.setForeground(UiTheme.text(dark));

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
        JPasswordField pinF = new JPasswordField("");
        pinF.setToolTipText(DataStore.isPinConfigured(cfg.appLockPin)
                ? "PIN is already set. Leave blank to keep existing PIN, or enter 4 digits to change."
                : "Enter a 4-digit numeric PIN");
        UiTheme.styleField(pinF, dark);

        JPanel proCard = UiTheme.cardPanel(dark);
        proCard.setLayout(new BorderLayout(0, 10));
        proCard.setAlignmentX(Component.LEFT_ALIGNMENT);
        proCard.add(sectionHeader("Pro Features, Receipt Footer, Bank Details & Security", dark), BorderLayout.NORTH);

        JPanel proGrid = new JPanel(new GridLayout(0, 2, 12, 8));
        proGrid.setOpaque(false);
        if (!full) {
            proGrid.add(styledLabel("Custom Footer, Bank Details, Bill Logo Size, Auto-Refresh & PIN Lock:", dark));
            JButton unlockPro = UiTheme.accentButton("[Pro] Unlock Full Access", UiTheme.ACCENT_AMBER);
            unlockPro.addActionListener(e -> UiTheme.showFullAccessRequired(this, store, "Pro Settings (Footer, Bank Details, Security)", onRefreshApp));
            proGrid.add(unlockPro);
        } else {
            proGrid.add(styledLabel("Receipt Footer (Sinhala):", dark)); proGrid.add(footerSiF);
            proGrid.add(styledLabel("Receipt Footer (English):", dark)); proGrid.add(footerEnF);
            proGrid.add(styledLabel("App Branding Footer:", dark)); proGrid.add(brandingFooterCb);
            proGrid.add(styledLabel("Bank Name:", dark)); proGrid.add(bankNameF);
            proGrid.add(styledLabel("Bank Account Holder Name:", dark)); proGrid.add(bankAccNameF);
            proGrid.add(styledLabel("Bank Account Number:", dark)); proGrid.add(bankAccNumF);
            proGrid.add(styledLabel("Bank Branch:", dark)); proGrid.add(bankBranchF);
            proGrid.add(styledLabel("Bank Details on Bills:", dark)); proGrid.add(showBankOnBillCb);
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

        JTextField headerImgF = new JTextField(full ? cfg.thermalHeaderPath : "");
        UiTheme.styleField(headerImgF, dark);
        headerImgF.setEnabled(full);
        if (!full) {
            headerImgF.setToolTipText("Thermal Print Header Image requires Full Access (Company Logo is used for shared bills).");
        }
        JButton pickHeaderBtn = UiTheme.secondaryButton(full ? "Browse..." : "Browse... [Pro]", dark);
        pickHeaderBtn.addActionListener(e -> {
            if (!full) {
                UiTheme.showFullAccessRequired(this, store, "Thermal Print Header Image", onRefreshApp);
                return;
            }
            JFileChooser fc = new JFileChooser();
            if (fc.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
                headerImgF.setText(fc.getSelectedFile().getAbsolutePath());
            }
        });
        JPanel headerRow = new JPanel(new BorderLayout(6, 0));
        headerRow.setOpaque(false);
        headerRow.add(headerImgF, BorderLayout.CENTER);
        headerRow.add(pickHeaderBtn, BorderLayout.EAST);

        JButton testPrintBtn = UiTheme.accentButton("Test Print Preview & Bill Size", UiTheme.ACCENT_TEAL);
        testPrintBtn.addActionListener(e -> ReceiptPrinter.showInteractiveTestPrintDialog(this, store, s));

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
        content.add(Box.createVerticalStrut(12));

        // 6. Online Backups — Google Firebase Cloud Sync (Full Access Only)
        JCheckBox fbAutoSyncCb = new JCheckBox("Auto-Sync to Firebase after issuing bills", cfg.firebaseAutoSyncEnabled);
        fbAutoSyncCb.setOpaque(false);
        fbAutoSyncCb.setFont(UiTheme.uiFont(Font.BOLD, 13));
        fbAutoSyncCb.setForeground(UiTheme.text(dark));
        fbAutoSyncCb.addActionListener(e -> {
            store.settings.firebaseAutoSyncEnabled = fbAutoSyncCb.isSelected();
            store.save();
        });

        JComboBox<String> fbIntervalCb = new JComboBox<>(new String[]{
            "Every 1 bill", "Every 3 bills", "Every 5 bills", "Custom"
        });
        UiTheme.styleCombo(fbIntervalCb, dark);
        if (cfg.firebaseSyncBillInterval == 1) fbIntervalCb.setSelectedIndex(0);
        else if (cfg.firebaseSyncBillInterval == 3) fbIntervalCb.setSelectedIndex(1);
        else if (cfg.firebaseSyncBillInterval == 5) fbIntervalCb.setSelectedIndex(2);
        else fbIntervalCb.setSelectedIndex(3);

        JTextField fbCustomIntervalF = new JTextField(String.valueOf(cfg.firebaseSyncBillInterval), 6);
        UiTheme.styleField(fbCustomIntervalF, dark);
        fbCustomIntervalF.setEnabled(fbIntervalCb.getSelectedIndex() == 3);
        fbIntervalCb.addActionListener(e -> {
            int idx = fbIntervalCb.getSelectedIndex();
            boolean isCustom = (idx == 3);
            fbCustomIntervalF.setEnabled(isCustom);
            if (!isCustom) {
                int val = idx == 0 ? 1 : (idx == 1 ? 3 : 5);
                fbCustomIntervalF.setText(String.valueOf(val));
                store.settings.firebaseSyncBillInterval = val;
                store.save();
            }
        });

        JPanel fbCard = UiTheme.accentCardPanel(dark, full ? UiTheme.ACCENT_BLUE : UiTheme.ACCENT_AMBER);
        fbCard.setLayout(new BoxLayout(fbCard, BoxLayout.Y_AXIS));
        fbCard.setAlignmentX(Component.LEFT_ALIGNMENT);

        if (!full) {
            JPanel lockRow = new JPanel(new BorderLayout(10, 0));
            lockRow.setOpaque(false);
            lockRow.setAlignmentX(Component.LEFT_ALIGNMENT);
            lockRow.add(sectionHeader("Online Backups — Google Firebase Cloud Sync", dark), BorderLayout.WEST);
            JButton unlockFb = UiTheme.accentButton("[Pro] Unlock Full Access", UiTheme.ACCENT_AMBER);
            unlockFb.addActionListener(e -> UiTheme.showFullAccessRequired(this, store, "Firebase Cloud Backup & Sync", onRefreshApp));
            lockRow.add(unlockFb, BorderLayout.EAST);
            fbCard.add(lockRow);
        } else {
            FirebaseSyncService fb = store.firebase;
            JPanel fbTop = new JPanel(new BorderLayout(8, 0));
            fbTop.setOpaque(false);
            fbTop.setAlignmentX(Component.LEFT_ALIGNMENT);
            fbTop.add(sectionHeader("Online Backups — Google Firebase Cloud Sync", dark), BorderLayout.WEST);
            JLabel fbPill = fb.isSignedIn()
                    ? UiTheme.pillBadge(
                            ("google".equals(fb.authProvider) ? "GOOGLE: " : "EMAIL: ") + fb.email,
                            dark ? new Color(0x1B, 0x3A, 0x29) : UiTheme.PRIMARY_SOFT, UiTheme.PRIMARY)
                    : UiTheme.pillBadge(
                            fb.isConfigured() ? "CONFIGURED • NOT SIGNED IN" : "NOT CONFIGURED",
                            new Color(0xFE, 0xF3, 0xC7), new Color(0x92, 0x40, 0x0E));
            fbTop.add(fbPill, BorderLayout.EAST);

            JLabel fbMeta = styledLabel(
                    "Project: " + fb.projectId
                            + (FirebaseSyncService.DEFAULT_PROJECT_ID.equals(fb.projectId) ? " (Built-in Default DB)" : " (Custom JSON)")
                            + "   |   Last Synced: " + (cfg.lastFirebaseSyncAt.isEmpty() ? "Never" : cfg.lastFirebaseSyncAt),
                    dark);
            fbMeta.setForeground(UiTheme.muted(dark));
            fbMeta.setAlignmentX(Component.LEFT_ALIGNMENT);

            JPanel fbAuthBtns = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
            fbAuthBtns.setOpaque(false);
            fbAuthBtns.setAlignmentX(Component.LEFT_ALIGNMENT);

            JButton importGsBtn = UiTheme.secondaryButton("Custom google-services.json...", dark);
            importGsBtn.addActionListener(e -> {
                JFileChooser fc = new JFileChooser();
                if (fc.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
                    try {
                        fb.importGoogleServicesJson(fc.getSelectedFile().toPath());
                        JOptionPane.showMessageDialog(this, "Firebase configured for project: " + fb.projectId);
                        rebuild();
                    } catch (Exception ex) {
                        JOptionPane.showMessageDialog(this, ex.getMessage(), "Config Error", JOptionPane.ERROR_MESSAGE);
                    }
                }
            });

            JButton emailSignBtn = UiTheme.secondaryButton("Email Sign-In / Sign-Up", dark);
            emailSignBtn.addActionListener(e -> openFirebaseEmailDialog(dark));

            JButton googleSignBtn = UiTheme.accentButton("Google Sign-In (Browser)", UiTheme.ACCENT_BLUE);
            googleSignBtn.addActionListener(e -> openFirebaseGoogleSignIn(dark, false));

            JButton oauthCfgBtn = UiTheme.secondaryButton("OAuth Setup", dark);
            oauthCfgBtn.addActionListener(e -> openFirebaseGoogleSignIn(dark, true));

            fbAuthBtns.add(emailSignBtn);
            fbAuthBtns.add(googleSignBtn);
            fbAuthBtns.add(oauthCfgBtn);
            fbAuthBtns.add(importGsBtn);
            if (!FirebaseSyncService.DEFAULT_PROJECT_ID.equals(fb.projectId)) {
                JButton resetDbBtn = UiTheme.secondaryButton("Reset Default DB", dark);
                resetDbBtn.addActionListener(e -> {
                    fb.resetToDefaultFirebase();
                    rebuild();
                });
                fbAuthBtns.add(resetDbBtn);
            }

            if (fb.isSignedIn()) {
                JButton signOutBtn = UiTheme.dangerButton("Sign Out");
                signOutBtn.addActionListener(e -> {
                    fb.signOut();
                    rebuild();
                });
                fbAuthBtns.add(signOutBtn);
            }

            fbAutoSyncCb.setAlignmentX(Component.LEFT_ALIGNMENT);

            JPanel fbIntervalRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
            fbIntervalRow.setOpaque(false);
            fbIntervalRow.setAlignmentX(Component.LEFT_ALIGNMENT);
            fbIntervalRow.add(styledLabel("Auto-Sync Interval (Bills):", dark));
            fbIntervalRow.add(fbIntervalCb);
            fbIntervalRow.add(styledLabel("Custom:", dark));
            fbIntervalRow.add(fbCustomIntervalF);
            JButton applyIntBtn = UiTheme.secondaryButton("Apply", dark);
            applyIntBtn.addActionListener(e -> {
                try {
                    int parsed = Math.max(1, Math.min(1000, Integer.parseInt(fbCustomIntervalF.getText().trim())));
                    fbCustomIntervalF.setText(String.valueOf(parsed));
                    store.settings.firebaseSyncBillInterval = parsed;
                    store.save();
                    JOptionPane.showMessageDialog(this, "Firebase auto-sync set to every " + parsed + " bill(s).");
                } catch (Exception ex) {
                    JOptionPane.showMessageDialog(this, "Enter a valid number (1 or greater).");
                }
            });
            fbIntervalRow.add(applyIntBtn);

            JPanel fbSyncBtns = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
            fbSyncBtns.setOpaque(false);
            fbSyncBtns.setAlignmentX(Component.LEFT_ALIGNMENT);

            JButton syncNowBtn = UiTheme.primaryButton("Sync to Firebase Now");
            syncNowBtn.setEnabled(fb.isSignedIn());
            syncNowBtn.addActionListener(e -> runFirebaseSyncWorker(syncNowBtn, false));

            JButton restoreFbBtn = UiTheme.accentButton("Restore from Firebase", UiTheme.ACCENT_TEAL);
            restoreFbBtn.setEnabled(fb.isSignedIn());
            restoreFbBtn.addActionListener(e -> {
                int ok = JOptionPane.showConfirmDialog(this,
                        "This replaces your local database with your latest Firebase cloud backup for "
                                + fb.email + ". Continue?",
                        "Restore from Firebase", JOptionPane.YES_NO_OPTION);
                if (ok == JOptionPane.YES_OPTION) {
                    runFirebaseSyncWorker(restoreFbBtn, true);
                }
            });

            fbSyncBtns.add(syncNowBtn);
            fbSyncBtns.add(restoreFbBtn);

            fbCard.add(fbTop);
            fbCard.add(Box.createVerticalStrut(6));
            fbCard.add(fbMeta);
            fbCard.add(Box.createVerticalStrut(10));
            fbCard.add(fbAuthBtns);
            fbCard.add(Box.createVerticalStrut(8));
            fbCard.add(fbAutoSyncCb);
            fbCard.add(Box.createVerticalStrut(4));
            fbCard.add(fbIntervalRow);
            fbCard.add(Box.createVerticalStrut(8));
            fbCard.add(fbSyncBtns);
            fbCard.add(Box.createVerticalStrut(12));

            // Cross-Device Sync (Same Phone Number — 2 Android / 2 Windows / Android + Windows)
            JSeparator crossSep = new JSeparator();
            crossSep.setForeground(UiTheme.border(dark));
            crossSep.setMaximumSize(new Dimension(Integer.MAX_VALUE, 2));
            fbCard.add(crossSep);
            fbCard.add(Box.createVerticalStrut(10));

            JPanel crossTop = new JPanel(new BorderLayout(8, 0));
            crossTop.setOpaque(false);
            crossTop.setAlignmentX(Component.LEFT_ALIGNMENT);
            crossTop.add(sectionHeader("Cross-Device Sync (Same Phone Number)", dark), BorderLayout.WEST);
            JLabel rolePill = cfg.isMainDevice
                    ? UiTheme.pillBadge("MAIN DEVICE", dark ? new Color(0x1B, 0x3A, 0x29) : UiTheme.PRIMARY_SOFT, UiTheme.PRIMARY)
                    : UiTheme.pillBadge("LINKED DEVICE", new Color(0xDB, 0xEA, 0xFE), new Color(0x1E, 0x40, 0xAF));
            crossTop.add(rolePill, BorderLayout.EAST);

            FirebaseSyncService.CrossDeviceRoomInfo roomInfo = store.crossDeviceRoomInfo;
            StringBuilder devSummary = new StringBuilder();
            devSummary.append("Phone: ").append(cfg.signedInPhone.isEmpty() ? "(not set)" : cfg.signedInPhone);
            if (roomInfo != null && !roomInfo.linkedDevices.isEmpty()) {
                devSummary.append("   |   Linked Devices (").append(roomInfo.linkedDevices.size()).append("): ");
                for (int i = 0; i < roomInfo.linkedDevices.size(); i++) {
                    FirebaseSyncService.LinkedDeviceInfo ld = roomInfo.linkedDevices.get(i);
                    if (i > 0) devSummary.append(", ");
                    devSummary.append(ld.platform.toUpperCase());
                    if (ld.isMain) devSummary.append(" [MAIN]");
                }
            }
            if (!cfg.lastCrossDeviceSyncAt.isEmpty()) {
                devSummary.append("   |   Last Synced: ").append(cfg.lastCrossDeviceSyncAt);
            }
            JLabel crossMeta = styledLabel(devSummary.toString(), dark);
            crossMeta.setForeground(UiTheme.muted(dark));
            crossMeta.setAlignmentX(Component.LEFT_ALIGNMENT);

            JCheckBox crossSyncCb = new JCheckBox(
                    "Enable Cross-Device Sync (syncs database across Android & Windows devices on the same phone number)",
                    cfg.crossDeviceSyncEnabled);
            crossSyncCb.setOpaque(false);
            crossSyncCb.setFont(UiTheme.uiFont(Font.BOLD, 13));
            crossSyncCb.setForeground(UiTheme.text(dark));
            crossSyncCb.setAlignmentX(Component.LEFT_ALIGNMENT);
            crossSyncCb.addActionListener(e -> {
                boolean enable = crossSyncCb.isSelected();
                if (!enable) {
                    store.settings.crossDeviceSyncEnabled = false;
                    store.configureCrossDevicePoll();
                    store.save();
                    rebuild();
                    return;
                }
                crossSyncCb.setEnabled(false);
                new SwingWorker<FirebaseSyncService.CrossDeviceSyncOutcome, Void>() {
                    @Override protected FirebaseSyncService.CrossDeviceSyncOutcome doInBackground() throws Exception {
                        return store.firebase.enableCrossDeviceSync(store, false);
                    }
                    @Override protected void done() {
                        crossSyncCb.setEnabled(true);
                        try {
                            FirebaseSyncService.CrossDeviceSyncOutcome out = get();
                            store.crossDeviceRoomInfo = out.roomInfo;
                            store.settings.crossDeviceSyncEnabled = true;
                            store.settings.isMainDevice = out.isMainDevice;
                            store.settings.lastCrossDeviceSyncAt = out.syncedAt;
                            store.configureCrossDevicePoll();
                            store.save();
                            JOptionPane.showMessageDialog(SettingsPanel.this,
                                    "pulled".equals(out.action)
                                            ? "Cross-Device Sync enabled! Pulled database from Main Device."
                                            : "Cross-Device Sync enabled! This PC is set as the Main Device.");
                            onRefreshApp.run();
                        } catch (Exception ex) {
                            crossSyncCb.setSelected(false);
                            Throwable c = ex.getCause() != null ? ex.getCause() : ex;
                            JOptionPane.showMessageDialog(SettingsPanel.this, c.getMessage(),
                                    "Cross-Device Sync Error", JOptionPane.ERROR_MESSAGE);
                        }
                    }
                }.execute();
            });

            JPanel crossBtns = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
            crossBtns.setOpaque(false);
            crossBtns.setAlignmentX(Component.LEFT_ALIGNMENT);

            JButton crossSyncNowBtn = UiTheme.primaryButton("Sync Devices Now");
            crossSyncNowBtn.setEnabled(cfg.crossDeviceSyncEnabled);
            crossSyncNowBtn.addActionListener(e -> {
                crossSyncNowBtn.setEnabled(false);
                String orig = crossSyncNowBtn.getText();
                crossSyncNowBtn.setText("Syncing...");
                new SwingWorker<FirebaseSyncService.CrossDeviceSyncOutcome, Void>() {
                    @Override protected FirebaseSyncService.CrossDeviceSyncOutcome doInBackground() throws Exception {
                        return store.firebase.smartCrossDeviceSync(store, false);
                    }
                    @Override protected void done() {
                        crossSyncNowBtn.setEnabled(true);
                        crossSyncNowBtn.setText(orig);
                        try {
                            FirebaseSyncService.CrossDeviceSyncOutcome out = get();
                            store.crossDeviceRoomInfo = out.roomInfo;
                            store.settings.isMainDevice = out.isMainDevice;
                            store.settings.lastCrossDeviceSyncAt = out.syncedAt;
                            store.save();
                            JOptionPane.showMessageDialog(SettingsPanel.this,
                                    "pulled".equals(out.action)
                                            ? "Pulled latest database from linked device!"
                                            : "Pushed latest database to linked devices!");
                            onRefreshApp.run();
                        } catch (Exception ex) {
                            Throwable c = ex.getCause() != null ? ex.getCause() : ex;
                            JOptionPane.showMessageDialog(SettingsPanel.this, c.getMessage(),
                                    "Cross-Device Sync Error", JOptionPane.ERROR_MESSAGE);
                        }
                    }
                }.execute();
            });

            JButton setMainBtn = UiTheme.accentButton("Set as Main Device", UiTheme.ACCENT_INDIGO);
            setMainBtn.addActionListener(e -> {
                int ok = JOptionPane.showConfirmDialog(this,
                        "Set this PC as the Main Device and push its database as the primary source for all devices signed in with "
                                + cfg.signedInPhone + "?",
                        "Set as Main Device", JOptionPane.YES_NO_OPTION);
                if (ok != JOptionPane.YES_OPTION) return;
                setMainBtn.setEnabled(false);
                new SwingWorker<FirebaseSyncService.CrossDeviceSyncOutcome, Void>() {
                    @Override protected FirebaseSyncService.CrossDeviceSyncOutcome doInBackground() throws Exception {
                        return store.firebase.pushCrossDeviceSnapshot(store, true);
                    }
                    @Override protected void done() {
                        setMainBtn.setEnabled(true);
                        try {
                            FirebaseSyncService.CrossDeviceSyncOutcome out = get();
                            store.crossDeviceRoomInfo = out.roomInfo;
                            store.settings.crossDeviceSyncEnabled = true;
                            store.settings.isMainDevice = true;
                            store.settings.lastCrossDeviceSyncAt = out.syncedAt;
                            store.configureCrossDevicePoll();
                            store.save();
                            JOptionPane.showMessageDialog(SettingsPanel.this,
                                    "This PC is now set as the Main Device and synced!");
                            onRefreshApp.run();
                        } catch (Exception ex) {
                            Throwable c = ex.getCause() != null ? ex.getCause() : ex;
                            JOptionPane.showMessageDialog(SettingsPanel.this, c.getMessage(),
                                    "Set Main Device Error", JOptionPane.ERROR_MESSAGE);
                        }
                    }
                }.execute();
            });

            crossBtns.add(crossSyncNowBtn);
            crossBtns.add(setMainBtn);

            fbCard.add(crossTop);
            fbCard.add(Box.createVerticalStrut(4));
            fbCard.add(crossMeta);
            fbCard.add(Box.createVerticalStrut(6));
            fbCard.add(crossSyncCb);
            fbCard.add(Box.createVerticalStrut(6));
            fbCard.add(crossBtns);
        }
        content.add(fbCard);
        content.add(Box.createVerticalStrut(12));

        // 7. Clear Shop Sales History (Full Access Only + Requires POS License Admin Authorization)
        JPanel clearCard = UiTheme.accentCardPanel(dark, UiTheme.ACCENT_RED);
        clearCard.setLayout(new BoxLayout(clearCard, BoxLayout.Y_AXIS));
        clearCard.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel clearTitle = sectionHeader(s.t("ආයතන අලෙවි ඉතිහාසය මැකීම (Clear Shop History)", "Clear Shop Sales History (Full Access • Admin Authorized)"), dark);
        clearTitle.setAlignmentX(Component.LEFT_ALIGNMENT);
        if (!full) {
            JLabel lockedClear = styledLabel("Clear Shop Sales History requires Full Access (and POS License Admin approval).", dark);
            lockedClear.setForeground(UiTheme.muted(dark));
            lockedClear.setAlignmentX(Component.LEFT_ALIGNMENT);
            JButton unlockClearBtn = UiTheme.primaryButton("Unlock Full Access");
            unlockClearBtn.setAlignmentX(Component.LEFT_ALIGNMENT);
            unlockClearBtn.addActionListener(e -> UiTheme.showFullAccessRequired(this, store, "Clear Shop Sales History", onRefreshApp));
            clearCard.add(clearTitle);
            clearCard.add(Box.createVerticalStrut(6));
            clearCard.add(lockedClear);
            clearCard.add(Box.createVerticalStrut(8));
            clearCard.add(unlockClearBtn);
        } else {
            JLabel clearDesc = styledLabel(
                    "Clears all bills, stock batches, returns, payments, settlements & balances (keeps Vendors, Customers, Fruits & Settings). Requires POS License Admin approval.",
                    dark);
            clearDesc.setForeground(UiTheme.muted(dark));
            clearDesc.setAlignmentX(Component.LEFT_ALIGNMENT);

            JLabel clearStatusLbl = styledLabel("Status: Click 'Check Approval' or 'Request Clear Approval'", dark);
            clearStatusLbl.setFont(UiTheme.uiFont(Font.BOLD, 12));
            clearStatusLbl.setAlignmentX(Component.LEFT_ALIGNMENT);

            JPanel clearBtns = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
            clearBtns.setOpaque(false);
            clearBtns.setAlignmentX(Component.LEFT_ALIGNMENT);

            JButton reqClearBtn = UiTheme.dangerButton("Request Clear Approval");
            JButton checkClearBtn = UiTheme.secondaryButton("Check Approval / Clear Now", dark);
            reqClearBtn.addActionListener(e -> {
                String reason = JOptionPane.showInputDialog(this,
                        "This sends a notification to the POS License Admin app for authorization.\nOptional reason (e.g. New season reset):",
                        "Request Clear Shop History", JOptionPane.WARNING_MESSAGE);
                if (reason == null) return;
                reqClearBtn.setEnabled(false);
                clearStatusLbl.setText("Status: Sending request to POS License Admin...");
                new SwingWorker<Void, Void>() {
                    @Override protected Void doInBackground() throws Exception {
                        store.firebase.submitClearHistoryRequest(
                                store.deviceId,
                                cfg.signedInPhone.isEmpty() ? cfg.formattedPhones() : cfg.signedInPhone,
                                cfg.activeShopName(),
                                reason);
                        return null;
                    }
                    @Override protected void done() {
                        reqClearBtn.setEnabled(true);
                        try {
                            get();
                            clearStatusLbl.setText("Status: PENDING — Waiting for POS License Admin approval.");
                            clearStatusLbl.setForeground(UiTheme.ACCENT_AMBER);
                            JOptionPane.showMessageDialog(SettingsPanel.this,
                                    "Approval request sent to POS License app!\nOnce approved by Admin, click 'Check Approval / Clear Now'.");
                        } catch (Exception ex) {
                            Throwable c = ex.getCause() != null ? ex.getCause() : ex;
                            clearStatusLbl.setText("Status: Failed — " + c.getMessage());
                            JOptionPane.showMessageDialog(SettingsPanel.this, c.getMessage(), "Request Failed", JOptionPane.ERROR_MESSAGE);
                        }
                    }
                }.execute();
            });

            checkClearBtn.addActionListener(e -> {
                checkClearBtn.setEnabled(false);
                clearStatusLbl.setText("Status: Checking POS License Admin approval...");
                new SwingWorker<Map<String, Object>, Void>() {
                    @Override protected Map<String, Object> doInBackground() {
                        return store.firebase.fetchClearHistoryRequest(store.deviceId);
                    }
                    @Override protected void done() {
                        checkClearBtn.setEnabled(true);
                        try {
                            Map<String, Object> rec = get();
                            String st = rec == null ? "" : MiniJson.str(rec, "status", "");
                            if ("approved".equalsIgnoreCase(st)) {
                                clearStatusLbl.setText("Status: APPROVED — Ready to clear history!");
                                clearStatusLbl.setForeground(UiTheme.PRIMARY);
                                int ok = JOptionPane.showConfirmDialog(SettingsPanel.this,
                                        "POS License Admin APPROVED your request!\n\n"
                                                + "Permanently clear all bills, stock batches, returns, settlements, payments & customer balances?\n"
                                                + "(Vendors, Customers, Fruit Catalog & Settings will be preserved.)",
                                        "Confirm Clear Shop History", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
                                if (ok == JOptionPane.YES_OPTION) {
                                    store.clearShopSalesHistory();
                                    new Thread(() -> store.firebase.markClearHistoryCompleted(store.deviceId, rec), "ClearHistoryComplete").start();
                                    clearStatusLbl.setText("Status: Shop sales history cleared successfully!");
                                    JOptionPane.showMessageDialog(SettingsPanel.this, "Shop sales history cleared successfully!");
                                    onRefreshApp.run();
                                }
                            } else if ("pending".equalsIgnoreCase(st)) {
                                clearStatusLbl.setText("Status: PENDING — Waiting for POS License Admin approval.");
                                clearStatusLbl.setForeground(UiTheme.ACCENT_AMBER);
                                JOptionPane.showMessageDialog(SettingsPanel.this, "Still waiting for approval in POS License app.");
                            } else if ("rejected".equalsIgnoreCase(st)) {
                                clearStatusLbl.setText("Status: REJECTED by Admin.");
                                clearStatusLbl.setForeground(UiTheme.ACCENT_RED);
                                JOptionPane.showMessageDialog(SettingsPanel.this, "Your clear history request was rejected by Admin.");
                            } else {
                                clearStatusLbl.setText("Status: No active clear approval found.");
                                JOptionPane.showMessageDialog(SettingsPanel.this, "No active approval found. Click 'Request Clear Approval' first.");
                            }
                        } catch (Exception ex) {
                            clearStatusLbl.setText("Status: Error checking approval.");
                        }
                    }
                }.execute();
            });

            clearBtns.add(reqClearBtn);
            clearBtns.add(checkClearBtn);
            clearCard.add(clearTitle);
            clearCard.add(Box.createVerticalStrut(4));
            clearCard.add(clearDesc);
            clearCard.add(Box.createVerticalStrut(6));
            clearCard.add(clearStatusLbl);
            clearCard.add(Box.createVerticalStrut(6));
            clearCard.add(clearBtns);
        }
        content.add(clearCard);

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
        JButton agreementBtn = UiTheme.secondaryButton("User Agreement", dark);
        agreementBtn.addActionListener(e -> new UserAgreementDialog(SwingUtilities.getWindowAncestor(this), store, true).setVisible(true));
        JPanel footLeft = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        footLeft.setOpaque(false);
        footLeft.add(meta);
        footLeft.add(agreementBtn);
        footer.add(footLeft, BorderLayout.WEST);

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
                next.showBrandingFooter = brandingFooterCb.isSelected();
                next.bankName = bankNameF.getText().trim();
                next.bankAccountName = bankAccNameF.getText().trim();
                next.bankAccountNumber = bankAccNumF.getText().trim();
                next.bankBranch = bankBranchF.getText().trim();
                next.showBankDetailsOnBill = showBankOnBillCb.isSelected();
                next.thermalLogoScale = (Integer) logoScaleCb.getSelectedItem();
                next.autoRefreshSeconds = refreshVals[Math.max(0, refreshCb.getSelectedIndex())];
                next.appLockEnabled = appLockCb.isSelected();
                String typedPin = new String(pinF.getPassword()).trim();
                if (!typedPin.isEmpty()) {
                    if (!typedPin.matches("^\\d{4}$")) {
                        JOptionPane.showMessageDialog(this, "Enter a valid 4-digit numeric PIN.");
                        return;
                    }
                    next.appLockPin = DataStore.hashPin(typedPin);
                } else {
                    next.appLockPin = store.settings.appLockPin;
                }
                if (next.appLockEnabled && !DataStore.isPinConfigured(next.appLockPin)) {
                    JOptionPane.showMessageDialog(this, "Enter a 4-digit PIN to enable App Lock.");
                    return;
                }
                next.firebaseAutoSyncEnabled = fbAutoSyncCb.isSelected();
                int intIdx = fbIntervalCb.getSelectedIndex();
                if (intIdx == 0) next.firebaseSyncBillInterval = 1;
                else if (intIdx == 1) next.firebaseSyncBillInterval = 3;
                else if (intIdx == 2) next.firebaseSyncBillInterval = 5;
                else {
                    try {
                        next.firebaseSyncBillInterval = Math.max(1, Math.min(1000, Integer.parseInt(fbCustomIntervalF.getText().trim())));
                    } catch (Exception ignored) {}
                }
            }
            next.themeColorHex = themeHexF.getText().trim().isEmpty() ? store.settings.themeColorHex : themeHexF.getText().trim();
            int tmIdx = themeModeCb.getSelectedIndex();
            next.darkMode = tmIdx != 0;
            next.amoledMode = tmIdx == 2;
            next.buttonRadius = shapeRadii[Math.max(0, btnShapeCb.getSelectedIndex())];
            next.recentBillsLimit = recentOpts[Math.max(0, recentLimitCb.getSelectedIndex())];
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

    private void openFirebaseEmailDialog(boolean dark) {
        FirebaseSyncService fb = store.firebase;
        if (!fb.isConfigured()) {
            JOptionPane.showMessageDialog(this, "Please click 'Import google-services.json' first.");
            return;
        }
        JDialog dlg = new JDialog(SwingUtilities.getWindowAncestor(this),
                "Firebase Email Sign-In / Sign-Up", Dialog.ModalityType.APPLICATION_MODAL);
        dlg.setSize(440, 290);
        dlg.setLocationRelativeTo(this);
        JPanel root = new JPanel();
        root.setLayout(new BoxLayout(root, BoxLayout.Y_AXIS));
        root.setBackground(UiTheme.bg(dark));
        root.setBorder(new EmptyBorder(16, 18, 16, 18));

        JTextField emailF = new JTextField(fb.email);
        UiTheme.styleField(emailF, dark);
        emailF.setMaximumSize(new Dimension(Integer.MAX_VALUE, 36));
        JPasswordField passF = new JPasswordField();
        UiTheme.styleField(passF, dark);
        passF.setMaximumSize(new Dimension(Integer.MAX_VALUE, 36));

        JLabel statusLbl = new JLabel("Enable Email/Password in Firebase Console -> Authentication.");
        statusLbl.setFont(UiTheme.uiFont(Font.PLAIN, 12));
        statusLbl.setForeground(UiTheme.muted(dark));
        statusLbl.setAlignmentX(Component.LEFT_ALIGNMENT);

        JButton signInBtn = UiTheme.primaryButton("Sign In");
        JButton signUpBtn = UiTheme.accentButton("Create Account", UiTheme.ACCENT_TEAL);
        JButton cancelBtn = UiTheme.secondaryButton("Cancel", dark);
        cancelBtn.addActionListener(e -> dlg.dispose());

        java.util.function.Consumer<Boolean> doAuth = (isSignUp) -> {
            String em = emailF.getText().trim();
            String pw = new String(passF.getPassword());
            signInBtn.setEnabled(false);
            signUpBtn.setEnabled(false);
            statusLbl.setText(isSignUp ? "Creating account..." : "Signing in...");
            new SwingWorker<Void, Void>() {
                @Override protected Void doInBackground() throws Exception {
                    if (isSignUp) fb.signUpWithEmail(em, pw);
                    else fb.signInWithEmail(em, pw);
                    return null;
                }
                @Override protected void done() {
                    signInBtn.setEnabled(true);
                    signUpBtn.setEnabled(true);
                    try {
                        get();
                        dlg.dispose();
                        JOptionPane.showMessageDialog(SettingsPanel.this,
                                "Signed in to Firebase as " + fb.email);
                        rebuild();
                    } catch (Exception ex) {
                        Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
                        statusLbl.setForeground(UiTheme.ACCENT_RED);
                        statusLbl.setText(cause.getMessage());
                    }
                }
            }.execute();
        };

        signInBtn.addActionListener(e -> doAuth.accept(false));
        signUpBtn.addActionListener(e -> doAuth.accept(true));

        JLabel eLbl = styledLabel("Email Address:", dark); eLbl.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel pLbl = styledLabel("Password (6+ chars):", dark); pLbl.setAlignmentX(Component.LEFT_ALIGNMENT);
        emailF.setAlignmentX(Component.LEFT_ALIGNMENT);
        passF.setAlignmentX(Component.LEFT_ALIGNMENT);

        JPanel btns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
        btns.setOpaque(false);
        btns.setAlignmentX(Component.LEFT_ALIGNMENT);
        btns.add(cancelBtn);
        btns.add(signUpBtn);
        btns.add(signInBtn);

        root.add(eLbl);
        root.add(Box.createVerticalStrut(4));
        root.add(emailF);
        root.add(Box.createVerticalStrut(10));
        root.add(pLbl);
        root.add(Box.createVerticalStrut(4));
        root.add(passF);
        root.add(Box.createVerticalStrut(10));
        root.add(statusLbl);
        root.add(Box.createVerticalStrut(12));
        root.add(btns);
        dlg.setContentPane(root);
        dlg.setVisible(true);
    }

    private void openFirebaseGoogleSignIn(boolean dark, boolean forceEditConfig) {
        FirebaseSyncService fb = store.firebase;
        if (!fb.isConfigured()) {
            JOptionPane.showMessageDialog(this, "Please click 'Import google-services.json' first.");
            return;
        }
        if (forceEditConfig || !fb.hasGoogleDesktopOAuth()) {
            JDialog setup = new JDialog(SwingUtilities.getWindowAncestor(this),
                    "Google OAuth Setup", Dialog.ModalityType.APPLICATION_MODAL);
            setup.setSize(560, 360);
            setup.setLocationRelativeTo(this);
            JPanel root = new JPanel();
            root.setLayout(new BoxLayout(root, BoxLayout.Y_AXIS));
            root.setBackground(UiTheme.bg(dark));
            root.setBorder(new EmptyBorder(16, 18, 16, 18));

            JLabel info = styledLabel(
                    "<html>Use a <b>Desktop app</b> OAuth Client ID in Google Cloud Console for project <b>"
                            + fb.projectId + "</b> (recommended), OR if using a <b>Web application</b> client, add "
                            + "<b>http://127.0.0.1:8765/callback</b> under Authorized redirect URIs:</html>",
                    dark);
            info.setAlignmentX(Component.LEFT_ALIGNMENT);

            JTextField cidF = new JTextField(fb.googleClientId);
            UiTheme.styleField(cidF, dark);
            cidF.setMaximumSize(new Dimension(Integer.MAX_VALUE, 36));
            cidF.setAlignmentX(Component.LEFT_ALIGNMENT);

            JTextField csecF = new JTextField(fb.googleClientSecret);
            UiTheme.styleField(csecF, dark);
            csecF.setMaximumSize(new Dimension(Integer.MAX_VALUE, 36));
            csecF.setAlignmentX(Component.LEFT_ALIGNMENT);

            JButton importOAuthBtn = UiTheme.secondaryButton("Import Desktop OAuth JSON...", dark);
            importOAuthBtn.addActionListener(e -> {
                JFileChooser fc = new JFileChooser();
                if (fc.showOpenDialog(setup) == JFileChooser.APPROVE_OPTION) {
                    try {
                        fb.importGoogleDesktopOAuthJson(fc.getSelectedFile().toPath());
                        cidF.setText(fb.googleClientId);
                        csecF.setText(fb.googleClientSecret);
                    } catch (Exception ex) {
                        JOptionPane.showMessageDialog(setup, ex.getMessage(), "Invalid OAuth JSON", JOptionPane.ERROR_MESSAGE);
                    }
                }
            });

            JButton contBtn = UiTheme.accentButton("Save & Open Google Sign-In", UiTheme.ACCENT_BLUE);
            contBtn.addActionListener(e -> {
                if (cidF.getText().trim().isEmpty() || csecF.getText().trim().isEmpty()) {
                    JOptionPane.showMessageDialog(setup, "Enter both Client ID and Client Secret.");
                    return;
                }
                fb.saveGoogleDesktopOAuth(cidF.getText(), csecF.getText());
                setup.dispose();
                launchGoogleBrowserOAuthWorker();
            });
            JButton cancelBtn = UiTheme.secondaryButton("Cancel", dark);
            cancelBtn.addActionListener(e -> setup.dispose());

            JPanel btns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
            btns.setOpaque(false);
            btns.setAlignmentX(Component.LEFT_ALIGNMENT);
            btns.add(importOAuthBtn);
            btns.add(cancelBtn);
            btns.add(contBtn);

            JLabel l1 = styledLabel("Desktop OAuth Client ID:", dark); l1.setAlignmentX(Component.LEFT_ALIGNMENT);
            JLabel l2 = styledLabel("Desktop OAuth Client Secret:", dark); l2.setAlignmentX(Component.LEFT_ALIGNMENT);

            root.add(info);
            root.add(Box.createVerticalStrut(10));
            root.add(l1);
            root.add(Box.createVerticalStrut(4));
            root.add(cidF);
            root.add(Box.createVerticalStrut(10));
            root.add(l2);
            root.add(Box.createVerticalStrut(4));
            root.add(csecF);
            root.add(Box.createVerticalStrut(14));
            root.add(btns);
            setup.setContentPane(root);
            setup.setVisible(true);
        } else {
            launchGoogleBrowserOAuthWorker();
        }
    }

    private void launchGoogleBrowserOAuthWorker() {
        JDialog waitDlg = new JDialog(SwingUtilities.getWindowAncestor(this),
                "Google Sign-In", Dialog.ModalityType.MODELESS);
        waitDlg.setSize(380, 120);
        waitDlg.setLocationRelativeTo(this);
        JLabel msg = new JLabel("Complete Google Sign-In in your web browser...", SwingConstants.CENTER);
        msg.setFont(UiTheme.uiFont(Font.BOLD, 13));
        waitDlg.add(msg);
        waitDlg.setVisible(true);

        new SwingWorker<Void, Void>() {
            @Override protected Void doInBackground() throws Exception {
                store.firebase.signInWithGoogleBrowser();
                return null;
            }
            @Override protected void done() {
                waitDlg.dispose();
                try {
                    get();
                    JOptionPane.showMessageDialog(SettingsPanel.this,
                            "Signed in with Google as " + store.firebase.email
                                    + "\n(Shares the same Firebase backup with your Android POS!)");
                    rebuild();
                } catch (Exception ex) {
                    Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
                    JOptionPane.showMessageDialog(SettingsPanel.this,
                            cause.getMessage(), "Google Sign-In Failed", JOptionPane.ERROR_MESSAGE);
                }
            }
        }.execute();
    }

    private void runFirebaseSyncWorker(JButton triggerBtn, boolean isRestore) {
        String origText = triggerBtn.getText();
        triggerBtn.setEnabled(false);
        triggerBtn.setText(isRestore ? "Restoring..." : "Syncing...");
        new SwingWorker<String, Void>() {
            @Override protected String doInBackground() throws Exception {
                return isRestore
                        ? store.firebase.restoreFromFirebase(store)
                        : store.firebase.syncToFirebase(store);
            }
            @Override protected void done() {
                triggerBtn.setEnabled(true);
                triggerBtn.setText(origText);
                try {
                    String ts = get();
                    JOptionPane.showMessageDialog(SettingsPanel.this,
                            (isRestore ? "Restored from Firebase successfully!" : "Synced to Firebase successfully!")
                                    + "\nTimestamp: " + ts);
                    onRefreshApp.run();
                } catch (Exception ex) {
                    Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
                    JOptionPane.showMessageDialog(SettingsPanel.this,
                            cause.getMessage(), "Firebase Error", JOptionPane.ERROR_MESSAGE);
                }
            }
        }.execute();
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
