package com.fruitpos.desktop;

import com.fruitpos.desktop.Models.*;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.List;

/**
 * Customers & Credit Ledger panel.
 * Recording a credit payment automatically updates Dashboard's Recent Bills!
 */
public final class CustomersPanel extends JPanel {
    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final DataStore store;
    private String search = "";

    public CustomersPanel(DataStore store) {
        this.store = store;
        setLayout(new BorderLayout(10, 10));
        setBorder(new EmptyBorder(12, 12, 12, 12));
        rebuild();
    }

    public void rebuild() {
        removeAll();
        boolean dark = store.settings.darkMode;
        Strings s = store.strings();
        setBackground(UiTheme.bg(dark));

        JPanel top = new JPanel(new BorderLayout(8, 0));
        top.setOpaque(false);
        JTextField searchF = new JTextField(search);
        searchF.addActionListener(e -> { search = searchF.getText(); rebuild(); });
        JButton goBtn = UiTheme.secondaryButton(s.search());
        goBtn.addActionListener(e -> { search = searchF.getText(); rebuild(); });
        JButton addBtn = UiTheme.primaryButton("+ " + s.t("නව ගැනුම්කරු", "Add Customer"));
        addBtn.addActionListener(e -> openCustomerDialog(null));
        JPanel rightBtns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        rightBtns.setOpaque(false);
        rightBtns.add(goBtn);
        rightBtns.add(addBtn);
        top.add(searchF, BorderLayout.CENTER);
        top.add(rightBtns, BorderLayout.EAST);
        add(top, BorderLayout.NORTH);

        List<Customer> filtered = new ArrayList<>();
        String q = search.trim().toLowerCase();
        for (Customer c : store.customers) {
            if (q.isEmpty()
                    || c.name.toLowerCase().contains(q)
                    || c.shopName.toLowerCase().contains(q)
                    || c.phone.toLowerCase().contains(q)) {
                filtered.add(c);
            }
        }

        DefaultTableModel tm = new DefaultTableModel(
                new String[]{"Customer", "Shop", "Phone", "Credit Limit (Rs.)", "Outstanding (Rs.)"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        for (Customer c : filtered) {
            tm.addRow(new Object[]{
                c.name, c.shopName, c.phone, UiTheme.money(c.creditLimit), UiTheme.money(c.outstandingBalance)
            });
        }
        JTable tbl = new JTable(tm);
        tbl.setRowHeight(28);
        tbl.setFont(UiTheme.uiFont(Font.PLAIN, 13));
        add(new JScrollPane(tbl), BorderLayout.CENTER);

        JPanel foot = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
        foot.setOpaque(false);
        JButton editBtn = UiTheme.secondaryButton("Edit");
        editBtn.addActionListener(e -> {
            int row = tbl.getSelectedRow();
            if (row >= 0 && row < filtered.size()) openCustomerDialog(filtered.get(row));
        });
        JButton histBtn = UiTheme.secondaryButton("Payment History");
        histBtn.addActionListener(e -> {
            int row = tbl.getSelectedRow();
            if (row >= 0 && row < filtered.size()) openPaymentHistory(filtered.get(row));
        });
        JButton settleBtn = UiTheme.primaryButton(s.settleCredit());
        settleBtn.addActionListener(e -> {
            int row = tbl.getSelectedRow();
            if (row >= 0 && row < filtered.size()) openRecordPaymentDialog(filtered.get(row));
        });
        foot.add(editBtn);
        foot.add(histBtn);
        foot.add(settleBtn);
        add(foot, BorderLayout.SOUTH);

        revalidate();
        repaint();
    }

    private void openCustomerDialog(Customer existing) {
        JTextField nameF = new JTextField(existing != null ? existing.name : "");
        JTextField shopF = new JTextField(existing != null ? existing.shopName : "");
        JTextField phoneF = new JTextField(existing != null ? existing.phone : "");
        JTextField limitF = new JTextField(existing != null ? String.format("%.2f", existing.creditLimit) : "0");

        JPanel form = new JPanel(new GridLayout(8, 1, 4, 4));
        form.add(new JLabel("Customer Name")); form.add(nameF);
        form.add(new JLabel("Shop Name")); form.add(shopF);
        form.add(new JLabel("Phone")); form.add(phoneF);
        form.add(new JLabel("Credit Limit (Rs.)")); form.add(limitF);

        if (JOptionPane.showConfirmDialog(this, form, existing == null ? "Add Customer" : "Edit Customer",
                JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION && !nameF.getText().trim().isEmpty()) {
            double lim = 0;
            try { lim = Double.parseDouble(limitF.getText().trim()); } catch (Exception ignored) {}
            if (existing == null) {
                store.addCustomer(nameF.getText(), phoneF.getText(), shopF.getText(), lim);
            } else {
                existing.name = nameF.getText().trim();
                existing.shopName = shopF.getText().trim();
                existing.phone = phoneF.getText().trim();
                existing.creditLimit = lim;
                store.updateCustomer(existing);
            }
        }
    }

    private void openRecordPaymentDialog(Customer c) {
        if (c.outstandingBalance <= 0.001) {
            JOptionPane.showMessageDialog(this, c.displayLabel() + " has no outstanding balance.");
            return;
        }
        JTextField amtF = new JTextField(String.format("%.2f", c.outstandingBalance));
        JTextField notesF = new JTextField();
        JPanel form = new JPanel(new GridLayout(5, 1, 4, 4));
        form.add(new JLabel("Outstanding Balance: Rs. " + UiTheme.money(c.outstandingBalance)));
        form.add(new JLabel("Paid Amount (Rs.)")); form.add(amtF);
        form.add(new JLabel("Notes")); form.add(notesF);

        if (JOptionPane.showConfirmDialog(this, form, store.strings().settleCredit() + " — " + c.displayLabel(),
                JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION) {
            double amt = 0;
            try { amt = Double.parseDouble(amtF.getText().trim()); } catch (Exception ignored) {}
            if (amt > 0) {
                CreditPayment cp = store.recordCreditPayment(c, amt, notesF.getText().trim());
                ReceiptPrinter.showPreviewDialog(this, store,
                        ReceiptPrinter.renderCreditPaymentReceipt(cp, store.settings, store.strings()), cp.receiptNo);
            }
        }
    }

    private void openPaymentHistory(Customer c) {
        JDialog dlg = new JDialog(SwingUtilities.getWindowAncestor(this),
                "Payment History — " + c.displayLabel(), Dialog.ModalityType.APPLICATION_MODAL);
        dlg.setSize(600, 420);
        dlg.setLocationRelativeTo(this);
        DefaultTableModel tm = new DefaultTableModel(new String[]{"Receipt", "Date", "Paid (Rs.)", "Remaining (Rs.)", "Notes"}, 0) {
            @Override public boolean isCellEditable(int r, int col) { return false; }
        };
        for (CreditPayment cp : store.creditPayments) {
            if (cp.customerId == c.id) {
                tm.addRow(new Object[]{cp.receiptNo, DT_FMT.format(Models.parseIso(cp.paidAt)),
                        UiTheme.money(cp.amount), UiTheme.money(cp.remainingBalance), cp.notes});
            }
        }
        JTable tbl = new JTable(tm);
        tbl.setRowHeight(26);
        dlg.add(new JScrollPane(tbl), BorderLayout.CENTER);
        JButton close = UiTheme.secondaryButton(store.strings().close());
        close.addActionListener(e -> dlg.dispose());
        JPanel f = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        f.add(close);
        dlg.add(f, BorderLayout.SOUTH);
        dlg.setVisible(true);
    }
}
