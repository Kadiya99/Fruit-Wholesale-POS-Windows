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
        setLayout(new BorderLayout(10, 10));
        setBorder(new EmptyBorder(12, 12, 12, 12));
        rebuild();
    }

    public void rebuild() {
        removeAll();
        boolean dark = store.settings.darkMode;
        Strings s = store.strings();
        setBackground(UiTheme.bg(dark));

        JPanel topBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        topBar.setOpaque(false);
        JButton addVendorBtn = UiTheme.secondaryButton("+ " + s.t("නව වෙන්ඩර්", "Add Vendor"));
        addVendorBtn.addActionListener(e -> openVendorDialog(null));
        JButton stockInBtn = UiTheme.primaryButton("+ " + s.stockIn());
        stockInBtn.addActionListener(e -> chooseStockTypeAndOpenStockIn(null));
        JButton fruitsBtn = UiTheme.secondaryButton(s.t("පළතුරු ලැයිස්තුව", "Fruit Catalog"));
        fruitsBtn.addActionListener(e -> openFruitCatalogDialog());
        topBar.add(addVendorBtn);
        topBar.add(stockInBtn);
        topBar.add(fruitsBtn);
        add(topBar, BorderLayout.NORTH);

        JTabbedPane tabs = new JTabbedPane();
        tabs.setFont(UiTheme.uiFont(Font.BOLD, 13));
        tabs.addTab(s.navVendors(), buildVendorsTab(dark, s));
        tabs.addTab(s.stocks(), buildStocksTab(dark, s));
        tabs.addTab((store.isFreeTier() ? "[Pro] " : "") + s.settlementHistory(),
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
        JPanel p = new JPanel(new BorderLayout(10, 10));
        p.setBackground(UiTheme.bg(dark));
        p.setBorder(new EmptyBorder(10, 4, 4, 4));

        JTextField searchF = new JTextField(vendorSearch);
        JButton searchBtn = UiTheme.secondaryButton(s.search());
        searchBtn.addActionListener(e -> { vendorSearch = searchF.getText(); rebuild(); });
        searchF.addActionListener(e -> { vendorSearch = searchF.getText(); rebuild(); });
        JPanel sRow = new JPanel(new BorderLayout(6, 0));
        sRow.setOpaque(false);
        sRow.add(searchF, BorderLayout.CENTER);
        sRow.add(searchBtn, BorderLayout.EAST);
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
        for (VendorUnsettledSummary sum : filtered) {
            listModel.addElement(sum.vendor.displayNameWithArea());
        }
        JList<String> vendorList = new JList<>(listModel);
        vendorList.setFont(UiTheme.uiFont(Font.BOLD, 14));
        vendorList.setFixedCellHeight(36);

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
                JLabel hint = new JLabel(s.t("විස්තර බැලීමට වෙන්ඩර් නම ක්ලික් කරන්න", "Click a vendor name to view details & actions"));
                hint.setHorizontalAlignment(SwingConstants.CENTER);
                hint.setForeground(UiTheme.muted(dark));
                detailHolder.add(hint, BorderLayout.CENTER);
            } else {
                VendorUnsettledSummary sel = chosen;
                JPanel card = UiTheme.cardPanel(dark);
                card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));

                JLabel nameL = new JLabel(sel.vendor.displayNameWithArea());
                nameL.setFont(UiTheme.uiFont(Font.BOLD, 18));
                nameL.setForeground(UiTheme.text(dark));

                JLabel phoneL = new JLabel("Phone: " + (sel.vendor.phone.isEmpty() ? "-" : sel.vendor.phone));
                phoneL.setFont(UiTheme.uiFont(Font.PLAIN, 13));
                phoneL.setForeground(UiTheme.muted(dark));

                String stockStr = formatStock(sel.remainingStockKg, sel.remainingStockBoxes);
                JLabel stockL = new JLabel("Remaining Vendor Stock: " + stockStr);
                stockL.setFont(UiTheme.uiFont(Font.BOLD, 14));
                stockL.setForeground(UiTheme.text(dark));

                JLabel payL = new JLabel("Net Unsettled Payable: Rs. " + UiTheme.money(sel.unsettledPayable));
                payL.setFont(UiTheme.uiFont(Font.BOLD, 16));
                payL.setForeground(sel.unsettledPayable > 0 ? UiTheme.PRIMARY : UiTheme.muted(dark));

                JPanel btns = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 8));
                btns.setOpaque(false);
                JButton editBtn = UiTheme.secondaryButton("Edit Vendor");
                editBtn.addActionListener(e -> openVendorDialog(sel.vendor));
                JButton inBtn = UiTheme.secondaryButton("+ " + s.stockIn());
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

                card.add(nameL);
                card.add(Box.createVerticalStrut(6));
                card.add(phoneL);
                card.add(Box.createVerticalStrut(12));
                card.add(stockL);
                card.add(Box.createVerticalStrut(6));
                card.add(payL);
                card.add(Box.createVerticalStrut(14));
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

        JSplitPane sp = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, new JScrollPane(vendorList), detailHolder);
        sp.setResizeWeight(0.42);
        p.add(sp, BorderLayout.CENTER);
        return p;
    }

    private JPanel buildStocksTab(boolean dark, Strings s) {
        JPanel p = new JPanel(new BorderLayout(8, 8));
        p.setBackground(UiTheme.bg(dark));
        p.setBorder(new EmptyBorder(10, 4, 4, 4));

        JPanel filterBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        filterBar.setOpaque(false);
        JButton allB = "all".equals(stockSourceFilter) ? UiTheme.primaryButton("All") : UiTheme.secondaryButton("All");
        allB.addActionListener(e -> { stockSourceFilter = "all"; rebuild(); });
        JButton vendB = "vendor".equals(stockSourceFilter) ? UiTheme.primaryButton(s.vendorStock()) : UiTheme.secondaryButton(s.vendorStock());
        vendB.addActionListener(e -> { stockSourceFilter = "vendor"; rebuild(); });
        JButton purB = "purchased".equals(stockSourceFilter) ? UiTheme.primaryButton(s.purchasedStock()) : UiTheme.secondaryButton(s.purchasedStock());
        purB.addActionListener(e -> { stockSourceFilter = "purchased"; rebuild(); });
        JTextField sField = new JTextField(stockSearch, 18);
        sField.addActionListener(e -> { stockSearch = sField.getText(); rebuild(); });
        JButton goBtn = UiTheme.secondaryButton(s.search());
        goBtn.addActionListener(e -> { stockSearch = sField.getText(); rebuild(); });

        filterBar.add(allB);
        filterBar.add(vendB);
        filterBar.add(purB);
        filterBar.add(sField);
        filterBar.add(goBtn);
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
                Models.resolveFruitForLang(b.fruitName, store.settings.language),
                b.sourceDisplayName(),
                qty,
                cost,
                DT_FMT.format(Models.parseIso(b.receivedAt))
            });
        }
        JTable tbl = new JTable(tm);
        tbl.setRowHeight(26);
        tbl.setFont(UiTheme.uiFont(Font.PLAIN, 13));
        p.add(new JScrollPane(tbl), BorderLayout.CENTER);

        JPanel foot = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
        foot.setOpaque(false);
        JButton editBtn = UiTheme.secondaryButton("Edit Selected Stock");
        editBtn.addActionListener(e -> {
            int row = tbl.getSelectedRow();
            if (row >= 0 && row < list.size()) openStockInDialog(null, list.get(row), list.get(row).stockSource);
        });
        JButton closeBtn = UiTheme.secondaryButton("Close Selected Lot");
        closeBtn.addActionListener(e -> {
            int row = tbl.getSelectedRow();
            if (row >= 0 && row < list.size()) store.closeBatch(list.get(row).id);
        });
        foot.add(editBtn);
        foot.add(closeBtn);
        p.add(foot, BorderLayout.SOUTH);
        return p;
    }

    private JPanel buildSettlementHistoryTab(boolean dark, Strings s) {
        JPanel p = new JPanel(new BorderLayout(8, 8));
        p.setBackground(UiTheme.bg(dark));
        p.setBorder(new EmptyBorder(10, 4, 4, 4));

        DefaultTableModel tm = new DefaultTableModel(
                new String[]{"Settlement No", "Vendor", "Date", "Gross (Rs.)", "Commission", "Net Payable (Rs.)"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        for (VendorSettlement st : store.settlements) {
            tm.addRow(new Object[]{
                st.settlementNo, st.vendorName, DT_FMT.format(Models.parseIso(st.settledAt)),
                UiTheme.money(st.grossSales), UiTheme.money(st.commissionAmount), UiTheme.money(st.netPayable)
            });
        }
        JTable tbl = new JTable(tm);
        tbl.setRowHeight(26);
        p.add(new JScrollPane(tbl), BorderLayout.CENTER);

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
        if (store.vendors.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Please add a vendor first.");
            return;
        }
        Object[] opts = {s.vendorStock(), s.purchasedStock(), s.cancel()};
        int choice = JOptionPane.showOptionDialog(
                this,
                s.t("තොග වර්ගය තෝරන්න:\n• වෙන්ඩර් තොග (10% කොමිස්)\n• මිලදී ගත් තොග (සෘජු මිලදී ගැනීම)",
                        "Select Stock Type:\n• Vendor Stock (consignment commission)\n• Purchased Stock (direct shop purchase with cost tracking)"),
                s.t("තොග වර්ගය තෝරන්න", "Select Stock Type"),
                JOptionPane.YES_NO_CANCEL_OPTION,
                JOptionPane.QUESTION_MESSAGE,
                null, opts, opts[0]
        );
        if (choice == 0) openStockInDialog(preselected, null, "vendor");
        else if (choice == 1) openStockInDialog(preselected, null, "purchased");
    }

    private void openStockInDialog(Vendor preselected, FruitBatch existing, String initialSource) {
        Strings s = store.strings();
        boolean isEdit = existing != null;
        String source = isEdit ? existing.stockSource : initialSource;
        boolean purchased = "purchased".equals(source);

        JComboBox<String> vendorCb = new JComboBox<>();
        int selIdx = 0;
        for (int i = 0; i < store.vendors.size(); i++) {
            Vendor v = store.vendors.get(i);
            vendorCb.addItem(v.displayNameWithArea());
            if ((isEdit && v.id == existing.vendorId) || (preselected != null && v.id == preselected.id)) selIdx = i;
        }
        vendorCb.setSelectedIndex(selIdx);

        JTextField supplierF = new JTextField(isEdit ? existing.supplierName : "");
        JTextField batchF = new JTextField(isEdit ? existing.batchCode : store.generateNextBatchCode(purchased));
        JComboBox<String> fruitCb = new JComboBox<>();
        fruitCb.setEditable(true);
        for (FruitCatalogItem f : store.fruits) fruitCb.addItem(f.name);
        if (isEdit) fruitCb.setSelectedItem(existing.fruitName);

        JComboBox<String> unitCb = new JComboBox<>(new String[]{"KG", "Boxes"});
        if (isEdit && existing.isBoxes()) unitCb.setSelectedIndex(1);

        JTextField qtyF = new JTextField(isEdit
                ? (existing.isBoxes() ? String.valueOf(existing.remainingCrates) : String.format("%.1f", existing.remainingWeightKg))
                : "");
        JTextField unitCostF = new JTextField(isEdit && existing.purchaseUnitCost > 0
                ? String.format("%.2f", existing.purchaseUnitCost) : "");
        JTextField notesF = new JTextField(isEdit ? existing.notes : "");

        JPanel form = new JPanel(new GridLayout(0, 2, 8, 6));
        form.add(new JLabel("Stock Type:"));
        form.add(new JLabel(purchased ? s.purchasedStock() : s.vendorStock()));
        form.add(new JLabel("Vendor:"));
        form.add(vendorCb);
        if (purchased) {
            form.add(new JLabel("Supplier / Seller (Optional):"));
            form.add(supplierF);
        }
        form.add(new JLabel("Batch Code:"));
        form.add(batchF);
        form.add(new JLabel("Fruit Type:"));
        form.add(fruitCb);
        form.add(new JLabel("Unit (KG / Boxes):"));
        form.add(unitCb);
        form.add(new JLabel("Quantity:"));
        form.add(qtyF);
        if (purchased) {
            form.add(new JLabel("Purchase Unit Cost (Rs.):"));
            form.add(unitCostF);
        }
        form.add(new JLabel("Notes:"));
        form.add(notesF);

        int ok = JOptionPane.showConfirmDialog(this, form,
                isEdit ? "Edit Stock" : (purchased ? s.purchasedStock() : s.vendorStock()),
                JOptionPane.OK_CANCEL_OPTION);
        if (ok == JOptionPane.OK_OPTION) {
            double qty;
            try { qty = Double.parseDouble(qtyF.getText().trim()); } catch (Exception ex) { return; }
            String fruit = String.valueOf(fruitCb.getSelectedItem()).trim();
            if (fruit.isEmpty() || qty <= 0) return;
            Vendor v = store.vendors.get(vendorCb.getSelectedIndex());
            String unit = unitCb.getSelectedIndex() == 1 ? "boxes" : "kg";
            double unitCost = 0;
            try { unitCost = Double.parseDouble(unitCostF.getText().trim()); } catch (Exception ignored) {}
            double totalCost = DataStore.round2(qty * unitCost);

            if (isEdit) {
                existing.batchCode = batchF.getText().trim();
                existing.vendorId = v.id;
                existing.fruitName = fruit;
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
                store.addBatch(batchF.getText().trim(), v.id, fruit, unit, source,
                        unitCost, totalCost, supplierF.getText().trim(), qty, notesF.getText().trim());
            }
        }
    }

    private void openVendorDialog(Vendor existing) {
        JTextField nameF = new JTextField(existing != null ? existing.name : "");
        JTextField phoneF = new JTextField(existing != null ? existing.phone : "");
        JTextField areaF = new JTextField(existing != null ? existing.area : "");
        JPanel form = new JPanel(new GridLayout(6, 1, 4, 4));
        form.add(new JLabel("Vendor Name"));
        form.add(nameF);
        form.add(new JLabel("Phone"));
        form.add(phoneF);
        form.add(new JLabel("Village / Area"));
        form.add(areaF);

        int ok = JOptionPane.showConfirmDialog(this, form,
                existing == null ? "Add Vendor" : "Edit Vendor", JOptionPane.OK_CANCEL_OPTION);
        if (ok == JOptionPane.OK_OPTION && !nameF.getText().trim().isEmpty()) {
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
        JTextField laborF = new JTextField("0");
        JTextField transF = new JTextField("0");
        JTextField notesF = new JTextField();
        JPanel form = new JPanel(new GridLayout(0, 2, 8, 6));
        form.add(new JLabel("Gross Sales:")); form.add(new JLabel("Rs. " + UiTheme.money(sum.unsettledGrossSales)));
        form.add(new JLabel("Commission:")); form.add(new JLabel("- Rs. " + UiTheme.money(sum.unsettledCommission)));
        form.add(new JLabel("Vendor Payable:")); form.add(new JLabel("Rs. " + UiTheme.money(sum.unsettledPayable)));
        form.add(new JLabel("Labor Deduction (Rs.):")); form.add(laborF);
        form.add(new JLabel("Transport Deduction (Rs.):")); form.add(transF);
        form.add(new JLabel("Notes:")); form.add(notesF);

        if (JOptionPane.showConfirmDialog(this, form, s.vendorSettlement() + " — " + sum.vendor.name,
                JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION) {
            double l = 0, t = 0;
            try { l = Double.parseDouble(laborF.getText().trim()); } catch (Exception ignored) {}
            try { t = Double.parseDouble(transF.getText().trim()); } catch (Exception ignored) {}
            VendorSettlement st = store.settleVendor(sum.vendor, l, t, notesF.getText().trim());
            ReceiptPrinter.showPreviewDialog(this, store,
                    ReceiptPrinter.renderSettlementReceipt(st, store.settings, s), st.settlementNo);
        }
    }

    private void openFruitCatalogDialog() {
        JDialog dlg = new JDialog(SwingUtilities.getWindowAncestor(this), "Fruit Catalog", Dialog.ModalityType.APPLICATION_MODAL);
        dlg.setSize(480, 440);
        dlg.setLocationRelativeTo(this);
        dlg.setLayout(new BorderLayout(8, 8));

        DefaultListModel<String> lm = new DefaultListModel<>();
        Runnable refresh = () -> {
            lm.clear();
            for (FruitCatalogItem f : store.fruits) lm.addElement(f.name);
        };
        refresh.run();
        JList<String> list = new JList<>(lm);
        list.setFont(UiTheme.uiFont(Font.PLAIN, 13));
        dlg.add(new JScrollPane(list), BorderLayout.CENTER);

        JPanel addRow = new JPanel(new FlowLayout(FlowLayout.LEFT));
        JTextField siF = new JTextField(12);
        JTextField enF = new JTextField(12);
        JButton addB = UiTheme.primaryButton("+ Add");
        addB.addActionListener(e -> {
            if (siF.getText().trim().isEmpty() && enF.getText().trim().isEmpty()) return;
            store.addFruit(siF.getText(), enF.getText());
            siF.setText(""); enF.setText("");
            refresh.run();
        });
        JButton delB = UiTheme.secondaryButton("Delete");
        delB.addActionListener(e -> {
            int idx = list.getSelectedIndex();
            if (idx >= 0 && idx < store.fruits.size()) {
                store.deleteFruit(store.fruits.get(idx).id);
                refresh.run();
            }
        });
        addRow.add(new JLabel("Si:")); addRow.add(siF);
        addRow.add(new JLabel("En:")); addRow.add(enF);
        addRow.add(addB); addRow.add(delB);
        dlg.add(addRow, BorderLayout.SOUTH);
        dlg.setVisible(true);
    }

    private static String formatStock(double kg, int boxes) {
        List<String> parts = new ArrayList<>();
        if (kg > 0.001) parts.add(String.format("%.1f Kg", kg));
        if (boxes > 0) parts.add(boxes + " Boxes");
        return parts.isEmpty() ? "0" : String.join(" + ", parts);
    }
}
