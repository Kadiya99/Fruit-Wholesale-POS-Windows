package com.fruitpos.desktop;

import com.fruitpos.desktop.Models.*;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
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
 * + One-click Excel-ready UTF-8 CSV Export for the active report tab.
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
        setLayout(new BorderLayout(12, 12));
        setBorder(new EmptyBorder(14, 16, 14, 16));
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

        // Top Date Navigation + Print & Excel CSV Export Bar
        JPanel topCard = UiTheme.cardPanel(dark);
        topCard.setLayout(new BorderLayout(10, 0));

        JPanel dateNav = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        dateNav.setOpaque(false);
        JLabel dateLbl = new JLabel(s.t("දිනය:", "Date:"));
        dateLbl.setFont(UiTheme.uiFont(Font.BOLD, 13));
        dateLbl.setForeground(UiTheme.muted(dark));

        JButton prevBtn = UiTheme.secondaryButton("< Prev", dark);
        prevBtn.addActionListener(e -> { selectedDate = selectedDate.minusDays(1); rebuild(); });
        JTextField dateField = new JTextField(selectedDate.format(DATE_FMT), 10);
        UiTheme.styleField(dateField, dark);
        dateField.setHorizontalAlignment(SwingConstants.CENTER);
        dateField.addActionListener(e -> {
            try { selectedDate = LocalDate.parse(dateField.getText().trim()); rebuild(); } catch (Exception ignored) {}
        });
        JButton nextBtn = UiTheme.secondaryButton("Next >", dark);
        nextBtn.addActionListener(e -> { selectedDate = selectedDate.plusDays(1); rebuild(); });
        JButton todayBtn = UiTheme.secondaryButton("Today", dark);
        todayBtn.addActionListener(e -> { selectedDate = LocalDate.now(); rebuild(); });

        dateNav.add(dateLbl);
        dateNav.add(prevBtn);
        dateNav.add(dateField);
        dateNav.add(nextBtn);
        dateNav.add(todayBtn);

        JPanel rightActions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        rightActions.setOpaque(false);
        JButton csvBtn = UiTheme.accentButton(s.t("CSV බාගන්න (Excel)", "Export CSV (Excel)"), UiTheme.ACCENT_TEAL);
        csvBtn.addActionListener(e -> exportActiveTabToCsv());
        JButton printRepBtn = UiTheme.primaryButton(s.printReport());
        printRepBtn.addActionListener(e -> printDailySummary());
        rightActions.add(csvBtn);
        rightActions.add(printRepBtn);

        topCard.add(dateNav, BorderLayout.WEST);
        topCard.add(rightActions, BorderLayout.EAST);
        add(topCard, BorderLayout.NORTH);

        JTabbedPane tabs = new JTabbedPane();
        UiTheme.styleTabbedPane(tabs, dark);
        tabs.addTab("  " + s.t("දෛනික අලෙවි වාර්තාව", "Daily Sales") + "  ", buildDailySalesTab(dark, s));
        tabs.addTab("  " + s.t("දෛනික කොමිස්", "Commission") + "  ", buildCommissionTab(dark, s));
        tabs.addTab("  " + s.t("වෙන්ඩර් වාර්තාව", "Vendor Statement") + "  ", buildVendorStatementTab(dark, s));
        tabs.addTab("  " + s.t("ණය වාර්තාව", "Customer Outstanding") + "  ", buildCustomerOutstandingTab(dark, s));
        tabs.addTab("  " + s.purchasedHistory() + "  ", buildPurchasedHistoryTab(dark, s));
        tabs.setSelectedIndex(Math.min(activeTabIndex, 4));
        tabs.addChangeListener(e -> activeTabIndex = tabs.getSelectedIndex());

        add(tabs, BorderLayout.CENTER);
        revalidate();
        repaint();
    }

    private JPanel buildDailySalesTab(boolean dark, Strings s) {
        DailyReportSummary d = store.getDailySummary(selectedDate);
        JPanel p = new JPanel(new BorderLayout(10, 10));
        p.setBackground(UiTheme.bg(dark));
        p.setBorder(new EmptyBorder(12, 4, 4, 4));

        JLabel hint = new JLabel(s.t("කෙටි ඉතිහාසය බැලීමට සහ මුද්‍රණය කිරීමට ඕනෑම අයිතමයක් ක්ලික් කරන්න",
                "Click any row below to inspect its Brief History & print report"));
        hint.setFont(UiTheme.uiFont(Font.PLAIN, 13));
        hint.setForeground(UiTheme.muted(dark));
        p.add(hint, BorderLayout.NORTH);

        List<Sale> dateSales = store.getSalesForDate(selectedDate);
        double cashCreditTotal = 0.0;
        double chequeCreditTotal = 0.0;
        for (Sale sl : dateSales) {
            if (sl.balanceAmount > 0.001) {
                if (sl.isCheque) chequeCreditTotal += sl.balanceAmount;
                else cashCreditTotal += sl.balanceAmount;
            }
        }

        String[][] rows = {
            {"Total Invoices", String.valueOf(d.invoiceCount)},
            {"Today's Sales", "Rs. " + UiTheme.money(d.totalSales)},
            {"Cash Sales", "Rs. " + UiTheme.money(d.cashSales + d.partialCashCollected)},
            {"Bank Sales", "Rs. " + UiTheme.money(d.bankSales)},
            {"Credit Given (All)", "Rs. " + UiTheme.money(d.creditGiven)},
            {"  ↳ Cash Credit", "Rs. " + UiTheme.money(cashCreditTotal)},
            {"  ↳ Cheque Credit", "Rs. " + UiTheme.money(chequeCreditTotal)},
            {"Credit Collected", "Rs. " + UiTheme.money(d.creditPaymentsCollected)},
            {"Today's Returns", "Rs. " + UiTheme.money(d.totalReturns)},
            {"Today's Other Payments", "Rs. " + UiTheme.money(d.laborPaymentsTotal)},
            {"Cash in Hand", "Rs. " + UiTheme.money(d.totalCashInHand())}
        };
        DefaultTableModel tm = new DefaultTableModel(new String[]{"Metric (Click for Brief History)", "Value"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        for (String[] r : rows) tm.addRow(r);

        JTable tbl = new JTable(tm);
        UiTheme.styleTable(tbl, dark, 1);
        tbl.setRowHeight(38);
        tbl.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                int row = tbl.getSelectedRow();
                if (row >= 0) openDailyMetricBriefHistory(row, rows[row][0].trim(), d);
            }
        });
        p.add(UiTheme.styledScroll(tbl, dark), BorderLayout.CENTER);
        return p;
    }

    private static final class HistoryEntry {
        final String text;
        final java.util.function.Consumer<Component> onPrint;
        final Color textColor;
        HistoryEntry(String text, java.util.function.Consumer<Component> onPrint) {
            this(text, onPrint, null);
        }
        HistoryEntry(String text, java.util.function.Consumer<Component> onPrint, Color textColor) {
            this.text = text;
            this.onPrint = onPrint;
            this.textColor = textColor;
        }
        @Override public String toString() { return text; }
    }

    private void openSalePrintOutput(Component parent, Sale sl) {
        Strings s = store.strings();
        ReceiptPrinter.showPreviewDialog(parent, store,
                ReceiptPrinter.renderSaleReceipt(sl, store.settings, s, false),
                sl.isCheque ? (sl.invoiceNo + " — Customer Copy") : sl.invoiceNo);
        if (sl.isCheque) {
            ReceiptPrinter.showPreviewDialog(parent, store,
                    ReceiptPrinter.renderSaleReceipt(sl, store.settings, s, true),
                    sl.invoiceNo + " — Shop Copy (Signature)");
        }
    }

    private void openDailyMetricBriefHistory(int rowIdx, String title, DailyReportSummary d) {
        List<HistoryEntry> entries = new ArrayList<>();
        Strings s = store.strings();
        switch (rowIdx) {
            case 0:
            case 1: {
                boolean dark = store.settings.darkMode;
                Set<Integer> paidTodayCustIds = new HashSet<>();
                for (CreditPayment cp : store.getCreditPaymentsForDate(selectedDate)) {
                    paidTodayCustIds.add(cp.customerId);
                }
                Color redColor = dark ? new Color(0xF8, 0x71, 0x71) : new Color(0xDC, 0x26, 0x26);
                Color blueColor = dark ? new Color(0x60, 0xA5, 0xFA) : new Color(0x1D, 0x4E, 0xD8);
                for (Sale sl : store.getSalesForDate(selectedDate)) {
                    boolean isCrOrPart = "credit".equals(sl.paymentMode) || "partial".equals(sl.paymentMode);
                    boolean paidToday = sl.remainingBalance() <= 0.001
                            || (sl.customerId != null && paidTodayCustIds.contains(sl.customerId));
                    Color rowColor = isCrOrPart ? (paidToday ? blueColor : redColor) : null;
                    String statusTag = isCrOrPart
                            ? (paidToday ? " [PAID]" : " [UNPAID: Rs." + UiTheme.money(sl.remainingBalance()) + "]")
                            : "";
                    String line = sl.invoiceNo + " [" + TIME_FMT.format(Models.parseIso(sl.createdAt)) + "] "
                            + sl.customerName + " (" + sl.paymentMode.toUpperCase() + ")" + statusTag
                            + (sl.discount > 0 ? " Disc:-" + UiTheme.money(sl.discount) : "")
                            + " = Rs. " + UiTheme.money(sl.totalAmount);
                    entries.add(new HistoryEntry(line, p -> openSalePrintOutput(p, sl), rowColor));
                    for (SaleItem it : sl.items) {
                        String fruit = Models.resolveFruitForLang(it.fruitName, store.settings.language);
                        String qtyStr = it.pricedByBox ? (it.crates + "Bx") : String.format("%.1fKg", it.weightKg);
                        entries.add(new HistoryEntry(
                                "   • " + fruit + " (" + it.batchCode + "): " + qtyStr
                                        + " × " + String.format("%.0f", it.unitPrice)
                                        + " = Rs. " + UiTheme.money(it.lineTotal),
                                null));
                    }
                }
                entries.add(new HistoryEntry("Total: Rs. " + UiTheme.money(d.totalSales) + " (" + d.invoiceCount + " invoices)", null));
                break;
            }
            case 2:
                for (Sale sl : store.getSalesForDate(selectedDate)) {
                    if ("cash".equals(sl.paymentMode) || ("partial".equals(sl.paymentMode) && sl.paidAmount > 0)) {
                        String line = sl.invoiceNo + " " + sl.customerName + " (" + sl.paymentMode.toUpperCase() + "): Rs. " + UiTheme.money(sl.paidAmount);
                        entries.add(new HistoryEntry(line, p -> openSalePrintOutput(p, sl)));
                    }
                }
                entries.add(new HistoryEntry("Total: Rs. " + UiTheme.money(d.cashSales + d.partialCashCollected), null));
                break;
            case 3:
                for (Sale sl : store.getSalesForDate(selectedDate)) {
                    if ("bank".equals(sl.paymentMode)) {
                        String line = sl.invoiceNo + " [" + TIME_FMT.format(Models.parseIso(sl.createdAt)) + "] "
                                + sl.customerName + " (BANK): Rs. " + UiTheme.money(sl.paidAmount);
                        entries.add(new HistoryEntry(line, p -> openSalePrintOutput(p, sl)));
                    }
                }
                entries.add(new HistoryEntry("Total Bank Sales: Rs. " + UiTheme.money(d.bankSales), null));
                break;
            case 4: {
                double cashCrSum = 0.0, chqCrSum = 0.0;
                entries.add(new HistoryEntry("=== CASH CREDIT HISTORY ===", null));
                int cashCnt = 0;
                for (Sale sl : store.getSalesForDate(selectedDate)) {
                    if (!sl.isCheque && sl.balanceAmount > 0.001) {
                        cashCrSum += sl.balanceAmount;
                        cashCnt++;
                        String line = sl.invoiceNo + " [" + TIME_FMT.format(Models.parseIso(sl.createdAt)) + "] "
                                + sl.customerName + " | Given: Rs. " + UiTheme.money(sl.balanceAmount)
                                + " | Open: Rs. " + UiTheme.money(sl.remainingBalance());
                        entries.add(new HistoryEntry(line, p -> openSalePrintOutput(p, sl)));
                    }
                }
                if (cashCnt == 0) entries.add(new HistoryEntry("  (None)", null));
                entries.add(new HistoryEntry("Cash Credit Subtotal (" + cashCnt + "): Rs. " + UiTheme.money(cashCrSum), null));
                entries.add(new HistoryEntry("", null));
                entries.add(new HistoryEntry("=== CHEQUE CREDIT HISTORY ===", null));
                int chqCnt = 0;
                for (Sale sl : store.getSalesForDate(selectedDate)) {
                    if (sl.isCheque && sl.balanceAmount > 0.001) {
                        chqCrSum += sl.balanceAmount;
                        chqCnt++;
                        String chqTag = sl.chequeNo != null && !sl.chequeNo.isEmpty() ? " [" + sl.chequeNo + "]" : " [CHEQUE]";
                        String line = sl.invoiceNo + " [" + TIME_FMT.format(Models.parseIso(sl.createdAt)) + "] "
                                + sl.customerName + chqTag + " | Given: Rs. " + UiTheme.money(sl.balanceAmount)
                                + " | Open: Rs. " + UiTheme.money(sl.remainingBalance());
                        entries.add(new HistoryEntry(line, p -> openSalePrintOutput(p, sl)));
                    }
                }
                if (chqCnt == 0) entries.add(new HistoryEntry("  (None)", null));
                entries.add(new HistoryEntry("Cheque Credit Subtotal (" + chqCnt + "): Rs. " + UiTheme.money(chqCrSum), null));
                entries.add(new HistoryEntry("--------------------------------", null));
                entries.add(new HistoryEntry("Total Credit Given: Rs. " + UiTheme.money(d.creditGiven), null));
                break;
            }
            case 5: {
                double sum = 0.0;
                for (Sale sl : store.getSalesForDate(selectedDate)) {
                    if (!sl.isCheque && sl.balanceAmount > 0.001) {
                        sum += sl.balanceAmount;
                        String line = sl.invoiceNo + " [" + TIME_FMT.format(Models.parseIso(sl.createdAt)) + "] "
                                + sl.customerName + " | Cash Credit: Rs. " + UiTheme.money(sl.balanceAmount)
                                + " | Open: Rs. " + UiTheme.money(sl.remainingBalance());
                        entries.add(new HistoryEntry(line, p -> openSalePrintOutput(p, sl)));
                    }
                }
                entries.add(new HistoryEntry("Total Cash Credit: Rs. " + UiTheme.money(sum), null));
                break;
            }
            case 6: {
                double sum = 0.0;
                for (Sale sl : store.getSalesForDate(selectedDate)) {
                    if (sl.isCheque && sl.balanceAmount > 0.001) {
                        sum += sl.balanceAmount;
                        String chqTag = sl.chequeNo != null && !sl.chequeNo.isEmpty() ? " [" + sl.chequeNo + "]" : " [CHEQUE]";
                        String line = sl.invoiceNo + " [" + TIME_FMT.format(Models.parseIso(sl.createdAt)) + "] "
                                + sl.customerName + chqTag + " | Cheque Credit: Rs. " + UiTheme.money(sl.balanceAmount)
                                + " | Open: Rs. " + UiTheme.money(sl.remainingBalance());
                        entries.add(new HistoryEntry(line, p -> openSalePrintOutput(p, sl)));
                    }
                }
                entries.add(new HistoryEntry("Total Cheque Credit: Rs. " + UiTheme.money(sum), null));
                break;
            }
            case 7:
                for (CreditPayment cp : store.getCreditPaymentsForDate(selectedDate)) {
                    String line = cp.receiptNo + " [" + TIME_FMT.format(Models.parseIso(cp.paidAt)) + "] "
                            + cp.customerName + ": Rs. " + UiTheme.money(cp.amount);
                    entries.add(new HistoryEntry(line, p -> ReceiptPrinter.showPreviewDialog(p, store,
                            ReceiptPrinter.renderCreditPaymentReceipt(cp, store.settings, s), cp.receiptNo)));
                }
                entries.add(new HistoryEntry("Total: Rs. " + UiTheme.money(d.creditPaymentsCollected), null));
                break;
            case 8:
                for (SaleReturn r : store.getSaleReturnsForDate(selectedDate)) {
                    String line = r.returnNo + " (" + r.invoiceNo + ") "
                            + Models.resolveFruitForLang(r.fruitName, store.settings.language)
                            + ": Rs. " + UiTheme.money(r.returnAmount) + " [" + r.refundMode + "]";
                    entries.add(new HistoryEntry(line, p -> ReceiptPrinter.showPreviewDialog(p, store,
                            ReceiptPrinter.renderReturnReceipt(r, store.settings, s), r.returnNo)));
                }
                entries.add(new HistoryEntry("Total: Rs. " + UiTheme.money(d.totalReturns), null));
                break;
            case 9:
                for (LaborPayment lp : store.getLaborPaymentsForDate(selectedDate)) {
                    String line = lp.voucherNo + " [" + (lp.isBank() ? "BANK" : "CASH") + "] ["
                            + TIME_FMT.format(Models.parseIso(lp.paidAt)) + "] "
                            + lp.workerName + ": Rs. " + UiTheme.money(lp.amount);
                    entries.add(new HistoryEntry(line, p -> ReceiptPrinter.showPreviewDialog(p, store,
                            ReceiptPrinter.renderLaborReceipt(lp, store.settings, s), lp.voucherNo)));
                }
                entries.add(new HistoryEntry("Cash Other Payments Total: Rs. " + UiTheme.money(d.laborPaymentsTotal), null));
                break;
            default:
                entries.add(new HistoryEntry("Cash Sales: + Rs. " + UiTheme.money(d.cashSales), null));
                entries.add(new HistoryEntry("Partial Cash: + Rs. " + UiTheme.money(d.partialCashCollected), null));
                entries.add(new HistoryEntry("Credit Collected: + Rs. " + UiTheme.money(d.creditPaymentsCollected), null));
                entries.add(new HistoryEntry("Cash Refunds: - Rs. " + UiTheme.money(d.cashRefunds), null));
                entries.add(new HistoryEntry("Other Payments: - Rs. " + UiTheme.money(d.laborPaymentsTotal), null));
                entries.add(new HistoryEntry("Cash in Hand: Rs. " + UiTheme.money(d.totalCashInHand()), null));
        }
        showBriefHistoryEntriesDialog(title + " — " + store.strings().briefHistory(), entries);
    }

    private void printDailySummary() {
        DailyReportSummary d = store.getDailySummary(selectedDate);
        double cashCr = 0.0, chqCr = 0.0;
        List<Sale> daySales = store.getSalesForDate(selectedDate);
        for (Sale sl : daySales) {
            if (sl.balanceAmount > 0.001) {
                if (sl.isCheque) chqCr += sl.balanceAmount;
                else cashCr += sl.balanceAmount;
            }
        }
        List<String> rows = new ArrayList<>(Arrays.asList(
                "Total Invoices: " + d.invoiceCount,
                "Total Sales: Rs. " + UiTheme.money(d.totalSales),
                "Cash Sales: Rs. " + UiTheme.money(d.cashSales + d.partialCashCollected),
                "Bank Sales: Rs. " + UiTheme.money(d.bankSales),
                "Credit Given: Rs. " + UiTheme.money(d.creditGiven),
                "  Cash Credit: Rs. " + UiTheme.money(cashCr),
                "  Cheque Credit: Rs. " + UiTheme.money(chqCr),
                "Credit Collected: Rs. " + UiTheme.money(d.creditPaymentsCollected),
                "Returns: Rs. " + UiTheme.money(d.totalReturns),
                "Other Payments: Rs. " + UiTheme.money(d.laborPaymentsTotal),
                "Commission: Rs. " + UiTheme.money(d.totalCommission),
                "Cash in Hand: Rs. " + UiTheme.money(d.totalCashInHand())
        ));
        boolean hasSoldItems = false;
        for (Sale sl : daySales) {
            if (!sl.items.isEmpty()) { hasSoldItems = true; break; }
        }
        if (hasSoldItems) {
            rows.add("--------------------------------");
            rows.add(store.strings().t("විකුණු අයිතම සහ මිල (Sold Items)", "SOLD ITEMS & PRICES"));
            for (Sale sl : daySales) {
                for (SaleItem it : sl.items) {
                    String fruit = Models.resolveFruitForLang(it.fruitName, store.settings.language);
                    String qtyStr = it.pricedByBox ? (it.crates + "Bx") : String.format("%.1fKg", it.weightKg);
                    rows.add(fruit + " (" + it.batchCode + ") " + qtyStr + " x "
                            + String.format("%.0f", it.unitPrice) + " = " + UiTheme.money(it.lineTotal));
                }
            }
        }
        ReceiptPrinter.showPreviewDialog(this, store,
                ReceiptPrinter.renderReportReceipt("Daily Sales Report", selectedDate.format(DATE_FMT), rows, store.settings),
                "Daily_Sales_" + selectedDate.format(DATE_FMT));
    }

    private JPanel buildCommissionTab(boolean dark, Strings s) {
        DailyReportSummary d = store.getDailySummary(selectedDate);
        JPanel p = new JPanel(new BorderLayout(10, 10));
        p.setBackground(UiTheme.bg(dark));
        p.setBorder(new EmptyBorder(12, 4, 4, 4));

        JPanel bannerCard = UiTheme.accentCardPanel(dark, UiTheme.PRIMARY);
        bannerCard.setLayout(new BorderLayout());
        JLabel banner = new JLabel("Daily Commission (" + selectedDate.format(DATE_FMT) + ")");
        banner.setFont(UiTheme.uiFont(Font.BOLD, 13));
        banner.setForeground(UiTheme.muted(dark));
        JLabel val = new JLabel("Rs. " + UiTheme.money(d.totalCommission));
        val.setFont(UiTheme.uiFont(Font.BOLD, 20));
        val.setForeground(UiTheme.PRIMARY);
        bannerCard.add(banner, BorderLayout.WEST);
        bannerCard.add(val, BorderLayout.EAST);
        p.add(bannerCard, BorderLayout.NORTH);

        DefaultTableModel tm = new DefaultTableModel(new String[]{"Fruit", "Batch", "Vendor", "Kg", "Gross (Rs.)", "Commission (Rs.)", "Vendor Share (Rs.)"}, 0) {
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
        UiTheme.styleTable(tbl, dark, 3, 4, 5, 6);
        p.add(UiTheme.styledScroll(tbl, dark), BorderLayout.CENTER);
        return p;
    }

    /** Simplified Vendor Statement: clean list, click a Vendor for Brief History + Print. */
    private JPanel buildVendorStatementTab(boolean dark, Strings s) {
        JPanel p = new JPanel(new BorderLayout(10, 10));
        p.setBackground(UiTheme.bg(dark));
        p.setBorder(new EmptyBorder(12, 4, 4, 4));

        JLabel hint = new JLabel(s.t("වෙන්ඩර් කෙටි ඉතිහාසය බැලීමට වෙන්ඩර් ක්ලික් කරන්න",
                "Click a vendor row below to open their Brief History & print statement"));
        hint.setFont(UiTheme.uiFont(Font.PLAIN, 13));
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
        UiTheme.styleTable(tbl, dark, 1);
        tbl.setRowHeight(38);
        tbl.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                int row = tbl.getSelectedRow();
                if (row >= 0 && row < summaries.size()) {
                    VendorUnsettledSummary v = summaries.get(row);
                    List<HistoryEntry> entries = new ArrayList<>();
                    entries.add(new HistoryEntry("Vendor: " + v.vendor.displayNameWithArea(), null));
                    entries.add(new HistoryEntry("Remaining Stock: " + String.format("%.1f Kg / %d Boxes", v.remainingStockKg, v.remainingStockBoxes), null));
                    entries.add(new HistoryEntry("Gross Unsettled Sales: Rs. " + UiTheme.money(v.unsettledGrossSales), null));
                    entries.add(new HistoryEntry("Commission: Rs. " + UiTheme.money(v.unsettledCommission), null));
                    entries.add(new HistoryEntry("Net Payable: Rs. " + UiTheme.money(v.unsettledPayable), null));
                    entries.add(new HistoryEntry("--- Unsettled Sold Items ---", null));
                    for (SaleItem it : store.getUnsettledSaleItemsForVendor(v.vendor.id)) {
                        entries.add(new HistoryEntry("• " + Models.resolveFruitForLang(it.fruitName, store.settings.language)
                                + " (" + it.batchCode + "): Rs. " + UiTheme.money(it.lineTotal), null));
                    }
                    entries.add(new HistoryEntry("--- Past Settlements (Click to Print) ---", null));
                    for (VendorSettlement st : store.getSettlementsForVendor(v.vendor.id)) {
                        entries.add(new HistoryEntry("• " + st.settlementNo + " (" + DT_FMT.format(Models.parseIso(st.settledAt))
                                + "): Rs. " + UiTheme.money(st.netPayable),
                                parentComp -> ReceiptPrinter.showPreviewDialog(parentComp, store,
                                        ReceiptPrinter.renderSettlementReceipt(st, store.settings, s), st.settlementNo)));
                    }
                    showBriefHistoryEntriesDialog("Vendor Statement — " + v.vendor.name, entries);
                }
            }
        });
        p.add(UiTheme.styledScroll(tbl, dark), BorderLayout.CENTER);
        return p;
    }

    private JPanel buildCustomerOutstandingTab(boolean dark, Strings s) {
        JPanel p = new JPanel(new BorderLayout(10, 10));
        p.setBackground(UiTheme.bg(dark));
        p.setBorder(new EmptyBorder(12, 4, 4, 4));

        JPanel bannerCard = UiTheme.accentCardPanel(dark, UiTheme.ACCENT_AMBER);
        bannerCard.setLayout(new BorderLayout());
        JLabel banner = new JLabel("Total Outstanding Credit");
        banner.setFont(UiTheme.uiFont(Font.BOLD, 13));
        banner.setForeground(UiTheme.muted(dark));
        JLabel val = new JLabel("Rs. " + UiTheme.money(store.getTotalCustomerOutstanding()));
        val.setFont(UiTheme.uiFont(Font.BOLD, 20));
        val.setForeground(UiTheme.ACCENT_AMBER);
        bannerCard.add(banner, BorderLayout.WEST);
        bannerCard.add(val, BorderLayout.EAST);
        p.add(bannerCard, BorderLayout.NORTH);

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
        UiTheme.styleTable(tbl, dark, 2, 3);
        p.add(UiTheme.styledScroll(tbl, dark), BorderLayout.CENTER);
        return p;
    }

    private JPanel buildPurchasedHistoryTab(boolean dark, Strings s) {
        JPanel p = new JPanel(new BorderLayout(10, 10));
        p.setBackground(UiTheme.bg(dark));
        p.setBorder(new EmptyBorder(12, 4, 4, 4));

        List<FruitBatch> list = store.getPurchasedBatches(purchasedFilterByDate ? selectedDate : null);
        double totalCost = 0;
        for (FruitBatch b : list) totalCost += b.purchaseTotalCost;

        JPanel topCard = UiTheme.accentCardPanel(dark, UiTheme.ACCENT_INDIGO);
        topCard.setLayout(new BorderLayout(10, 0));
        JPanel toggles = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        toggles.setOpaque(false);
        JButton allB = !purchasedFilterByDate
                ? UiTheme.accentButton("All Dates", UiTheme.ACCENT_INDIGO) : UiTheme.secondaryButton("All Dates", dark);
        allB.addActionListener(e -> { purchasedFilterByDate = false; rebuild(); });
        JButton dayB = purchasedFilterByDate
                ? UiTheme.accentButton("Date: " + selectedDate.format(DATE_FMT), UiTheme.ACCENT_INDIGO)
                : UiTheme.secondaryButton("Date: " + selectedDate.format(DATE_FMT), dark);
        dayB.addActionListener(e -> { purchasedFilterByDate = true; rebuild(); });
        toggles.add(allB);
        toggles.add(dayB);

        JLabel sumLbl = new JLabel("Total Purchased (" + list.size() + " lots): Rs. " + UiTheme.money(totalCost));
        sumLbl.setFont(UiTheme.uiFont(Font.BOLD, 16));
        sumLbl.setForeground(UiTheme.ACCENT_INDIGO);

        topCard.add(toggles, BorderLayout.WEST);
        topCard.add(sumLbl, BorderLayout.EAST);
        p.add(topCard, BorderLayout.NORTH);

        DefaultTableModel tm = new DefaultTableModel(
                new String[]{"Batch Code", "Fruit", "Supplier / Vendor", "Qty (Initial / Rem)", "Unit Cost (Rs.)", "Total Cost (Rs.)", "Date"}, 0) {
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
        UiTheme.styleTable(tbl, dark, 3, 4, 5);
        p.add(UiTheme.styledScroll(tbl, dark), BorderLayout.CENTER);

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

    /** Exports the currently visible report tab to a UTF-8 BOM CSV file that opens cleanly in Excel. */
    private void exportActiveTabToCsv() {
        String dateTag = selectedDate.format(DATE_FMT);
        String defaultName;
        List<String[]> rows = new ArrayList<>();

        switch (activeTabIndex) {
            case 0: {
                defaultName = "daily_sales_" + dateTag + ".csv";
                DailyReportSummary d = store.getDailySummary(selectedDate);
                rows.add(new String[]{"Metric", "Amount / Value"});
                rows.add(new String[]{"Date", dateTag});
                rows.add(new String[]{"Total Invoices", String.valueOf(d.invoiceCount)});
                rows.add(new String[]{"Total Sales (Rs.)", String.format("%.2f", d.totalSales)});
                rows.add(new String[]{"Cash Sales (Rs.)", String.format("%.2f", d.cashSales + d.partialCashCollected)});
                rows.add(new String[]{"Credit Given (Rs.)", String.format("%.2f", d.creditGiven)});
                rows.add(new String[]{"Credit Collected (Rs.)", String.format("%.2f", d.creditPaymentsCollected)});
                rows.add(new String[]{"Returns (Rs.)", String.format("%.2f", d.totalReturns)});
                rows.add(new String[]{"Other Payments (Rs.)", String.format("%.2f", d.laborPaymentsTotal)});
                rows.add(new String[]{"Commission (Rs.)", String.format("%.2f", d.totalCommission)});
                rows.add(new String[]{"Cash in Hand (Rs.)", String.format("%.2f", d.totalCashInHand())});
                break;
            }
            case 1: {
                defaultName = "commission_" + dateTag + ".csv";
                rows.add(new String[]{"Fruit", "Batch", "Vendor", "Kg", "Gross (Rs.)", "Commission (Rs.)", "Vendor Share (Rs.)"});
                for (Map<String, Object> row : store.getCommissionBreakdownForDate(selectedDate)) {
                    rows.add(new String[]{
                        String.valueOf(row.get("fruit_name")),
                        String.valueOf(row.get("batch_code")),
                        String.valueOf(row.get("vendor_name")),
                        String.format("%.1f", (Double) row.get("total_kg")),
                        String.format("%.2f", (Double) row.get("gross_sales")),
                        String.format("%.2f", (Double) row.get("commission_amount")),
                        String.format("%.2f", (Double) row.get("vendor_amount"))
                    });
                }
                break;
            }
            case 2: {
                defaultName = "vendor_statement_" + dateTag + ".csv";
                rows.add(new String[]{"Vendor", "Area", "Remaining Kg", "Remaining Boxes", "Unsettled Gross (Rs.)", "Commission (Rs.)", "Net Payable (Rs.)"});
                for (VendorUnsettledSummary v : store.getVendorUnsettledSummaries()) {
                    rows.add(new String[]{
                        v.vendor.name, v.vendor.area,
                        String.format("%.1f", v.remainingStockKg),
                        String.valueOf(v.remainingStockBoxes),
                        String.format("%.2f", v.unsettledGrossSales),
                        String.format("%.2f", v.unsettledCommission),
                        String.format("%.2f", v.unsettledPayable)
                    });
                }
                break;
            }
            case 3: {
                defaultName = "customer_outstanding_" + dateTag + ".csv";
                rows.add(new String[]{"Customer", "Shop", "Phone", "Credit Limit (Rs.)", "Outstanding (Rs.)"});
                for (Customer c : store.customers) {
                    if (c.outstandingBalance > 0.01) {
                        rows.add(new String[]{
                            c.name, c.shopName, c.phone,
                            String.format("%.2f", c.creditLimit),
                            String.format("%.2f", c.outstandingBalance)
                        });
                    }
                }
                break;
            }
            default: {
                defaultName = "purchased_history_" + (purchasedFilterByDate ? dateTag : "all") + ".csv";
                rows.add(new String[]{"Batch Code", "Fruit", "Supplier / Vendor", "Unit", "Initial Qty", "Remaining Qty", "Unit Cost (Rs.)", "Total Cost (Rs.)", "Received"});
                for (FruitBatch b : store.getPurchasedBatches(purchasedFilterByDate ? selectedDate : null)) {
                    rows.add(new String[]{
                        b.batchCode, b.fruitName, b.sourceDisplayName(), b.stockUnit,
                        b.isBoxes() ? String.valueOf(b.initialCrates) : String.format("%.1f", b.initialWeightKg),
                        b.isBoxes() ? String.valueOf(b.remainingCrates) : String.format("%.1f", b.remainingWeightKg),
                        String.format("%.2f", b.purchaseUnitCost),
                        String.format("%.2f", b.purchaseTotalCost),
                        DT_FMT.format(Models.parseIso(b.receivedAt))
                    });
                }
                break;
            }
        }

        JFileChooser fc = new JFileChooser();
        fc.setSelectedFile(new File(defaultName));
        if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
        File out = fc.getSelectedFile();
        try (FileOutputStream fos = new FileOutputStream(out)) {
            // Write UTF-8 BOM so Microsoft Excel renders Sinhala Unicode properly
            fos.write(new byte[]{(byte) 0xEF, (byte) 0xBB, (byte) 0xBF});
            try (Writer w = new OutputStreamWriter(fos, StandardCharsets.UTF_8)) {
                for (String[] row : rows) {
                    for (int i = 0; i < row.length; i++) {
                        if (i > 0) w.write(',');
                        w.write(csvEscape(row[i]));
                    }
                    w.write("\r\n");
                }
            }
            AppLogger.get().info("Reports", "Exported CSV report to " + out.getAbsolutePath());
            JOptionPane.showMessageDialog(this, "CSV exported successfully:\n" + out.getAbsolutePath());
        } catch (Exception ex) {
            AppLogger.get().error("Reports", "CSV export failed", ex);
            JOptionPane.showMessageDialog(this, "Export failed: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    static String csvEscape(String s) {
        if (s == null) return "";
        String val = s;
        if (!val.isEmpty()) {
            char first = val.charAt(0);
            boolean isSignedNumber = (first == '-' || first == '+')
                    && val.matches("^[+-]?\\d+(\\.\\d+)?$");
            if (!isSignedNumber && (first == '=' || first == '+' || first == '-'
                    || first == '@' || first == '\t' || first == '\r')) {
                val = "'" + val;
            }
        }
        if (val.contains(",") || val.contains("\"") || val.contains("\n") || val.contains("\r")) {
            return "\"" + val.replace("\"", "\"\"") + "\"";
        }
        return val;
    }

    private void showBriefHistoryEntriesDialog(String title, List<HistoryEntry> entries) {
        boolean dark = store.settings.darkMode;
        Strings s = store.strings();
        JDialog dlg = new JDialog(SwingUtilities.getWindowAncestor(this), title, Dialog.ModalityType.APPLICATION_MODAL);
        dlg.setSize(680, 500);
        dlg.setLocationRelativeTo(this);
        JPanel root = new JPanel(new BorderLayout(10, 10));
        root.setBackground(UiTheme.bg(dark));
        root.setBorder(new EmptyBorder(12, 12, 12, 12));

        boolean hasPrintable = false;
        List<String> plainLines = new ArrayList<>();
        DefaultListModel<HistoryEntry> model = new DefaultListModel<>();
        for (HistoryEntry he : entries) {
            model.addElement(he);
            plainLines.add(he.text);
            if (he.onPrint != null) hasPrintable = true;
        }

        if (hasPrintable) {
            JLabel hint = new JLabel(s.t(
                    "ඕනෑම බිල්පතක්/රිසිට්පතක් මුද්‍රණ පෙරදසුන බැලීමට එය මත ක්ලික් කරන්න",
                    "Click any bill / receipt row below to open its Print Output"));
            hint.setFont(UiTheme.uiFont(Font.BOLD, 12));
            hint.setForeground(UiTheme.PRIMARY);
            root.add(hint, BorderLayout.NORTH);
        }

        JList<HistoryEntry> list = new JList<>(model);
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setFont(UiTheme.monoFont(Font.PLAIN, 13));
        list.setBackground(UiTheme.card(dark));
        list.setForeground(UiTheme.text(dark));
        list.setFixedCellHeight(30);
        list.setCellRenderer((jl, val, idx, isSel, hasFocus) -> {
            String prefix = val.onPrint != null ? "[PRINT] " : "        ";
            JLabel l = new JLabel(prefix + val.text);
            l.setOpaque(true);
            l.setFont(UiTheme.monoFont(val.onPrint != null ? Font.BOLD : Font.PLAIN, 13));
            l.setBorder(new EmptyBorder(3, 10, 3, 10));
            if (isSel) {
                l.setBackground(UiTheme.PRIMARY);
                l.setForeground(Color.WHITE);
            } else {
                l.setBackground(UiTheme.card(dark));
                l.setForeground(val.textColor != null
                        ? val.textColor
                        : (val.onPrint != null ? UiTheme.text(dark) : UiTheme.muted(dark)));
            }
            return l;
        });
        list.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                int idx = list.locationToIndex(e.getPoint());
                if (idx >= 0 && idx < model.size()) {
                    HistoryEntry sel = model.get(idx);
                    if (sel.onPrint != null) {
                        sel.onPrint.accept(dlg);
                    }
                }
            }
        });
        root.add(UiTheme.styledScroll(list, dark), BorderLayout.CENTER);

        JPanel foot = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 2));
        foot.setOpaque(false);
        if (hasPrintable) {
            JButton openBillBtn = UiTheme.accentButton(s.t("තෝරාගත් බිල බලන්න", "View Selected Bill"), UiTheme.ACCENT_TEAL);
            openBillBtn.addActionListener(e -> {
                HistoryEntry sel = list.getSelectedValue();
                if (sel != null && sel.onPrint != null) {
                    sel.onPrint.accept(dlg);
                } else {
                    JOptionPane.showMessageDialog(dlg, s.t("කරුණාකර [PRINT] බිල්පතක් තෝරන්න", "Please select a [PRINT] bill row."));
                }
            });
            foot.add(openBillBtn);
        }
        JButton printBtn = UiTheme.primaryButton(s.printReport());
        printBtn.addActionListener(e -> ReceiptPrinter.showPreviewDialog(dlg, store,
                ReceiptPrinter.renderReportReceipt(title, selectedDate.format(DATE_FMT), plainLines, store.settings),
                title));
        JButton closeBtn = UiTheme.secondaryButton(s.close(), dark);
        closeBtn.addActionListener(e -> dlg.dispose());
        foot.add(printBtn);
        foot.add(closeBtn);
        root.add(foot, BorderLayout.SOUTH);
        dlg.setContentPane(root);
        dlg.setVisible(true);
    }
}
