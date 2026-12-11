package com.fruitpos.desktop;

import com.fruitpos.desktop.Models.*;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Item Returns dialog with Return History.
 * Processing any return automatically removes that bill from Dashboard's Recent Bills.
 */
public final class ReturnsDialog extends JDialog {
    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    public ReturnsDialog(Window owner, DataStore store, Sale initialSale) {
        super(owner, store.strings().returnItem(), ModalityType.APPLICATION_MODAL);
        setSize(700, 520);
        setLocationRelativeTo(owner);
        Strings s = store.strings();

        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab(s.returnItem(), buildReturnTab(store, initialSale));
        tabs.addTab(s.t("ආපසු ඉතිහාසය", "Return History") + " (" + store.saleReturns.size() + ")", buildHistoryTab(store));
        add(tabs, BorderLayout.CENTER);

        JPanel foot = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        JButton close = UiTheme.secondaryButton(s.close());
        close.addActionListener(e -> dispose());
        foot.add(close);
        add(foot, BorderLayout.SOUTH);
    }

    private JPanel buildReturnTab(DataStore store, Sale initialSale) {
        Strings s = store.strings();
        JPanel p = new JPanel(new BorderLayout(10, 10));
        p.setBorder(new EmptyBorder(12, 12, 12, 12));

        JComboBox<String> saleCombo = new JComboBox<>();
        List<Sale> allSales = store.sales;
        int initIdx = 0;
        for (int i = 0; i < allSales.size(); i++) {
            Sale sl = allSales.get(i);
            saleCombo.addItem(sl.invoiceNo + " • " + sl.customerName + " (Rs. " + UiTheme.money(sl.totalAmount) + ")");
            if (initialSale != null && sl.id == initialSale.id) initIdx = i;
        }

        DefaultTableModel tm = new DefaultTableModel(new String[]{"Fruit", "Batch", "Sold Qty", "Unit Price", "Total (Rs.)"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        JTable table = new JTable(tm);
        table.setRowHeight(26);

        Runnable reloadItems = () -> {
            tm.setRowCount(0);
            int idx = saleCombo.getSelectedIndex();
            if (idx < 0 || idx >= allSales.size()) return;
            for (SaleItem it : allSales.get(idx).items) {
                String fruit = Models.resolveFruitForLang(it.fruitName, store.settings.language);
                String qty = it.pricedByBox ? (it.crates + " Boxes") : String.format("%.2f Kg", it.weightKg);
                tm.addRow(new Object[]{fruit, it.batchCode, qty, UiTheme.money(it.unitPrice), UiTheme.money(it.lineTotal)});
            }
        };
        saleCombo.addActionListener(e -> reloadItems.run());
        if (!allSales.isEmpty()) {
            saleCombo.setSelectedIndex(initIdx);
            reloadItems.run();
        }

        JButton returnBtn = UiTheme.primaryButton(s.returnItem());
        returnBtn.addActionListener(e -> {
            int sIdx = saleCombo.getSelectedIndex();
            int iIdx = table.getSelectedRow();
            if (sIdx < 0 || iIdx < 0) {
                JOptionPane.showMessageDialog(this, "Select a bill and an item row first.");
                return;
            }
            Sale sale = allSales.get(sIdx);
            SaleItem item = sale.items.get(iIdx);
            double maxQty = item.pricedByBox
                    ? (item.crates - store.getReturnedCratesForItem(item.id))
                    : (item.weightKg - store.getReturnedWeightForItem(item.id));
            if (maxQty <= 0.001) {
                JOptionPane.showMessageDialog(this, "This item has already been fully returned.");
                return;
            }

            JTextField qtyF = new JTextField(item.pricedByBox ? String.valueOf((int) maxQty) : String.format("%.2f", maxQty));
            JComboBox<String> modeCb = new JComboBox<>(sale.customerId != null
                    ? new String[]{"Cash Refund", "Deduct from Credit"}
                    : new String[]{"Cash Refund"});
            JCheckBox restockCb = new JCheckBox("Add back to Batch stock", true);
            JTextField reasonF = new JTextField();

            JPanel form = new JPanel(new GridLayout(7, 1, 4, 4));
            form.add(new JLabel("Return Quantity (" + (item.pricedByBox ? "Boxes" : "Kg") + ", max " + maxQty + ")"));
            form.add(qtyF);
            form.add(new JLabel("Refund Mode"));
            form.add(modeCb);
            form.add(restockCb);
            form.add(new JLabel("Reason"));
            form.add(reasonF);

            if (JOptionPane.showConfirmDialog(this, form, s.returnItem(), JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION) {
                try {
                    double q = Double.parseDouble(qtyF.getText().trim());
                    String mode = modeCb.getSelectedIndex() == 1 ? "reduce_credit" : "cash";
                    SaleReturn sr = store.createSaleReturn(
                            sale, item,
                            item.pricedByBox ? 0.0 : q,
                            item.pricedByBox ? (int) Math.round(q) : 0,
                            mode, restockCb.isSelected(), reasonF.getText().trim()
                    );
                    ReceiptPrinter.showPreviewDialog(this, store,
                            ReceiptPrinter.renderReturnReceipt(sr, store.settings, s), sr.returnNo);
                    dispose();
                } catch (Exception ex) {
                    JOptionPane.showMessageDialog(this, ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
                }
            }
        });

        p.add(saleCombo, BorderLayout.NORTH);
        p.add(new JScrollPane(table), BorderLayout.CENTER);
        JPanel foot = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        foot.add(returnBtn);
        p.add(foot, BorderLayout.SOUTH);
        return p;
    }

    private JPanel buildHistoryTab(DataStore store) {
        JPanel p = new JPanel(new BorderLayout(8, 8));
        p.setBorder(new EmptyBorder(10, 10, 10, 10));
        DefaultTableModel tm = new DefaultTableModel(new String[]{"Return No", "Bill", "Customer", "Fruit", "Refund (Rs.)", "Date"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        for (SaleReturn r : store.saleReturns) {
            tm.addRow(new Object[]{
                r.returnNo, r.invoiceNo, r.customerName,
                Models.resolveFruitForLang(r.fruitName, store.settings.language),
                UiTheme.money(r.returnAmount), DT_FMT.format(Models.parseIso(r.createdAt))
            });
        }
        JTable tbl = new JTable(tm);
        tbl.setRowHeight(26);
        p.add(new JScrollPane(tbl), BorderLayout.CENTER);
        return p;
    }
}
