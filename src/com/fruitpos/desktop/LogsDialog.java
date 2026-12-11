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
 * In-app diagnostic Logs viewer dialog (All / Errors / Warnings / Info, Search, Copy, Export, Clear).
 */
public final class LogsDialog extends JDialog {
    private AppLogger.Level filterLevel = null;
    private String query = "";
    private JTextArea logArea;

    public LogsDialog(Window owner, DataStore store) {
        super(owner, store.strings().navLogs() + " & Diagnostics", ModalityType.APPLICATION_MODAL);
        setSize(760, 540);
        setLocationRelativeTo(owner);
        setLayout(new BorderLayout(8, 8));

        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 6));
        JTextField searchF = new JTextField(18);
        searchF.addActionListener(e -> { query = searchF.getText(); refresh(); });
        JButton searchBtn = UiTheme.secondaryButton("Search");
        searchBtn.addActionListener(e -> { query = searchF.getText(); refresh(); });

        JButton allB = UiTheme.secondaryButton("All");
        allB.addActionListener(e -> { filterLevel = null; refresh(); });
        JButton errB = UiTheme.secondaryButton("Errors");
        errB.addActionListener(e -> { filterLevel = AppLogger.Level.ERROR; refresh(); });
        JButton warnB = UiTheme.secondaryButton("Warnings");
        warnB.addActionListener(e -> { filterLevel = AppLogger.Level.WARN; refresh(); });
        JButton infoB = UiTheme.secondaryButton("Info");
        infoB.addActionListener(e -> { filterLevel = AppLogger.Level.INFO; refresh(); });

        top.add(allB); top.add(errB); top.add(warnB); top.add(infoB);
        top.add(searchF); top.add(searchBtn);
        add(top, BorderLayout.NORTH);

        logArea = new JTextArea();
        logArea.setEditable(false);
        logArea.setFont(new Font("Consolas", Font.PLAIN, 12));
        logArea.setBorder(new EmptyBorder(8, 10, 8, 10));
        add(new JScrollPane(logArea), BorderLayout.CENTER);

        JPanel foot = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 6));
        JButton copyBtn = UiTheme.secondaryButton("Copy Logs");
        copyBtn.addActionListener(e -> {
            Toolkit.getDefaultToolkit().getSystemClipboard()
                    .setContents(new StringSelection(AppLogger.get().exportText(filterLevel, query)), null);
            JOptionPane.showMessageDialog(this, "Logs copied to clipboard.");
        });
        JButton exportBtn = UiTheme.secondaryButton("Export .txt");
        exportBtn.addActionListener(e -> {
            JFileChooser fc = new JFileChooser();
            String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));
            fc.setSelectedFile(new File("fruit_pos_windows_logs_" + stamp + ".txt"));
            if (fc.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
                try {
                    Files.writeString(fc.getSelectedFile().toPath(),
                            AppLogger.get().exportText(filterLevel, query), StandardCharsets.UTF_8);
                    JOptionPane.showMessageDialog(this, "Saved: " + fc.getSelectedFile().getAbsolutePath());
                } catch (Exception ex) {
                    JOptionPane.showMessageDialog(this, ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
                }
            }
        });
        JButton clearBtn = UiTheme.secondaryButton("Clear Logs");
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
        add(foot, BorderLayout.SOUTH);

        refresh();
    }

    private void refresh() {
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
