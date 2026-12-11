package com.fruitpos.desktop;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.text.DecimalFormat;

/**
 * Shared modern styling, Day/Night palette, formatting, and Full-Access gate dialogs.
 */
public final class UiTheme {
    public static final Color PRIMARY = new Color(0x1B, 0x7F, 0x4B);
    public static final Color PRIMARY_DARK = new Color(0x14, 0x62, 0x3A);
    public static final Color ACCENT_AMBER = new Color(0xD9, 0x77, 0x06);
    public static final Color ACCENT_BLUE = new Color(0x1D, 0x4E, 0xD8);
    public static final Color ACCENT_RED = new Color(0xDC, 0x26, 0x26);
    public static final Color ACCENT_INDIGO = new Color(0x43, 0x38, 0xCA);

    private static final DecimalFormat MONEY = new DecimalFormat("#,##0.00");

    private UiTheme() {}

    public static String money(double v) { return MONEY.format(v); }

    public static Color bg(boolean dark) { return dark ? new Color(0x14, 0x18, 0x16) : new Color(0xF4, 0xF7, 0xF5); }
    public static Color card(boolean dark) { return dark ? new Color(0x1E, 0x24, 0x21) : Color.WHITE; }
    public static Color border(boolean dark) { return dark ? new Color(0x32, 0x3D, 0x37) : new Color(0xDC, 0xE3, 0xDF); }
    public static Color text(boolean dark) { return dark ? new Color(0xEE, 0xF4, 0xF0) : new Color(0x1A, 0x22, 0x1D); }
    public static Color muted(boolean dark) { return dark ? new Color(0x9C, 0xAC, 0xA2) : new Color(0x5C, 0x6B, 0x62); }

    public static Font uiFont(int style, int size) {
        // Nirmala UI renders both Sinhala Unicode and English cleanly on Windows
        return new Font("Nirmala UI", style, size);
    }

    public static JButton primaryButton(String text) {
        JButton b = new JButton(text);
        b.setBackground(PRIMARY);
        b.setForeground(Color.WHITE);
        b.setFocusPainted(false);
        b.setFont(uiFont(Font.BOLD, 13));
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return b;
    }

    public static JButton secondaryButton(String text) {
        JButton b = new JButton(text);
        b.setFocusPainted(false);
        b.setFont(uiFont(Font.PLAIN, 13));
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return b;
    }

    public static JPanel cardPanel(boolean dark) {
        JPanel p = new JPanel();
        p.setBackground(card(dark));
        p.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(border(dark), 1),
                new EmptyBorder(12, 14, 12, 14)));
        return p;
    }

    public static void showFullAccessRequired(Component parent, DataStore store, String featureName, Runnable onActivated) {
        Strings s = store.strings();
        int choice = JOptionPane.showOptionDialog(
                parent,
                (featureName != null ? featureName + "\n\n" : "") + s.fullAccessRequired(),
                s.t("Full Access අවශ්‍යයි", "Full Access Required"),
                JOptionPane.YES_NO_OPTION,
                JOptionPane.INFORMATION_MESSAGE,
                null,
                new Object[]{s.t("Full Access සක්‍රීය කරන්න", "Activate Full Access"), s.close()},
                s.t("Full Access සක්‍රීය කරන්න", "Activate Full Access")
        );
        if (choice == 0) {
            Window owner = SwingUtilities.getWindowAncestor(parent);
            PhoneSignInDialog dlg = new PhoneSignInDialog(owner, store, true);
            dlg.setVisible(true);
            if (onActivated != null) onActivated.run();
        }
    }

    public static JPanel lockedView(DataStore store, String featureTitle, Runnable onActivated) {
        boolean dark = store.settings.darkMode;
        Strings s = store.strings();
        JPanel outer = new JPanel(new GridBagLayout());
        outer.setBackground(bg(dark));

        JPanel box = cardPanel(dark);
        box.setLayout(new BoxLayout(box, BoxLayout.Y_AXIS));
        box.setPreferredSize(new Dimension(440, 220));

        JLabel title = new JLabel(featureTitle + "  [Full Access]");
        title.setFont(uiFont(Font.BOLD, 18));
        title.setForeground(ACCENT_AMBER);
        title.setAlignmentX(Component.CENTER_ALIGNMENT);

        JTextArea desc = new JTextArea(s.fullAccessRequired());
        desc.setWrapStyleWord(true);
        desc.setLineWrap(true);
        desc.setEditable(false);
        desc.setOpaque(false);
        desc.setFont(uiFont(Font.PLAIN, 13));
        desc.setForeground(text(dark));
        desc.setMaximumSize(new Dimension(390, 90));

        JButton btn = primaryButton(s.t("Full Access සක්‍රීය කරන්න", "Activate Full Access"));
        btn.setAlignmentX(Component.CENTER_ALIGNMENT);
        btn.addActionListener(e -> showFullAccessRequired(outer, store, featureTitle, onActivated));

        box.add(Box.createVerticalStrut(12));
        box.add(title);
        box.add(Box.createVerticalStrut(14));
        box.add(desc);
        box.add(Box.createVerticalStrut(16));
        box.add(btn);

        outer.add(box);
        return outer;
    }
}
