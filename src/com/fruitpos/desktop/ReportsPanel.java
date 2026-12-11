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

/**
 * Full-Access Reports Panel (v1.1.2):
 * 1. Daily Sales Report — click ANY metric row for Brief History + Print Report
 * 2. Daily Commission Report
 * 3. Vendor Statement — simplified vendor list; click a vendor for Brief History + Print
 * 4. Customer Outstanding
 * 5. Purchased History — All Dates / Selected Date toggle + total cost + Print Report
 */
public final class ReportsPanel extends JPanel {
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final DataStore store;
    private final Runnable onRefreshApp;
    private LocalDate selectedDate = LocalDate.now();
    private boolean purchasedFilterByDate = false;
    private int activeTabIndex = 0;

    public ReportsPanel(DataStore store, Runnable onRefreshApp) {
        this.store = store;
        this.onRefreshApp = onRefreshApp;
        setLayout(new BorderLayout(10, 10));
        setBorder(new EmptyBorder(12, 12, 12, 12));
        rebuild();
    }

    public void rebuild() {
        removeAll();
        boolean dark = store.settings.darkMode;
        Strings s = store.strings();
        setBackground(UiTheme.bg(dark));

        if (store.isFreeTier()) {
            add(UiTheme.lockedView(store, s.navReports(), onRefreshApp), BorderLayout.CENTER);
            revalidate();
            repaint();
            return;
        }

        // Top Date Navigation + Print Report Bar
        JPanel topBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        topBar.setOpaque(false);
        JButton prevBtn = UiTheme.secondaryButton("< Prev");
        prevBtn.addActionListener(e -> { selectedDate = selectedDate.minusDays(1); rebuild(); });
        JTextField dateField = new JTextField(selectedDate.format(DATE_FMT), 10);
        dateField.addActionListener(e -> {
            try { selectedDate = LocalDate.parse(dateField.getText().trim()); rebuild(); } catch (Exception ignored) {}
        });
        JButton nextBtn = UiTheme.secondaryButton("Next >");
        nextBtn.addActionListener(e -> { selectedDate = selectedDate.plusDays(1); rebuild(); });
        JButton todayBtn = UiTheme.secondaryButton("Today");
        todayBtn.addActionListener(e -> { selectedDate = LocalDate.now(); rebuild(); });
        JButton printRepBtn = UiTheme.primaryButton(s.printReport());
        printRepBtn.addActionListener(e -> printDailySummary());

        topBar.add(new JLabel("Date:"));
        topBar.add(prevBtn);
        topBar.add(dateField);
        topBar.add(nextBtn);
        topBar.add(todayBtn);
        topBar.add(Box.createHorizontalStrut(12));
        topBar.add(printRepBtn);
        add(topBar, BorderLayout.NORTH);

        JTabbedPane tabs = new JTabbedPane();
        tabs.setFont(UiTheme.uiFont(Font.BOLD, 13));
        tabs.addTab(s.t("දෛනික අලෙවි වාර්තාව", "Daily Sales"), buildDailySalesTab(dark, s));
        tabs.addTab(s.t("දෛනික කොමිස්", "Commission"), buildCommissionTab(dark, s));
        tabs.addTab(s.t("වෙන්ඩර් වාර්තාව", "Vendor Statement"), buildVendorStatementTab(dark, s));
        tabs.addTab(s.t("ණය වාර්තාව", "Customer Outstanding"), buildCustomerOutstandingTab(dark, s));
        tabs.addTab(s.purchasedHistory(), buildPurchasedHistoryTab(dark, s));
        tabs.setSelectedIndex(Math.min(activeTabIndex, 4));
        tabs.addChangeListener(e -> activeTabIndex = tabs.getSelectedIndex());

        add(tabs, BorderLayout.CENTER);
        revalidate();
        repaint();
    }

    private JPanel buildDailySalesTab(boolean dark, Strings s) {
        DailyReportSummary d = store.getDailySummary(selectedDate);
        JPanel p = new JPanel(new BorderLayout(8, 8));
        p.setBackground(UiTheme.bg(dark));
        p.setBorder(new EmptyBorder(10, 4, 4, 4));

        JLabel hint = new JLabel(s.t("කෙටි ඉතිහාසය බැලීමට ඕනෑම අයිතමයක් ක්ලික් කරන්න",
                "Click any row below to inspect its Brief History & print"));
        hint.setForeground(UiTheme.muted(dark));
        p.add(hint, BorderLayout.NORTH);

        String[][] rows = {
            {"Total Invoices", String.valueOf(d.invoiceCount)},
            {"Today's Sales", "Rs. " + UiTheme.money(d.totalSales)},
            {"Cash Sales", "Rs. " + UiTheme.money(d.cashSales + d.partialCashCollected)},
            {"Credit Given", "Rs. " + UiTheme.money(d.creditGiven)},
            {"Credit Collected", "Rs. " + UiTheme.money(d.creditPaymentsCollected)},
            {"Today's Returns", "Rs. " + UiTheme.money(d.totalReturns)},
            {"Today's Labor Payments", "Rs. " + UiTheme.money(d.laborPaymentsTotal)},
            {"Cash in Hand", "Rs. " + UiTheme.money(d.totalCashInHand())}
        };
        DefaultTableModel tm = new DefaultTableModel(new String[]{"Metric (Click for Brief History)", "Value"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        for (String[] r : rows) tm.addRow(r);

        JTable tbl = new JTable(tm);
        tbl.setRowHeight(34);
        tbl.setFont(UiTheme.uiFont(Font.BOLD, 14));
        tbl.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                int row = tbl.getSelectedRow();
                if (row >= 0) openDailyMetricBriefHistory(row, rows[row][0], d);
            }
        });
        p.add(new JScrollPane(tbl), BorderLayout.CENTER);
        return p;
    }

    private void openDailyMetricBriefHistory(int rowIdx, String title, DailyReportSummary d) {
        List<String> lines = new ArrayList<>();
        switch (rowIdx) {
            case 0:
            case 1:
                for (Sale sl : store.getSalesForDate(selectedDate)) {
                    lines.add(sl.invoiceNo + " [" + TIME_FMT.format(Models.parseIso(sl.createdAt)) + "] "
                            + sl.customerName + " (" + sl.paymentMode.toUpperCase() + ")"
                            + (sl.discount > 0 ? " Disc:-" + UiTheme.money(sl.discount) : "")
                            + " = Rs. " + UiTheme.money(sl.totalAmount));
                }
                lines.add("Total: Rs. " + UiTheme.money(d.totalSales) + " (" + d.invoiceCount + " invoices)");
                break;
            case 2:
                for (Sale sl : store.getSalesForDate(selectedDate)) {
                    if ("cash".equals(sl.paymentMode) || ("partial".equals(sl.paymentMode) && sl.paidAmount > 0)) {
                        lines.add(sl.invoiceNo + " " + sl.customerName + " (" + sl.paymentMode.toUpperCase() + "): Rs. " + UiTheme.money(sl.paidAmount));
                    }
                }
                lines.add("Total: Rs. " + UiTheme.money(d.cashSales + d.partialCashCollected));
                break;
            case 3:
                for (Sale sl : store.getSalesForDate(selectedDate)) {
                    if (sl.balanceAmount > 0.001) {
                        lines.add(sl.invoiceNo + " " + sl.customerName + " | Given: Rs. " + UiTheme.money(sl.balanceAmount)
                                + " | Open: Rs. " + UiTheme.money(sl.remainingBalance()));
                    }
                }
                lines.add("Total: Rs. " + UiTheme.money(d.creditGiven));
                break;
            case 4:
                for (CreditPayment cp : store.getCreditPaymentsForDate(selectedDate)) {
                    lines.add(cp.receiptNo + " [" + TIME_FMT.format(Models.parseIso(cp.paidAt)) + "] "
                            + cp.customerName + ": Rs. " + UiTheme.money(cp.amount));
                }
                lines.add("Total: Rs. " + UiTheme.money(d.creditPaymentsCollected));
                break;
            case 5:
                for (SaleReturn r : store.getSaleReturnsForDate(selectedDate)) {
                    lines.add(r.returnNo + " (" + r.invoiceNo + ") "
                            + Models.resolveFruitForLang(r.fruitName, store.settings.language)
                            + ": Rs. " + UiTheme.money(r.returnAmount) + " [" + r.refundMode + "]");
                }
                lines.add("Total: Rs. " + UiTheme.money(d.totalReturns));
                break;
            case 6:
                for (LaborPayment lp : store.getLaborPaymentsForDate(selectedDate)) {
                    lines.add(lp.voucherNo + " [" + TIME_FMT.format(Models.parseIso(lp.paidAt)) + "] "
                            + lp.workerName + ": Rs. " + UiTheme.money(lp.amount));
                }
                lines.add("Total: Rs. " + UiTheme.money(d.laborPaymentsTotal));
                break;
            default:
                lines.add("Cash Sales: + Rs. " + UiTheme.money(d.cashSales));
                lines.add("Partial Cash: + Rs. " + UiTheme.money(d.partialCashCollected));
                lines.add("Credit Collected: + Rs. " + UiTheme.money(d.creditPaymentsCollected));
                lines.add("Cash Refunds: - Rs. " + UiTheme.money(d.cashRefunds));
                lines.add("Labor Payments: - Rs. " + UiTheme.money(d.laborPaymentsTotal));
                lines.add("Cash in Hand: Rs. " + UiTheme.money(d.totalCashInHand()));
        }
        showBriefHistoryDialog(title + " — " + store.strings().briefHistory(), lines);
    }

    private void printDailySummary() {
        DailyReportSummary d = store.getDailySummary(selectedDate);
        List<String> rows = Arrays.asList(
                "Total Invoices: " + d.invoiceCount,
                "Total Sales: Rs. " + UiTheme.money(d.totalSales),
                "Cash Sales: Rs. " + UiTheme.money(d.cashSales + d.partialCashCollected),
                "Credit Given: Rs. " + UiTheme.money(d.creditGiven),
                "Credit Collected: Rs. " + UiTheme.money(d.creditPaymentsCollected),
                "Returns: Rs. " + UiTheme.money(d.totalReturns),
                "Labor Payments: Rs. " + UiTheme.money(d.laborPaymentsTotal),
                "Commission: Rs. " + UiTheme.money(d.totalCommission),
                "Cash in Hand: Rs. " + UiTheme.money(d.totalCashInHand())
        );
        ReceiptPrinter.showPreviewDialog(this, store,
                ReceiptPrinter.renderReportReceipt("Daily Sales Report", selectedDate.format(DATE_FMT), rows, store.settings),
                "Daily_Sales_" + selectedDate.format(DATE_FMT));
    }

    private JPanel buildCommissionTab(boolean dark, Strings s) {
        DailyReportSummary d = store.getDailySummary(selectedDate);
        JPanel p = new JPanel(new BorderLayout(8, 8));
        p.setBackground(UiTheme.bg(dark));
        p.setBorder(new EmptyBorder(10, 4, 4, 4));

        JLabel banner = new JLabel("Daily Commission (" + selectedDate.format(DATE_FMT) + "): Rs. " + UiTheme.money(d.totalCommission));
        banner.setFont(UiTheme.uiFont(Font.BOLD, 17));
        banner.setForeground(UiTheme.PRIMARY);
        p.add(banner, BorderLayout.NORTH);

        DefaultTableModel tm = new DefaultTableModel(new String[]{"Fruit", "Batch", "Vendor", "Kg", "Gross (Rs.)", "Commission", "Vendor Share"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        for (Map<String, Object> row : store.getCommissionBreakdownForDate(selectedDate)) {
            tm.addRow(new Object[]{
                Models.resolveFruitForLang(String.valueOf(row.get("fruit_name")), store.settings.language),
                row.get("batch_code"), row.get("vendor_name"),
                String.format("%.1f", (Double) row.get("total_kg")),
                UiTheme.money((Double) row.get("gross_sales")),
                UiTheme.money((Double) row.get("commission_amount")),
                UiTheme.money((Double) row.get("vendor_amount"))
            });
        }
        JTable tbl = new JTable(tm);
        tbl.setRowHeight(26);
        p.add(new JScrollPane(tbl), BorderLayout.CENTER);
        return p;
    }

    /** Simplified Vendor Statement: clean list, click a Vendor for Brief History + Print. */
    private JPanel buildVendorStatementTab(boolean dark, Strings s) {
        JPanel p = new JPanel(new BorderLayout(8, 8));
        p.setBackground(UiTheme.bg(dark));
        p.setBorder(new EmptyBorder(10, 4, 4, 4));

        JLabel hint = new JLabel(s.t("වෙන්ඩර් කෙටි ඉතිහාසය බැලීමට වෙන්ඩර් ක්ලික් කරන්න",
                "Click a vendor to open their Brief History & print statement"));
        hint.setForeground(UiTheme.muted(dark));
        p.add(hint, BorderLayout.NORTH);

        List<VendorUnsettledSummary> summaries = store.getVendorUnsettledSummaries();
        DefaultTableModel tm = new DefaultTableModel(new String[]{"Vendor", "Net Payable (Rs.)"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        for (VendorUnsettledSummary v : summaries) {
            tm.addRow(new Object[]{v.vendor.displayNameWithArea(), UiTheme.money(v.unsettledPayable)});
        }
        JTable tbl = new JTable(tm);
        tbl.setRowHeight(32);
        tbl.setFont(UiTheme.uiFont(Font.BOLD, 13));
        tbl.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                int row = tbl.getSelectedRow();
                if (row >= 0 && row < summaries.size()) {
                    VendorUnsettledSummary v = summaries.get(row);
                    List<String> lines = new ArrayList<>();
                    lines.add("Vendor: " + v.vendor.displayNameWithArea());
                    lines.add("Remaining Stock: " + String.format("%.1f Kg / %d Boxes", v.remainingStockKg, v.remainingStockBoxes));
                    lines.add("Gross Unsettled Sales: Rs. " + UiTheme.money(v.unsettledGrossSales));
                    lines.add("Commission: Rs. " + UiTheme.money(v.unsettledCommission));
                    lines.add("Net Payable: Rs. " + UiTheme.money(v.unsettledPayable));
                    lines.add("--- Unsettled Sold Items ---");
                    for (SaleItem it : store.getUnsettledSaleItemsForVendor(v.vendor.id)) {
                        lines.add("• " + Models.resolveFruitForLang(it.fruitName, store.settings.language)
                                + " (" + it.batchCode + "): Rs. " + UiTheme.money(it.lineTotal));
                    }
                    lines.add("--- Past Settlements ---");
                    for (VendorSettlement st : store.getSettlementsForVendor(v.vendor.id)) {
                        lines.add("• " + st.settlementNo + " (" + DT_FMT.format(Models.parseIso(st.settledAt))
                                + "): Rs. " + UiTheme.money(st.netPayable));
                    }
                    showBriefHistoryDialog("Vendor Statement — " + v.vendor.name, lines);
                }
            }
        });
        p.add(new JScrollPane(tbl), BorderLayout.CENTER);
        return p;
    }

    private JPanel buildCustomerOutstandingTab(boolean dark, Strings s) {
        JPanel p = new JPanel(new BorderLayout(8, 8));
        p.setBackground(UiTheme.bg(dark));
        p.setBorder(new EmptyBorder(10, 4, 4, 4));

        JLabel banner = new JLabel("Total Outstanding Credit: Rs. " + UiTheme.money(store.getTotalCustomerOutstanding()));
        banner.setFont(UiTheme.uiFont(Font.BOLD, 17));
        banner.setForeground(UiTheme.ACCENT_AMBER);
        p.add(banner, BorderLayout.NORTH);

        List<Customer> debtors = new ArrayList<>();
        for (Customer c : store.customers) if (c.outstandingBalance > 0.01) debtors.add(c);
        debtors.sort((a, b) -> Double.compare(b.outstandingBalance, a.outstandingBalance));

        DefaultTableModel tm = new DefaultTableModel(new String[]{"Customer", "Phone", "Credit Limit (Rs.)", "Outstanding (Rs.)"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        for (Customer c : debtors) {
            tm.addRow(new Object[]{c.displayLabel(), c.phone, UiTheme.money(c.creditLimit), UiTheme.money(c.outstandingBalance)});
        }
        JTable tbl = new JTable(tm);
        tbl.setRowHeight(26);
        p.add(new JScrollPane(tbl), BorderLayout.CENTER);
        return p;
    }

    private JPanel buildPurchasedHistoryTab(boolean dark, Strings s) {
        JPanel p = new JPanel(new BorderLayout(8, 8));
        p.setBackground(UiTheme.bg(dark));
        p.setBorder(new EmptyBorder(10, 4, 4, 4));

        List<FruitBatch> list = store.getPurchasedBatches(purchasedFilterByDate ? selectedDate : null);
        double totalCost = 0;
        for (FruitBatch b : list) totalCost += b.purchaseTotalCost;

        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        top.setOpaque(false);
        JButton allB = !purchasedFilterByDate ? UiTheme.primaryButton("All Dates") : UiTheme.secondaryButton("All Dates");
        allB.addActionListener(e -> { purchasedFilterByDate = false; rebuild(); });
        JButton dayB = purchasedFilterByDate ? UiTheme.primaryButton("Date: " + selectedDate.format(DATE_FMT))
                : UiTheme.secondaryButton("Date: " + selectedDate.format(DATE_FMT));
        dayB.addActionListener(e -> { purchasedFilterByDate = true; rebuild(); });
        JLabel sumLbl = new JLabel("   Total Purchased (" + list.size() + " lots): Rs. " + UiTheme.money(totalCost));
        sumLbl.setFont(UiTheme.uiFont(Font.BOLD, 15));
        sumLbl.setForeground(UiTheme.ACCENT_INDIGO);
        top.add(allB);
        top.add(dayB);
        top.add(sumLbl);
        p.add(top, BorderLayout.NORTH);

        DefaultTableModel tm = new DefaultTableModel(
                new String[]{"Batch Code", "Fruit", "Supplier / Vendor", "Qty (Initial / Rem)", "Unit Cost", "Total Cost (Rs.)", "Date"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        for (FruitBatch b : list) {
            String qty = b.isBoxes()
                    ? (b.initialCrates + " / " + b.remainingCrates + " Bx")
                    : String.format("%.1f / %.1f Kg", b.initialWeightKg, b.remainingWeightKg);
            tm.addRow(new Object[]{
                b.batchCode,
                Models.resolveFruitForLang(b.fruitName, store.settings.language),
                b.sourceDisplayName(), qty,
                UiTheme.money(b.purchaseUnitCost),
                UiTheme.money(b.purchaseTotalCost),
                DT_FMT.format(Models.parseIso(b.receivedAt))
            });
        }
        JTable tbl = new JTable(tm);
        tbl.setRowHeight(26);
        p.add(new JScrollPane(tbl), BorderLayout.CENTER);

        double finalTotal = totalCost;
        JPanel foot = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        foot.setOpaque(false);
        JButton printB = UiTheme.primaryButton(s.printReport());
        printB.addActionListener(e -> {
            List<String> lines = new ArrayList<>();
            for (FruitBatch b : list) {
                lines.add(b.batchCode + " " + Models.resolveFruitForLang(b.fruitName, store.settings.language)
                        + " (" + b.sourceDisplayName() + "): Rs. " + UiTheme.money(b.purchaseTotalCost));
            }
            lines.add("Total: Rs. " + UiTheme.money(finalTotal));
            ReceiptPrinter.showPreviewDialog(this, store,
                    ReceiptPrinter.renderReportReceipt(s.purchasedHistory(), selectedDate.format(DATE_FMT), lines, store.settings),
                    "Purchased_History");
        });
        foot.add(printB);
        p.add(foot, BorderLayout.SOUTH);
        return p;
    }

    private void showBriefHistoryDialog(String title, List<String> lines) {
        JDialog dlg = new JDialog(SwingUtilities.getWindowAncestor(this), title, Dialog.ModalityType.APPLICATION_MODAL);
        dlg.setSize(600, 460);
        dlg.setLocationRelativeTo(this);
        dlg.setLayout(new BorderLayout(8, 8));

        JTextArea area = new JTextArea(lines.isEmpty() ? store.strings().noData() : String.join("\n", lines));
        area.setEditable(false);
        area.setFont(new Font("Consolas", Font.PLAIN, 13));
        area.setBorder(new EmptyBorder(10, 12, 10, 12));
        dlg.add(new JScrollPane(area), BorderLayout.CENTER);

        JPanel foot = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        JButton printBtn = UiTheme.primaryButton(store.strings().printReport());
        printBtn.addActionListener(e -> {
            ReceiptPrinter.showPreviewDialog(dlg, store,
                    ReceiptPrinter.renderReportReceipt(title, selectedDate.format(DATE_FMT), lines, store.settings),
                    title);
        });
        JButton closeBtn = UiTheme.secondaryButton(store.strings().close());
        closeBtn.addActionListener(e -> dlg.dispose());
        foot.add(printBtn);
        foot.add(closeBtn);
        dlg.add(foot, BorderLayout.SOUTH);
        dlg.setVisible(true);
    }
}
