package com.fruitpos.desktop;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.TableModelEvent;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/**
 * Standalone Non-Stock Quick Bill Dialog:
 * Editable Item Name, Quantity, Price, and Box Count rows.
 * Prints directly without adding an invoice number and WITHOUT touching stock or sales DB.
 */
public final class NonStockBillDialog extends JDialog {
    private final DataStore store;
    private final DefaultTableModel model;
    private final JTable table;
    private final JTextField customerField;
    private final JTextField notesField;
    private final JLabel totalLabel;
    private final JLabel boxesLabel;

    public NonStockBillDialog(Window owner, DataStore store) {
        super(owner, store.strings().t("තොග රහිත බිල (Non-Stock Bill)", "Non-Stock Quick Bill"),
                ModalityType.APPLICATION_MODAL);
        this.store = store;
        boolean dark = store.settings.darkMode;
        Strings s = store.strings();

        setSize(760, 560);
        setLocationRelativeTo(owner);

        JPanel root = new JPanel(new BorderLayout(12, 12));
        root.setBackground(UiTheme.bg(dark));
        root.setBorder(new EmptyBorder(16, 18, 16, 18));

        // Header + info banner
        JPanel top = new JPanel();
        top.setOpaque(false);
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));

        JLabel info = new JLabel(s.t(
                "මෙම බිල තොග පද්ධතියට හෝ වාර්තාවලට බල නොපාන අතර බිල් අංකයක් (Invoice No) ඇතුළත් නොවේ.",
                "Standalone quick bill — does NOT affect stock or sales records, and prints with NO invoice number."));
        info.setFont(UiTheme.uiFont(Font.BOLD, 12));
        info.setForeground(UiTheme.ACCENT_AMBER);
        info.setAlignmentX(Component.LEFT_ALIGNMENT);
        top.add(info);
        top.add(Box.createVerticalStrut(10));

        JPanel meta = new JPanel(new GridLayout(1, 4, 10, 0));
        meta.setOpaque(false);
        customerField = new JTextField();
        UiTheme.styleField(customerField, dark);
        notesField = new JTextField();
        UiTheme.styleField(notesField, dark);

        JLabel cLbl = new JLabel(s.t("ගැනුම්කරුගේ නම (විකල්ප):", "Customer Name (Optional):"));
        cLbl.setForeground(UiTheme.muted(dark));
        JLabel nLbl = new JLabel(s.t("සටහන් (විකල්ප):", "Notes (Optional):"));
        nLbl.setForeground(UiTheme.muted(dark));

        meta.add(cLbl);
        meta.add(customerField);
        meta.add(nLbl);
        meta.add(notesField);
        meta.setAlignmentX(Component.LEFT_ALIGNMENT);
        top.add(meta);
        root.add(top, BorderLayout.NORTH);

        // Editable Table: Item Name, Quantity, Price (Rs.), Box Count, Line Total (Rs.)
        model = new DefaultTableModel(new String[]{
            s.t("අයිතමයේ නම (Item Name)", "Item Name"),
            s.t("ප්‍රමාණය (Qty)", "Quantity"),
            s.t("මිල (Price Rs.)", "Price (Rs.)"),
            s.t("පෙට්ටි ගණන (Box Count)", "Box Count"),
            s.t("එකතුව (Total Rs.)", "Total (Rs.)")
        }, 0) {
            @Override public boolean isCellEditable(int row, int col) {
                return col < 4;
            }
        };
        model.addRow(new Object[]{"", "1", "0", "0", "0.00"});

        table = new JTable(model);
        UiTheme.styleTable(table, dark, 1, 2, 3, 4);
        table.setRowHeight(32);
        table.putClientProperty("terminateEditOnFocusLost", Boolean.TRUE);

        totalLabel = new JLabel(s.t("මුළු එකතුව", "Grand Total") + ": Rs. 0.00");
        totalLabel.setFont(UiTheme.uiFont(Font.BOLD, 18));
        totalLabel.setForeground(UiTheme.PRIMARY);
        boxesLabel = new JLabel(s.t("මුළු පෙට්ටි", "Total Boxes") + ": 0");
        boxesLabel.setFont(UiTheme.uiFont(Font.BOLD, 13));
        boxesLabel.setForeground(UiTheme.muted(dark));

        final boolean[] recalculating = {false};
        model.addTableModelListener(e -> {
            if (recalculating[0]) return;
            if (e.getType() == TableModelEvent.UPDATE || e.getType() == TableModelEvent.INSERT
                    || e.getType() == TableModelEvent.DELETE) {
                recalculating[0] = true;
                try {
                    recomputeTotals();
                } finally {
                    recalculating[0] = false;
                }
            }
        });

        JPanel center = UiTheme.cardPanel(dark);
        center.setLayout(new BorderLayout(8, 8));
        center.add(UiTheme.styledScroll(table, dark), BorderLayout.CENTER);

        JPanel rowActions = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        rowActions.setOpaque(false);
        JButton addRowBtn = UiTheme.secondaryButton("+ " + s.t("අයිතමයක් එක් කරන්න", "Add Row"), dark);
        addRowBtn.addActionListener(e -> {
            stopEditing();
            model.addRow(new Object[]{"", "1", "0", "0", "0.00"});
        });
        JButton delRowBtn = UiTheme.dangerButton(s.t("තෝරාගත් පේළිය මකන්න", "Remove Row"));
        delRowBtn.addActionListener(e -> {
            stopEditing();
            int r = table.getSelectedRow();
            if (r >= 0 && model.getRowCount() > 1) {
                model.removeRow(r);
                recomputeTotals();
            }
        });
        rowActions.add(addRowBtn);
        rowActions.add(delRowBtn);
        center.add(rowActions, BorderLayout.SOUTH);
        root.add(center, BorderLayout.CENTER);

        // Footer: Totals + Preview / Print
        JPanel foot = new JPanel(new BorderLayout(10, 6));
        foot.setOpaque(false);

        JPanel totBox = new JPanel();
        totBox.setOpaque(false);
        totBox.setLayout(new BoxLayout(totBox, BoxLayout.Y_AXIS));
        totBox.add(totalLabel);
        totBox.add(boxesLabel);
        foot.add(totBox, BorderLayout.WEST);

        JPanel btns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
        btns.setOpaque(false);
        JButton previewBtn = UiTheme.secondaryButton(s.t("බිල පරීක්ෂා කරන්න", "Preview Bill"), dark);
        previewBtn.addActionListener(e -> handlePrint(false));
        JButton printBtn = UiTheme.primaryButton(s.t("මුද්‍රණය කරන්න", "Print Now"));
        printBtn.addActionListener(e -> handlePrint(true));
        JButton closeBtn = UiTheme.secondaryButton(s.close(), dark);
        closeBtn.addActionListener(e -> dispose());
        btns.add(previewBtn);
        btns.add(printBtn);
        btns.add(closeBtn);
        foot.add(btns, BorderLayout.EAST);

        root.add(foot, BorderLayout.SOUTH);
        setContentPane(root);
    }

    private void stopEditing() {
        if (table.isEditing()) {
            table.getCellEditor().stopCellEditing();
        }
    }

    private double parseD(Object v) {
        try {
            return Math.max(0.0, Double.parseDouble(String.valueOf(v).trim().replace(",", "")));
        } catch (Exception e) {
            return 0.0;
        }
    }

    private int parseI(Object v) {
        try {
            return Math.max(0, Integer.parseInt(String.valueOf(v).trim()));
        } catch (Exception e) {
            return 0;
        }
    }

    private void recomputeTotals() {
        double grand = 0.0;
        int boxes = 0;
        for (int r = 0; r < model.getRowCount(); r++) {
            double qty = parseD(model.getValueAt(r, 1));
            double price = parseD(model.getValueAt(r, 2));
            int bx = parseI(model.getValueAt(r, 3));
            double mul = qty > 0 ? qty : (bx > 0 ? bx : 1);
            double line = DataStore.round2(mul * price);
            model.setValueAt(UiTheme.money(line), r, 4);
            grand += line;
            boxes += bx;
        }
        Strings s = store.strings();
        totalLabel.setText(s.t("මුළු එකතුව", "Grand Total") + ": Rs. " + UiTheme.money(grand));
        boxesLabel.setText(s.t("මුළු පෙට්ටි", "Total Boxes") + ": " + boxes);
    }

    private List<ReceiptPrinter.NonStockBillItem> collectItems() {
        stopEditing();
        List<ReceiptPrinter.NonStockBillItem> out = new ArrayList<>();
        for (int r = 0; r < model.getRowCount(); r++) {
            String name = String.valueOf(model.getValueAt(r, 0)).trim();
            double qty = parseD(model.getValueAt(r, 1));
            double price = parseD(model.getValueAt(r, 2));
            int bx = parseI(model.getValueAt(r, 3));
            if (name.isEmpty()) continue;
            if (qty <= 0 && bx <= 0) qty = 1;
            out.add(new ReceiptPrinter.NonStockBillItem(name, qty, price, bx));
        }
        return out;
    }

    private void handlePrint(boolean printDirectly) {
        List<ReceiptPrinter.NonStockBillItem> items = collectItems();
        if (items.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Enter at least one item name to print.");
            return;
        }
        BufferedImage img = ReceiptPrinter.renderNonStockBillReceipt(
                items, customerField.getText(), notesField.getText(), store.settings, store.strings());
        if (printDirectly) {
            try {
                ReceiptPrinter.printUsingSettings(img, store.settings);
                JOptionPane.showMessageDialog(this, store.strings().t("මුද්‍රණය සාර්ථකයි!", "Non-Stock Bill printed!"));
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "Printer error: " + ex.getMessage());
                ReceiptPrinter.showPreviewDialog(this, store, img, "Non_Stock_Bill");
            }
        } else {
            ReceiptPrinter.showPreviewDialog(this, store, img, "Non_Stock_Bill");
        }
    }
}
