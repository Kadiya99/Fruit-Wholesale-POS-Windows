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
import java.util.List;
import java.util.function.IntConsumer;

public final class DashboardPanel extends JPanel {
    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final DataStore store;
    private final IntConsumer onNavigateTab;

    public DashboardPanel(DataStore store, IntConsumer onNavigateTab) {
        this.store = store;
        this.onNavigateTab = onNavigateTab;
        setLayout(new BorderLayout(12, 12));
        setBorder(new EmptyBorder(14, 14, 14, 14));
        rebuild();
    }

    public void rebuild() {
        removeAll();
        boolean dark = store.settings.darkMode;
        Strings s = store.strings();
        setBackground(UiTheme.bg(dark));

        DailyReportSummary today = store.getDailySummary(LocalDate.now());

        // Top KPI Grid
        JPanel top = new JPanel();
        top.setOpaque(false);
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));

        JPanel kpiGrid = new JPanel(new GridLayout(1, 4, 12, 12));
        kpiGrid.setOpaque(false);
        kpiGrid.add(kpiCard(s.todaySales(), s.currency() + " " + UiTheme.money(today.totalSales), UiTheme.PRIMARY, dark));
        kpiGrid.add(kpiCard(s.todayCommission(), s.currency() + " " + UiTheme.money(today.totalCommission), new Color(0x0D, 0x94, 0x88), dark));
        kpiGrid.add(kpiCard(s.cashInHand(), s.currency() + " " + UiTheme.money(today.totalCashInHand()), UiTheme.ACCENT_BLUE, dark));
        kpiGrid.add(kpiCard(s.totalOutstanding(), s.currency() + " " + UiTheme.money(store.getTotalCustomerOutstanding()), UiTheme.ACCENT_AMBER, dark));
        top.add(kpiGrid);
        top.add(Box.createVerticalStrut(12));

        // Quick Actions Bar
        JPanel actionsCard = UiTheme.cardPanel(dark);
        actionsCard.setLayout(new FlowLayout(FlowLayout.LEFT, 10, 4));
        JButton newBill = UiTheme.primaryButton("+ " + s.newSale());
        newBill.addActionListener(e -> onNavigateTab.accept(1));
        JButton stockIn = UiTheme.secondaryButton(s.stockIn() + " (" + store.getAvailableBatches().size() + ")");
        stockIn.addActionListener(e -> onNavigateTab.accept(2));
        JButton settle = UiTheme.secondaryButton(s.settleCredit());
        settle.addActionListener(e -> onNavigateTab.accept(3));
        JButton retBtn = UiTheme.secondaryButton(s.returnItem());
        retBtn.addActionListener(e -> {
            ReturnsDialog dlg = new ReturnsDialog(SwingUtilities.getWindowAncestor(this), store, null);
            dlg.setVisible(true);
        });
        JButton repBtn = UiTheme.secondaryButton((store.isFreeTier() ? "[Pro] " : "") + s.navReports());
        repBtn.addActionListener(e -> onNavigateTab.accept(4));

        actionsCard.add(newBill);
        actionsCard.add(stockIn);
        actionsCard.add(settle);
        actionsCard.add(retBtn);
        actionsCard.add(repBtn);
        top.add(actionsCard);

        add(top, BorderLayout.NORTH);

        // Recent Bills (excludes returned bills; auto-updates settled credit status!)
        JPanel recentCard = UiTheme.cardPanel(dark);
        recentCard.setLayout(new BorderLayout(8, 8));

        JPanel recHeader = new JPanel(new BorderLayout());
        recHeader.setOpaque(false);
        JLabel recTitle = new JLabel(s.recentBills() + " (" + store.getRecentBillsExcludingReturned().size() + ")");
        recTitle.setFont(UiTheme.uiFont(Font.BOLD, 16));
        recTitle.setForeground(UiTheme.text(dark));
        JLabel hint = new JLabel(s.t("බිල්පත බැලීමට / මුද්‍රණයට දෙවරක් ක්ලික් කරන්න", "Double-click a bill to preview / print"));
        hint.setFont(UiTheme.uiFont(Font.PLAIN, 12));
        hint.setForeground(UiTheme.muted(dark));
        recHeader.add(recTitle, BorderLayout.WEST);
        recHeader.add(hint, BorderLayout.EAST);
        recentCard.add(recHeader, BorderLayout.NORTH);

        List<Sale> recent = store.getRecentBillsExcludingReturned();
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
                sale.customerName,
                TS_FMT.format(Models.parseIso(sale.createdAt)),
                sale.paymentMode.toUpperCase(),
                UiTheme.money(sale.totalAmount),
                status
            });
        }
        JTable table = new JTable(tm);
        table.setRowHeight(28);
        table.setFont(UiTheme.uiFont(Font.PLAIN, 13));
        table.getTableHeader().setFont(UiTheme.uiFont(Font.BOLD, 13));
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
        recentCard.add(new JScrollPane(table), BorderLayout.CENTER);

        JPanel recFooter = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
        recFooter.setOpaque(false);
        JButton previewSelected = UiTheme.secondaryButton(s.t("බිල්පත බලන්න", "Preview / Print Selected"));
        previewSelected.addActionListener(e -> {
            int row = table.getSelectedRow();
            if (row < 0 || row >= recent.size()) return;
            Sale sale = recent.get(row);
            ReceiptPrinter.showPreviewDialog(this, store,
                    ReceiptPrinter.renderSaleReceipt(sale, store.settings, s), sale.invoiceNo);
        });
        JButton returnSelected = UiTheme.secondaryButton(s.returnItem());
        returnSelected.addActionListener(e -> {
            int row = table.getSelectedRow();
            Sale initial = (row >= 0 && row < recent.size()) ? recent.get(row) : null;
            new ReturnsDialog(SwingUtilities.getWindowAncestor(this), store, initial).setVisible(true);
        });
        recFooter.add(returnSelected);
        recFooter.add(previewSelected);
        recentCard.add(recFooter, BorderLayout.SOUTH);

        add(recentCard, BorderLayout.CENTER);
        revalidate();
        repaint();
    }

    private JPanel kpiCard(String label, String value, Color accent, boolean dark) {
        JPanel p = UiTheme.cardPanel(dark);
        p.setLayout(new BorderLayout(4, 6));
        JLabel l = new JLabel(label);
        l.setFont(UiTheme.uiFont(Font.BOLD, 12));
        l.setForeground(UiTheme.muted(dark));
        JLabel v = new JLabel(value);
        v.setFont(UiTheme.uiFont(Font.BOLD, 20));
        v.setForeground(accent);
        p.add(l, BorderLayout.NORTH);
        p.add(v, BorderLayout.CENTER);
        return p;
    }
}
