package com.fruitpos.desktop;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.StringSelection;

/**
 * Phone Number Sign-In & Offline 365-Day Annual License Activation dialog.
 * - Automatically displays this Windows PC's unique Device ID with Copy button.
 * - Instructions to send Device ID via SMS to +94750750651.
 * - Valid YYYYMMDD-SIGNATURE key unlocks Full Access for 365 days.
 * - Leaving License Key empty + Continue proceeds in Free Tier mode.
 */
public final class PhoneSignInDialog extends JDialog {
    private boolean completed = false;

    public PhoneSignInDialog(Window owner, DataStore store, boolean openedFromSettings) {
        super(owner, store.strings().t("දුරකථන අංකයෙන් පිවිසෙන්න", "Phone Sign-In & License"),
                ModalityType.APPLICATION_MODAL);
        setSize(580, 610);
        setLocationRelativeTo(owner);
        setDefaultCloseOperation(openedFromSettings ? DISPOSE_ON_CLOSE : DO_NOTHING_ON_CLOSE);

        boolean dark = store.settings.darkMode;
        Strings s = store.strings();

        JPanel root = new JPanel();
        root.setLayout(new BoxLayout(root, BoxLayout.Y_AXIS));
        root.setBackground(UiTheme.bg(dark));
        root.setBorder(new EmptyBorder(18, 20, 18, 20));

        // Header banner card
        JPanel headerCard = UiTheme.accentCardPanel(dark, store.isFullAccess() ? UiTheme.PRIMARY : UiTheme.ACCENT_AMBER);
        headerCard.setLayout(new BoxLayout(headerCard, BoxLayout.Y_AXIS));
        headerCard.setAlignmentX(Component.LEFT_ALIGNMENT);
        headerCard.setMaximumSize(new Dimension(Integer.MAX_VALUE, 90));

        JPanel hRow = new JPanel(new BorderLayout(8, 0));
        hRow.setOpaque(false);
        hRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel title = new JLabel(s.appTitle() + "  •  Windows v" + Models.APP_VERSION);
        title.setFont(UiTheme.uiFont(Font.BOLD, 17));
        title.setForeground(UiTheme.text(dark));
        JLabel badge = store.isFullAccess()
                ? UiTheme.pillBadge("FULL ACCESS", dark ? new Color(0x1B, 0x3A, 0x29) : UiTheme.PRIMARY_SOFT, UiTheme.PRIMARY)
                : UiTheme.pillBadge(store.license.isExpired() ? "EXPIRED" : "FREE TIER",
                        new Color(0xFE, 0xF3, 0xC7), new Color(0x92, 0x40, 0x0E));
        hRow.add(title, BorderLayout.WEST);
        hRow.add(badge, BorderLayout.EAST);

        JLabel planLbl = new JLabel(store.isFullAccess()
                ? "Valid until " + store.license.expiryDate + " (" + store.license.daysRemaining + " days remaining)"
                : (store.license.isExpired()
                        ? "Your 365-day license has expired. Renew below or continue in Free Tier."
                        : "Enter your phone & tap Continue — any saved Firebase license activates automatically!"));
        planLbl.setFont(UiTheme.uiFont(Font.PLAIN, 12));
        planLbl.setForeground(UiTheme.muted(dark));
        planLbl.setAlignmentX(Component.LEFT_ALIGNMENT);

        headerCard.add(hRow);
        headerCard.add(Box.createVerticalStrut(6));
        headerCard.add(planLbl);

        // Device ID Card
        JPanel idBox = UiTheme.cardPanel(dark);
        idBox.setLayout(new BoxLayout(idBox, BoxLayout.Y_AXIS));
        idBox.setMaximumSize(new Dimension(Integer.MAX_VALUE, 130));
        idBox.setAlignmentX(Component.LEFT_ALIGNMENT);

        JLabel idTitle = new JLabel("Unique Device ID (Send via SMS to " + LicenseEngine.LICENSE_SMS_NUMBER + ")");
        idTitle.setFont(UiTheme.uiFont(Font.BOLD, 12));
        idTitle.setForeground(UiTheme.muted(dark));
        idTitle.setAlignmentX(Component.LEFT_ALIGNMENT);

        JTextField idField = new JTextField(store.deviceId);
        idField.setEditable(false);
        UiTheme.styleField(idField, dark);
        idField.setFont(UiTheme.monoFont(Font.BOLD, 16));
        JButton copyBtn = UiTheme.accentButton("Copy ID", UiTheme.ACCENT_TEAL);
        copyBtn.addActionListener(e -> {
            Toolkit.getDefaultToolkit().getSystemClipboard()
                    .setContents(new StringSelection(store.deviceId), null);
            JOptionPane.showMessageDialog(this, "Device ID copied: " + store.deviceId);
        });
        JPanel idRow = new JPanel(new BorderLayout(8, 0));
        idRow.setOpaque(false);
        idRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        idRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 38));
        idRow.add(idField, BorderLayout.CENTER);
        idRow.add(copyBtn, BorderLayout.EAST);

        JLabel smsInstr = new JLabel(
                "<html>Send this Device ID via SMS to <b>" + LicenseEngine.LICENSE_SMS_NUMBER
                        + "</b> to receive your 365-day annual license key.</html>");
        smsInstr.setFont(UiTheme.uiFont(Font.PLAIN, 12));
        smsInstr.setForeground(UiTheme.muted(dark));
        smsInstr.setAlignmentX(Component.LEFT_ALIGNMENT);

        idBox.add(idTitle);
        idBox.add(Box.createVerticalStrut(6));
        idBox.add(idRow);
        idBox.add(Box.createVerticalStrut(8));
        idBox.add(smsInstr);

        // Phone + License Form Card
        JPanel formCard = UiTheme.cardPanel(dark);
        formCard.setLayout(new BoxLayout(formCard, BoxLayout.Y_AXIS));
        formCard.setAlignmentX(Component.LEFT_ALIGNMENT);

        JLabel phoneLbl = new JLabel("Your Phone Number (e.g. 077 123 4567):");
        phoneLbl.setFont(UiTheme.uiFont(Font.BOLD, 12));
        phoneLbl.setForeground(UiTheme.muted(dark));
        phoneLbl.setAlignmentX(Component.LEFT_ALIGNMENT);

        JTextField phoneF = new JTextField(store.settings.signedInPhone);
        UiTheme.styleField(phoneF, dark);
        phoneF.setFont(UiTheme.uiFont(Font.PLAIN, 14));
        phoneF.setAlignmentX(Component.LEFT_ALIGNMENT);
        phoneF.setMaximumSize(new Dimension(Integer.MAX_VALUE, 38));

        JLabel keyLbl = new JLabel("License Key (YYYYMMDD-SIGNATURE — leave empty for Free Tier):");
        keyLbl.setFont(UiTheme.uiFont(Font.BOLD, 12));
        keyLbl.setForeground(UiTheme.muted(dark));
        keyLbl.setAlignmentX(Component.LEFT_ALIGNMENT);

        JTextField keyF = new JTextField(store.settings.licenseKey);
        UiTheme.styleField(keyF, dark);
        keyF.setFont(UiTheme.monoFont(Font.PLAIN, 14));

        JButton pasteBtn = UiTheme.secondaryButton("Paste Key", dark);
        pasteBtn.addActionListener(e -> {
            try {
                Object data = Toolkit.getDefaultToolkit().getSystemClipboard().getData(DataFlavor.stringFlavor);
                if (data != null) keyF.setText(data.toString().trim());
            } catch (Exception ignored) {}
        });
        JPanel keyRow = new JPanel(new BorderLayout(8, 0));
        keyRow.setOpaque(false);
        keyRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        keyRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 38));
        keyRow.add(keyF, BorderLayout.CENTER);
        keyRow.add(pasteBtn, BorderLayout.EAST);

        JLabel errorLbl = new JLabel(" ");
        errorLbl.setForeground(UiTheme.ACCENT_RED);
        errorLbl.setFont(UiTheme.uiFont(Font.BOLD, 12));
        errorLbl.setAlignmentX(Component.LEFT_ALIGNMENT);

        JButton checkCloudBtn = UiTheme.accentButton("Check My License in Firebase", UiTheme.ACCENT_BLUE);
        checkCloudBtn.setAlignmentX(Component.LEFT_ALIGNMENT);
        checkCloudBtn.addActionListener(e -> {
            checkCloudBtn.setEnabled(false);
            errorLbl.setForeground(UiTheme.ACCENT_BLUE);
            errorLbl.setText("Checking Firebase for your issued license...");
            new SwingWorker<java.util.Map<String, Object>, Void>() {
                @Override protected java.util.Map<String, Object> doInBackground() {
                    return store.firebase.fetchCloudLicenseRecord(store.deviceId);
                }
                @Override protected void done() {
                    checkCloudBtn.setEnabled(true);
                    try {
                        java.util.Map<String, Object> rec = get();
                        String cloudStatus = rec == null ? "" : MiniJson.str(rec, "status", "");
                        if ("revoked".equalsIgnoreCase(cloudStatus)) {
                            store.revokeLocalLicense();
                            keyF.setText("");
                            errorLbl.setForeground(UiTheme.ACCENT_RED);
                            errorLbl.setText("Your license plan was removed by admin. Contact " + LicenseEngine.LICENSE_SMS_NUMBER + " to renew.");
                            return;
                        }
                        String foundKey = rec == null ? "" : MiniJson.str(rec, "license_key", "").trim().toUpperCase();
                        String foundPhone = rec == null ? "" : MiniJson.str(rec, "phone", "").trim();
                        if (!foundKey.isEmpty()) {
                            keyF.setText(foundKey);
                            if (phoneF.getText().trim().isEmpty() && !foundPhone.isEmpty()) {
                                phoneF.setText(foundPhone);
                            }
                            LicenseEngine.VerificationResult check = LicenseEngine.verify(
                                    store.deviceId, foundKey, java.time.LocalDate.now());
                            if (check.isFullAccess()) {
                                String effPhone = phoneF.getText().trim().length() >= 7
                                        ? phoneF.getText().trim()
                                        : (!foundPhone.isEmpty() ? foundPhone : "077 000 0000");
                                store.completePhoneSignIn(effPhone, check.normalizedKey);
                                JOptionPane.showMessageDialog(PhoneSignInDialog.this,
                                        "License found in Firebase!\nKey: " + check.normalizedKey
                                                + "\nFull Access unlocked until " + check.expiryDate + "!");
                                completed = true;
                                dispose();
                                return;
                            }
                            errorLbl.setForeground(UiTheme.ACCENT_RED);
                            errorLbl.setText(check.isExpired()
                                    ? "Your Firebase license key has expired. Send Device ID to " + LicenseEngine.LICENSE_SMS_NUMBER + " to renew."
                                    : "Invalid license key found in Firebase for this Device ID.");
                            return;
                        }
                        // Register pending request if user typed phone
                        String typedPhone = phoneF.getText().trim();
                        if (typedPhone.length() >= 7) {
                            Thread reg = new Thread(() -> store.firebase.upsertCloudLicense(store.deviceId, typedPhone, "", ""), "CloudLicReq");
                            reg.setDaemon(true);
                            reg.start();
                        }
                        errorLbl.setForeground(UiTheme.ACCENT_AMBER);
                        errorLbl.setText("No active license issued in Firebase yet. Click again once issued.");
                    } catch (Exception ex) {
                        errorLbl.setForeground(UiTheme.ACCENT_RED);
                        errorLbl.setText("Firebase check failed: " + ex.getMessage());
                    }
                }
            }.execute();
        });

        formCard.add(phoneLbl);
        formCard.add(Box.createVerticalStrut(4));
        formCard.add(phoneF);
        formCard.add(Box.createVerticalStrut(12));
        formCard.add(keyLbl);
        formCard.add(Box.createVerticalStrut(4));
        formCard.add(keyRow);
        formCard.add(Box.createVerticalStrut(10));
        formCard.add(checkCloudBtn);
        formCard.add(Box.createVerticalStrut(8));
        formCard.add(errorLbl);

        JPanel btnRow = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
        btnRow.setOpaque(false);
        btnRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        if (openedFromSettings) {
            JButton cancelBtn = UiTheme.secondaryButton(s.cancel(), dark);
            cancelBtn.addActionListener(e -> dispose());
            btnRow.add(cancelBtn);
        } else {
            JButton exitBtn = UiTheme.secondaryButton("Exit", dark);
            exitBtn.addActionListener(e -> System.exit(0));
            btnRow.add(exitBtn);
        }

        JButton contBtn = UiTheme.primaryButton("Continue");
        contBtn.addActionListener(e -> {
            String phone = phoneF.getText().trim();
            String key = keyF.getText().trim();
            if (phone.length() < 7) {
                errorLbl.setForeground(UiTheme.ACCENT_RED);
                errorLbl.setText("Please enter a valid phone number.");
                return;
            }
            contBtn.setEnabled(false);
            errorLbl.setForeground(UiTheme.ACCENT_BLUE);
            errorLbl.setText(key.isEmpty() ? "Checking Firebase license..." : "Verifying license key...");
            new SwingWorker<LicenseEngine.VerificationResult, Void>() {
                @Override protected LicenseEngine.VerificationResult doInBackground() {
                    return store.completePhoneSignIn(phone, key);
                }
                @Override protected void done() {
                    contBtn.setEnabled(true);
                    try {
                        LicenseEngine.VerificationResult res = get();
                        if (!key.isEmpty() && !res.isFullAccess()) {
                            errorLbl.setForeground(UiTheme.ACCENT_RED);
                            errorLbl.setText(res.isExpired()
                                    ? "This license key has expired. Send Device ID to " + LicenseEngine.LICENSE_SMS_NUMBER + " to renew."
                                    : "Invalid license key for this Device ID.");
                            return;
                        }
                        if (res.isFullAccess()) {
                            String msg = key.isEmpty()
                                    ? (res.daysRemaining <= 7
                                            ? "7-Day Free Trial activated automatically!\nValid until " + res.expiryDate + "!"
                                            : "License verified automatically from Firebase!\nFull Access unlocked until " + res.expiryDate + "!")
                                    : "Full Access unlocked until " + res.expiryDate + "!";
                            JOptionPane.showMessageDialog(PhoneSignInDialog.this, msg);
                        }
                        completed = true;
                        dispose();
                    } catch (Exception ex) {
                        errorLbl.setForeground(UiTheme.ACCENT_RED);
                        errorLbl.setText("Sign-in error: " + ex.getMessage());
                    }
                }
            }.execute();
        });
        btnRow.add(contBtn);

        root.add(headerCard);
        root.add(Box.createVerticalStrut(12));
        root.add(idBox);
        root.add(Box.createVerticalStrut(12));
        root.add(formCard);
        root.add(Box.createVerticalStrut(14));
        root.add(btnRow);

        setContentPane(root);
    }

    public boolean isCompleted() { return completed; }
}
