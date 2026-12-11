package com.fruitpos.desktop;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.datatransfer.StringSelection;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * In-app diagnostic Logs viewer dialog (All / Errors / Warnings / Info with counts, Search, Copy, Export, Clear).
 */
public final class LogsDialog extends JDialog {
    private final boolean dark;
    private AppLogger.Level filterLevel = null;
    private String query = "";
    private final JTextArea logArea;
    private final UiTheme.RoundedButton allB;
    private final UiTheme.RoundedButton errB;
    private final UiTheme.RoundedButton warnB;
    private final UiTheme.RoundedButton infoB;

    public LogsDialog(Window owner, DataStore store) {
        super(owner, store.strings().navLogs() + " & Diagnostics", ModalityType.APPLICATION_MODAL);
        this.dark = store.settings.darkMode;
        setSize(820, 560);
        setLocationRelativeTo(owner);

        JPanel root = new JPanel(new BorderLayout(10, 10));
        root.setBackground(UiTheme.bg(dark));
        root.setBorder(new EmptyBorder(12, 14, 12, 14));

        JPanel top = new JPanel(new BorderLayout(8, 0));
        top.setOpaque(false);

        JPanel filters = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        filters.setOpaque(false);
        allB = (UiTheme.RoundedButton) UiTheme.secondaryButton("All", dark);
        allB.addActionListener(e -> { filterLevel = null; refresh(); });
        errB = (UiTheme.RoundedButton) UiTheme.secondaryButton("Errors", dark);
        errB.addActionListener(e -> { filterLevel = AppLogger.Level.ERROR; refresh(); });
        warnB = (UiTheme.RoundedButton) UiTheme.secondaryButton("Warnings", dark);
        warnB.addActionListener(e -> { filterLevel = AppLogger.Level.WARN; refresh(); });
        infoB = (UiTheme.RoundedButton) UiTheme.secondaryButton("Info", dark);
        infoB.addActionListener(e -> { filterLevel = AppLogger.Level.INFO; refresh(); });
        filters.add(allB);
        filters.add(errB);
        filters.add(warnB);
        filters.add(infoB);

        JPanel searchWrap = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        searchWrap.setOpaque(false);
        JTextField searchF = new JTextField(16);
        UiTheme.styleField(searchF, dark);
        searchF.addActionListener(e -> { query = searchF.getText(); refresh(); });
        JButton searchBtn = UiTheme.secondaryButton("Search", dark);
        searchBtn.addActionListener(e -> { query = searchF.getText(); refresh(); });
        searchWrap.add(searchF);
        searchWrap.add(searchBtn);

        top.add(filters, BorderLayout.WEST);
        top.add(searchWrap, BorderLayout.EAST);
        root.add(top, BorderLayout.NORTH);

        logArea = new JTextArea();
        logArea.setEditable(false);
        logArea.setFont(UiTheme.monoFont(Font.PLAIN, 12));
        logArea.setBackground(UiTheme.card(dark));
        logArea.setForeground(UiTheme.text(dark));
        logArea.setBorder(new EmptyBorder(10, 12, 10, 12));
        root.add(UiTheme.styledScroll(logArea, dark), BorderLayout.CENTER);

        JPanel foot = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 2));
        foot.setOpaque(false);
        JButton copyBtn = UiTheme.secondaryButton("Copy Logs", dark);
        copyBtn.addActionListener(e -> {
            Toolkit.getDefaultToolkit().getSystemClipboard()
                    .setContents(new StringSelection(AppLogger.get().exportText(filterLevel, query)), null);
            JOptionPane.showMessageDialog(this, "Logs copied to clipboard.");
        });
        JButton exportBtn = UiTheme.accentButton("Export .txt", UiTheme.ACCENT_TEAL);
        exportBtn.addActionListener(e -> {
            JFileChooser fc = new JFileChooser();
            String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));
            fc.setSelectedFile(new File("fruit_pos_windows_logs_" + stamp + ".txt"));
            if (fc.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
                try {
                    Files.writeString(fc.getSelectedFile().toPath(),
                            AppLogger.get().exportText(filterLevel, query), StandardCharsets.UTF_8);
                    JOptionPane.showMessageDialog(this, "Saved:\n" + fc.getSelectedFile().getAbsolutePath());
                } catch (Exception ex) {
                    JOptionPane.showMessageDialog(this, ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
                }
            }
        });
        JButton clearBtn = UiTheme.dangerButton("Clear Logs");
        clearBtn.addActionListener(e -> {
            if (JOptionPane.showConfirmDialog(this, "Clear all logs?", "Confirm", JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION) {
                AppLogger.get().clear();
                refresh();
            }
        });
        JButton closeBtn = UiTheme.primaryButton("Close");
        closeBtn.addActionListener(e -> dispose());

        foot.add(copyBtn);
        foot.add(exportBtn);
        foot.add(clearBtn);
        foot.add(closeBtn);
        root.add(foot, BorderLayout.SOUTH);

        setContentPane(root);
        refresh();
    }

    private void updateFilterStyles() {
        int allC = AppLogger.get().filter(null, "").size();
        int errC = AppLogger.get().filter(AppLogger.Level.ERROR, "").size();
        int warnC = AppLogger.get().filter(AppLogger.Level.WARN, "").size();
        int infoC = AppLogger.get().filter(AppLogger.Level.INFO, "").size();

        allB.setText("All (" + allC + ")");
        errB.setText("Errors (" + errC + ")");
        warnB.setText("Warnings (" + warnC + ")");
        infoB.setText("Info (" + infoC + ")");

        styleFilter(allB, filterLevel == null, UiTheme.PRIMARY);
        styleFilter(errB, filterLevel == AppLogger.Level.ERROR, UiTheme.ACCENT_RED);
        styleFilter(warnB, filterLevel == AppLogger.Level.WARN, UiTheme.ACCENT_AMBER);
        styleFilter(infoB, filterLevel == AppLogger.Level.INFO, UiTheme.ACCENT_BLUE);
    }

    private void styleFilter(UiTheme.RoundedButton b, boolean active, Color accent) {
        if (active) {
            b.setPalette(accent, accent.darker(), Color.WHITE, null);
        } else {
            Color fill = dark ? new Color(0x23, 0x2F, 0x29) : new Color(0xF8, 0xFA, 0xF9);
            Color hov = dark ? new Color(0x2D, 0x3D, 0x35) : new Color(0xE8, 0xF0, 0xEC);
            b.setPalette(fill, hov, UiTheme.text(dark), UiTheme.border(dark));
        }
    }

    private void refresh() {
        updateFilterStyles();
        List<AppLogger.Entry> list = AppLogger.get().filter(filterLevel, query);
        if (list.isEmpty()) {
            logArea.setText("No log entries found.");
        } else {
            StringBuilder sb = new StringBuilder();
            for (AppLogger.Entry e : list) {
                if (sb.length() > 0) sb.append("\n\n");
                sb.append(e.formatLine());
            }
            logArea.setText(sb.toString());
            logArea.setCaretPosition(0);
        }
    }
}
