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
        JButton oldCreditBtn = UiTheme.secondaryButton(
                store.isFullAccess()
                        ? s.t("පැරණි ණය ඉතිහාසය", "Old Credit History")
                        : s.t("පැරණි ණය [Pro]", "Old Credit History [Pro]"),
                dark);
        oldCreditBtn.addActionListener(e -> openGlobalOldCreditHistory());
        JButton addBtn = UiTheme.primaryButton("+ " + s.t("නව ගැනුම්කරු", "Add Customer"));
        addBtn.addActionListener(e -> openCustomerDialog(null));

        JPanel rightBtns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        rightBtns.setOpaque(false);
        rightBtns.add(goBtn);
        if (!search.trim().isEmpty()) rightBtns.add(clearBtn);
        rightBtns.add(oldCreditBtn);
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

        JPanel foot = new JPanel(new BorderLayout(0, 6));
        foot.setOpaque(false);
        JLabel tip = new JLabel(s.t("ගෙවීම් ඉතිහාසය බැලීමට පේළිය මත දෙවරක් ක්ලික් කරන්න",
                "Tip: Double-click any customer row to view Payment History"));
        tip.setFont(UiTheme.uiFont(Font.PLAIN, 12));
        tip.setForeground(UiTheme.muted(dark));
        foot.add(tip, BorderLayout.NORTH);

        JPanel footBtns = new JPanel(new UiTheme.WrapLayout(FlowLayout.RIGHT, 8, 4));
        footBtns.setOpaque(false);
        JButton editBtn = UiTheme.secondaryButton("Edit", dark);
        editBtn.addActionListener(e -> {
            int row = tbl.getSelectedRow();
            if (row >= 0 && row < filtered.size()) openCustomerDialog(filtered.get(row));
        });
        JButton removeBtn = store.isFullAccess()
                ? UiTheme.dangerButton(s.t("ඉවත් කරන්න", "Remove"))
                : UiTheme.secondaryButton(s.t("ඉවත් කරන්න [Pro]", "Remove [Pro]"), dark);
        removeBtn.addActionListener(e -> {
            if (!store.isFullAccess()) {
                UiTheme.showFullAccessRequired(this, store, "Remove Customer", this::rebuild);
                return;
            }
            int row = tbl.getSelectedRow();
            if (row < 0 || row >= filtered.size()) {
                JOptionPane.showMessageDialog(this, "Select a customer row to remove.");
                return;
            }
            Customer c = filtered.get(row);
            String warn = c.outstandingBalance > 0.01
                    ? ("\n\nWarning: This customer still has an outstanding balance of Rs. " + UiTheme.money(c.outstandingBalance) + ".")
                    : "";
            int ok = JOptionPane.showConfirmDialog(this,
                    "Remove customer '" + c.displayLabel() + "'?" + warn
                            + "\nPast bills & sales reports will remain intact.",
                    "Confirm Remove Customer", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
            if (ok == JOptionPane.YES_OPTION) {
                store.deleteCustomer(c.id);
                rebuild();
            }
        });
        JButton addOldCreditBtn = UiTheme.secondaryButton(
                store.isFullAccess()
                        ? "+ " + s.t("පැරණි ණය එක් කරන්න", "Add Old Credit")
                        : "+ " + s.t("පැරණි ණය [Pro]", "Add Old Credit [Pro]"),
                dark);
        addOldCreditBtn.addActionListener(e -> {
            int row = tbl.getSelectedRow();
            Customer sel = (row >= 0 && row < filtered.size()) ? filtered.get(row) : null;
            openAddOldCreditDialog(sel);
        });
        JButton histBtn = UiTheme.secondaryButton(s.t("ගෙවීම් ඉතිහාසය", "Credit Ledger"), dark);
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
        footBtns.add(removeBtn);
        footBtns.add(addOldCreditBtn);
        footBtns.add(histBtn);
        footBtns.add(settleBtn);
        foot.add(footBtns, BorderLayout.CENTER);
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

    private void openAddOldCreditDialog(Customer preselected) {
        if (!store.isFullAccess()) {
            UiTheme.showFullAccessRequired(this, store, "Old Credit History", this::rebuild);
            return;
        }
        if (store.customers.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Please add a customer first.");
            return;
        }
        Strings s = store.strings();
        boolean dark = store.settings.darkMode;

        JComboBox<String> custCb = new JComboBox<>();
        int selIdx = 0;
        for (int i = 0; i < store.customers.size(); i++) {
            Customer c = store.customers.get(i);
            custCb.addItem(c.displayLabel() + " — Bal: Rs. " + UiTheme.money(c.outstandingBalance));
            if (preselected != null && c.id == preselected.id) selIdx = i;
        }
        custCb.setSelectedIndex(selIdx);
        if (preselected != null) custCb.setEnabled(false);

        JTextField amtF = new JTextField();
        JTextField dateF = new JTextField(java.time.LocalDate.now().toString());
        JTextField notesF = new JTextField(s.t("පැරණි ණය ශේෂය", "Old credit balance"));

        JPanel form = new JPanel(new GridLayout(8, 1, 4, 6));
        form.add(new JLabel("Customer:")); form.add(custCb);
        form.add(new JLabel("Old Credit Amount (Rs.):")); form.add(amtF);
        form.add(new JLabel("Date (YYYY-MM-DD):")); form.add(dateF);
        form.add(new JLabel("Notes:")); form.add(notesF);

        if (UiTheme.showThemedFormDialog(this, s.t("පැරණි ණය එක් කරන්න", "Add Old Credit"),
                form, dark, s.save(), s.cancel())) {
            double amt = 0;
            try { amt = Double.parseDouble(amtF.getText().trim()); } catch (Exception ignored) {}
            if (amt <= 0) return;
            Customer chosen = store.customers.get(custCb.getSelectedIndex());
            String isoDate;
            try {
                java.time.LocalDate d = java.time.LocalDate.parse(dateF.getText().trim());
                isoDate = d.atStartOfDay().format(java.time.format.DateTimeFormatter.ISO_LOCAL_DATE_TIME);
            } catch (Exception ex) {
                isoDate = Models.nowIso();
            }
            store.recordOldCreditEntry(chosen, amt, notesF.getText().trim(), isoDate);
            JOptionPane.showMessageDialog(this, "Old credit added for " + chosen.displayLabel() + ".");
        }
    }

    private void openGlobalOldCreditHistory() {
        if (!store.isFullAccess()) {
            UiTheme.showFullAccessRequired(this, store, "Old Credit History", this::rebuild);
            return;
        }
        boolean dark = store.settings.darkMode;
        Strings s = store.strings();
        JDialog dlg = new JDialog(SwingUtilities.getWindowAncestor(this),
                s.t("පැරණි ණය ඉතිහාසය (Old Credit History)", "Old Credit History — All Customers"),
                Dialog.ModalityType.APPLICATION_MODAL);
        dlg.setSize(720, 480);
        dlg.setLocationRelativeTo(this);
        JPanel root = new JPanel(new BorderLayout(10, 10));
        root.setBackground(UiTheme.bg(dark));
        root.setBorder(new EmptyBorder(14, 14, 14, 14));

        DefaultTableModel tm = new DefaultTableModel(
                new String[]{"Entry No", "Customer", "Date", "Amount (Rs.)", "Notes"}, 0) {
            @Override public boolean isCellEditable(int r, int col) { return false; }
        };
        for (OldCreditEntry oc : store.oldCreditEntries) {
            tm.addRow(new Object[]{
                oc.entryNo, oc.customerName, DT_FMT.format(Models.parseIso(oc.recordedAt)),
                UiTheme.money(oc.amount), oc.notes
            });
        }
        JTable tbl = new JTable(tm);
        UiTheme.styleTable(tbl, dark, 3);
        root.add(UiTheme.styledScroll(tbl, dark), BorderLayout.CENTER);

        JPanel foot = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        foot.setOpaque(false);
        JButton addBtn = UiTheme.primaryButton("+ " + s.t("පැරණි ණය එක් කරන්න", "Add Old Credit"));
        addBtn.addActionListener(e -> {
            dlg.dispose();
            openAddOldCreditDialog(null);
        });
        JButton closeBtn = UiTheme.secondaryButton(s.close(), dark);
        closeBtn.addActionListener(e -> dlg.dispose());
        foot.add(addBtn);
        foot.add(closeBtn);
        root.add(foot, BorderLayout.SOUTH);
        dlg.setContentPane(root);
        dlg.setVisible(true);
    }

    private void openPaymentHistory(Customer c) {
        boolean dark = store.settings.darkMode;
        Strings s = store.strings();
        JDialog dlg = new JDialog(SwingUtilities.getWindowAncestor(this),
                s.t("පැරණි ණය ඉතිහාසය", "Old Credit History & Ledger") + " — " + c.displayLabel(),
                Dialog.ModalityType.APPLICATION_MODAL);
        dlg.setSize(760, 520);
        dlg.setLocationRelativeTo(this);
        JPanel root = new JPanel(new BorderLayout(10, 10));
        root.setBackground(UiTheme.bg(dark));
        root.setBorder(new EmptyBorder(14, 14, 14, 14));

        JPanel hdr = new JPanel(new BorderLayout(8, 0));
        hdr.setOpaque(false);
        JLabel balLbl = new JLabel(c.displayLabel() + "   |   "
                + s.t("මුළු ණය ශේෂය", "Outstanding Balance") + ": Rs. " + UiTheme.money(c.outstandingBalance));
        balLbl.setFont(UiTheme.uiFont(Font.BOLD, 15));
        balLbl.setForeground(UiTheme.ACCENT_AMBER);
        hdr.add(balLbl, BorderLayout.WEST);

        JPanel hdrBtns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        hdrBtns.setOpaque(false);
        JButton addOldBtn = UiTheme.secondaryButton(
                store.isFullAccess()
                        ? "+ " + s.t("පැරණි ණය එක් කරන්න", "Add Old Credit")
                        : "+ " + s.t("පැරණි ණය [Pro]", "Add Old Credit [Pro]"),
                dark);
        addOldBtn.addActionListener(e -> {
            if (!store.isFullAccess()) {
                UiTheme.showFullAccessRequired(dlg, store, "Old Credit History", () -> { dlg.dispose(); rebuild(); });
                return;
            }
            dlg.dispose();
            openAddOldCreditDialog(c);
        });
        hdrBtns.add(addOldBtn);
        hdr.add(hdrBtns, BorderLayout.EAST);
        root.add(hdr, BorderLayout.NORTH);

        // Tab 1: Old Credit Entries
        List<OldCreditEntry> custOld = new ArrayList<>();
        DefaultTableModel oldTm = new DefaultTableModel(new String[]{"Entry No", "Date", "Amount (Rs.)", "Notes"}, 0) {
            @Override public boolean isCellEditable(int r, int col) { return false; }
        };
        for (OldCreditEntry oc : store.oldCreditEntries) {
            if (oc.customerId == c.id) {
                custOld.add(oc);
                oldTm.addRow(new Object[]{oc.entryNo, DT_FMT.format(Models.parseIso(oc.recordedAt)),
                        UiTheme.money(oc.amount), oc.notes});
            }
        }
        JTable oldTbl = new JTable(oldTm);
        UiTheme.styleTable(oldTbl, dark, 2);

        // Tab 2: Credit Invoices (double-click to preview/reprint, incl. Cheque 2 copies)
        List<Sale> custSales = new ArrayList<>();
        DefaultTableModel saleTm = new DefaultTableModel(
                new String[]{"Invoice", "Date", "Mode", "Total (Rs.)", "Paid (Rs.)", "Status / Due"}, 0) {
            @Override public boolean isCellEditable(int r, int col) { return false; }
        };
        for (Sale sl : store.sales) {
            if (sl.customerId != null && sl.customerId == c.id) {
                custSales.add(sl);
                String modeTxt = sl.isCheque ? "CREDIT (CHEQUE)" : sl.paymentMode.toUpperCase();
                String statusTxt = sl.remainingBalance() > 0.001
                        ? ("Due: Rs. " + UiTheme.money(sl.remainingBalance()))
                        : "Settled";
                saleTm.addRow(new Object[]{sl.invoiceNo, DT_FMT.format(Models.parseIso(sl.createdAt)),
                        modeTxt, UiTheme.money(sl.totalAmount), UiTheme.money(sl.effectivePaidAmount()), statusTxt});
            }
        }
        JTable saleTbl = new JTable(saleTm);
        UiTheme.styleTable(saleTbl, dark, 3, 4);
        saleTbl.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                int r = saleTbl.getSelectedRow();
                if (e.getClickCount() == 2 && r >= 0 && r < custSales.size()) {
                    Sale sl = custSales.get(r);
                    ReceiptPrinter.showPreviewDialog(dlg, store,
                            ReceiptPrinter.renderSaleReceipt(sl, store.settings, s, false),
                            sl.isCheque ? (sl.invoiceNo + " — Customer Copy") : sl.invoiceNo);
                    if (sl.isCheque) {
                        ReceiptPrinter.showPreviewDialog(dlg, store,
                                ReceiptPrinter.renderSaleReceipt(sl, store.settings, s, true),
                                sl.invoiceNo + " — Shop Copy (Signature)");
                    }
                }
            }
        });

        // Tab 3: Credit Payments
        List<CreditPayment> custPays = new ArrayList<>();
        DefaultTableModel payTm = new DefaultTableModel(
                new String[]{"Receipt", "Date", "Paid (Rs.)", "Remaining (Rs.)", "Notes"}, 0) {
            @Override public boolean isCellEditable(int r, int col) { return false; }
        };
        for (CreditPayment cp : store.creditPayments) {
            if (cp.customerId == c.id) {
                custPays.add(cp);
                payTm.addRow(new Object[]{cp.receiptNo, DT_FMT.format(Models.parseIso(cp.paidAt)),
                        UiTheme.money(cp.amount), UiTheme.money(cp.remainingBalance), cp.notes});
            }
        }
        JTable payTbl = new JTable(payTm);
        UiTheme.styleTable(payTbl, dark, 2, 3);
        payTbl.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                int r = payTbl.getSelectedRow();
                if (e.getClickCount() == 2 && r >= 0 && r < custPays.size()) {
                    CreditPayment cp = custPays.get(r);
                    ReceiptPrinter.showPreviewDialog(dlg, store,
                            ReceiptPrinter.renderCreditPaymentReceipt(cp, store.settings, s), cp.receiptNo);
                }
            }
        });

        JTabbedPane tabs = new JTabbedPane();
        UiTheme.styleTabbedPane(tabs, dark);
        if (store.isFullAccess()) {
            tabs.addTab("Old Credit (" + custOld.size() + ")", UiTheme.styledScroll(oldTbl, dark));
        } else {
            JPanel lockedOld = new JPanel(new GridBagLayout());
            lockedOld.setBackground(UiTheme.bg(dark));
            JPanel inner = new JPanel();
            inner.setOpaque(false);
            inner.setLayout(new BoxLayout(inner, BoxLayout.Y_AXIS));
            JLabel lockLbl = new JLabel("Old Credit History requires Full Access.");
            lockLbl.setFont(UiTheme.uiFont(Font.BOLD, 14));
            lockLbl.setForeground(UiTheme.text(dark));
            lockLbl.setAlignmentX(Component.CENTER_ALIGNMENT);
            JButton unlockBtn = UiTheme.primaryButton("Unlock Full Access");
            unlockBtn.setAlignmentX(Component.CENTER_ALIGNMENT);
            unlockBtn.addActionListener(e -> UiTheme.showFullAccessRequired(dlg, store, "Old Credit History", () -> { dlg.dispose(); rebuild(); }));
            inner.add(lockLbl);
            inner.add(Box.createVerticalStrut(10));
            inner.add(unlockBtn);
            lockedOld.add(inner);
            tabs.addTab("Old Credit [Pro]", lockedOld);
        }
        tabs.addTab("Credit Invoices (" + custSales.size() + ")", UiTheme.styledScroll(saleTbl, dark));
        tabs.addTab("Payments (" + custPays.size() + ")", UiTheme.styledScroll(payTbl, dark));
        root.add(tabs, BorderLayout.CENTER);

        JButton printHistBtn = UiTheme.primaryButton(s.printReport());
        printHistBtn.addActionListener(e -> {
            List<String> lines = new ArrayList<>();
            lines.add("Customer: " + c.displayLabel());
            lines.add("Outstanding Balance: Rs. " + UiTheme.money(c.outstandingBalance));
            for (OldCreditEntry oc : custOld) {
                lines.add(oc.entryNo + " " + DT_FMT.format(Models.parseIso(oc.recordedAt))
                        + " +Rs. " + UiTheme.money(oc.amount) + (oc.notes.isEmpty() ? "" : " (" + oc.notes + ")"));
            }
            for (int i = 0; i < Math.min(12, custSales.size()); i++) {
                Sale sl = custSales.get(i);
                lines.add(sl.invoiceNo + " Rs. " + UiTheme.money(sl.totalAmount)
                        + " (Due: Rs. " + UiTheme.money(sl.remainingBalance()) + ")");
            }
            for (int i = 0; i < Math.min(12, custPays.size()); i++) {
                CreditPayment cp = custPays.get(i);
                lines.add(cp.receiptNo + " -Rs. " + UiTheme.money(cp.amount));
            }
            ReceiptPrinter.showPreviewDialog(dlg, store,
                    ReceiptPrinter.renderReportReceipt("Old Credit History", java.time.LocalDate.now().toString(), lines, store.settings),
                    "Credit_History_" + c.name.replace(" ", "_"));
        });
        JButton close = UiTheme.secondaryButton(s.close(), dark);
        close.addActionListener(e -> dlg.dispose());
        JPanel f = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        f.setOpaque(false);
        f.add(printHistBtn);
        f.add(close);
        root.add(f, BorderLayout.SOUTH);
        dlg.setContentPane(root);
        dlg.setVisible(true);
    }
}
