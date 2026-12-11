package com.fruitpos.desktop;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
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
        setSize(520, 510);
        setLocationRelativeTo(owner);
        setDefaultCloseOperation(openedFromSettings ? DISPOSE_ON_CLOSE : DO_NOTHING_ON_CLOSE);

        Strings s = store.strings();
        JPanel root = new JPanel();
        root.setLayout(new BoxLayout(root, BoxLayout.Y_AXIS));
        root.setBorder(new EmptyBorder(16, 18, 16, 18));

        JLabel title = new JLabel(s.appTitle() + "  (Windows v" + Models.APP_VERSION + ")");
        title.setFont(UiTheme.uiFont(Font.BOLD, 18));
        title.setForeground(UiTheme.PRIMARY);
        title.setAlignmentX(Component.LEFT_ALIGNMENT);

        JLabel planLbl = new JLabel("Current Plan: " + (store.isFullAccess()
                ? "Full Access (Valid until " + store.license.expiryDate + ", " + store.license.daysRemaining + " days left)"
                : (store.license.isExpired() ? "License Expired" : "Free Tier")));
        planLbl.setFont(UiTheme.uiFont(Font.BOLD, 13));
        planLbl.setForeground(store.isFullAccess() ? UiTheme.PRIMARY : UiTheme.ACCENT_AMBER);
        planLbl.setAlignmentX(Component.LEFT_ALIGNMENT);

        // Device ID Card
        JPanel idBox = new JPanel(new BorderLayout(8, 6));
        idBox.setBorder(BorderFactory.createTitledBorder("Unique Device ID (Send via SMS to " + LicenseEngine.LICENSE_SMS_NUMBER + ")"));
        idBox.setMaximumSize(new Dimension(Integer.MAX_VALUE, 115));
        idBox.setAlignmentX(Component.LEFT_ALIGNMENT);

        JTextField idField = new JTextField(store.deviceId);
        idField.setEditable(false);
        idField.setFont(new Font("Consolas", Font.BOLD, 16));
        JButton copyBtn = UiTheme.secondaryButton("Copy ID");
        copyBtn.addActionListener(e -> {
            Toolkit.getDefaultToolkit().getSystemClipboard()
                    .setContents(new StringSelection(store.deviceId), null);
            JOptionPane.showMessageDialog(this, "Device ID copied: " + store.deviceId);
        });
        JPanel idRow = new JPanel(new BorderLayout(8, 0));
        idRow.add(idField, BorderLayout.CENTER);
        idRow.add(copyBtn, BorderLayout.EAST);

        JLabel smsInstr = new JLabel(
                "<html>Send this Device ID via SMS to <b>" + LicenseEngine.LICENSE_SMS_NUMBER
                        + "</b> to receive your 365-day annual license key.</html>");
        smsInstr.setFont(UiTheme.uiFont(Font.PLAIN, 12));
        idBox.add(idRow, BorderLayout.NORTH);
        idBox.add(smsInstr, BorderLayout.CENTER);

        // Phone + License Form
        JPanel form = new JPanel(new GridLayout(0, 1, 6, 6));
        form.setAlignmentX(Component.LEFT_ALIGNMENT);
        form.setMaximumSize(new Dimension(Integer.MAX_VALUE, 200));

        JTextField phoneF = new JTextField(store.settings.signedInPhone);
        phoneF.setFont(UiTheme.uiFont(Font.PLAIN, 14));
        JTextField keyF = new JTextField(store.settings.licenseKey);
        keyF.setFont(new Font("Consolas", Font.PLAIN, 14));

        JLabel errorLbl = new JLabel(" ");
        errorLbl.setForeground(UiTheme.ACCENT_RED);
        errorLbl.setFont(UiTheme.uiFont(Font.BOLD, 12));

        form.add(new JLabel("Your Phone Number (e.g. 077 123 4567):"));
        form.add(phoneF);
        form.add(new JLabel("License Key (YYYYMMDD-SIGNATURE — leave empty for Free Tier):"));
        form.add(keyF);
        form.add(errorLbl);

        JPanel btnRow = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
        btnRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        if (openedFromSettings) {
            JButton cancelBtn = UiTheme.secondaryButton(s.cancel());
            cancelBtn.addActionListener(e -> dispose());
            btnRow.add(cancelBtn);
        } else {
            JButton exitBtn = UiTheme.secondaryButton("Exit");
            exitBtn.addActionListener(e -> System.exit(0));
            btnRow.add(exitBtn);
        }

        JButton contBtn = UiTheme.primaryButton("Continue");
        contBtn.addActionListener(e -> {
            String phone = phoneF.getText().trim();
            String key = keyF.getText().trim();
            if (phone.length() < 7) {
                errorLbl.setText("Please enter a valid phone number.");
                return;
            }
            LicenseEngine.VerificationResult res = store.completePhoneSignIn(phone, key);
            if (!key.isEmpty() && !res.isFullAccess()) {
                errorLbl.setText(res.isExpired()
                        ? "This license key has expired. Send Device ID to " + LicenseEngine.LICENSE_SMS_NUMBER + " to renew."
                        : "Invalid license key for this Device ID.");
                return;
            }
            if (res.isFullAccess()) {
                JOptionPane.showMessageDialog(this, "Full Access unlocked until " + res.expiryDate + "!");
            }
            completed = true;
            dispose();
        });
        btnRow.add(contBtn);

        root.add(title);
        root.add(Box.createVerticalStrut(6));
        root.add(planLbl);
        root.add(Box.createVerticalStrut(12));
        root.add(idBox);
        root.add(Box.createVerticalStrut(12));
        root.add(form);
        root.add(Box.createVerticalStrut(12));
        root.add(btnRow);

        add(root);
    }

    public boolean isCompleted() { return completed; }
}
