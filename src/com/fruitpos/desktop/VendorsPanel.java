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
 * Vendors, Stocks (Vendor Stock + Purchased Stock), and Settlement History panel.
 * - Vendors tab: simplified list showing Vendor Name; click a vendor to reveal details & actions.
 * - Stocks tab: renamed from Batches/Lots, filterable by All / Vendor Stock / Purchased Stock.
 * - Stock In: prompts Vendor Stock vs Purchased Stock.
 */
public final class VendorsPanel extends JPanel {
    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final DataStore store;
    private final Runnable onRefreshApp;
    private Integer selectedVendorId = null;
    private String stockSourceFilter = "all"; // all | vendor | purchased
    private String vendorSearch = "";
    private String stockSearch = "";
    private int activeTabIndex = 0;

    public VendorsPanel(DataStore store, Runnable onRefreshApp) {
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

        // Top action bar
        JPanel topBar = UiTheme.cardPanel(dark);
        topBar.setLayout(new BorderLayout(10, 0));
        JPanel leftActions = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        leftActions.setOpaque(false);
        JButton stockInBtn = UiTheme.primaryButton("+ " + s.stockIn());
        stockInBtn.addActionListener(e -> chooseStockTypeAndOpenStockIn(null));
        JButton addVendorBtn = UiTheme.accentButton("+ " + s.t("නව වෙන්ඩර්", "Add Vendor"), UiTheme.ACCENT_TEAL);
        addVendorBtn.addActionListener(e -> openVendorDialog(null));
        JButton fruitsBtn = UiTheme.secondaryButton(s.t("පළතුරු ලැයිස්තුව", "Fruit Catalog"), dark);
        fruitsBtn.addActionListener(e -> openFruitCatalogDialog());
        leftActions.add(stockInBtn);
        leftActions.add(addVendorBtn);
        leftActions.add(fruitsBtn);
        topBar.add(leftActions, BorderLayout.WEST);

        JLabel statPill = UiTheme.pillBadge(
                store.vendors.size() + " Vendors  •  " + store.getAvailableBatches().size() + " Active Lots",
                dark ? new Color(0x23, 0x33, 0x2B) : UiTheme.PRIMARY_SOFT,
                dark ? new Color(0x86, 0xEF, 0xAC) : UiTheme.PRIMARY);
        JPanel pillWrap = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 2));
        pillWrap.setOpaque(false);
        pillWrap.add(statPill);
        topBar.add(pillWrap, BorderLayout.EAST);
        add(topBar, BorderLayout.NORTH);

        JTabbedPane tabs = new JTabbedPane();
        UiTheme.styleTabbedPane(tabs, dark);
        tabs.addTab("  " + s.navVendors() + "  ", buildVendorsTab(dark, s));
        tabs.addTab("  " + s.stocks() + "  ", buildStocksTab(dark, s));
        tabs.addTab("  " + (store.isFreeTier() ? "[Pro] " : "") + s.settlementHistory() + "  ",
                store.isFreeTier()
                        ? UiTheme.lockedView(store, s.settlementHistory(), onRefreshApp)
                        : buildSettlementHistoryTab(dark, s));
        tabs.setSelectedIndex(Math.min(activeTabIndex, 2));
        tabs.addChangeListener(e -> activeTabIndex = tabs.getSelectedIndex());

        add(tabs, BorderLayout.CENTER);
        revalidate();
        repaint();
    }

    /** Simplified Vendor list: shows only Vendor Name (Area); click to reveal details/actions. */
    private JPanel buildVendorsTab(boolean dark, Strings s) {
        JPanel p = new JPanel(new BorderLayout(12, 12));
        p.setBackground(UiTheme.bg(dark));
        p.setBorder(new EmptyBorder(12, 4, 4, 4));

        JTextField searchF = new JTextField(vendorSearch);
        UiTheme.styleField(searchF, dark);
        searchF.setToolTipText(s.t("වෙන්ඩර් නම, ප්‍රදේශය හෝ දුරකථන අංකය සොයන්න", "Search vendor name, area, or phone"));
        JButton searchBtn = UiTheme.secondaryButton(s.search(), dark);
        searchBtn.addActionListener(e -> { vendorSearch = searchF.getText(); rebuild(); });
        searchF.addActionListener(e -> { vendorSearch = searchF.getText(); rebuild(); });
        JButton clearBtn = UiTheme.secondaryButton(s.t("මකන්න", "Clear"), dark);
        clearBtn.addActionListener(e -> { vendorSearch = ""; rebuild(); });

        JPanel sRow = new JPanel(new BorderLayout(8, 0));
        sRow.setOpaque(false);
        JLabel sLbl = new JLabel(s.t("සොයන්න:", "Search Vendors:"));
        sLbl.setFont(UiTheme.uiFont(Font.BOLD, 13));
        sLbl.setForeground(UiTheme.muted(dark));
        JPanel sBtns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        sBtns.setOpaque(false);
        sBtns.add(searchBtn);
        if (!vendorSearch.trim().isEmpty()) sBtns.add(clearBtn);
        sRow.add(sLbl, BorderLayout.WEST);
        sRow.add(searchF, BorderLayout.CENTER);
        sRow.add(sBtns, BorderLayout.EAST);
        p.add(sRow, BorderLayout.NORTH);

        List<VendorUnsettledSummary> all = store.getVendorUnsettledSummaries();
        List<VendorUnsettledSummary> filtered = new ArrayList<>();
        String q = vendorSearch.trim().toLowerCase();
        for (VendorUnsettledSummary sum : all) {
            if (q.isEmpty()
                    || sum.vendor.name.toLowerCase().contains(q)
                    || sum.vendor.area.toLowerCase().contains(q)
                    || sum.vendor.phone.toLowerCase().contains(q)) {
                filtered.add(sum);
            }
        }

        DefaultListModel<String> listModel = new DefaultListModel<>();
        int preselectIdx = -1;
        for (int i = 0; i < filtered.size(); i++) {
            VendorUnsettledSummary sum = filtered.get(i);
            listModel.addElement(sum.vendor.displayNameWithArea());
            if (selectedVendorId != null && sum.vendor.id == selectedVendorId) preselectIdx = i;
        }
        JList<String> vendorList = new JList<>(listModel);
        vendorList.setBackground(UiTheme.card(dark));
        vendorList.setForeground(UiTheme.text(dark));
        vendorList.setFixedCellHeight(42);
        vendorList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        vendorList.setCellRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean isSelected, boolean cellHasFocus) {
                JLabel l = (JLabel) super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
                l.setFont(UiTheme.uiFont(Font.BOLD, 14));
                l.setBorder(BorderFactory.createCompoundBorder(
                        BorderFactory.createMatteBorder(0, 0, 1, 0, UiTheme.border(dark)),
                        new EmptyBorder(0, 14, 0, 14)));
                if (isSelected) {
                    l.setBackground(dark ? new Color(0x1E, 0x4D, 0x34) : new Color(0xDC, 0xF2, 0xE5));
                    l.setForeground(dark ? Color.WHITE : new Color(0x0E, 0x4A, 0x2B));
                } else {
                    l.setBackground(index % 2 == 0 ? UiTheme.card(dark) : UiTheme.cardAlt(dark));
                    l.setForeground(UiTheme.text(dark));
                }
                return l;
            }
        });
        if (preselectIdx >= 0) vendorList.setSelectedIndex(preselectIdx);

        JPanel detailHolder = new JPanel(new BorderLayout());
        detailHolder.setOpaque(false);

        Runnable renderDetail = () -> {
            detailHolder.removeAll();
            VendorUnsettledSummary chosen = null;
            for (VendorUnsettledSummary sum : filtered) {
                if (selectedVendorId != null && sum.vendor.id == selectedVendorId) {
                    chosen = sum;
                    break;
                }
            }
            if (chosen == null) {
                JPanel emptyCard = UiTheme.cardPanel(dark);
                emptyCard.setLayout(new GridBagLayout());
                JLabel hint = new JLabel(s.t("විස්තර බැලීමට වෙන්ඩර් නම ක්ලික් කරන්න",
                        "Click a vendor name on the left to view details & actions"));
                hint.setFont(UiTheme.uiFont(Font.PLAIN, 14));
                hint.setForeground(UiTheme.muted(dark));
                emptyCard.add(hint);
                detailHolder.add(emptyCard, BorderLayout.CENTER);
            } else {
                VendorUnsettledSummary sel = chosen;
                JPanel card = UiTheme.accentCardPanel(dark,
                        sel.unsettledPayable > 0.001 ? UiTheme.ACCENT_AMBER : UiTheme.PRIMARY);
                card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));

                JPanel headRow = new JPanel(new BorderLayout(8, 0));
                headRow.setOpaque(false);
                headRow.setAlignmentX(Component.LEFT_ALIGNMENT);
                JLabel nameL = new JLabel(sel.vendor.displayNameWithArea());
                nameL.setFont(UiTheme.uiFont(Font.BOLD, 20));
                nameL.setForeground(UiTheme.text(dark));
                headRow.add(nameL, BorderLayout.WEST);

                JLabel badge = sel.unsettledPayable > 0.001
                        ? UiTheme.pillBadge("UNSETTLED PAYABLE", new Color(0xFE, 0xF3, 0xC7), new Color(0x92, 0x40, 0x0E))
                        : UiTheme.pillBadge("SETTLED", dark ? new Color(0x1B, 0x3A, 0x29) : UiTheme.PRIMARY_SOFT, UiTheme.PRIMARY);
                headRow.add(badge, BorderLayout.EAST);

                JLabel phoneL = new JLabel("Phone: " + (sel.vendor.phone.isEmpty() ? "-" : sel.vendor.phone));
                phoneL.setFont(UiTheme.uiFont(Font.PLAIN, 13));
                phoneL.setForeground(UiTheme.muted(dark));
                phoneL.setAlignmentX(Component.LEFT_ALIGNMENT);

                // Mini metrics grid
                JPanel metrics = new JPanel(new GridLayout(1, 2, 10, 0));
                metrics.setOpaque(false);
                metrics.setAlignmentX(Component.LEFT_ALIGNMENT);
                metrics.setMaximumSize(new Dimension(Integer.MAX_VALUE, 84));

                JPanel stockBox = UiTheme.cardPanel(dark);
                stockBox.setLayout(new BoxLayout(stockBox, BoxLayout.Y_AXIS));
                JLabel sTitle = new JLabel("Remaining Vendor Stock");
                sTitle.setFont(UiTheme.uiFont(Font.BOLD, 11));
                sTitle.setForeground(UiTheme.muted(dark));
                JLabel sVal = new JLabel(formatStock(sel.remainingStockKg, sel.remainingStockBoxes));
                sVal.setFont(UiTheme.uiFont(Font.BOLD, 16));
                sVal.setForeground(UiTheme.text(dark));
                stockBox.add(sTitle);
                stockBox.add(Box.createVerticalStrut(4));
                stockBox.add(sVal);

                JPanel payBox = UiTheme.cardPanel(dark);
                payBox.setLayout(new BoxLayout(payBox, BoxLayout.Y_AXIS));
                JLabel pTitle = new JLabel("Net Unsettled Payable (" + sel.unsettledItemCount + " items)");
                pTitle.setFont(UiTheme.uiFont(Font.BOLD, 11));
                pTitle.setForeground(UiTheme.muted(dark));
                JLabel pVal = new JLabel("Rs. " + UiTheme.money(sel.unsettledPayable));
                pVal.setFont(UiTheme.uiFont(Font.BOLD, 17));
                pVal.setForeground(sel.unsettledPayable > 0.001 ? UiTheme.ACCENT_AMBER : UiTheme.PRIMARY);
                payBox.add(pTitle);
                payBox.add(Box.createVerticalStrut(4));
                payBox.add(pVal);

                metrics.add(stockBox);
                metrics.add(payBox);

                JPanel btns = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
                btns.setOpaque(false);
                btns.setAlignmentX(Component.LEFT_ALIGNMENT);
                JButton editBtn = UiTheme.secondaryButton("Edit Vendor", dark);
                editBtn.addActionListener(e -> openVendorDialog(sel.vendor));
                JButton inBtn = UiTheme.accentButton("+ " + s.stockIn(), UiTheme.ACCENT_TEAL);
                inBtn.addActionListener(e -> chooseStockTypeAndOpenStockIn(sel.vendor));
                JButton settleBtn = UiTheme.primaryButton((store.isFreeTier() ? "[Pro] " : "") + s.vendorSettlement());
                settleBtn.setEnabled(store.isFreeTier() || sel.unsettledItemCount > 0);
                settleBtn.addActionListener(e -> {
                    if (store.isFreeTier()) {
                        UiTheme.showFullAccessRequired(this, store, s.vendorSettlement(), onRefreshApp);
                        return;
                    }
                    openSettleVendorDialog(sel);
                });
                btns.add(editBtn);
                btns.add(inBtn);
                btns.add(settleBtn);
                if (store.vendorHasAnyStock(sel.vendor.id)) {
                    JButton otherChgBtn = UiTheme.secondaryButton(
                            (store.isFreeTier() ? "[Pro] " : "") + s.t("වෙනත් ගාස්තු", "Other Charges"), dark);
                    otherChgBtn.addActionListener(e -> {
                        if (store.isFreeTier()) {
                            UiTheme.showFullAccessRequired(this, store, "Vendor Other Charges", onRefreshApp);
                            return;
                        }
                        openVendorOtherChargesDialog(sel.vendor);
                    });
                    btns.add(otherChgBtn);
                }

                card.add(headRow);
                card.add(Box.createVerticalStrut(6));
                card.add(phoneL);
                card.add(Box.createVerticalStrut(14));
                card.add(metrics);
                card.add(Box.createVerticalStrut(16));
                card.add(btns);
                detailHolder.add(card, BorderLayout.NORTH);
            }
            detailHolder.revalidate();
            detailHolder.repaint();
        };

        vendorList.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                int idx = vendorList.getSelectedIndex();
                if (idx >= 0 && idx < filtered.size()) {
                    selectedVendorId = filtered.get(idx).vendor.id;
                    renderDetail.run();
                }
            }
        });
        renderDetail.run();

        JSplitPane sp = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT,
                UiTheme.styledScroll(vendorList, dark), detailHolder);
        sp.setResizeWeight(0.38);
        sp.setDividerSize(10);
        UiTheme.styleSplitPane(sp, dark);
        p.add(sp, BorderLayout.CENTER);
        return p;
    }

    private JPanel buildStocksTab(boolean dark, Strings s) {
        JPanel p = new JPanel(new BorderLayout(10, 10));
        p.setBackground(UiTheme.bg(dark));
        p.setBorder(new EmptyBorder(12, 4, 4, 4));

        JPanel filterBar = new JPanel(new BorderLayout(8, 0));
        filterBar.setOpaque(false);

        JPanel pillBtns = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        pillBtns.setOpaque(false);
        JButton allB = "all".equals(stockSourceFilter)
                ? UiTheme.primaryButton("All") : UiTheme.secondaryButton("All", dark);
        allB.addActionListener(e -> { stockSourceFilter = "all"; rebuild(); });
        JButton vendB = "vendor".equals(stockSourceFilter)
                ? UiTheme.accentButton(s.vendorStock(), UiTheme.ACCENT_TEAL) : UiTheme.secondaryButton(s.vendorStock(), dark);
        vendB.addActionListener(e -> { stockSourceFilter = "vendor"; rebuild(); });
        JButton purB = "purchased".equals(stockSourceFilter)
                ? UiTheme.accentButton(s.purchasedStock(), UiTheme.ACCENT_INDIGO) : UiTheme.secondaryButton(s.purchasedStock(), dark);
        purB.addActionListener(e -> { stockSourceFilter = "purchased"; rebuild(); });
        pillBtns.add(allB);
        pillBtns.add(vendB);
        pillBtns.add(purB);

        JPanel searchBox = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        searchBox.setOpaque(false);
        JTextField sField = new JTextField(stockSearch, 18);
        UiTheme.styleField(sField, dark);
        sField.addActionListener(e -> { stockSearch = sField.getText(); rebuild(); });
        JButton goBtn = UiTheme.secondaryButton(s.search(), dark);
        goBtn.addActionListener(e -> { stockSearch = sField.getText(); rebuild(); });
        searchBox.add(sField);
        searchBox.add(goBtn);

        filterBar.add(pillBtns, BorderLayout.WEST);
        filterBar.add(searchBox, BorderLayout.EAST);
        p.add(filterBar, BorderLayout.NORTH);

        List<FruitBatch> list = new ArrayList<>();
        String q = stockSearch.trim().toLowerCase();
        for (FruitBatch b : store.getAvailableBatches()) {
            if (!"all".equals(stockSourceFilter) && !stockSourceFilter.equals(b.stockSource)) continue;
            if (!q.isEmpty()
                    && !b.fruitName.toLowerCase().contains(q)
                    && !b.batchCode.toLowerCase().contains(q)
                    && !b.sourceDisplayName().toLowerCase().contains(q)) continue;
            list.add(b);
        }

        DefaultTableModel tm = new DefaultTableModel(
                new String[]{"Batch Code", "Type", "Fruit", "Vendor / Supplier", "Remaining / Initial", "Purchase Cost", "Received"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        for (FruitBatch b : list) {
            String qty = b.isBoxes()
                    ? (b.remainingCrates + " / " + b.initialCrates + " Boxes")
                    : String.format("%.1f / %.1f Kg", b.remainingWeightKg, b.initialWeightKg);
            String cost = b.isPurchased() ? ("Rs. " + UiTheme.money(b.purchaseTotalCost)) : "-";
            tm.addRow(new Object[]{
                b.batchCode,
                b.isPurchased() ? s.purchasedStock() : s.vendorStock(),
                Models.resolveFruitForLang(b.fruitName, store.settings.language)
                        + (b.quality != null && !b.quality.trim().isEmpty() ? " [" + b.quality.trim() + "]" : ""),
                b.sourceDisplayName(),
                qty,
                cost,
                DT_FMT.format(Models.parseIso(b.receivedAt))
            });
        }
        JTable tbl = new JTable(tm);
        UiTheme.styleTable(tbl, dark, 4, 5);
        tbl.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) {
                    int row = tbl.getSelectedRow();
                    if (row >= 0 && row < list.size()) openStockInDialog(null, list.get(row), list.get(row).stockSource);
                }
            }
        });
        p.add(UiTheme.styledScroll(tbl, dark), BorderLayout.CENTER);

        JPanel foot = new JPanel(new BorderLayout());
        foot.setOpaque(false);
        JLabel tip = new JLabel(s.t("තොග සංස්කරණය කිරීමට පේළිය මත දෙවරක් ක්ලික් කරන්න",
                "Tip: Double-click any stock lot to edit quantity or cost"));
        tip.setFont(UiTheme.uiFont(Font.PLAIN, 12));
        tip.setForeground(UiTheme.muted(dark));
        foot.add(tip, BorderLayout.WEST);

        JPanel footBtns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 2));
        footBtns.setOpaque(false);
        JButton editBtn = UiTheme.secondaryButton("Edit Selected Stock", dark);
        editBtn.addActionListener(e -> {
            int row = tbl.getSelectedRow();
            if (row >= 0 && row < list.size()) openStockInDialog(null, list.get(row), list.get(row).stockSource);
        });
        JButton clearStockBtn = UiTheme.accentButton(s.t("තොගය ඉවත් / නාස්ති කරන්න", "Clear Stock (Damage / Remove)"), UiTheme.ACCENT_AMBER);
        clearStockBtn.addActionListener(e -> {
            int row = tbl.getSelectedRow();
            if (row >= 0 && row < list.size()) openClearStockDialog(list.get(row));
        });
        footBtns.add(editBtn);
        footBtns.add(clearStockBtn);
        foot.add(footBtns, BorderLayout.EAST);
        p.add(foot, BorderLayout.SOUTH);
        return p;
    }

    private void openClearStockDialog(FruitBatch b) {
        Strings s = store.strings();
        boolean dark = store.settings.darkMode;
        String remLabel = b.isBoxes()
                ? (b.remainingCrates + " Boxes")
                : String.format("%.1f Kg", b.remainingWeightKg);

        JDialog dlg = new JDialog(SwingUtilities.getWindowAncestor(this),
                s.t("තොගය ඉවත් / නාස්ති කරන්න", "Clear Stock") + " — " + b.batchCode,
                Dialog.ModalityType.APPLICATION_MODAL);
        dlg.setSize(460, 290);
        dlg.setLocationRelativeTo(this);
        JPanel root = new JPanel(new BorderLayout(10, 10));
        root.setBackground(UiTheme.bg(dark));
        root.setBorder(new EmptyBorder(14, 16, 14, 16));

        JPanel body = new JPanel();
        body.setOpaque(false);
        body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));

        JLabel itemLbl = new JLabel(Models.resolveFruitForLang(b.fruitName, store.settings.language)
                + " (" + b.batchCode + ") — Remaining: " + remLabel);
        itemLbl.setFont(UiTheme.uiFont(Font.BOLD, 14));
        itemLbl.setForeground(UiTheme.text(dark));
        itemLbl.setAlignmentX(Component.LEFT_ALIGNMENT);

        JLabel infoLbl = new JLabel("<html>• <b>Add as Damage</b>: records remaining stock as Damage Stock &amp; prints it on Vendor Settlement Bill.<br>• <b>Remove Stock</b>: clears stock without adding damage.</html>");
        infoLbl.setFont(UiTheme.uiFont(Font.PLAIN, 12));
        infoLbl.setForeground(UiTheme.muted(dark));
        infoLbl.setAlignmentX(Component.LEFT_ALIGNMENT);

        JLabel reasonLbl = new JLabel("Damage Reason / Notes (Optional):");
        reasonLbl.setFont(UiTheme.uiFont(Font.BOLD, 12));
        reasonLbl.setForeground(UiTheme.text(dark));
        reasonLbl.setAlignmentX(Component.LEFT_ALIGNMENT);

        JTextField reasonF = new JTextField();
        UiTheme.styleField(reasonF, dark);
        reasonF.setAlignmentX(Component.LEFT_ALIGNMENT);
        reasonF.setMaximumSize(new Dimension(Integer.MAX_VALUE, 36));

        body.add(itemLbl);
        body.add(Box.createVerticalStrut(8));
        body.add(infoLbl);
        body.add(Box.createVerticalStrut(12));
        body.add(reasonLbl);
        body.add(Box.createVerticalStrut(4));
        body.add(reasonF);
        root.add(body, BorderLayout.CENTER);

        JPanel foot = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 2));
        foot.setOpaque(false);
        JButton cancelBtn = UiTheme.secondaryButton(s.cancel(), dark);
        cancelBtn.addActionListener(e -> dlg.dispose());
        JButton removeBtn = UiTheme.dangerButton("Remove Stock");
        removeBtn.addActionListener(e -> {
            store.clearOrRemoveBatch(b.id);
            dlg.dispose();
            rebuild();
        });
        JButton damageBtn = UiTheme.accentButton("Add as Damage", UiTheme.ACCENT_AMBER);
        damageBtn.addActionListener(e -> {
            store.markBatchAsDamage(b.id, reasonF.getText().trim());
            dlg.dispose();
            JOptionPane.showMessageDialog(this, "Recorded " + remLabel + " as Damage Stock (will appear on Vendor Settlement Bill).");
            rebuild();
        });
        foot.add(cancelBtn);
        foot.add(removeBtn);
        foot.add(damageBtn);
        root.add(foot, BorderLayout.SOUTH);

        dlg.setContentPane(root);
        dlg.setVisible(true);
    }

    private JPanel buildSettlementHistoryTab(boolean dark, Strings s) {
        JPanel p = new JPanel(new BorderLayout(10, 10));
        p.setBackground(UiTheme.bg(dark));
        p.setBorder(new EmptyBorder(12, 4, 4, 4));

        DefaultTableModel tm = new DefaultTableModel(
                new String[]{"Settlement No", "Vendor", "Date", "Gross (Rs.)", "Commission (Rs.)", "Net Payable (Rs.)"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        for (VendorSettlement st : store.settlements) {
            tm.addRow(new Object[]{
                st.settlementNo, st.vendorName, DT_FMT.format(Models.parseIso(st.settledAt)),
                UiTheme.money(st.grossSales), UiTheme.money(st.commissionAmount), UiTheme.money(st.netPayable)
            });
        }
        JTable tbl = new JTable(tm);
        UiTheme.styleTable(tbl, dark, 3, 4, 5);
        tbl.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) {
                    int row = tbl.getSelectedRow();
                    if (row >= 0 && row < store.settlements.size()) {
                        VendorSettlement st = store.settlements.get(row);
                        ReceiptPrinter.showPreviewDialog(VendorsPanel.this, store,
                                ReceiptPrinter.renderSettlementReceipt(st, store.settings, s), st.settlementNo);
                    }
                }
            }
        });
        p.add(UiTheme.styledScroll(tbl, dark), BorderLayout.CENTER);

        JPanel foot = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        foot.setOpaque(false);
        JButton printBtn = UiTheme.primaryButton(s.print());
        printBtn.addActionListener(e -> {
            int row = tbl.getSelectedRow();
            if (row >= 0 && row < store.settlements.size()) {
                VendorSettlement st = store.settlements.get(row);
                ReceiptPrinter.showPreviewDialog(this, store,
                        ReceiptPrinter.renderSettlementReceipt(st, store.settings, s), st.settlementNo);
            }
        });
        foot.add(printBtn);
        p.add(foot, BorderLayout.SOUTH);
        return p;
    }

    public void chooseStockTypeAndOpenStockIn(Vendor preselected) {
        Strings s = store.strings();
        boolean dark = store.settings.darkMode;
        int choice = UiTheme.showThemedOptionDialog(
                this,
                s.t("තොග වර්ගය තෝරන්න", "Select Stock Type"),
                s.t("තොග වර්ගය තෝරන්න:\n• වෙන්ඩර් තොග (10% කොමිස්)\n• මිලදී ගත් තොග (සෘජු මිලදී ගැනීම)",
                        "Select Stock Type:\n• Vendor Stock (consignment commission)\n• Purchased Stock (direct shop purchase with cost tracking)"),
                dark,
                s.vendorStock(), s.purchasedStock(), s.cancel()
        );
        if (choice == 0) openStockInDialog(preselected, null, "vendor");
        else if (choice == 1) openStockInDialog(preselected, null, "purchased");
    }

    private void openStockInDialog(Vendor preselected, FruitBatch existing, String initialSource) {
        Strings s = store.strings();
        boolean dark = store.settings.darkMode;
        boolean isEdit = existing != null;
        String source = isEdit ? existing.stockSource : initialSource;
        boolean purchased = "purchased".equals(source);

        JComboBox<String> vendorCb = new JComboBox<>();
        Runnable reloadVendors = () -> {
            vendorCb.removeAllItems();
            for (Vendor v : store.vendors) vendorCb.addItem(v.displayNameWithArea());
        };
        reloadVendors.run();
        int selIdx = -1;
        for (int i = 0; i < store.vendors.size(); i++) {
            Vendor v = store.vendors.get(i);
            if ((isEdit && v.id == existing.vendorId) || (preselected != null && v.id == preselected.id)) {
                selIdx = i;
                break;
            }
        }
        if (selIdx < 0 && !store.vendors.isEmpty()) selIdx = 0;
        if (selIdx >= 0) vendorCb.setSelectedIndex(selIdx);

        JButton addVendorInlineBtn = UiTheme.secondaryButton("+ " + s.t("වෙන්ඩර් එක් කරන්න", "Add Vendor"), dark);
        addVendorInlineBtn.addActionListener(e -> {
            JTextField nameF = new JTextField();
            JTextField phoneF = new JTextField();
            JTextField areaF = new JTextField();
            JPanel vf = new JPanel(new GridLayout(6, 1, 4, 6));
            vf.add(new JLabel("Vendor Name")); vf.add(nameF);
            vf.add(new JLabel("Phone")); vf.add(phoneF);
            vf.add(new JLabel("Village / Area")); vf.add(areaF);
            boolean vok = UiTheme.showThemedFormDialog(
                    SwingUtilities.getWindowAncestor(addVendorInlineBtn),
                    s.t("නව වෙන්ඩර් කෙනෙක්", "Add Vendor"),
                    vf, dark, s.save(), s.cancel());
            if (vok && !nameF.getText().trim().isEmpty()) {
                Vendor added = store.addVendor(nameF.getText(), phoneF.getText(), areaF.getText());
                selectedVendorId = added.id;
                reloadVendors.run();
                for (int i = 0; i < store.vendors.size(); i++) {
                    if (store.vendors.get(i).id == added.id) {
                        vendorCb.setSelectedIndex(i);
                        break;
                    }
                }
            }
        });
        JPanel vendorRow = new JPanel(new BorderLayout(6, 0));
        vendorRow.setOpaque(false);
        vendorRow.add(vendorCb, BorderLayout.CENTER);
        vendorRow.add(addVendorInlineBtn, BorderLayout.EAST);

        JTextField supplierF = new JTextField(isEdit ? existing.supplierName : "");
        String initVendorName = (selIdx >= 0 && selIdx < store.vendors.size()) ? store.vendors.get(selIdx).name : null;
        JTextField batchF = new JTextField(isEdit ? existing.batchCode : store.generateNextBatchCode(purchased, initVendorName));
        if (!isEdit) {
            vendorCb.addActionListener(e -> {
                int idx = vendorCb.getSelectedIndex();
                if (idx >= 0 && idx < store.vendors.size()) {
                    batchF.setText(store.generateNextBatchCode(purchased, store.vendors.get(idx).name));
                }
            });
        }
        final String[] selectedFruitHolder = {isEdit ? existing.fruitName : ""};
        final String[] selectedQualityHolder = {isEdit ? existing.quality : ""};

        JPanel fruitTilesWrap = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 6));
        fruitTilesWrap.setBackground(UiTheme.card(dark));
        JTextField fruitFilterF = new JTextField();
        UiTheme.styleField(fruitFilterF, dark);
        JLabel selFruitLbl = new JLabel(selectedFruitHolder[0].isEmpty()
                ? s.t("තෝරාගත් පළතුර: -", "Selected Fruit: -")
                : Models.resolveFruitForLang(selectedFruitHolder[0], store.settings.language));
        selFruitLbl.setFont(UiTheme.uiFont(Font.BOLD, 12));
        selFruitLbl.setForeground(UiTheme.PRIMARY);

        // Wire selection re-render cleanly
        Runnable[] rebuildFruitRef = new Runnable[1];
        rebuildFruitRef[0] = () -> {
            fruitTilesWrap.removeAll();
            String fq = fruitFilterF.getText().trim().toLowerCase();
            for (FruitCatalogItem f : store.fruits) {
                if (!fq.isEmpty() && !f.name.toLowerCase().contains(fq)) continue;
                boolean isSel = f.name.equals(selectedFruitHolder[0]);
                String label = Models.resolveFruitForLang(f.name, store.settings.language);
                JButton tile = isSel ? UiTheme.primaryButton(label) : UiTheme.secondaryButton(label, dark);
                tile.setFont(UiTheme.uiFont(isSel ? Font.BOLD : Font.PLAIN, 12));
                tile.addActionListener(ev -> {
                    selectedFruitHolder[0] = f.name;
                    selFruitLbl.setText(label);
                    rebuildFruitRef[0].run();
                });
                fruitTilesWrap.add(tile);
            }
            fruitTilesWrap.revalidate();
            fruitTilesWrap.repaint();
        };
        fruitFilterF.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            @Override public void insertUpdate(javax.swing.event.DocumentEvent e) { rebuildFruitRef[0].run(); }
            @Override public void removeUpdate(javax.swing.event.DocumentEvent e) { rebuildFruitRef[0].run(); }
            @Override public void changedUpdate(javax.swing.event.DocumentEvent e) { rebuildFruitRef[0].run(); }
        });
        rebuildFruitRef[0].run();

        JButton addFruitInlineBtn = UiTheme.secondaryButton("+ " + s.t("පළතුරක් එක් කරන්න", "Add Fruit Type"), dark);
        addFruitInlineBtn.addActionListener(e -> {
            JTextField siF = new JTextField();
            JTextField enF = new JTextField();
            JPanel ff = new JPanel(new GridLayout(4, 1, 4, 6));
            ff.add(new JLabel("Fruit Name (Sinhala):")); ff.add(siF);
            ff.add(new JLabel("Fruit Name (English):")); ff.add(enF);
            boolean fok = UiTheme.showThemedFormDialog(
                    SwingUtilities.getWindowAncestor(addFruitInlineBtn),
                    s.t("නව පළතුරු වර්ගයක් එක් කරන්න", "Add Fruit Type"),
                    ff, dark, s.save(), s.cancel());
            if (fok) {
                String si = siF.getText().trim();
                String en = enF.getText().trim();
                if (!si.isEmpty() || !en.isEmpty()) {
                    store.addFruit(si.isEmpty() ? en : si, en.isEmpty() ? si : en);
                    String combined = (si.isEmpty() ? en : si) + (en.isEmpty() || en.equals(si) ? "" : " / " + en);
                    String matched = combined;
                    for (FruitCatalogItem item : store.fruits) {
                        if ((!si.isEmpty() && item.nameSi.equalsIgnoreCase(si))
                                || (!en.isEmpty() && item.nameEn.equalsIgnoreCase(en))) {
                            matched = item.name;
                        }
                    }
                    selectedFruitHolder[0] = matched;
                    selFruitLbl.setText(Models.resolveFruitForLang(matched, store.settings.language));
                    rebuildFruitRef[0].run();
                }
            }
        });

        JPanel qualityPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        qualityPanel.setOpaque(false);
        Runnable[] rebuildQualityRef = new Runnable[1];
        rebuildQualityRef[0] = () -> {
            qualityPanel.removeAll();
            for (String qOpt : Models.QUALITY_OPTIONS) {
                boolean isSel = qOpt.equals(selectedQualityHolder[0]);
                String lbl = qOpt.isEmpty() ? s.t("සාමාන්‍ය", "Standard") : qOpt;
                JButton qBtn = isSel ? UiTheme.primaryButton(lbl) : UiTheme.secondaryButton(lbl, dark);
                qBtn.setFont(UiTheme.uiFont(isSel ? Font.BOLD : Font.PLAIN, 11));
                qBtn.addActionListener(ev -> {
                    selectedQualityHolder[0] = qOpt;
                    rebuildQualityRef[0].run();
                });
                qualityPanel.add(qBtn);
            }
            qualityPanel.revalidate();
            qualityPanel.repaint();
        };
        rebuildQualityRef[0].run();

        JPanel fruitSection = new JPanel(new BorderLayout(6, 6));
        fruitSection.setOpaque(false);
        JPanel fruitTop = new JPanel(new BorderLayout(6, 0));
        fruitTop.setOpaque(false);
        fruitTop.add(fruitFilterF, BorderLayout.CENTER);
        fruitTop.add(addFruitInlineBtn, BorderLayout.EAST);
        JScrollPane fruitTilesScroll = UiTheme.styledScroll(fruitTilesWrap, dark);
        fruitTilesScroll.setPreferredSize(new Dimension(420, 105));
        fruitSection.add(fruitTop, BorderLayout.NORTH);
        fruitSection.add(fruitTilesScroll, BorderLayout.CENTER);
        fruitSection.add(selFruitLbl, BorderLayout.SOUTH);

        JComboBox<String> unitCb = new JComboBox<>(new String[]{"KG", "Boxes"});
        if (isEdit && existing.isBoxes()) unitCb.setSelectedIndex(1);

        JTextField qtyF = new JTextField(isEdit
                ? (existing.isBoxes() ? String.valueOf(existing.remainingCrates) : String.format("%.1f", existing.remainingWeightKg))
                : "");
        JTextField unitCostF = new JTextField(isEdit && existing.purchaseUnitCost > 0
                ? String.format("%.2f", existing.purchaseUnitCost) : "");
        JTextField notesF = new JTextField(isEdit ? existing.notes : "");

        JPanel topFields = new JPanel(new GridLayout(0, 2, 10, 8));
        topFields.setOpaque(false);
        topFields.add(new JLabel("Stock Type:"));
        topFields.add(new JLabel(purchased ? s.purchasedStock() : s.vendorStock()));
        topFields.add(new JLabel("Vendor:"));
        topFields.add(vendorRow);
        if (purchased) {
            topFields.add(new JLabel("Supplier / Seller (Optional):"));
            topFields.add(supplierF);
        }
        topFields.add(new JLabel("Batch Code:"));
        topFields.add(batchF);

        JPanel bottomFields = new JPanel(new GridLayout(0, 2, 10, 8));
        bottomFields.setOpaque(false);
        bottomFields.add(new JLabel("Unit (KG / Boxes):"));
        bottomFields.add(unitCb);
        bottomFields.add(new JLabel("Quantity:"));
        bottomFields.add(qtyF);
        if (purchased) {
            bottomFields.add(new JLabel("Purchase Unit Cost (Rs.):"));
            bottomFields.add(unitCostF);
        }
        bottomFields.add(new JLabel("Notes:"));
        bottomFields.add(notesF);

        JPanel form = new JPanel();
        form.setOpaque(false);
        form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));
        form.add(topFields);
        form.add(Box.createVerticalStrut(8));
        JLabel fLbl = new JLabel(s.t("පළතුරු වර්ගය තෝරන්න (Fruit Type):", "Select Fruit Type (Tiles):"));
        fLbl.setAlignmentX(Component.LEFT_ALIGNMENT);
        form.add(fLbl);
        form.add(Box.createVerticalStrut(4));
        fruitSection.setAlignmentX(Component.LEFT_ALIGNMENT);
        form.add(fruitSection);
        form.add(Box.createVerticalStrut(6));
        JLabel qLbl = new JLabel(s.t("ගුණාත්මකභාවය (Quality):", "Quality:"));
        qLbl.setAlignmentX(Component.LEFT_ALIGNMENT);
        form.add(qLbl);
        qualityPanel.setAlignmentX(Component.LEFT_ALIGNMENT);
        form.add(qualityPanel);
        form.add(Box.createVerticalStrut(8));
        form.add(bottomFields);

        boolean ok = UiTheme.showThemedFormDialog(this,
                isEdit ? "Edit Stock" : (purchased ? s.purchasedStock() : s.vendorStock()),
                form, dark, s.save(), s.cancel());
        if (ok) {
            int vIdx = vendorCb.getSelectedIndex();
            if (vIdx < 0 || vIdx >= store.vendors.size()) {
                JOptionPane.showMessageDialog(this, "Please add or select a vendor first.");
                return;
            }
            double qty;
            try { qty = Double.parseDouble(qtyF.getText().trim()); } catch (Exception ex) { return; }
            String fruit = selectedFruitHolder[0] == null ? "" : selectedFruitHolder[0].trim();
            if (fruit.isEmpty() || qty <= 0) return;
            Vendor v = store.vendors.get(vIdx);
            String unit = unitCb.getSelectedIndex() == 1 ? "boxes" : "kg";
            double unitCost = 0;
            try { unitCost = Double.parseDouble(unitCostF.getText().trim()); } catch (Exception ignored) {}
            double totalCost = DataStore.round2(qty * unitCost);

            if (isEdit) {
                existing.batchCode = batchF.getText().trim();
                existing.vendorId = v.id;
                existing.fruitName = fruit;
                existing.quality = selectedQualityHolder[0] == null ? "" : selectedQualityHolder[0].trim();
                existing.stockUnit = unit;
                existing.purchaseUnitCost = purchased ? unitCost : 0.0;
                existing.purchaseTotalCost = purchased ? totalCost : 0.0;
                existing.supplierName = purchased ? supplierF.getText().trim() : "";
                if ("boxes".equals(unit)) {
                    int qInt = (int) Math.round(qty);
                    existing.remainingCrates = qInt;
                    if (qInt > existing.initialCrates) existing.initialCrates = qInt;
                    existing.remainingWeightKg = 0;
                    existing.initialWeightKg = 0;
                } else {
                    existing.remainingWeightKg = qty;
                    if (qty > existing.initialWeightKg) existing.initialWeightKg = qty;
                    existing.remainingCrates = 0;
                    existing.initialCrates = 0;
                }
                existing.notes = notesF.getText().trim();
                existing.isClosed = false;
                store.updateBatch(existing);
            } else {
                store.addBatch(batchF.getText().trim(), v.id, fruit, selectedQualityHolder[0], unit, source,
                        unitCost, totalCost, supplierF.getText().trim(), qty, notesF.getText().trim());
            }
        }
    }

    private void openVendorDialog(Vendor existing) {
        Strings s = store.strings();
        boolean dark = store.settings.darkMode;
        JTextField nameF = new JTextField(existing != null ? existing.name : "");
        JTextField phoneF = new JTextField(existing != null ? existing.phone : "");
        JTextField areaF = new JTextField(existing != null ? existing.area : "");
        JPanel form = new JPanel(new GridLayout(6, 1, 4, 6));
        form.add(new JLabel("Vendor Name"));
        form.add(nameF);
        form.add(new JLabel("Phone"));
        form.add(phoneF);
        form.add(new JLabel("Village / Area"));
        form.add(areaF);

        boolean ok = UiTheme.showThemedFormDialog(this,
                existing == null ? "Add Vendor" : "Edit Vendor",
                form, dark, s.save(), s.cancel());
        if (ok && !nameF.getText().trim().isEmpty()) {
            if (existing == null) {
                Vendor v = store.addVendor(nameF.getText(), phoneF.getText(), areaF.getText());
                selectedVendorId = v.id;
            } else {
                existing.name = nameF.getText().trim();
                existing.phone = phoneF.getText().trim();
                existing.area = areaF.getText().trim();
                store.updateVendor(existing);
            }
        }
    }

    private void openSettleVendorDialog(VendorUnsettledSummary sum) {
        Strings s = store.strings();
        boolean dark = store.settings.darkMode;
        List<SaleItem> unsettledItems = store.getUnsettledSaleItemsForVendor(sum.vendor.id);
        double commPct = store.settings.commissionPercent;

        // Map each unsettled item's batch to its stock received date (yyyy-MM-dd) for Split by Stock Date
        Map<Integer, String> itemDateById = new HashMap<>();
        LinkedHashSet<String> dateSet = new LinkedHashSet<>();
        for (SaleItem it : unsettledItems) {
            FruitBatch b = store.findBatch(it.batchId);
            String dStr = (b != null && b.receivedAt != null && b.receivedAt.length() >= 10)
                    ? b.receivedAt.substring(0, 10)
                    : java.time.LocalDate.now().toString();
            itemDateById.put(it.id, dStr);
            dateSet.add(dStr);
        }
        List<String> stockDates = new ArrayList<>(dateSet);
        stockDates.sort(Comparator.reverseOrder());

        JDialog dlg = new JDialog(SwingUtilities.getWindowAncestor(this),
                s.vendorSettlement() + " — " + sum.vendor.name, Dialog.ModalityType.APPLICATION_MODAL);
        dlg.setSize(760, 620);
        dlg.setLocationRelativeTo(this);
        JPanel root = new JPanel(new BorderLayout(0, 10));
        root.setBackground(UiTheme.bg(dark));
        root.setBorder(new EmptyBorder(16, 18, 14, 18));

        // Top mode selector: Keep Current vs Edit Settlement + Split Vendor Bill (All / By Date / Custom Stock)
        JPanel top = new JPanel();
        top.setOpaque(false);
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
        JLabel hdr = new JLabel(s.vendorSettlement() + " — " + sum.vendor.displayNameWithArea());
        hdr.setFont(UiTheme.uiFont(Font.BOLD, 16));
        hdr.setForeground(UiTheme.text(dark));
        hdr.setAlignmentX(Component.LEFT_ALIGNMENT);

        JPanel modeRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 2));
        modeRow.setOpaque(false);
        modeRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        JRadioButton keepRb = new JRadioButton(s.t("පවතින අගයන් තබන්න (Keep Current)", "Keep Current"), true);
        JRadioButton editRb = new JRadioButton(s.t("සංස්කරණය කරන්න (Edit Stock, Price & Commission)", "Edit (Stock, Stock Price & Commission)"), false);
        keepRb.setOpaque(false); editRb.setOpaque(false);
        keepRb.setForeground(UiTheme.text(dark)); editRb.setForeground(UiTheme.text(dark));
        keepRb.setFont(UiTheme.uiFont(Font.BOLD, 13)); editRb.setFont(UiTheme.uiFont(Font.BOLD, 13));
        ButtonGroup bg = new ButtonGroup();
        bg.add(keepRb); bg.add(editRb);
        modeRow.add(keepRb); modeRow.add(editRb);

        JPanel splitRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        splitRow.setOpaque(false);
        splitRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel splitLbl = new JLabel(s.t("බිල බෙදීම (Split Bill):", "Split Vendor Bill:"));
        splitLbl.setFont(UiTheme.uiFont(Font.BOLD, 12));
        splitLbl.setForeground(UiTheme.muted(dark));
        JComboBox<String> splitModeCb = new JComboBox<>(new String[]{
            s.t("සියලුම නොපියවූ තොග (All)", "All Unsettled Stock"),
            s.t("දිනය අනුව බෙදන්න (By Stock Date)", "Split by Stock Date"),
            s.t("අභිරුචි තොග තෝරන්න (Custom Stock)", "Custom Stock Selection")
        });
        UiTheme.styleCombo(splitModeCb, dark);
        JComboBox<String> dateFilterCb = new JComboBox<>(stockDates.toArray(new String[0]));
        UiTheme.styleCombo(dateFilterCb, dark);
        dateFilterCb.setVisible(false);
        JLabel splitHintLbl = new JLabel("");
        splitHintLbl.setFont(UiTheme.uiFont(Font.PLAIN, 12));
        splitHintLbl.setForeground(UiTheme.ACCENT_AMBER);
        splitRow.add(splitLbl);
        splitRow.add(splitModeCb);
        splitRow.add(dateFilterCb);
        splitRow.add(splitHintLbl);

        top.add(hdr);
        top.add(Box.createVerticalStrut(4));
        top.add(modeRow);
        top.add(splitRow);
        root.add(top, BorderLayout.NORTH);

        // Table: col 0 = Include checkbox, col 1 = Item (Batch + Date), col 2 = Stock, col 3 = Price, col 4 = Comm, col 5 = Total
        String[] itemCols = {"Sel", "Item (Batch • Stock Date)", "Stock (Kg/Box)", "Stock Price (Rs.)", "Commission (Rs.)", "Line Total (Rs.)"};
        DefaultTableModel tm = new DefaultTableModel(itemCols, 0) {
            @Override public Class<?> getColumnClass(int col) {
                return col == 0 ? Boolean.class : String.class;
            }
            @Override public boolean isCellEditable(int row, int col) {
                if (col == 0) return splitModeCb.getSelectedIndex() == 2;
                return editRb.isSelected() && (col == 2 || col == 3 || col == 4);
            }
        };
        for (SaleItem it : unsettledItems) {
            double qty = it.pricedByBox ? it.crates : it.weightKg;
            String dStr = itemDateById.getOrDefault(it.id, "");
            tm.addRow(new Object[]{
                Boolean.TRUE,
                Models.resolveFruitForLang(it.fruitName, store.settings.language) + " (" + it.batchCode + " • " + dStr + ")",
                it.pricedByBox ? String.valueOf(it.crates) : String.format("%.1f", qty),
                String.format("%.2f", it.unitPrice),
                String.format("%.2f", it.commissionAmount),
                UiTheme.money(it.lineTotal)
            });
        }
        JTable itemTable = new JTable(tm);
        UiTheme.styleTable(itemTable, dark, 2, 3, 4, 5);
        itemTable.getColumnModel().getColumn(0).setMaxWidth(42);
        itemTable.putClientProperty("terminateEditOnFocusLost", Boolean.TRUE);
        JScrollPane tableScroll = UiTheme.styledScroll(itemTable, dark);
        tableScroll.setPreferredSize(new Dimension(700, 195));

        JLabel grossVal = new JLabel("Rs. " + UiTheme.money(sum.unsettledGrossSales));
        JLabel commVal = new JLabel("- Rs. " + UiTheme.money(sum.unsettledCommission));
        JLabel shareVal = new JLabel("Rs. " + UiTheme.money(sum.unsettledPayable));
        JLabel netVal = new JLabel("Rs. " + UiTheme.money(sum.unsettledPayable));
        grossVal.setFont(UiTheme.uiFont(Font.BOLD, 13)); grossVal.setForeground(UiTheme.text(dark));
        commVal.setFont(UiTheme.uiFont(Font.BOLD, 13)); commVal.setForeground(UiTheme.ACCENT_RED);
        shareVal.setFont(UiTheme.uiFont(Font.BOLD, 13)); shareVal.setForeground(UiTheme.text(dark));
        netVal.setFont(UiTheme.uiFont(Font.BOLD, 16)); netVal.setForeground(UiTheme.PRIMARY);

        List<LaborPayment> unsettledVendorLabor = store.getUnsettledVendorLaborCharges(sum.vendor.id);
        double autoVendorLabor = 0.0;
        for (LaborPayment lp : unsettledVendorLabor) autoVendorLabor += lp.amount;

        JTextField laborF = new JTextField(autoVendorLabor > 0 ? String.format("%.2f", autoVendorLabor) : "0");
        JTextField transF = new JTextField("0");
        JTextField notesF = new JTextField();
        UiTheme.styleField(laborF, dark);
        UiTheme.styleField(transF, dark);
        UiTheme.styleField(notesF, dark);

        JRadioButton settleCashRb = new JRadioButton(s.t("මුදල් (Cash — Cash in Hand අඩු වී Other Payments වෙත)", "Cash (Deduct Cash in Hand & Add to Other Payments)"), true);
        JRadioButton settleBankRb = new JRadioButton(s.t("බැංකු (Bank)", "Bank"), false);
        settleCashRb.setOpaque(false); settleBankRb.setOpaque(false);
        settleCashRb.setForeground(UiTheme.text(dark)); settleBankRb.setForeground(UiTheme.text(dark));
        ButtonGroup payMethodBg = new ButtonGroup();
        payMethodBg.add(settleCashRb); payMethodBg.add(settleBankRb);
        JPanel payMethodRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        payMethodRow.setOpaque(false);
        payMethodRow.add(settleCashRb);
        payMethodRow.add(settleBankRb);

        final boolean[] updating = {false};
        Runnable recompute = () -> {
            double l = 0, t = 0;
            try { l = Math.max(0, Double.parseDouble(laborF.getText().trim())); } catch (Exception ignored) {}
            try { t = Math.max(0, Double.parseDouble(transF.getText().trim())); } catch (Exception ignored) {}

            int selectedCount = 0;
            for (int r = 0; r < tm.getRowCount(); r++) {
                if (Boolean.TRUE.equals(tm.getValueAt(r, 0))) selectedCount++;
            }
            boolean isPartialSplit = selectedCount < tm.getRowCount();
            splitHintLbl.setText(isPartialSplit
                    ? ("Selected " + selectedCount + "/" + tm.getRowCount() + " (rest stays unsettled)")
                    : (tm.getRowCount() + " items"));

            double effGross = sum.unsettledGrossSales;
            double effComm = sum.unsettledCommission;
            double effShare = sum.unsettledPayable;
            if (editRb.isSelected() || isPartialSplit) {
                effGross = 0;
                effComm = 0;
                for (int r = 0; r < tm.getRowCount(); r++) {
                    if (!Boolean.TRUE.equals(tm.getValueAt(r, 0))) continue;
                    double q = 0, p = 0, c = 0;
                    try { q = Math.max(0, Double.parseDouble(String.valueOf(tm.getValueAt(r, 2)).trim())); } catch (Exception ignored) {}
                    try { p = Math.max(0, Double.parseDouble(String.valueOf(tm.getValueAt(r, 3)).trim())); } catch (Exception ignored) {}
                    try { c = Math.max(0, Double.parseDouble(String.valueOf(tm.getValueAt(r, 4)).trim())); } catch (Exception ignored) {}
                    double line = DataStore.round2(q * p);
                    effGross += line;
                    effComm += Math.min(c, line);
                }
                effShare = Math.max(0, DataStore.round2(effGross - effComm));
            }
            double net = Math.max(0, DataStore.round2(effShare - l - t));
            grossVal.setText("Rs. " + UiTheme.money(effGross));
            commVal.setText("- Rs. " + UiTheme.money(effComm));
            shareVal.setText("Rs. " + UiTheme.money(effShare));
            netVal.setText("Rs. " + UiTheme.money(net));
        };

        Runnable applySplitFilter = () -> {
            int mode = splitModeCb.getSelectedIndex();
            dateFilterCb.setVisible(mode == 1);
            updating[0] = true;
            try {
                if (mode == 0) {
                    for (int r = 0; r < tm.getRowCount(); r++) tm.setValueAt(Boolean.TRUE, r, 0);
                } else if (mode == 1) {
                    String selDate = dateFilterCb.getSelectedItem() == null ? "" : String.valueOf(dateFilterCb.getSelectedItem());
                    for (int r = 0; r < unsettledItems.size(); r++) {
                        String dStr = itemDateById.getOrDefault(unsettledItems.get(r).id, "");
                        tm.setValueAt(selDate.equals(dStr), r, 0);
                    }
                }
            } finally {
                updating[0] = false;
            }
            tableScroll.setVisible(editRb.isSelected() || mode != 0);
            recompute.run();
            dlg.revalidate();
            dlg.repaint();
        };

        splitModeCb.addActionListener(e -> applySplitFilter.run());
        dateFilterCb.addActionListener(e -> applySplitFilter.run());

        tm.addTableModelListener(ev -> {
            if (updating[0]) return;
            int row = ev.getFirstRow();
            int col = ev.getColumn();
            if (col == 0) {
                recompute.run();
                return;
            }
            if (!editRb.isSelected()) return;
            if (row >= 0 && row < tm.getRowCount() && (col == 2 || col == 3 || col == 4)) {
                updating[0] = true;
                try {
                    double q = 0, p = 0;
                    try { q = Math.max(0, Double.parseDouble(String.valueOf(tm.getValueAt(row, 2)).trim())); } catch (Exception ignored) {}
                    try { p = Math.max(0, Double.parseDouble(String.valueOf(tm.getValueAt(row, 3)).trim())); } catch (Exception ignored) {}
                    double line = DataStore.round2(q * p);
                    if (col == 2 || col == 3) {
                        double autoC = DataStore.round2(line * commPct / 100.0);
                        tm.setValueAt(String.format("%.2f", autoC), row, 4);
                    }
                    tm.setValueAt(UiTheme.money(line), row, 5);
                } finally {
                    updating[0] = false;
                }
                recompute.run();
            }
        });

        javax.swing.event.DocumentListener dl = new javax.swing.event.DocumentListener() {
            @Override public void insertUpdate(javax.swing.event.DocumentEvent e) { recompute.run(); }
            @Override public void removeUpdate(javax.swing.event.DocumentEvent e) { recompute.run(); }
            @Override public void changedUpdate(javax.swing.event.DocumentEvent e) { recompute.run(); }
        };
        laborF.getDocument().addDocumentListener(dl);
        transF.getDocument().addDocumentListener(dl);
        keepRb.addActionListener(e -> { tableScroll.setVisible(splitModeCb.getSelectedIndex() != 0); recompute.run(); dlg.revalidate(); });
        editRb.addActionListener(e -> { tableScroll.setVisible(true); recompute.run(); dlg.revalidate(); });
        tableScroll.setVisible(false);

        JPanel formCard = UiTheme.cardPanel(dark);
        formCard.setLayout(new GridLayout(0, 2, 10, 8));
        JLabel l1 = new JLabel("Gross Sales:"); l1.setForeground(UiTheme.muted(dark));
        JLabel l2 = new JLabel("Commission:"); l2.setForeground(UiTheme.muted(dark));
        JLabel l3 = new JLabel("Vendor Payable:"); l3.setForeground(UiTheme.muted(dark));
        JLabel l4 = new JLabel(autoVendorLabor > 0
                ? "Labor Deduction (Auto-added Rs. " + UiTheme.money(autoVendorLabor) + "):"
                : "Labor Deduction (Rs.):");
        l4.setForeground(UiTheme.text(dark));
        JLabel l5 = new JLabel("Other Charge Deduction (Rs.):"); l5.setForeground(UiTheme.text(dark));
        JLabel l6 = new JLabel("Notes:"); l6.setForeground(UiTheme.text(dark));
        JLabel lPay = new JLabel("Payment Method (Cash / Bank):"); lPay.setForeground(UiTheme.text(dark));
        JLabel l7 = new JLabel("Net Payable:"); l7.setFont(UiTheme.uiFont(Font.BOLD, 15)); l7.setForeground(UiTheme.text(dark));
        formCard.add(l1); formCard.add(grossVal);
        formCard.add(l2); formCard.add(commVal);
        formCard.add(l3); formCard.add(shareVal);
        formCard.add(l4); formCard.add(laborF);
        formCard.add(l5); formCard.add(transF);
        formCard.add(l6); formCard.add(notesF);
        formCard.add(lPay); formCard.add(payMethodRow);
        formCard.add(l7); formCard.add(netVal);

        JPanel center = new JPanel(new BorderLayout(0, 10));
        center.setOpaque(false);
        center.add(tableScroll, BorderLayout.NORTH);
        center.add(formCard, BorderLayout.CENTER);
        root.add(center, BorderLayout.CENTER);

        JPanel foot = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        foot.setOpaque(false);
        JButton cancelBtn = UiTheme.secondaryButton(s.cancel(), dark);
        cancelBtn.addActionListener(e -> dlg.dispose());
        JButton confirmBtn = UiTheme.primaryButton(s.confirm());
        confirmBtn.addActionListener(e -> {
            if (itemTable.isEditing()) itemTable.getCellEditor().stopCellEditing();
            Set<Integer> selectedIds = new LinkedHashSet<>();
            for (int r = 0; r < unsettledItems.size(); r++) {
                if (Boolean.TRUE.equals(tm.getValueAt(r, 0))) {
                    selectedIds.add(unsettledItems.get(r).id);
                }
            }
            if (selectedIds.isEmpty()) {
                JOptionPane.showMessageDialog(dlg, "Select at least one stock item to settle.");
                return;
            }
            boolean isSplit = selectedIds.size() < unsettledItems.size();
            double l = 0, t = 0;
            try { l = Math.max(0, Double.parseDouble(laborF.getText().trim())); } catch (Exception ignored) {}
            try { t = Math.max(0, Double.parseDouble(transF.getText().trim())); } catch (Exception ignored) {}
            List<SaleItem> editedList = null;
            if (editRb.isSelected() && !unsettledItems.isEmpty()) {
                editedList = new ArrayList<>();
                for (int r = 0; r < unsettledItems.size(); r++) {
                    if (!Boolean.TRUE.equals(tm.getValueAt(r, 0))) continue;
                    SaleItem orig = unsettledItems.get(r);
                    double q = 0, p = 0, c = 0;
                    try { q = Math.max(0, Double.parseDouble(String.valueOf(tm.getValueAt(r, 2)).trim())); } catch (Exception ignored) {}
                    try { p = Math.max(0, Double.parseDouble(String.valueOf(tm.getValueAt(r, 3)).trim())); } catch (Exception ignored) {}
                    try { c = Math.max(0, Double.parseDouble(String.valueOf(tm.getValueAt(r, 4)).trim())); } catch (Exception ignored) {}
                    double line = DataStore.round2(q * p);
                    double effC = DataStore.round2(Math.min(c, line));
                    SaleItem ed = new SaleItem();
                    ed.id = orig.id;
                    ed.saleId = orig.saleId;
                    ed.batchId = orig.batchId;
                    ed.batchCode = orig.batchCode;
                    ed.vendorId = orig.vendorId;
                    ed.vendorName = orig.vendorName;
                    ed.fruitName = orig.fruitName;
                    ed.pricedByBox = orig.pricedByBox;
                    ed.weightKg = orig.pricedByBox ? orig.weightKg : q;
                    ed.crates = orig.pricedByBox ? (int) Math.round(q) : orig.crates;
                    ed.unitPrice = p;
                    ed.lineTotal = line;
                    ed.commissionAmount = effC;
                    ed.vendorAmount = DataStore.round2(Math.max(0, line - effC));
                    editedList.add(ed);
                }
            }
            String payMethod = settleBankRb.isSelected() ? "bank" : "cash";
            VendorSettlement st = store.settleVendor(
                    sum.vendor, l, t, payMethod, notesF.getText().trim(), editedList, isSplit ? selectedIds : null);
            dlg.dispose();
            ReceiptPrinter.showPreviewDialog(this, store,
                    ReceiptPrinter.renderSettlementReceipt(st, store.settings, s), st.settlementNo);
        });
        foot.add(cancelBtn);
        foot.add(confirmBtn);
        root.add(foot, BorderLayout.SOUTH);

        recompute.run();
        dlg.setContentPane(root);
        dlg.setVisible(true);
    }

    private void openVendorOtherChargesDialog(Vendor vendor) {
        Strings s = store.strings();
        boolean dark = store.settings.darkMode;
        JRadioButton cashRb = new JRadioButton(s.t("මුදල් (Cash — Cash in Hand අඩු වී Other Payments වෙත)", "Cash (Deduct Cash in Hand & Add to Other Payments)"), true);
        JRadioButton bankRb = new JRadioButton(s.t("බැංකු (Bank — Bank Other Payment)", "Bank (Record as Bank in Other Payments)"), false);
        cashRb.setOpaque(false); bankRb.setOpaque(false);
        cashRb.setForeground(UiTheme.text(dark)); bankRb.setForeground(UiTheme.text(dark));
        ButtonGroup bg = new ButtonGroup();
        bg.add(cashRb); bg.add(bankRb);

        JTextField amtF = new JTextField();
        JTextField noteF = new JTextField();
        JPanel form = new JPanel(new GridLayout(0, 1, 4, 6));
        form.add(cashRb);
        form.add(bankRb);
        form.add(new JLabel("Amount (Rs.):"));
        form.add(amtF);
        form.add(new JLabel("Note / Description:"));
        form.add(noteF);

        boolean ok = UiTheme.showThemedFormDialog(this,
                s.t("වෙනත් ගාස්තු", "Other Charges") + " — " + vendor.displayNameWithArea(),
                form, dark, s.save(), s.cancel());
        if (ok) {
            double amt;
            try { amt = Double.parseDouble(amtF.getText().trim()); } catch (Exception ex) { return; }
            if (amt <= 0) return;
            String method = bankRb.isSelected() ? "bank" : "cash";
            String note = noteF.getText().trim();
            store.recordLaborPayment(
                    vendor.name + " — " + (note.isEmpty() ? "Other Charge" : note),
                    amt, method, "vendor_other_charge", vendor.id, vendor.name, note);
            JOptionPane.showMessageDialog(this,
                    "cash".equals(method)
                            ? s.t("වෙනත් ගාස්තු Cash ලෙස සුරකින ලදී (Cash in Hand අඩු වී Other Payments වෙත එක් විය).",
                                  "Saved as Cash (deducted from Cash in Hand & added to Other Payments).")
                            : s.t("වෙනත් ගාස්තු Bank ලෙස Other Payments වෙත සුරකින ලදී.",
                                  "Saved as Bank in Other Payments."));
        }
    }

    private void openFruitCatalogDialog() {
        boolean dark = store.settings.darkMode;
        JDialog dlg = new JDialog(SwingUtilities.getWindowAncestor(this), "Fruit Catalog", Dialog.ModalityType.APPLICATION_MODAL);
        dlg.setSize(540, 460);
        dlg.setLocationRelativeTo(this);
        JPanel root = new JPanel(new BorderLayout(10, 10));
        root.setBackground(UiTheme.bg(dark));
        root.setBorder(new EmptyBorder(12, 12, 12, 12));

        DefaultListModel<String> lm = new DefaultListModel<>();
        Runnable refresh = () -> {
            lm.clear();
            for (FruitCatalogItem f : store.fruits) lm.addElement(f.name);
        };
        refresh.run();
        JList<String> list = new JList<>(lm);
        list.setFont(UiTheme.uiFont(Font.PLAIN, 13));
        list.setBackground(UiTheme.card(dark));
        list.setForeground(UiTheme.text(dark));
        list.setFixedCellHeight(30);
        root.add(UiTheme.styledScroll(list, dark), BorderLayout.CENTER);

        JPanel addRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        addRow.setOpaque(false);
        JTextField siF = new JTextField(11);
        UiTheme.styleField(siF, dark);
        JTextField enF = new JTextField(11);
        UiTheme.styleField(enF, dark);
        JButton addB = UiTheme.primaryButton("+ Add");
        addB.addActionListener(e -> {
            if (siF.getText().trim().isEmpty() && enF.getText().trim().isEmpty()) return;
            store.addFruit(siF.getText(), enF.getText());
            siF.setText(""); enF.setText("");
            refresh.run();
        });
        JButton delB = UiTheme.dangerButton("Delete");
        delB.addActionListener(e -> {
            int idx = list.getSelectedIndex();
            if (idx >= 0 && idx < store.fruits.size()) {
                store.deleteFruit(store.fruits.get(idx).id);
                refresh.run();
            }
        });
        JLabel siL = new JLabel("Si:"); siL.setForeground(UiTheme.text(dark));
        JLabel enL = new JLabel("En:"); enL.setForeground(UiTheme.text(dark));
        addRow.add(siL); addRow.add(siF);
        addRow.add(enL); addRow.add(enF);
        addRow.add(addB); addRow.add(delB);
        root.add(addRow, BorderLayout.SOUTH);
        dlg.setContentPane(root);
        dlg.setVisible(true);
    }

    private static String formatStock(double kg, int boxes) {
        List<String> parts = new ArrayList<>();
        if (kg > 0.001) parts.add(String.format("%.1f Kg", kg));
        if (boxes > 0) parts.add(boxes + " Boxes");
        return parts.isEmpty() ? "0" : String.join(" + ", parts);
    }
}
