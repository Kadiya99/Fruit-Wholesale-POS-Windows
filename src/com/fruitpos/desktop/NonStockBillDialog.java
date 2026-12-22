package com.fruitpos.desktop;

import com.fruitpos.desktop.Models.NonStockBillRecord;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.TableModelEvent;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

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
        JButton histBtn = UiTheme.secondaryButton(s.history() + " (" + store.nonStockBills.size() + ")", dark);
        histBtn.addActionListener(e -> openHistoryDialog());
        JButton previewBtn = UiTheme.secondaryButton(s.t("බිල පරීක්ෂා කරන්න", "Preview Bill"), dark);
        previewBtn.addActionListener(e -> handlePrint(false));
        JButton printBtn = UiTheme.primaryButton(s.t("මුද්‍රණය කරන්න", "Print Now"));
        printBtn.addActionListener(e -> handlePrint(true));
        JButton closeBtn = UiTheme.secondaryButton(s.close(), dark);
        closeBtn.addActionListener(e -> dispose());
        btns.add(histBtn);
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
        // Save to Non-Stock Bills history (does NOT touch sales, stock, or invoice numbers)
        store.saveNonStockBill(customerField.getText(), notesField.getText(), items);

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

    @SuppressWarnings("unchecked")
    private List<ReceiptPrinter.NonStockBillItem> parseRecordItems(NonStockBillRecord rec) {
        List<ReceiptPrinter.NonStockBillItem> out = new ArrayList<>();
        try {
            Object parsed = MiniJson.parse(rec.itemsJson);
            if (parsed instanceof List<?>) {
                for (Object o : (List<?>) parsed) {
                    if (o instanceof Map<?, ?>) {
                        Map<String, Object> m = (Map<String, Object>) o;
                        out.add(new ReceiptPrinter.NonStockBillItem(
                                MiniJson.str(m, "item_name", ""),
                                MiniJson.numDouble(m, "quantity", 0.0),
                                MiniJson.numDouble(m, "unit_price", 0.0),
                                MiniJson.numInt(m, "boxes", 0)
                        ));
                    }
                }
            }
        } catch (Exception ignored) {}
        return out;
    }

    private void openHistoryDialog() {
        Strings s = store.strings();
        boolean dark = store.settings.darkMode;
        DateTimeFormatter dtFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

        JDialog dlg = new JDialog(this, s.t("තොග-රහිත බිල්පත් ඉතිහාසය", "Non-Stock Bills History"),
                ModalityType.APPLICATION_MODAL);
        dlg.setSize(720, 480);
        dlg.setLocationRelativeTo(this);
        JPanel root = new JPanel(new BorderLayout(8, 10));
        root.setBackground(UiTheme.bg(dark));
        root.setBorder(new EmptyBorder(14, 16, 14, 16));

        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        top.setOpaque(false);
        JLabel dateLbl = new JLabel(s.t("දිනය තෝරන්න (YYYY-MM-DD):", "Select Date (YYYY-MM-DD):"));
        dateLbl.setFont(UiTheme.uiFont(Font.BOLD, 12));
        dateLbl.setForeground(UiTheme.text(dark));
        JTextField dateField = new JTextField("", 11);
        UiTheme.styleField(dateField, dark);
        JButton todayBtn = UiTheme.secondaryButton(s.t("අද", "Today"), dark);
        JButton filterBtn = UiTheme.secondaryButton(s.t("පෙරහන් කරන්න", "Filter"), dark);
        JButton allBtn = UiTheme.secondaryButton(s.t("සියලු දින", "All Dates"), dark);
        top.add(dateLbl);
        top.add(dateField);
        top.add(filterBtn);
        top.add(todayBtn);
        top.add(allBtn);
        root.add(top, BorderLayout.NORTH);

        String[] cols = {"Date / Time", "Customer", "Items", "Boxes", "Total (Rs.)"};
        DefaultTableModel tm = new DefaultTableModel(cols, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        JTable tbl = new JTable(tm);
        UiTheme.styleTable(tbl, dark, 2, 3, 4);
        tbl.setRowHeight(32);

        List<NonStockBillRecord> currentList = new ArrayList<>();
        Runnable reload = () -> {
            tm.setRowCount(0);
            currentList.clear();
            LocalDate filterDate = null;
            String raw = dateField.getText().trim();
            if (!raw.isEmpty()) {
                try {
                    filterDate = LocalDate.parse(raw);
                } catch (Exception ex) {
                    JOptionPane.showMessageDialog(dlg, "Use YYYY-MM-DD date format (e.g. " + LocalDate.now() + ").");
                    return;
                }
            }
            for (NonStockBillRecord rec : store.getNonStockBills(filterDate)) {
                currentList.add(rec);
                List<ReceiptPrinter.NonStockBillItem> its = parseRecordItems(rec);
                String cust = rec.customerName.isEmpty() ? s.walkInCustomer() : rec.customerName;
                tm.addRow(new Object[]{
                    dtFmt.format(Models.parseIso(rec.createdAt)),
                    cust,
                    its.size() + " items",
                    rec.totalBoxes,
                    UiTheme.money(rec.totalAmount)
                });
            }
        };
        filterBtn.addActionListener(e -> reload.run());
        dateField.addActionListener(e -> reload.run());
        todayBtn.addActionListener(e -> { dateField.setText(LocalDate.now().toString()); reload.run(); });
        allBtn.addActionListener(e -> { dateField.setText(""); reload.run(); });
        reload.run();

        root.add(UiTheme.styledScroll(tbl, dark), BorderLayout.CENTER);

        JPanel foot = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 2));
        foot.setOpaque(false);
        JButton printSelBtn = UiTheme.primaryButton(s.t("නැවත මුද්‍රණය / බලන්න", "Preview / Reprint"));
        printSelBtn.addActionListener(e -> {
            int row = tbl.getSelectedRow();
            if (row < 0 || row >= currentList.size()) return;
            NonStockBillRecord rec = currentList.get(row);
            BufferedImage img = ReceiptPrinter.renderNonStockBillReceipt(
                    parseRecordItems(rec), rec.customerName, rec.notes, store.settings, s);
            ReceiptPrinter.showPreviewDialog(dlg, store, img, "Non_Stock_Bill");
        });
        JButton removeBtn = UiTheme.dangerButton(s.t("ඉතිහාසයෙන් ඉවත් කරන්න", "Remove from History"));
        removeBtn.addActionListener(e -> {
            int row = tbl.getSelectedRow();
            if (row < 0 || row >= currentList.size()) return;
            NonStockBillRecord rec = currentList.get(row);
            int ok = JOptionPane.showConfirmDialog(dlg,
                    s.t("මෙම තොග-රහිත බිල ඉතිහාසයෙන් මකා දමන්නද?", "Remove this Non-Stock Bill from history?"),
                    s.t("ඉවත් කරන්න", "Remove"), JOptionPane.YES_NO_OPTION);
            if (ok == JOptionPane.YES_OPTION) {
                store.deleteNonStockBill(rec.id);
                reload.run();
            }
        });
        JButton closeBtn = UiTheme.secondaryButton(s.close(), dark);
        closeBtn.addActionListener(e -> dlg.dispose());
        foot.add(printSelBtn);
        foot.add(removeBtn);
        foot.add(closeBtn);
        root.add(foot, BorderLayout.SOUTH);

        dlg.setContentPane(root);
        dlg.setVisible(true);
    }
}
