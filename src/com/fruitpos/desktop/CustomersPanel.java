package com.fruitpos.desktop;

import com.fruitpos.desktop.Models.*;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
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
        setLayout(new BorderLayout(12, 12));
        setBorder(new EmptyBorder(14, 16, 14, 16));
        rebuild();
    }

    public void rebuild() {
        removeAll();
        boolean dark = store.settings.darkMode;
        Strings s = store.strings();
        setBackground(UiTheme.bg(dark));

        int debtorsCount = 0;
        for (Customer c : store.customers) if (c.outstandingBalance > 0.01) debtorsCount++;

        // Top KPI + Search container
        JPanel northWrap = new JPanel();
        northWrap.setLayout(new BoxLayout(northWrap, BoxLayout.Y_AXIS));
        northWrap.setOpaque(false);

        JPanel kpiRow = new JPanel(new GridLayout(1, 2, 12, 0));
        kpiRow.setOpaque(false);
        kpiRow.add(miniKpi(s.t("මුළු ගැනුම්කරුවන්", "Total Customers"),
                String.valueOf(store.customers.size()),
                debtorsCount + " " + s.t("ණය ගැනුම්කරුවන්", "with active credit"),
                UiTheme.ACCENT_BLUE, dark));
        kpiRow.add(miniKpi(s.t("මුළු ණය ශේෂය", "Total Credit Outstanding"),
                "Rs. " + UiTheme.money(store.getTotalCustomerOutstanding()),
                s.t("ගෙවීම් සටහන් කළ විට Recent Bills ස්වයංක්‍රීයව යාවත්කාලීන වේ",
                        "Settling credit automatically updates Dashboard Recent Bills"),
                UiTheme.ACCENT_AMBER, dark));
        northWrap.add(kpiRow);
        northWrap.add(Box.createVerticalStrut(12));

        JPanel top = new JPanel(new BorderLayout(8, 0));
        top.setOpaque(false);
        JTextField searchF = new JTextField(search);
        UiTheme.styleField(searchF, dark);
        searchF.setToolTipText(s.t("නම, වෙළඳසැල හෝ දුරකථන අංකය සොයන්න", "Search customer name, shop, or phone"));
        searchF.addActionListener(e -> { search = searchF.getText(); rebuild(); });
        JButton goBtn = UiTheme.secondaryButton(s.search(), dark);
        goBtn.addActionListener(e -> { search = searchF.getText(); rebuild(); });
        JButton clearBtn = UiTheme.secondaryButton(s.t("මකන්න", "Clear"), dark);
        clearBtn.addActionListener(e -> { search = ""; rebuild(); });
        JButton addBtn = UiTheme.primaryButton("+ " + s.t("නව ගැනුම්කරු", "Add Customer"));
        addBtn.addActionListener(e -> openCustomerDialog(null));

        JPanel rightBtns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        rightBtns.setOpaque(false);
        rightBtns.add(goBtn);
        if (!search.trim().isEmpty()) rightBtns.add(clearBtn);
        rightBtns.add(addBtn);
        top.add(searchF, BorderLayout.CENTER);
        top.add(rightBtns, BorderLayout.EAST);
        northWrap.add(top);

        add(northWrap, BorderLayout.NORTH);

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
                new String[]{"Customer", "Shop", "Phone", "Credit Limit (Rs.)", "Outstanding (Rs.)", "Status"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        for (Customer c : filtered) {
            String status = c.outstandingBalance > 0.01
                    ? "Due: " + UiTheme.money(c.outstandingBalance)
                    : "Settled";
            tm.addRow(new Object[]{
                c.name, c.shopName, c.phone,
                UiTheme.money(c.creditLimit),
                UiTheme.money(c.outstandingBalance),
                status
            });
        }
        JTable tbl = new JTable(tm);
        UiTheme.styleTable(tbl, dark, 3, 4);
        tbl.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) {
                    int row = tbl.getSelectedRow();
                    if (row >= 0 && row < filtered.size()) openPaymentHistory(filtered.get(row));
                }
            }
        });
        add(UiTheme.styledScroll(tbl, dark), BorderLayout.CENTER);

        JPanel foot = new JPanel(new BorderLayout());
        foot.setOpaque(false);
        JLabel tip = new JLabel(s.t("ගෙවීම් ඉතිහාසය බැලීමට පේළිය මත දෙවරක් ක්ලික් කරන්න",
                "Tip: Double-click any customer row to view Payment History"));
        tip.setFont(UiTheme.uiFont(Font.PLAIN, 12));
        tip.setForeground(UiTheme.muted(dark));
        foot.add(tip, BorderLayout.WEST);

        JPanel footBtns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 2));
        footBtns.setOpaque(false);
        JButton editBtn = UiTheme.secondaryButton("Edit", dark);
        editBtn.addActionListener(e -> {
            int row = tbl.getSelectedRow();
            if (row >= 0 && row < filtered.size()) openCustomerDialog(filtered.get(row));
        });
        JButton histBtn = UiTheme.secondaryButton("Payment History", dark);
        histBtn.addActionListener(e -> {
            int row = tbl.getSelectedRow();
            if (row >= 0 && row < filtered.size()) openPaymentHistory(filtered.get(row));
        });
        JButton settleBtn = UiTheme.accentButton(s.settleCredit(), UiTheme.ACCENT_AMBER);
        settleBtn.addActionListener(e -> {
            int row = tbl.getSelectedRow();
            if (row >= 0 && row < filtered.size()) openRecordPaymentDialog(filtered.get(row));
        });
        footBtns.add(editBtn);
        footBtns.add(histBtn);
        footBtns.add(settleBtn);
        foot.add(footBtns, BorderLayout.EAST);
        add(foot, BorderLayout.SOUTH);

        revalidate();
        repaint();
    }

    private JPanel miniKpi(String title, String value, String sub, Color accent, boolean dark) {
        JPanel card = UiTheme.accentCardPanel(dark, accent);
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        JLabel t = new JLabel(title);
        t.setFont(UiTheme.uiFont(Font.BOLD, 12));
        t.setForeground(UiTheme.muted(dark));
        JLabel v = new JLabel(value);
        v.setFont(UiTheme.uiFont(Font.BOLD, 21));
        v.setForeground(accent);
        JLabel sl = new JLabel(sub);
        sl.setFont(UiTheme.uiFont(Font.PLAIN, 11));
        sl.setForeground(UiTheme.muted(dark));
        card.add(t);
        card.add(Box.createVerticalStrut(4));
        card.add(v);
        card.add(Box.createVerticalStrut(2));
        card.add(sl);
        return card;
    }

    private void openCustomerDialog(Customer existing) {
        Strings s = store.strings();
        boolean dark = store.settings.darkMode;
        JTextField nameF = new JTextField(existing != null ? existing.name : "");
        JTextField shopF = new JTextField(existing != null ? existing.shopName : "");
        JTextField phoneF = new JTextField(existing != null ? existing.phone : "");
        JTextField limitF = new JTextField(existing != null ? String.format("%.2f", existing.creditLimit) : "0");

        JPanel form = new JPanel(new GridLayout(8, 1, 4, 6));
        form.add(new JLabel("Customer Name")); form.add(nameF);
        form.add(new JLabel("Shop Name")); form.add(shopF);
        form.add(new JLabel("Phone")); form.add(phoneF);
        form.add(new JLabel("Credit Limit (Rs.)")); form.add(limitF);

        if (UiTheme.showThemedFormDialog(this, existing == null ? "Add Customer" : "Edit Customer",
                form, dark, s.save(), s.cancel()) && !nameF.getText().trim().isEmpty()) {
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
        Strings s = store.strings();
        boolean dark = store.settings.darkMode;
        JTextField amtF = new JTextField(String.format("%.2f", c.outstandingBalance));
        JTextField notesF = new JTextField();
        JPanel form = new JPanel(new GridLayout(5, 1, 4, 6));
        form.add(new JLabel("Outstanding Balance: Rs. " + UiTheme.money(c.outstandingBalance)));
        form.add(new JLabel("Paid Amount (Rs.)")); form.add(amtF);
        form.add(new JLabel("Notes")); form.add(notesF);

        if (UiTheme.showThemedFormDialog(this, s.settleCredit() + " — " + c.displayLabel(),
                form, dark, s.save(), s.cancel())) {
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
        boolean dark = store.settings.darkMode;
        JDialog dlg = new JDialog(SwingUtilities.getWindowAncestor(this),
                "Payment History — " + c.displayLabel(), Dialog.ModalityType.APPLICATION_MODAL);
        dlg.setSize(640, 440);
        dlg.setLocationRelativeTo(this);
        JPanel root = new JPanel(new BorderLayout(10, 10));
        root.setBackground(UiTheme.bg(dark));
        root.setBorder(new EmptyBorder(12, 12, 12, 12));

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
        UiTheme.styleTable(tbl, dark, 2, 3);
        root.add(UiTheme.styledScroll(tbl, dark), BorderLayout.CENTER);

        JButton close = UiTheme.secondaryButton(store.strings().close(), dark);
        close.addActionListener(e -> dlg.dispose());
        JPanel f = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        f.setOpaque(false);
        f.add(close);
        root.add(f, BorderLayout.SOUTH);
        dlg.setContentPane(root);
        dlg.setVisible(true);
    }
}
