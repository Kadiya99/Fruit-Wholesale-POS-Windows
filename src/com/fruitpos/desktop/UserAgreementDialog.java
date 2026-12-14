package com.fruitpos.desktop;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;

/**
 * First-launch User Agreement & Terms of Use modal dialog (and Settings viewer).
 */
public final class UserAgreementDialog extends JDialog {
    private boolean accepted = false;

    public UserAgreementDialog(Window owner, DataStore store, boolean readOnly) {
        super(owner,
                store.strings().t("පරිශීලක ගිවිසුම සහ භාවිත නියමයන්", "User Agreement & Terms of Use"),
                ModalityType.APPLICATION_MODAL);
        boolean dark = store.settings.darkMode;
        Strings s = store.strings();

        setSize(580, 500);
        setLocationRelativeTo(owner);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);

        JPanel root = new JPanel(new BorderLayout(12, 12));
        root.setBackground(UiTheme.bg(dark));
        root.setBorder(new EmptyBorder(18, 20, 16, 20));

        JPanel head = new JPanel();
        head.setOpaque(false);
        head.setLayout(new BoxLayout(head, BoxLayout.Y_AXIS));
        JLabel title = new JLabel(s.t("පරිශීලක ගිවිසුම (User Agreement)", "User Agreement & Terms of Use"));
        title.setFont(UiTheme.uiFont(Font.BOLD, 19));
        title.setForeground(UiTheme.PRIMARY);
        JLabel sub = new JLabel("Fruit Wholesale POS • v" + Models.APP_VERSION);
        sub.setFont(UiTheme.uiFont(Font.PLAIN, 12));
        sub.setForeground(UiTheme.muted(dark));
        head.add(title);
        head.add(Box.createVerticalStrut(4));
        head.add(sub);
        root.add(head, BorderLayout.NORTH);

        String terms = "FRUIT WHOLESALE POS — USER AGREEMENT & TERMS OF USE\n"
                + "=====================================================\n\n"
                + "1. License & Permitted Use\n"
                + "   • Fruit Wholesale POS is licensed per device (Device ID) under Free Tier or Full Access plans.\n"
                + "   • Full Access license keys are non-transferable and valid for the activated plan duration.\n"
                + "   • Attempting to bypass licensing, reverse-engineer keys, or redistribute paid features is prohibited.\n\n"
                + "2. Data Ownership & Backups\n"
                + "   • All business records (sales, stocks, vendors, customers, settlements) belong to you.\n"
                + "   • Data is stored offline on your computer. Optional Firebase Sync & Google Drive Cloud Backup\n"
                + "     are provided for convenience; you are responsible for keeping regular backups.\n\n"
                + "3. Billing, Financial Accuracy & Tax Responsibility\n"
                + "   • Please verify receipt amounts, discounts, bank details, and vendor settlements before printing.\n"
                + "   • Non-Stock Quick Bills are standalone print slips and do not affect stock or financial ledgers.\n\n"
                + "4. Updates & Support\n"
                + "   • Official updates are published via GitHub Releases.\n"
                + "   • For licensing & technical support: Harshana (+94750750651).\n\n"
                + "සිංහල සාරාංශය:\n"
                + "• මෙම මෘදුකාංගය ඔබේ උපාංගය සඳහා බලපත්‍රගත කර ඇති අතර ඔබේ ව්‍යාපාරික දත්ත සියල්ල ඔබටම අයත් වේ.\n"
                + "• දත්ත සුරක්ෂිත කිරීම සඳහා නිතිපතා Backup ලබා ගැනීම ඔබේ වගකීමකි.\n"
                + "• සේවා සහ බලපත්‍ර සහාය සඳහා: +94750750651 (Harshana).";

        JTextArea area = new JTextArea(terms);
        area.setEditable(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setFont(UiTheme.uiFont(Font.PLAIN, 13));
        area.setBackground(UiTheme.card(dark));
        area.setForeground(UiTheme.text(dark));
        area.setBorder(new EmptyBorder(12, 14, 12, 14));
        area.setCaretPosition(0);
        root.add(UiTheme.styledScroll(area, dark), BorderLayout.CENTER);

        JPanel foot = new JPanel(new BorderLayout(8, 8));
        foot.setOpaque(false);

        if (readOnly) {
            JPanel btns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
            btns.setOpaque(false);
            JButton closeBtn = UiTheme.primaryButton(s.close());
            closeBtn.addActionListener(e -> dispose());
            btns.add(closeBtn);
            foot.add(btns, BorderLayout.SOUTH);
        } else {
            JCheckBox agreeCb = new JCheckBox(s.t(
                    "මම ඉහත පරිශීලක ගිවිසුම කියවා එයට එකඟ වෙමි",
                    "I have read and agree to the User Agreement & Terms of Use"));
            agreeCb.setOpaque(false);
            agreeCb.setForeground(UiTheme.text(dark));
            agreeCb.setFont(UiTheme.uiFont(Font.BOLD, 13));
            foot.add(agreeCb, BorderLayout.NORTH);

            JPanel btns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
            btns.setOpaque(false);
            JButton declineBtn = UiTheme.secondaryButton(s.t("පිටවන්න", "Decline & Exit"), dark);
            declineBtn.addActionListener(e -> {
                accepted = false;
                dispose();
            });
            JButton acceptBtn = UiTheme.primaryButton(s.t("එකඟ වී ඉදිරියට යන්න", "Accept & Continue"));
            acceptBtn.setEnabled(false);
            agreeCb.addActionListener(e -> acceptBtn.setEnabled(agreeCb.isSelected()));
            acceptBtn.addActionListener(e -> {
                store.acceptUserAgreement();
                accepted = true;
                dispose();
            });
            btns.add(declineBtn);
            btns.add(acceptBtn);
            foot.add(btns, BorderLayout.SOUTH);
        }

        root.add(foot, BorderLayout.SOUTH);
        setContentPane(root);
    }

    public boolean isAccepted() {
        return accepted;
    }
}
