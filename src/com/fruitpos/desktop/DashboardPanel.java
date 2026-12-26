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
    private final Runnable onOpenOtherPayments;
    private final Runnable onOpenSettleCredit;
    private String billSearch = "";
    private String sortField = "date"; // date | name | invoice
    private boolean sortAsc = false;
    private boolean todayFullQuickToggle = false;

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
        this(store, onNavigateTab, () -> onNavigateTab.accept(1), () -> onNavigateTab.accept(3));
    }

    public DashboardPanel(DataStore store, IntConsumer onNavigateTab, Runnable onOpenOtherPayments) {
        this(store, onNavigateTab, onOpenOtherPayments, () -> onNavigateTab.accept(3));
    }

    public DashboardPanel(DataStore store, IntConsumer onNavigateTab, Runnable onOpenOtherPayments, Runnable onOpenSettleCredit) {
        this.store = store;
        this.onNavigateTab = onNavigateTab;
        this.onOpenOtherPayments = onOpenOtherPayments != null ? onOpenOtherPayments : () -> onNavigateTab.accept(1);
        this.onOpenSettleCredit = onOpenSettleCredit != null ? onOpenSettleCredit : () -> onNavigateTab.accept(3);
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

        JPanel top = new JPanel(new BorderLayout(0, 12));
        top.setOpaque(false);

        // 4 Elevated KPI Cards (clickable to view Brief History)
        JPanel kpiGrid = new JPanel(new GridLayout(1, 4, 14, 14));
        kpiGrid.setOpaque(false);
        kpiGrid.add(kpiCard(s.todaySales(), s.currency() + " " + UiTheme.money(today.totalSales),
                today.invoiceCount + " " + s.t("බිල්පත් අද • ක්ලික් කරන්න", "bills today • Click for history"),
                UiTheme.PRIMARY, dark, () -> showKpiHistory("sales")));
        kpiGrid.add(kpiCard(s.todayCommission(), s.currency() + " " + UiTheme.money(today.totalCommission),
                String.format("%.1f%% rate • Click for history", store.settings.commissionPercent),
                UiTheme.ACCENT_TEAL, dark, () -> showKpiHistory("commission")));
        kpiGrid.add(kpiCard(s.cashInHand(), s.currency() + " " + UiTheme.money(today.totalCashInHand()),
                store.getAvailableBatches().size() + " " + s.t("සක්‍රීය තොග • ක්ලික් කරන්න", "active stocks • Click for history"),
                UiTheme.ACCENT_BLUE, dark, () -> showKpiHistory("cash")));
        kpiGrid.add(kpiCard(s.totalOutstanding(), s.currency() + " " + UiTheme.money(store.getTotalCustomerOutstanding()),
                debtorCount + " " + s.t("ණය ගැනුම්කරුවන් • ක්ලික් කරන්න", "credit customers • Click for history"),
                UiTheme.ACCENT_AMBER, dark, () -> showKpiHistory("outstanding")));
        top.add(kpiGrid, BorderLayout.NORTH);

        // Quick Actions Bar (customizable in Settings, true wrapped multi-row alignment)
        JPanel actionsCard = UiTheme.cardPanel(dark);
        actionsCard.setLayout(new UiTheme.WrapLayout(FlowLayout.LEFT, 8, 8));
        List<String> qa = store.settings.quickActions;
        if (qa.contains("new_sale")) {
            JButton newBill = UiTheme.primaryButton("+ " + s.newSale() + " (F2)");
            newBill.addActionListener(e -> onNavigateTab.accept(1));
            actionsCard.add(newBill);
        }
        if (qa.contains("non_stock_bill")) {
            JButton nsb = UiTheme.secondaryButton(s.t("තොග රහිත බිල", "Non-Stock Bill"), dark);
            nsb.addActionListener(e -> new NonStockBillDialog(SwingUtilities.getWindowAncestor(this), store).setVisible(true));
            actionsCard.add(nsb);
        }
        if (qa.contains("stock_in")) {
            JButton stockIn = UiTheme.secondaryButton("+ " + s.stockIn() + " (" + store.getAvailableBatches().size() + ")", dark);
            stockIn.addActionListener(e -> onNavigateTab.accept(2));
            actionsCard.add(stockIn);
        }
        if (qa.contains("settle_credit")) {
            JButton settle = UiTheme.secondaryButton(s.settleCredit(), dark);
            settle.addActionListener(e -> onOpenSettleCredit.run());
            actionsCard.add(settle);
        }
        if (qa.contains("other_payments")) {
            JButton opBtn = UiTheme.secondaryButton((store.isFreeTier() ? "[Pro] " : "") + s.laborPayment(), dark);
            opBtn.addActionListener(e -> {
                if (store.isFreeTier()) {
                    UiTheme.showFullAccessRequired(this, store, s.laborPayment(), this::rebuild);
                    return;
                }
                onOpenOtherPayments.run();
            });
            actionsCard.add(opBtn);
        }
        if (qa.contains("vendor_settlement")) {
            JButton vSettle = UiTheme.secondaryButton((store.isFreeTier() ? "[Pro] " : "") + s.vendorSettlement(), dark);
            vSettle.addActionListener(e -> {
                if (store.isFreeTier()) {
                    UiTheme.showFullAccessRequired(this, store, s.vendorSettlement(), this::rebuild);
                    return;
                }
                onNavigateTab.accept(2);
            });
            actionsCard.add(vSettle);
        }
        if (qa.contains("return_item")) {
            JButton retBtn = UiTheme.secondaryButton(s.returnItem(), dark);
            retBtn.addActionListener(e -> new ReturnsDialog(SwingUtilities.getWindowAncestor(this), store, null).setVisible(true));
            actionsCard.add(retBtn);
        }
        if (qa.contains("add_vendor")) {
            JButton avBtn = UiTheme.secondaryButton("+ " + s.t("වෙන්ඩර්", "Add Vendor"), dark);
            avBtn.addActionListener(e -> onNavigateTab.accept(2));
            actionsCard.add(avBtn);
        }
        if (qa.contains("add_customer")) {
            JButton acBtn = UiTheme.secondaryButton("+ " + s.t("ගැනුම්කරු", "Add Customer"), dark);
            acBtn.addActionListener(e -> onNavigateTab.accept(3));
            actionsCard.add(acBtn);
        }
        if (qa.contains("reports")) {
            JButton repBtn = UiTheme.secondaryButton((store.isFreeTier() ? "[Pro] " : "") + s.navReports(), dark);
            repBtn.addActionListener(e -> onNavigateTab.accept(4));
            actionsCard.add(repBtn);
        }
        if (qa.contains("settings")) {
            JButton stBtn = UiTheme.secondaryButton(s.navSettings(), dark);
            stBtn.addActionListener(e -> onNavigateTab.accept(5));
            actionsCard.add(stBtn);
        }
        if (qa.contains("sync_now")) {
            JButton syncBtn = UiTheme.secondaryButton((store.isFreeTier() ? "[Pro] " : "") + s.t("දැන් Sync", "Sync Now"), dark);
            syncBtn.addActionListener(e -> {
                if (store.isFreeTier()) {
                    UiTheme.showFullAccessRequired(this, store, "Cloud Sync", this::rebuild);
                    return;
                }
                store.scheduleCrossDevicePushIfEnabled();
                store.scheduleFirebaseAutoSyncIfEnabled();
                JOptionPane.showMessageDialog(this, s.t("Cloud Sync ආරම්භ කරන ලදී.", "Background Cloud Sync triggered."));
            });
            actionsCard.add(syncBtn);
        }
        top.add(actionsCard, BorderLayout.CENTER);

        add(top, BorderLayout.NORTH);

        // Recent Bills Card (auto-excludes returned bills & auto-updates settled credit)
        JPanel recentCard = UiTheme.cardPanel(dark);
        recentCard.setLayout(new BorderLayout(10, 10));

        boolean showTodayFull = todayFullQuickToggle || store.settings.recentBillsLimit == 0;
        LocalDate todayDate = LocalDate.now();
        List<Sale> allRecent = store.getRecentBillsExcludingReturned();
        List<Sale> filtered = new ArrayList<>();
        String q = billSearch.trim().toLowerCase();
        for (Sale sl : allRecent) {
            if (showTodayFull && !Models.parseIso(sl.createdAt).toLocalDate().equals(todayDate)) {
                continue;
            }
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
        List<Sale> recent = showTodayFull
                ? filtered
                : (filtered.size() > maxBills ? new ArrayList<>(filtered.subList(0, maxBills)) : filtered);

        JPanel recHeader = new JPanel(new BorderLayout(0, 6));
        recHeader.setOpaque(false);
        JLabel recTitle = new JLabel(showTodayFull
                ? (s.recentBills() + " — " + s.t("අද සියලු බිල්පත්", "Today's Full Bills") + " (" + recent.size() + ")")
                : (s.recentBills() + "  (" + recent.size() + " / " + maxBills + ")"));
        recTitle.setFont(UiTheme.uiFont(Font.BOLD, 16));
        recTitle.setForeground(UiTheme.text(dark));

        JPanel searchRow = new JPanel(new UiTheme.WrapLayout(FlowLayout.LEFT, 6, 4));
        searchRow.setOpaque(false);

        JButton todayToggleBtn = showTodayFull
                ? UiTheme.primaryButton(s.t("අද සියල්ල [ON]", "Today Full [ON]"))
                : UiTheme.secondaryButton(s.t("අද සියල්ල", "Today Full"), dark);
        todayToggleBtn.addActionListener(e -> {
            if (store.settings.recentBillsLimit == 0) {
                store.settings.recentBillsLimit = 5;
                todayFullQuickToggle = false;
                store.updateSettings(store.settings);
            } else {
                todayFullQuickToggle = !todayFullQuickToggle;
                rebuild();
            }
        });
        searchRow.add(todayToggleBtn);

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
                sortAsc ? s.t("ආරෝහණ (Asc)", "Asc (A-Z)") : s.t("අවරෝහණ (Desc)", "Desc (Z-A)"), dark);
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

        recHeader.add(recTitle, BorderLayout.NORTH);
        recHeader.add(searchRow, BorderLayout.CENTER);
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
                sale.isCheque ? "CREDIT (CHEQUE)" : sale.paymentMode.toUpperCase(),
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
                            ReceiptPrinter.renderSaleReceipt(sale, store.settings, s, false),
                            sale.isCheque ? (sale.invoiceNo + " — Customer Copy") : sale.invoiceNo);
                    if (sale.isCheque) {
                        ReceiptPrinter.showPreviewDialog(
                                DashboardPanel.this,
                                store,
                                ReceiptPrinter.renderSaleReceipt(sale, store.settings, s, true),
                                sale.invoiceNo + " — Shop Copy (Signature)");
                    }
                }
            }
        });
        recentCard.add(UiTheme.styledScroll(table, dark), BorderLayout.CENTER);

        JPanel recFooter = new JPanel(new BorderLayout(0, 4));
        recFooter.setOpaque(false);
        JLabel hint = new JLabel(s.t("බිල්පත මුද්‍රණයට දෙවරක් ක්ලික් කරන්න", "Tip: Double-click any bill to preview or print"));
        hint.setFont(UiTheme.uiFont(Font.PLAIN, 12));
        hint.setForeground(UiTheme.muted(dark));

        JPanel footBtns = new JPanel(new UiTheme.WrapLayout(FlowLayout.RIGHT, 8, 2));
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
                    ReceiptPrinter.renderSaleReceipt(sale, store.settings, s, false),
                    sale.isCheque ? (sale.invoiceNo + " — Customer Copy") : sale.invoiceNo);
            if (sale.isCheque) {
                ReceiptPrinter.showPreviewDialog(this, store,
                        ReceiptPrinter.renderSaleReceipt(sale, store.settings, s, true),
                        sale.invoiceNo + " — Shop Copy (Signature)");
            }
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

    private void showKpiHistory(String metricKey) {
        boolean dark = store.settings.darkMode;
        Strings s = store.strings();
        LocalDate todayDate = LocalDate.now();
        DailyReportSummary d = store.getDailySummary(todayDate);
        DateTimeFormatter timeOnly = DateTimeFormatter.ofPattern("HH:mm");

        String title;
        List<String> lines = new ArrayList<>();
        if ("sales".equals(metricKey)) {
            title = s.todaySales();
            for (Sale sl : store.getSalesForDate(todayDate)) {
                lines.add(sl.invoiceNo + " [" + timeOnly.format(Models.parseIso(sl.createdAt)) + "] "
                        + displayBillCustomer(sl, s) + " (" + sl.paymentMode.toUpperCase() + ") = Rs. "
                        + UiTheme.money(sl.totalAmount));
            }
            lines.add("Total: Rs. " + UiTheme.money(d.totalSales) + " (" + d.invoiceCount + " invoices)");
        } else if ("commission".equals(metricKey)) {
            title = s.todayCommission();
            for (Map<String, Object> r : store.getCommissionBreakdownForDate(todayDate)) {
                String fruit = Models.resolveFruitForLang(String.valueOf(r.get("fruit_name")), store.settings.language);
                String batch = String.valueOf(r.get("batch_code"));
                double comm = ((Number) r.get("commission_total")).doubleValue();
                lines.add(fruit + " (" + batch + "): Rs. " + UiTheme.money(comm));
            }
            lines.add("Total Commission: Rs. " + UiTheme.money(d.totalCommission));
        } else if ("cash".equals(metricKey)) {
            title = s.cashInHand();
            lines.add("Cash Sales: + Rs. " + UiTheme.money(d.cashSales));
            lines.add("Partial Cash: + Rs. " + UiTheme.money(d.partialCashCollected));
            lines.add("Credit Collected: + Rs. " + UiTheme.money(d.creditPaymentsCollected));
            lines.add("Cash Refunds: - Rs. " + UiTheme.money(d.cashRefunds));
            lines.add("Other Payments: - Rs. " + UiTheme.money(d.laborPaymentsTotal));
            lines.add("Cash in Hand: Rs. " + UiTheme.money(d.totalCashInHand()));
        } else {
            title = s.totalOutstanding();
            List<Customer> debtors = new ArrayList<>();
            for (Customer c : store.customers) if (c.outstandingBalance > 0.001) debtors.add(c);
            debtors.sort((a, b) -> Double.compare(b.outstandingBalance, a.outstandingBalance));
            for (Customer c : debtors) {
                lines.add(c.displayLabel() + (c.phone.isEmpty() ? "" : " (" + c.phone + ")")
                        + ": Rs. " + UiTheme.money(c.outstandingBalance));
            }
            lines.add("Total Outstanding: Rs. " + UiTheme.money(store.getTotalCustomerOutstanding())
                    + " (" + debtors.size() + " customers)");
        }

        JDialog dlg = new JDialog(SwingUtilities.getWindowAncestor(this),
                title + " — " + s.briefHistory(), Dialog.ModalityType.APPLICATION_MODAL);
        dlg.setSize(580, 420);
        dlg.setLocationRelativeTo(this);
        JPanel root = new JPanel(new BorderLayout(8, 10));
        root.setBackground(UiTheme.bg(dark));
        root.setBorder(new EmptyBorder(14, 16, 14, 16));

        JTextArea area = new JTextArea(String.join("\n", lines));
        area.setEditable(false);
        area.setFont(UiTheme.uiFont(Font.PLAIN, 13));
        area.setBackground(UiTheme.card(dark));
        area.setForeground(UiTheme.text(dark));
        area.setBorder(new EmptyBorder(10, 12, 10, 12));
        root.add(UiTheme.styledScroll(area, dark), BorderLayout.CENTER);

        JPanel foot = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        foot.setOpaque(false);
        JButton printB = UiTheme.primaryButton(s.printReport());
        printB.addActionListener(e -> ReceiptPrinter.showPreviewDialog(dlg, store,
                ReceiptPrinter.renderReportReceipt(title, todayDate.toString(), lines, store.settings),
                title.replace(" ", "_")));
        JButton closeB = UiTheme.secondaryButton(s.close(), dark);
        closeB.addActionListener(e -> dlg.dispose());
        foot.add(printB);
        foot.add(closeB);
        root.add(foot, BorderLayout.SOUTH);
        dlg.setContentPane(root);
        dlg.setVisible(true);
    }

    private JPanel kpiCard(String label, String value, String sub, Color accent, boolean dark, Runnable onClick) {
        JPanel p = UiTheme.accentCardPanel(dark, accent);
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        p.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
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
        p.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                if (onClick != null) onClick.run();
            }
        });
        return p;
    }
}
