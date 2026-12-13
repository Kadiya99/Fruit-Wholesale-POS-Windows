package com.fruitpos.desktop;

import com.fruitpos.desktop.Models.*;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.List;
import java.util.function.IntConsumer;

public final class DashboardPanel extends JPanel {
    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final DataStore store;
    private final IntConsumer onNavigateTab;
    private String billSearch = "";
    private String sortField = "date"; // date | name | invoice
    private boolean sortAsc = false;

    private String displayBillCustomer(Sale sale, Strings s) {
        String raw = sale.customerName == null ? "" : sale.customerName.trim();
        String lower = raw.toLowerCase();
        if (sale.customerId == null || raw.isEmpty()
                || "walk-in customer".equals(lower)
                || "walk-in".equals(lower)
                || "සාමාන්‍ය ගැනුම්කරු".equals(raw)) {
            return s.walkInCustomer();
        }
        return raw;
    }

    public DashboardPanel(DataStore store, IntConsumer onNavigateTab) {
        this.store = store;
        this.onNavigateTab = onNavigateTab;
        setLayout(new BorderLayout(14, 14));
        setBorder(new EmptyBorder(16, 18, 16, 18));
        rebuild();
    }

    public void rebuild() {
        removeAll();
        boolean dark = store.settings.darkMode;
        Strings s = store.strings();
        setBackground(UiTheme.bg(dark));

        DailyReportSummary today = store.getDailySummary(LocalDate.now());
        int debtorCount = 0;
        for (Customer c : store.customers) if (c.outstandingBalance > 0.01) debtorCount++;

        JPanel top = new JPanel();
        top.setOpaque(false);
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));

        // 4 Elevated KPI Cards with colored accent stripes & live subtext
        JPanel kpiGrid = new JPanel(new GridLayout(1, 4, 14, 14));
        kpiGrid.setOpaque(false);
        kpiGrid.add(kpiCard(s.todaySales(), s.currency() + " " + UiTheme.money(today.totalSales),
                today.invoiceCount + " " + s.t("බිල්පත් අද", "bills today"), UiTheme.PRIMARY, dark));
        kpiGrid.add(kpiCard(s.todayCommission(), s.currency() + " " + UiTheme.money(today.totalCommission),
                String.format("%.1f%% rate", store.settings.commissionPercent), UiTheme.ACCENT_TEAL, dark));
        kpiGrid.add(kpiCard(s.cashInHand(), s.currency() + " " + UiTheme.money(today.totalCashInHand()),
                store.getAvailableBatches().size() + " " + s.t("සක්‍රීය තොග", "active stocks"), UiTheme.ACCENT_BLUE, dark));
        kpiGrid.add(kpiCard(s.totalOutstanding(), s.currency() + " " + UiTheme.money(store.getTotalCustomerOutstanding()),
                debtorCount + " " + s.t("ණය ගැනුම්කරුවන්", "credit customers"), UiTheme.ACCENT_AMBER, dark));
        top.add(kpiGrid);
        top.add(Box.createVerticalStrut(14));

        // Quick Actions Bar
        JPanel actionsCard = UiTheme.cardPanel(dark);
        actionsCard.setLayout(new FlowLayout(FlowLayout.LEFT, 10, 4));
        JButton newBill = UiTheme.primaryButton("+ " + s.newSale() + " (F2)");
        newBill.addActionListener(e -> onNavigateTab.accept(1));
        JButton stockIn = UiTheme.secondaryButton("+ " + s.stockIn() + " (" + store.getAvailableBatches().size() + ")", dark);
        stockIn.addActionListener(e -> onNavigateTab.accept(2));
        JButton settle = UiTheme.secondaryButton(s.settleCredit(), dark);
        settle.addActionListener(e -> onNavigateTab.accept(3));
        JButton retBtn = UiTheme.secondaryButton(s.returnItem(), dark);
        retBtn.addActionListener(e -> new ReturnsDialog(SwingUtilities.getWindowAncestor(this), store, null).setVisible(true));
        JButton repBtn = UiTheme.secondaryButton((store.isFreeTier() ? "[Pro] " : "") + s.navReports(), dark);
        repBtn.addActionListener(e -> onNavigateTab.accept(4));

        actionsCard.add(newBill);
        actionsCard.add(stockIn);
        actionsCard.add(settle);
        actionsCard.add(retBtn);
        actionsCard.add(repBtn);
        top.add(actionsCard);

        add(top, BorderLayout.NORTH);

        // Recent Bills Card (auto-excludes returned bills & auto-updates settled credit)
        JPanel recentCard = UiTheme.cardPanel(dark);
        recentCard.setLayout(new BorderLayout(10, 10));

        List<Sale> allRecent = store.getRecentBillsExcludingReturned();
        List<Sale> filtered = new ArrayList<>();
        String q = billSearch.trim().toLowerCase();
        for (Sale sl : allRecent) {
            String custDisplay = displayBillCustomer(sl, s);
            if (q.isEmpty()
                    || sl.invoiceNo.toLowerCase().contains(q)
                    || custDisplay.toLowerCase().contains(q)
                    || sl.customerName.toLowerCase().contains(q)
                    || sl.paymentMode.toLowerCase().contains(q)) {
                filtered.add(sl);
            }
        }
        filtered.sort((a, b) -> {
            int cmp;
            if ("name".equals(sortField)) {
                cmp = displayBillCustomer(a, s).toLowerCase()
                        .compareTo(displayBillCustomer(b, s).toLowerCase());
            } else if ("invoice".equals(sortField)) {
                cmp = a.invoiceNo.toLowerCase().compareTo(b.invoiceNo.toLowerCase());
            } else {
                cmp = Models.parseIso(a.createdAt).compareTo(Models.parseIso(b.createdAt));
            }
            if (cmp == 0) cmp = Integer.compare(a.id, b.id);
            return sortAsc ? cmp : -cmp;
        });
        int maxBills = store.settings.recentBillsLimit > 0 ? store.settings.recentBillsLimit : 5;
        List<Sale> recent = filtered.size() > maxBills ? new ArrayList<>(filtered.subList(0, maxBills)) : filtered;

        JPanel recHeader = new JPanel(new BorderLayout(10, 0));
        recHeader.setOpaque(false);
        JLabel recTitle = new JLabel(s.recentBills() + "  (" + recent.size() + " / " + maxBills + ")");
        recTitle.setFont(UiTheme.uiFont(Font.BOLD, 16));
        recTitle.setForeground(UiTheme.text(dark));

        JPanel searchRow = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        searchRow.setOpaque(false);

        JComboBox<String> sortCb = new JComboBox<>(new String[]{
            s.t("දිනය (Date)", "Sort: Date"),
            s.t("නම (Name)", "Sort: Name"),
            s.t("බිල් අංකය (Invoice)", "Sort: Invoice No")
        });
        sortCb.setSelectedIndex("name".equals(sortField) ? 1 : ("invoice".equals(sortField) ? 2 : 0));
        UiTheme.styleCombo(sortCb, dark);
        sortCb.addActionListener(e -> {
            int idx = sortCb.getSelectedIndex();
            sortField = idx == 1 ? "name" : (idx == 2 ? "invoice" : "date");
            rebuild();
        });

        JButton orderBtn = UiTheme.secondaryButton(
                sortAsc ? s.t("↑ ආරෝහණ", "↑ Asc") : s.t("↓ අවරෝහණ", "↓ Desc"), dark);
        orderBtn.addActionListener(e -> { sortAsc = !sortAsc; rebuild(); });

        JTextField searchF = new JTextField(billSearch, 15);
        UiTheme.styleField(searchF, dark);
        searchF.addActionListener(e -> { billSearch = searchF.getText(); rebuild(); });
        JButton findB = UiTheme.secondaryButton(s.search(), dark);
        findB.addActionListener(e -> { billSearch = searchF.getText(); rebuild(); });
        searchRow.add(sortCb);
        searchRow.add(orderBtn);
        searchRow.add(searchF);
        searchRow.add(findB);

        recHeader.add(recTitle, BorderLayout.WEST);
        recHeader.add(searchRow, BorderLayout.EAST);
        recentCard.add(recHeader, BorderLayout.NORTH);

        String[] cols = {"Invoice", "Customer", "Date / Time", "Mode", "Total (Rs.)", "Status / Due"};
        DefaultTableModel tm = new DefaultTableModel(cols, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        for (Sale sale : recent) {
            String status;
            if (sale.remainingBalance() > 0.001) {
                status = "Due: Rs. " + UiTheme.money(sale.remainingBalance());
            } else if (sale.isCreditSettled()) {
                status = "Settled";
            } else {
                status = "Paid";
            }
            tm.addRow(new Object[]{
                sale.invoiceNo,
                displayBillCustomer(sale, s),
                TS_FMT.format(Models.parseIso(sale.createdAt)),
                sale.paymentMode.toUpperCase(),
                UiTheme.money(sale.totalAmount),
                status
            });
        }
        JTable table = new JTable(tm);
        UiTheme.styleTable(table, dark, 4);
        table.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                int row = table.getSelectedRow();
                if (e.getClickCount() == 2 && row >= 0 && row < recent.size()) {
                    Sale sale = recent.get(row);
                    ReceiptPrinter.showPreviewDialog(
                            DashboardPanel.this,
                            store,
                            ReceiptPrinter.renderSaleReceipt(sale, store.settings, s),
                            sale.invoiceNo);
                }
            }
        });
        recentCard.add(UiTheme.styledScroll(table, dark), BorderLayout.CENTER);

        JPanel recFooter = new JPanel(new BorderLayout());
        recFooter.setOpaque(false);
        JLabel hint = new JLabel(s.t("බිල්පත මුද්‍රණයට දෙවරක් ක්ලික් කරන්න", "Tip: Double-click any bill to preview or print"));
        hint.setFont(UiTheme.uiFont(Font.PLAIN, 12));
        hint.setForeground(UiTheme.muted(dark));

        JPanel footBtns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 2));
        footBtns.setOpaque(false);
        JButton returnSelected = UiTheme.secondaryButton(s.returnItem(), dark);
        returnSelected.addActionListener(e -> {
            int row = table.getSelectedRow();
            Sale initial = (row >= 0 && row < recent.size()) ? recent.get(row) : null;
            new ReturnsDialog(SwingUtilities.getWindowAncestor(this), store, initial).setVisible(true);
        });
        JButton previewSelected = UiTheme.primaryButton(s.t("බිල්පත බලන්න / මුද්‍රණය", "Preview / Print Bill"));
        previewSelected.addActionListener(e -> {
            int row = table.getSelectedRow();
            if (row < 0 || row >= recent.size()) return;
            Sale sale = recent.get(row);
            ReceiptPrinter.showPreviewDialog(this, store,
                    ReceiptPrinter.renderSaleReceipt(sale, store.settings, s), sale.invoiceNo);
        });
        footBtns.add(returnSelected);
        footBtns.add(previewSelected);
        recFooter.add(hint, BorderLayout.WEST);
        recFooter.add(footBtns, BorderLayout.EAST);
        recentCard.add(recFooter, BorderLayout.SOUTH);

        add(recentCard, BorderLayout.CENTER);
        revalidate();
        repaint();
    }

    private JPanel kpiCard(String label, String value, String sub, Color accent, boolean dark) {
        JPanel p = UiTheme.accentCardPanel(dark, accent);
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        JLabel l = new JLabel(label);
        l.setFont(UiTheme.uiFont(Font.BOLD, 12));
        l.setForeground(UiTheme.muted(dark));

        JLabel v = new JLabel(value);
        v.setFont(UiTheme.uiFont(Font.BOLD, 22));
        v.setForeground(accent);

        JLabel subLbl = new JLabel(sub);
        subLbl.setFont(UiTheme.uiFont(Font.PLAIN, 11));
        subLbl.setForeground(UiTheme.muted(dark));

        p.add(l);
        p.add(Box.createVerticalStrut(6));
        p.add(v);
        p.add(Box.createVerticalStrut(4));
        p.add(subLbl);
        return p;
    }
}
