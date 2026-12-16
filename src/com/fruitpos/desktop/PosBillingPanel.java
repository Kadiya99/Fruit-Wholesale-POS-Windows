package com.fruitpos.desktop;

import com.fruitpos.desktop.Models.*;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.List;

/**
 * Modern POS Billing Panel:
 * - Inline Labor Payment (with History button) & Settle Credit buttons (Full Access)
 * - Fast KG & Boxes entry (Enter key on Price adds directly to cart)
 * - Live Customer Search filter
 * - Additional Charges (Full Access), Discount (all tiers), live Grand Total summary banner
 */
public final class PosBillingPanel extends JPanel {
    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final DataStore store;
    private final List<SaleItem> cart = new ArrayList<>();

    private String selectedVendorSource = null;
    private FruitBatch selectedBatch = null;
    private JPanel vendorTilesPanel;
    private JPanel fruitTilesPanel;
    private JLabel selectedBatchInfoLbl;
    private JComboBox<String> priceBasisCombo;
    private JTextField boxesField, weightField, priceField;
    private JLabel liveLineLabel, cartSubtotalLabel, grandTotalLabel, breakdownLabel, balanceLabel, creditWarningLabel;
    private DefaultTableModel cartModel;
    private JTable cartTable;
    private JTextField laborField, transportField, discountField, customerFilterField, paidField, chequeNoField, notesField;
    private JComboBox<String> paymentModeCombo;
    private JCheckBox chequeCheck, includePrevBalCheck;
    private JLabel chequeNoLabel;
    private JComboBox<CustomerOption> customerCombo;
    private String tempCustomerName = "";

    private static final class CustomerOption {
        final Customer customer;
        final String label;
        CustomerOption(Customer c, String l) { this.customer = c; this.label = l; }
        @Override public String toString() { return label; }
    }

    public PosBillingPanel(DataStore store) {
        this.store = store;
        setLayout(new BorderLayout(12, 12));
        setBorder(new EmptyBorder(14, 18, 14, 18));
        rebuild();
    }

    public void rebuild() {
        removeAll();
        boolean dark = store.settings.darkMode;
        Strings s = store.strings();
        setBackground(UiTheme.bg(dark));

        // Top inline quick actions (Non-Stock Bill + Pro Labor Payment & Settle Credit)
        JPanel topBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        topBar.setOpaque(false);
        JButton nonStockBtn = UiTheme.secondaryButton("+ " + s.t("තොග රහිත බිල", "Non-Stock Bill"), dark);
        nonStockBtn.addActionListener(e -> new NonStockBillDialog(SwingUtilities.getWindowAncestor(this), store).setVisible(true));
        topBar.add(nonStockBtn);
        if (store.isFullAccess()) {
            JButton laborBtn = UiTheme.accentButton("+ " + s.laborPayment(), UiTheme.ACCENT_INDIGO);
            laborBtn.addActionListener(e -> openLaborPaymentDialog());
            JButton settleBtn = UiTheme.accentButton(s.settleCredit(), UiTheme.ACCENT_TEAL);
            settleBtn.addActionListener(e -> openSettleCreditDialog());
            topBar.add(laborBtn);
            topBar.add(settleBtn);
        }
        add(topBar, BorderLayout.NORTH);

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT);
        split.setResizeWeight(0.58);
        split.setDividerSize(10);
        UiTheme.styleSplitPane(split, dark);

        // LEFT: Batch Entry + Cart
        JPanel left = new JPanel(new BorderLayout(12, 12));
        left.setOpaque(false);

        JPanel entryCard = UiTheme.cardPanel(dark);
        entryCard.setLayout(new GridBagLayout());
        GridBagConstraints gc = new GridBagConstraints();
        gc.insets = new Insets(4, 5, 4, 5);
        gc.fill = GridBagConstraints.HORIZONTAL;
        gc.weightx = 1.0;

        vendorTilesPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 6));
        vendorTilesPanel.setOpaque(false);
        fruitTilesPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 6));
        fruitTilesPanel.setOpaque(false);
        selectedBatchInfoLbl = new JLabel("");
        selectedBatchInfoLbl.setFont(UiTheme.uiFont(Font.BOLD, 12));
        selectedBatchInfoLbl.setForeground(UiTheme.PRIMARY);

        priceBasisCombo = new JComboBox<>(new String[]{"Per Box", "Per KG"});
        UiTheme.styleCombo(priceBasisCombo, dark);
        boxesField = new JTextField(); UiTheme.styleField(boxesField, dark);
        weightField = new JTextField(); UiTheme.styleField(weightField, dark);
        priceField = new JTextField(); UiTheme.styleField(priceField, dark);
        priceField.addActionListener(e -> addItemToCart());

        liveLineLabel = new JLabel(s.t("එකතුව", "Line Total") + ": Rs. 0.00");
        liveLineLabel.setFont(UiTheme.uiFont(Font.BOLD, 15));
        liveLineLabel.setForeground(UiTheme.PRIMARY);

        DocumentListener liveCalc = simpleDocListener(this::updateLiveTotals);
        boxesField.getDocument().addDocumentListener(liveCalc);
        weightField.getDocument().addDocumentListener(liveCalc);
        priceField.getDocument().addDocumentListener(liveCalc);
        priceBasisCombo.addActionListener(e -> updateLiveTotals());

        int r = 0;
        gc.gridx = 0; gc.gridy = r; gc.gridwidth = 4;
        JLabel selLbl = new JLabel("1. " + s.t("වෙන්ඩර් තෝරන්න", "Select Vendor") + "  →  2. " + s.t("පළතුරු වර්ගය තෝරන්න", "Select Fruit Type"));
        selLbl.setFont(UiTheme.uiFont(Font.BOLD, 14));
        selLbl.setForeground(UiTheme.text(dark));
        entryCard.add(selLbl, gc);

        r++; gc.gridy = r;
        entryCard.add(vendorTilesPanel, gc);

        r++; gc.gridy = r;
        entryCard.add(fruitTilesPanel, gc);

        r++; gc.gridy = r;
        entryCard.add(selectedBatchInfoLbl, gc);

        refreshBatchTiles(dark);

        r++; gc.gridwidth = 1;
        gc.gridx = 0; gc.gridy = r; entryCard.add(lbl("Price By", dark), gc);
        gc.gridx = 1; entryCard.add(lbl("Boxes", dark), gc);
        gc.gridx = 2; entryCard.add(lbl("Weight (Kg)", dark), gc);
        gc.gridx = 3; entryCard.add(lbl("Unit Price (Rs.) [Enter]", dark), gc);

        r++;
        gc.gridx = 0; gc.gridy = r; entryCard.add(priceBasisCombo, gc);
        gc.gridx = 1; entryCard.add(boxesField, gc);
        gc.gridx = 2; entryCard.add(weightField, gc);
        gc.gridx = 3; entryCard.add(priceField, gc);

        r++;
        gc.gridx = 0; gc.gridy = r; gc.gridwidth = 2;
        entryCard.add(liveLineLabel, gc);
        gc.gridx = 2; gc.gridwidth = 2;
        JButton addCartBtn = UiTheme.primaryButton("+ " + s.t("බිලට එක් කරන්න", "Add to Bill"));
        addCartBtn.addActionListener(e -> addItemToCart());
        entryCard.add(addCartBtn, gc);

        left.add(entryCard, BorderLayout.NORTH);

        // Cart Table
        JPanel cartCard = UiTheme.cardPanel(dark);
        cartCard.setLayout(new BorderLayout(8, 8));
        JPanel cartHeader = new JPanel(new BorderLayout());
        cartHeader.setOpaque(false);
        JLabel cartTitle = new JLabel(s.t("බිල් අයිතම", "Bill Cart"));
        cartTitle.setFont(UiTheme.uiFont(Font.BOLD, 15));
        cartTitle.setForeground(UiTheme.text(dark));
        cartSubtotalLabel = new JLabel("Rs. 0.00");
        cartSubtotalLabel.setFont(UiTheme.uiFont(Font.BOLD, 16));
        cartSubtotalLabel.setForeground(UiTheme.PRIMARY);
        cartHeader.add(cartTitle, BorderLayout.WEST);
        cartHeader.add(cartSubtotalLabel, BorderLayout.EAST);
        cartCard.add(cartHeader, BorderLayout.NORTH);

        cartModel = new DefaultTableModel(new String[]{"Fruit", "Batch", "Qty", "Rate", "Total (Rs.)"}, 0) {
            @Override public boolean isCellEditable(int row, int col) { return false; }
        };
        cartTable = new JTable(cartModel);
        UiTheme.styleTable(cartTable, dark, 3, 4);
        cartCard.add(UiTheme.styledScroll(cartTable, dark), BorderLayout.CENTER);

        JButton clearCartBtn = UiTheme.secondaryButton("Clear Cart", dark);
        clearCartBtn.addActionListener(e -> { cart.clear(); refreshCartTable(); });
        JButton removeBtn = UiTheme.dangerButton(s.t("ඉවත් කරන්න", "Remove Selected"));
        removeBtn.addActionListener(e -> {
            int row = cartTable.getSelectedRow();
            if (row >= 0 && row < cart.size()) {
                cart.remove(row);
                refreshCartTable();
            }
        });
        JPanel cartFoot = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 2));
        cartFoot.setOpaque(false);
        cartFoot.add(clearCartBtn);
        cartFoot.add(removeBtn);
        cartCard.add(cartFoot, BorderLayout.SOUTH);

        left.add(cartCard, BorderLayout.CENTER);

        // RIGHT: Charges, Discount, Customer Search, Payment & Submit
        JPanel rightCard = UiTheme.cardPanel(dark);
        rightCard.setLayout(new GridBagLayout());
        GridBagConstraints rc = new GridBagConstraints();
        rc.insets = new Insets(4, 5, 4, 5);
        rc.fill = GridBagConstraints.HORIZONTAL;
        rc.weightx = 1.0;

        laborField = new JTextField(); UiTheme.styleField(laborField, dark);
        transportField = new JTextField(); UiTheme.styleField(transportField, dark);
        discountField = new JTextField(); UiTheme.styleField(discountField, dark);
        customerFilterField = new JTextField(); UiTheme.styleField(customerFilterField, dark);
        paidField = new JTextField(); UiTheme.styleField(paidField, dark);
        chequeNoField = new JTextField(); UiTheme.styleField(chequeNoField, dark);
        notesField = new JTextField(); UiTheme.styleField(notesField, dark);
        chequeCheck = new JCheckBox(s.t("චෙක්පත් ගෙවීම (බිල්පත් 2ක්: පාරිභෝගික + ආයතන අත්සන)", "Cheque Payment (2 Bills: Customer + Shop Signature)"));
        chequeCheck.setOpaque(false);
        chequeCheck.setFont(UiTheme.uiFont(Font.BOLD, 12));
        chequeCheck.setForeground(UiTheme.text(dark));
        chequeCheck.setVisible(false);
        chequeNoLabel = lbl(s.t("චෙක්පත් අංකය / බැංකුව (විකල්ප)", "Cheque No / Bank (Optional)"), dark);
        chequeNoLabel.setVisible(false);
        chequeNoField.setVisible(false);
        chequeCheck.addActionListener(e -> {
            boolean showNo = chequeCheck.isVisible() && chequeCheck.isSelected();
            chequeNoLabel.setVisible(showNo);
            chequeNoField.setVisible(showNo);
            rightCard.revalidate();
            rightCard.repaint();
        });

        includePrevBalCheck = new JCheckBox(s.t("පැරණි ණය ශේෂය බිලට එක් කරන්න (විකල්ප)", "Include Previous Credit Balance on Bill (Optional)"));
        includePrevBalCheck.setOpaque(false);
        includePrevBalCheck.setFont(UiTheme.uiFont(Font.BOLD, 12));
        includePrevBalCheck.setForeground(UiTheme.ACCENT_AMBER);
        includePrevBalCheck.setVisible(false);
        includePrevBalCheck.addActionListener(e -> updateGrandTotals());

        paymentModeCombo = new JComboBox<>(new String[]{
            "Cash",
            store.isFullAccess() ? "Bank" : "Bank (Pro)",
            "Credit",
            "Partial"
        });
        UiTheme.styleCombo(paymentModeCombo, dark);
        customerCombo = new JComboBox<>();
        UiTheme.styleCombo(customerCombo, dark);
        refreshCustomerCombo("");

        DocumentListener payCalc = simpleDocListener(this::updateGrandTotals);
        laborField.getDocument().addDocumentListener(payCalc);
        transportField.getDocument().addDocumentListener(payCalc);
        discountField.getDocument().addDocumentListener(payCalc);
        paidField.getDocument().addDocumentListener(payCalc);
        customerFilterField.getDocument().addDocumentListener(simpleDocListener(
                () -> refreshCustomerCombo(customerFilterField.getText())));
        paymentModeCombo.addActionListener(e -> {
            String sel = String.valueOf(paymentModeCombo.getSelectedItem());
            if (sel.startsWith("Bank") && !store.isFullAccess()) {
                paymentModeCombo.setSelectedIndex(0);
                UiTheme.showFullAccessRequired(this, store, "Bank Payment & Bank Details", this::rebuild);
                return;
            }
            paidField.setEnabled("Partial".equals(sel));
            boolean isCredit = "Credit".equals(sel);
            chequeCheck.setVisible(isCredit);
            if (!isCredit) {
                chequeCheck.setSelected(false);
                chequeNoField.setText("");
            }
            boolean showNo = isCredit && chequeCheck.isSelected();
            chequeNoLabel.setVisible(showNo);
            chequeNoField.setVisible(showNo);
            rightCard.revalidate();
            rightCard.repaint();
            updateGrandTotals();
        });
        customerCombo.addActionListener(e -> updateGrandTotals());
        paidField.setEnabled(false);

        int rr = 0;
        if (store.isFullAccess()) {
            rc.gridx = 0; rc.gridy = rr; rc.gridwidth = 2;
            JLabel addLbl = new JLabel(s.t("අමතර ගාස්තු (විකල්ප)", "Additional Charges (Optional)"));
            addLbl.setFont(UiTheme.uiFont(Font.BOLD, 14));
            addLbl.setForeground(UiTheme.text(dark));
            rightCard.add(addLbl, rc);

            rr++; rc.gridwidth = 1;
            rc.gridx = 0; rc.gridy = rr; rightCard.add(lbl(s.laborFee() + " (Rs.)", dark), rc);
            rc.gridx = 1; rightCard.add(lbl(s.transportFee() + " (Rs.)", dark), rc);

            rr++;
            rc.gridx = 0; rc.gridy = rr; rightCard.add(laborField, rc);
            rc.gridx = 1; rightCard.add(transportField, rc);
            rr++;
        }

        rc.gridx = 0; rc.gridy = rr; rc.gridwidth = 2;
        rightCard.add(lbl(s.discount() + " (Rs.)", dark), rc);
        rr++; rc.gridy = rr;
        rightCard.add(discountField, rc);

        // Grand Total Summary Banner
        rr++; rc.gridy = rr;
        JPanel summaryBox = new UiTheme.RoundedCard(
                dark ? new Color(0x13, 0x33, 0x22) : UiTheme.PRIMARY_SOFT,
                UiTheme.PRIMARY, null, 12, new EmptyBorder(10, 14, 10, 14));
        summaryBox.setLayout(new BoxLayout(summaryBox, BoxLayout.Y_AXIS));
        breakdownLabel = new JLabel("Subtotal: Rs. 0.00");
        breakdownLabel.setFont(UiTheme.uiFont(Font.PLAIN, 12));
        breakdownLabel.setForeground(UiTheme.muted(dark));
        grandTotalLabel = new JLabel(s.t("මුළු එකතුව", "Grand Total") + ": Rs. 0.00");
        grandTotalLabel.setFont(UiTheme.uiFont(Font.BOLD, 20));
        grandTotalLabel.setForeground(dark ? new Color(0x86, 0xEF, 0xAC) : UiTheme.PRIMARY);
        summaryBox.add(breakdownLabel);
        summaryBox.add(Box.createVerticalStrut(2));
        summaryBox.add(grandTotalLabel);
        rightCard.add(summaryBox, rc);

        rr++; rc.gridy = rr;
        rightCard.add(lbl(s.t("ගෙවීම් ක්‍රමය", "Payment Mode"), dark), rc);
        rr++; rc.gridy = rr;
        rightCard.add(paymentModeCombo, rc);
        rr++; rc.gridy = rr;
        rightCard.add(chequeCheck, rc);
        rr++; rc.gridy = rr;
        rightCard.add(chequeNoLabel, rc);
        rr++; rc.gridy = rr;
        rightCard.add(chequeNoField, rc);

        rr++; rc.gridy = rr;
        rightCard.add(lbl(s.t("ගැනුම්කරු සොයන්න", "Search & Select Customer"), dark), rc);
        rr++; rc.gridy = rr;
        JPanel custSearchRow = new JPanel(new BorderLayout(6, 0));
        custSearchRow.setOpaque(false);
        custSearchRow.add(customerFilterField, BorderLayout.CENTER);
        JButton quickAddCustBtn = UiTheme.secondaryButton("+ " + s.t("නව ගැනුම්කරු", "Add New"), dark);
        quickAddCustBtn.addActionListener(e -> openQuickAddCustomerDialog(dark));
        custSearchRow.add(quickAddCustBtn, BorderLayout.EAST);
        rightCard.add(custSearchRow, rc);
        rr++; rc.gridy = rr;
        rightCard.add(customerCombo, rc);
        rr++; rc.gridy = rr;
        rightCard.add(includePrevBalCheck, rc);

        rr++; rc.gridy = rr;
        rightCard.add(lbl(s.t("ගෙවූ මුදල (Partial)", "Paid Amount (Partial)"), dark), rc);
        rr++; rc.gridy = rr;
        rightCard.add(paidField, rc);

        rr++; rc.gridy = rr;
        balanceLabel = new JLabel("Balance Due: Rs. 0.00");
        balanceLabel.setFont(UiTheme.uiFont(Font.BOLD, 14));
        balanceLabel.setForeground(UiTheme.ACCENT_AMBER);
        rightCard.add(balanceLabel, rc);

        rr++; rc.gridy = rr;
        creditWarningLabel = new JLabel("");
        creditWarningLabel.setFont(UiTheme.uiFont(Font.BOLD, 12));
        creditWarningLabel.setForeground(UiTheme.ACCENT_RED);
        rightCard.add(creditWarningLabel, rc);

        rr++; rc.gridy = rr;
        rightCard.add(lbl(s.t("සටහන්", "Notes"), dark), rc);
        rr++; rc.gridy = rr;
        rightCard.add(notesField, rc);

        rr++; rc.gridy = rr; rc.gridwidth = 1;
        JButton savePreviewBtn = UiTheme.secondaryButton(s.t("සුරැක බලන්න", "Save & Preview"), dark);
        savePreviewBtn.addActionListener(e -> submitSale(false));
        JButton savePrintBtn = UiTheme.primaryButton(s.t("සුරැක මුද්‍රණය", "Save & Print"));
        savePrintBtn.addActionListener(e -> submitSale(true));
        rc.gridx = 0; rightCard.add(savePreviewBtn, rc);
        rc.gridx = 1; rightCard.add(savePrintBtn, rc);

        rr++; rc.gridx = 0; rc.gridy = rr; rc.gridwidth = 2; rc.weighty = 1.0;
        rightCard.add(Box.createGlue(), rc);

        split.setLeftComponent(left);
        split.setRightComponent(UiTheme.styledScroll(rightCard, dark));
        add(split, BorderLayout.CENTER);

        refreshCartTable();
        revalidate();
        repaint();
    }

    private void refreshBatchTiles(boolean dark) {
        vendorTilesPanel.removeAll();
        fruitTilesPanel.removeAll();
        Strings s = store.strings();
        List<FruitBatch> avail = store.getAvailableBatches();
        if (avail.isEmpty()) {
            selectedVendorSource = null;
            selectedBatch = null;
            JLabel emptyLbl = new JLabel(s.t("සක්‍රීය තොග නොමැත. පළමුව වෙන්ඩර් කොටසින් තොග එක් කරන්න.",
                    "No available batches. Add Stock In from Vendors first."));
            emptyLbl.setForeground(UiTheme.muted(dark));
            vendorTilesPanel.add(emptyLbl);
            selectedBatchInfoLbl.setText("");
            boxesField.setEnabled(false);
            priceBasisCombo.setEnabled(false);
            vendorTilesPanel.revalidate();
            vendorTilesPanel.repaint();
            fruitTilesPanel.revalidate();
            fruitTilesPanel.repaint();
            return;
        }

        Map<String, List<FruitBatch>> groups = new LinkedHashMap<>();
        for (FruitBatch b : avail) {
            groups.computeIfAbsent(b.sourceDisplayName(), k -> new ArrayList<>()).add(b);
        }
        if (selectedBatch != null) {
            FruitBatch refreshed = null;
            for (FruitBatch b : avail) {
                if (b.id == selectedBatch.id) { refreshed = b; break; }
            }
            selectedBatch = refreshed;
        }
        if (selectedVendorSource != null && !groups.containsKey(selectedVendorSource)) {
            selectedVendorSource = null;
        }
        if (selectedVendorSource == null && selectedBatch != null) {
            selectedVendorSource = selectedBatch.sourceDisplayName();
        }

        for (Map.Entry<String, List<FruitBatch>> entry : groups.entrySet()) {
            String vendorKey = entry.getKey();
            List<FruitBatch> vBatches = entry.getValue();
            boolean isSel = vendorKey.equals(selectedVendorSource);
            String subtitle = vBatches.size() == 1
                    ? Models.resolveFruitForLang(vBatches.get(0).fruitName, store.settings.language)
                    : (vBatches.size() + " " + s.t("තොග", "types"));
            JButton tile = isSel
                    ? UiTheme.primaryButton(vendorKey + " (" + subtitle + ")")
                    : UiTheme.secondaryButton(vendorKey + " (" + subtitle + ")", dark);
            tile.addActionListener(e -> {
                selectedVendorSource = vendorKey;
                boxesField.setText("");
                weightField.setText("");
                priceField.setText("");
                // Auto-select automatically if vendor only has 1 stock type!
                selectedBatch = vBatches.size() == 1 ? vBatches.get(0) : null;
                refreshBatchTiles(dark);
            });
            vendorTilesPanel.add(tile);
        }

        if (selectedVendorSource != null && groups.containsKey(selectedVendorSource)) {
            List<FruitBatch> vBatches = groups.get(selectedVendorSource);
            if (vBatches.size() == 1 && (selectedBatch == null || selectedBatch.id != vBatches.get(0).id)) {
                selectedBatch = vBatches.get(0);
            }
            for (FruitBatch b : vBatches) {
                String fruit = Models.resolveFruitForLang(b.fruitName, store.settings.language);
                String rem = b.isBoxes() ? (b.remainingCrates + " Bx") : String.format("%.1f Kg", b.remainingWeightKg);
                boolean isSel = selectedBatch != null && selectedBatch.id == b.id;
                String label = (isSel ? "✓ " : "") + fruit + " [" + b.batchCode + " • " + rem + "]";
                JButton fTile = isSel
                        ? UiTheme.accentButton(label, UiTheme.ACCENT_TEAL)
                        : UiTheme.secondaryButton(label, dark);
                fTile.addActionListener(e -> {
                    selectedBatch = b;
                    boxesField.setText("");
                    weightField.setText("");
                    priceField.setText("");
                    refreshBatchTiles(dark);
                });
                fruitTilesPanel.add(fTile);
            }
        }

        boolean isBoxes = selectedBatch != null && selectedBatch.isBoxes();
        boxesField.setEnabled(isBoxes);
        priceBasisCombo.setEnabled(isBoxes);
        if (selectedBatch != null) {
            String fName = Models.resolveFruitForLang(selectedBatch.fruitName, store.settings.language);
            String rem = selectedBatch.isBoxes()
                    ? (selectedBatch.remainingCrates + " Boxes")
                    : String.format("%.2f Kg", selectedBatch.remainingWeightKg);
            selectedBatchInfoLbl.setText("Selected: " + fName + " • " + selectedBatch.batchCode
                    + " (" + selectedBatch.sourceDisplayName() + ") — Remaining: " + rem);
        } else if (selectedVendorSource != null) {
            selectedBatchInfoLbl.setText(s.t("ඉහත පළතුරු වර්ගය තෝරන්න", "Tap a Fruit Type tile above to bill"));
        } else {
            selectedBatchInfoLbl.setText(s.t("පළමුව ඉහත වෙන්ඩර් තෝරන්න", "Tap a Vendor tile above to begin"));
        }
        updateLiveTotals();
        vendorTilesPanel.revalidate();
        vendorTilesPanel.repaint();
        fruitTilesPanel.revalidate();
        fruitTilesPanel.repaint();
    }

    private void openQuickAddCustomerDialog(boolean dark) {
        Strings s = store.strings();
        JComboBox<String> modeCb = new JComboBox<>(new String[]{
                s.t("තාවකාලික ගැනුම්කරු (මෙම බිලට පමණි)", "Temporary Customer (This Bill Only)"),
                s.t("ස්ථිර ගැනුම්කරු (ලැයිස්තුවට සුරකින්න)", "Permanent Customer (Save to Customers)")
        });
        UiTheme.styleCombo(modeCb, dark);
        JTextField nameF = new JTextField();
        JTextField phoneF = new JTextField();
        JTextField shopF = new JTextField();
        JTextField limitF = new JTextField("0");
        shopF.setEnabled(false);
        limitF.setEnabled(false);
        modeCb.addActionListener(e -> {
            boolean perm = modeCb.getSelectedIndex() == 1;
            shopF.setEnabled(perm);
            limitF.setEnabled(perm);
        });

        JPanel form = new JPanel(new GridLayout(10, 1, 4, 5));
        form.add(new JLabel("Customer Type:")); form.add(modeCb);
        form.add(new JLabel("Customer Name:")); form.add(nameF);
        form.add(new JLabel("Phone (Optional):")); form.add(phoneF);
        form.add(new JLabel("Shop Name (Permanent only):")); form.add(shopF);
        form.add(new JLabel("Credit Limit Rs. (Permanent only):")); form.add(limitF);

        if (UiTheme.showThemedFormDialog(this, s.t("නව ගැනුම්කරුවෙක් එක් කරන්න", "Add New Customer"),
                form, dark, s.save(), s.cancel())) {
            String nm = nameF.getText().trim();
            if (nm.isEmpty()) {
                JOptionPane.showMessageDialog(this, "Please enter customer name.");
                return;
            }
            if (modeCb.getSelectedIndex() == 1) {
                double lim = parseDouble(limitF.getText());
                Customer created = store.addCustomer(nm, phoneF.getText().trim(), shopF.getText().trim(), lim);
                tempCustomerName = "";
                customerFilterField.setText("");
                refreshCustomerCombo("");
                for (int i = 0; i < customerCombo.getItemCount(); i++) {
                    CustomerOption opt = customerCombo.getItemAt(i);
                    if (opt != null && opt.customer != null && opt.customer.id == created.id) {
                        customerCombo.setSelectedIndex(i);
                        break;
                    }
                }
            } else {
                String ph = phoneF.getText().trim();
                tempCustomerName = ph.isEmpty() ? nm : (nm + " (" + ph + ")");
                customerFilterField.setText("");
                refreshCustomerCombo("");
                customerCombo.setSelectedIndex(0);
            }
            updateGrandTotals();
        }
    }

    private void refreshCustomerCombo(String filter) {
        String q = filter == null ? "" : filter.trim().toLowerCase();
        customerCombo.removeAllItems();
        if (q.isEmpty()) {
            if (!tempCustomerName.isEmpty()) {
                customerCombo.addItem(new CustomerOption(null, "[TEMP] " + tempCustomerName));
            }
            customerCombo.addItem(new CustomerOption(null, store.strings().t("සාමාන්‍ය ගැනුම්කරු", "Walk-in Customer")));
        }
        for (Customer c : store.customers) {
            if (q.isEmpty()
                    || c.name.toLowerCase().contains(q)
                    || c.shopName.toLowerCase().contains(q)
                    || c.phone.toLowerCase().contains(q)) {
                customerCombo.addItem(new CustomerOption(c, c.displayLabel() + " — Bal: Rs. " + UiTheme.money(c.outstandingBalance)));
            }
        }
    }

    private void updateLiveTotals() {
        if (selectedBatch == null) {
            liveLineLabel.setText("Line Total: Rs. 0.00");
            return;
        }
        double price = parseDouble(priceField.getText());
        double line;
        if (selectedBatch.isBoxes()) {
            boolean byBox = priceBasisCombo.getSelectedIndex() == 0;
            line = byBox ? (parseInt(boxesField.getText()) * price) : (parseDouble(weightField.getText()) * price);
        } else {
            line = parseDouble(weightField.getText()) * price;
        }
        liveLineLabel.setText("Line Total: Rs. " + UiTheme.money(line));
    }

    private void addItemToCart() {
        if (selectedBatch == null) {
            JOptionPane.showMessageDialog(this, "Please select a Vendor & Fruit Type tile first.");
            return;
        }
        FruitBatch b = selectedBatch;
        double price = parseDouble(priceField.getText());
        if (price <= 0) {
            JOptionPane.showMessageDialog(this, "Please enter a valid unit price.");
            return;
        }
        double rate = b.isPurchased() ? 0.0 : (store.settings.commissionPercent / 100.0);

        SaleItem item = new SaleItem();
        item.batchId = b.id;
        item.batchCode = b.batchCode;
        item.vendorId = b.vendorId;
        item.vendorName = b.sourceDisplayName();
        item.fruitName = b.fruitName;
        item.unitPrice = price;

        if (b.isBoxes()) {
            int boxes = parseInt(boxesField.getText());
            if (boxes <= 0) {
                JOptionPane.showMessageDialog(this, "Please enter a valid box count.");
                return;
            }
            int inCart = 0;
            for (SaleItem si : cart) if (si.batchId == b.id) inCart += si.crates;
            if (boxes > b.remainingCrates - inCart) {
                JOptionPane.showMessageDialog(this, "Insufficient stock (" + (b.remainingCrates - inCart) + " Boxes available).");
                return;
            }
            boolean byBox = priceBasisCombo.getSelectedIndex() == 0;
            double wt = parseDouble(weightField.getText());
            if (!byBox && wt <= 0) {
                JOptionPane.showMessageDialog(this, "Please enter Weight (Kg) when pricing per KG.");
                return;
            }
            item.crates = boxes;
            item.weightKg = wt;
            item.pricedByBox = byBox;
            item.lineTotal = DataStore.round2(byBox ? boxes * price : wt * price);
        } else {
            double wt = parseDouble(weightField.getText());
            if (wt <= 0) {
                JOptionPane.showMessageDialog(this, "Please enter a valid weight (Kg).");
                return;
            }
            double inCart = 0;
            for (SaleItem si : cart) if (si.batchId == b.id) inCart += si.weightKg;
            if (wt > b.remainingWeightKg - inCart + 0.001) {
                JOptionPane.showMessageDialog(this, "Insufficient stock (" + String.format("%.2f", b.remainingWeightKg - inCart) + " Kg available).");
                return;
            }
            item.weightKg = wt;
            item.crates = 0;
            item.pricedByBox = false;
            item.lineTotal = DataStore.round2(wt * price);
        }

        item.commissionAmount = b.isPurchased() ? 0.0 : DataStore.round2(item.lineTotal * rate);
        item.vendorAmount = b.isPurchased() ? 0.0 : DataStore.round2(item.lineTotal - item.commissionAmount);
        cart.add(item);
        boxesField.setText("");
        weightField.setText("");
        priceField.setText("");
        refreshCartTable();
    }

    private void refreshCartTable() {
        cartModel.setRowCount(0);
        double sub = 0;
        for (SaleItem it : cart) {
            sub += it.lineTotal;
            String fruit = Models.resolveFruitForLang(it.fruitName, store.settings.language);
            String qty = it.pricedByBox ? (it.crates + " Bx") : String.format("%.2f Kg", it.weightKg);
            cartModel.addRow(new Object[]{fruit, it.batchCode, qty, UiTheme.money(it.unitPrice), UiTheme.money(it.lineTotal)});
        }
        cartSubtotalLabel.setText("Rs. " + UiTheme.money(sub));
        updateGrandTotals();
    }

    private double computeGrandTotal() {
        double sub = 0;
        for (SaleItem it : cart) sub += it.lineTotal;
        double labor = store.isFullAccess() ? Math.max(0, parseDouble(laborField.getText())) : 0.0;
        double transport = store.isFullAccess() ? Math.max(0, parseDouble(transportField.getText())) : 0.0;
        double gross = sub + labor + transport;
        double disc = Math.max(0, Math.min(gross, parseDouble(discountField.getText())));
        return DataStore.round2(Math.max(0, gross - disc));
    }

    private void updateGrandTotals() {
        double sub = 0;
        for (SaleItem it : cart) sub += it.lineTotal;
        double labor = store.isFullAccess() ? Math.max(0, parseDouble(laborField.getText())) : 0.0;
        double transport = store.isFullAccess() ? Math.max(0, parseDouble(transportField.getText())) : 0.0;
        double disc = Math.max(0, Math.min(sub + labor + transport, parseDouble(discountField.getText())));
        double total = computeGrandTotal();

        StringBuilder bd = new StringBuilder("Items: Rs. " + UiTheme.money(sub));
        if (labor + transport > 0) bd.append("  + Charges: Rs. ").append(UiTheme.money(labor + transport));
        if (disc > 0) bd.append("  - Disc: Rs. ").append(UiTheme.money(disc));
        breakdownLabel.setText(bd.toString());
        grandTotalLabel.setText(store.strings().t("මුළු එකතුව", "Grand Total") + ": Rs. " + UiTheme.money(total));

        String mode = String.valueOf(paymentModeCombo.getSelectedItem());
        double bal = 0;
        if ("Credit".equals(mode)) bal = total;
        else if ("Partial".equals(mode)) bal = Math.max(0, total - parseDouble(paidField.getText()));
        balanceLabel.setText("Balance Due: Rs. " + UiTheme.money(bal));

        CustomerOption co = (CustomerOption) customerCombo.getSelectedItem();
        if (co != null && co.customer != null && co.customer.outstandingBalance > 0.001) {
            includePrevBalCheck.setVisible(true);
            includePrevBalCheck.setText(store.strings().t(
                    "පැරණි ණය බිලට එක් කරන්න (Rs. " + UiTheme.money(co.customer.outstandingBalance)
                            + " -> මුළු: Rs. " + UiTheme.money(co.customer.outstandingBalance + bal) + ")",
                    "Include Old Credit on Bill (Prev: Rs. " + UiTheme.money(co.customer.outstandingBalance)
                            + " -> Total: Rs. " + UiTheme.money(co.customer.outstandingBalance + bal) + ")"));
        } else {
            includePrevBalCheck.setVisible(false);
            includePrevBalCheck.setSelected(false);
        }
        if (co != null && co.customer != null && co.customer.creditLimit > 0
                && (co.customer.outstandingBalance + bal) > co.customer.creditLimit) {
            creditWarningLabel.setText("Warning: Credit limit (Rs. " + UiTheme.money(co.customer.creditLimit) + ") exceeded!");
        } else {
            creditWarningLabel.setText("");
        }
    }

    private void submitSale(boolean printDirectly) {
        if (cart.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Add at least one item to the bill.");
            return;
        }
        String modeUi = String.valueOf(paymentModeCombo.getSelectedItem());
        String modeDb;
        if (modeUi.startsWith("Bank")) {
            if (!store.isFullAccess()) {
                UiTheme.showFullAccessRequired(this, store, "Bank Payment & Bank Details", this::rebuild);
                return;
            }
            modeDb = "bank";
        } else if ("Credit".equals(modeUi)) {
            modeDb = "credit";
        } else if ("Partial".equals(modeUi)) {
            modeDb = "partial";
        } else {
            modeDb = "cash";
        }
        CustomerOption co = (CustomerOption) customerCombo.getSelectedItem();
        Customer cust = co != null ? co.customer : null;
        if (("credit".equals(modeDb) || "partial".equals(modeDb)) && cust == null) {
            JOptionPane.showMessageDialog(this, "Please select a customer for Credit or Partial payment.");
            return;
        }
        double total = computeGrandTotal();
        double paid = total;
        if ("credit".equals(modeDb)) paid = 0;
        else if ("partial".equals(modeDb)) {
            paid = parseDouble(paidField.getText());
            if (paid < 0 || paid >= total) {
                JOptionPane.showMessageDialog(this, "Enter a valid paid amount less than the grand total.");
                return;
            }
        }
        try {
            boolean isCheque = "credit".equals(modeDb) && chequeCheck.isSelected();
            boolean incPrev = cust != null && includePrevBalCheck.isSelected();
            String effectiveWalkIn = (cust == null && co != null && co.label.startsWith("[TEMP] ") && !tempCustomerName.isEmpty())
                    ? tempCustomerName
                    : store.strings().t("සාමාන්‍ය ගැනුම්කරු", "Walk-in Customer");
            Sale saved = store.completeSale(
                    cust,
                    effectiveWalkIn,
                    modeDb,
                    new ArrayList<>(cart),
                    paid,
                    isCheque,
                    chequeNoField.getText(),
                    incPrev,
                    store.isFullAccess() ? parseDouble(laborField.getText()) : 0.0,
                    store.isFullAccess() ? parseDouble(transportField.getText()) : 0.0,
                    parseDouble(discountField.getText()),
                    notesField.getText()
            );
            BufferedImage customerCopy = ReceiptPrinter.renderSaleReceipt(saved, store.settings, store.strings(), false);
            BufferedImage shopCopy = saved.isCheque
                    ? ReceiptPrinter.renderSaleReceipt(saved, store.settings, store.strings(), true)
                    : null;
            if (printDirectly) {
                try {
                    ReceiptPrinter.printUsingSettings(customerCopy, store.settings);
                    if (shopCopy != null) {
                        Thread.sleep(600);
                        ReceiptPrinter.printUsingSettings(shopCopy, store.settings);
                        JOptionPane.showMessageDialog(this, "Saved & printed 2 Cheque copies: Customer + Shop (" + saved.invoiceNo + ")");
                    } else {
                        JOptionPane.showMessageDialog(this, "Saved & printed (" + saved.invoiceNo + ")");
                    }
                } catch (Exception pex) {
                    JOptionPane.showMessageDialog(this, "Bill saved (" + saved.invoiceNo + "), printer error: " + pex.getMessage());
                    ReceiptPrinter.showPreviewDialog(this, store, customerCopy,
                            shopCopy != null ? (saved.invoiceNo + " — Customer Copy") : saved.invoiceNo);
                    if (shopCopy != null) {
                        ReceiptPrinter.showPreviewDialog(this, store, shopCopy, saved.invoiceNo + " — Shop Copy (Signature)");
                    }
                }
            } else {
                ReceiptPrinter.showPreviewDialog(this, store, customerCopy,
                        shopCopy != null ? (saved.invoiceNo + " — Customer Copy") : saved.invoiceNo);
                if (shopCopy != null) {
                    ReceiptPrinter.showPreviewDialog(this, store, shopCopy, saved.invoiceNo + " — Shop Copy (Signature)");
                }
            }
            cart.clear();
            laborField.setText("");
            transportField.setText("");
            discountField.setText("");
            customerFilterField.setText("");
            tempCustomerName = "";
            paidField.setText("");
            chequeCheck.setSelected(false);
            chequeNoField.setText("");
            includePrevBalCheck.setSelected(false);
            notesField.setText("");
            paymentModeCombo.setSelectedIndex(0);
            refreshBatchTiles(store.settings.darkMode);
            refreshCustomerCombo("");
            refreshCartTable();
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void openLaborPaymentDialog() {
        Strings s = store.strings();
        boolean dark = store.settings.darkMode;
        JDialog dlg = new JDialog(SwingUtilities.getWindowAncestor(this), s.laborPayment(), Dialog.ModalityType.APPLICATION_MODAL);
        dlg.setSize(460, 340);
        dlg.setLocationRelativeTo(this);
        JPanel root = new JPanel(new BorderLayout(8, 10));
        root.setBackground(UiTheme.bg(dark));
        root.setBorder(new EmptyBorder(14, 16, 14, 16));

        JPanel top = new JPanel(new BorderLayout());
        top.setOpaque(false);
        top.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 2, 0, UiTheme.PRIMARY),
                new EmptyBorder(0, 0, 8, 0)));
        JLabel hdr = new JLabel(s.laborPayment());
        hdr.setFont(UiTheme.uiFont(Font.BOLD, 16));
        hdr.setForeground(UiTheme.text(dark));
        JButton histBtn = UiTheme.secondaryButton(s.history() + " (" + store.laborPayments.size() + ")", dark);
        histBtn.addActionListener(e -> { dlg.dispose(); openLaborHistoryDialog(); });
        top.add(hdr, BorderLayout.WEST);
        top.add(histBtn, BorderLayout.EAST);
        root.add(top, BorderLayout.NORTH);

        JPanel form = new JPanel(new GridLayout(6, 1, 4, 6));
        form.setOpaque(false);
        JTextField workerF = new JTextField(); UiTheme.styleField(workerF, dark);
        JTextField amtF = new JTextField(); UiTheme.styleField(amtF, dark);
        JTextField notesF = new JTextField(); UiTheme.styleField(notesF, dark);
        form.add(lbl("Description / Payee", dark)); form.add(workerF);
        form.add(lbl("Amount (Rs.)", dark)); form.add(amtF);
        form.add(lbl("Notes", dark)); form.add(notesF);
        JPanel card = UiTheme.cardPanel(dark);
        card.setLayout(new BorderLayout());
        card.add(form, BorderLayout.CENTER);
        root.add(card, BorderLayout.CENTER);

        JPanel btns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        btns.setOpaque(false);
        JButton cancel = UiTheme.secondaryButton(s.cancel(), dark);
        cancel.addActionListener(e -> dlg.dispose());
        JButton save = UiTheme.primaryButton(s.save());
        save.addActionListener(e -> {
            double amt = parseDouble(amtF.getText());
            if (workerF.getText().trim().isEmpty() || amt <= 0) return;
            LaborPayment lp = store.recordLaborPayment(workerF.getText().trim(), amt, notesF.getText().trim());
            dlg.dispose();
            ReceiptPrinter.showPreviewDialog(this, store,
                    ReceiptPrinter.renderLaborReceipt(lp, store.settings, s), lp.voucherNo);
        });
        btns.add(cancel);
        btns.add(save);
        root.add(btns, BorderLayout.SOUTH);
        dlg.setContentPane(root);
        dlg.setVisible(true);
    }

    private void openLaborHistoryDialog() {
        Strings s = store.strings();
        boolean dark = store.settings.darkMode;
        JDialog dlg = new JDialog(SwingUtilities.getWindowAncestor(this), s.laborHistory(), Dialog.ModalityType.APPLICATION_MODAL);
        dlg.setSize(680, 480);
        dlg.setLocationRelativeTo(this);
        JPanel root = new JPanel(new BorderLayout(8, 10));
        root.setBackground(UiTheme.bg(dark));
        root.setBorder(new EmptyBorder(14, 16, 14, 16));

        DefaultTableModel tm = new DefaultTableModel(new String[]{"Voucher", "Description / Payee", "Date / Time", "Amount (Rs.)", "Notes"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        List<LaborPayment> shown = new ArrayList<>();
        JLabel summaryLbl = new JLabel("");
        summaryLbl.setFont(UiTheme.uiFont(Font.BOLD, 14));
        summaryLbl.setForeground(UiTheme.PRIMARY);

        JRadioButton todayRb = new JRadioButton(s.t("අද ගෙවීම් (Today's Payments)", "Today's Payments"), true);
        JRadioButton allRb = new JRadioButton(s.t("සියලු ඉතිහාසය (All History)", "All History"), false);
        todayRb.setOpaque(false); allRb.setOpaque(false);
        todayRb.setForeground(UiTheme.text(dark)); allRb.setForeground(UiTheme.text(dark));
        todayRb.setFont(UiTheme.uiFont(Font.BOLD, 13)); allRb.setFont(UiTheme.uiFont(Font.BOLD, 13));
        ButtonGroup bg = new ButtonGroup();
        bg.add(todayRb); bg.add(allRb);

        Runnable reloadRows = () -> {
            tm.setRowCount(0);
            shown.clear();
            java.time.LocalDate today = java.time.LocalDate.now();
            double sum = 0.0;
            for (LaborPayment lp : store.laborPayments) {
                if (todayRb.isSelected() && !Models.parseIso(lp.paidAt).toLocalDate().equals(today)) {
                    continue;
                }
                shown.add(lp);
                sum += lp.amount;
                tm.addRow(new Object[]{lp.voucherNo, lp.workerName, DT_FMT.format(Models.parseIso(lp.paidAt)), UiTheme.money(lp.amount), lp.notes});
            }
            summaryLbl.setText(shown.size() + " " + s.t("ගෙවීම්", "payments") + "  •  Rs. " + UiTheme.money(sum));
        };
        todayRb.addActionListener(e -> reloadRows.run());
        allRb.addActionListener(e -> reloadRows.run());
        reloadRows.run();

        JPanel topBar = new JPanel(new BorderLayout(8, 0));
        topBar.setOpaque(false);
        JPanel filterBtns = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        filterBtns.setOpaque(false);
        filterBtns.add(todayRb);
        filterBtns.add(allRb);
        topBar.add(filterBtns, BorderLayout.WEST);
        topBar.add(summaryLbl, BorderLayout.EAST);
        root.add(topBar, BorderLayout.NORTH);

        JTable table = new JTable(tm);
        UiTheme.styleTable(table, dark, 3);
        root.add(UiTheme.styledScroll(table, dark), BorderLayout.CENTER);

        JPanel foot = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        foot.setOpaque(false);
        JButton printBtn = UiTheme.primaryButton(s.print());
        printBtn.addActionListener(e -> {
            int row = table.getSelectedRow();
            if (row < 0 || row >= shown.size()) return;
            LaborPayment lp = shown.get(row);
            ReceiptPrinter.showPreviewDialog(dlg, store,
                    ReceiptPrinter.renderLaborReceipt(lp, store.settings, s), lp.voucherNo);
        });
        JButton close = UiTheme.secondaryButton(s.close(), dark);
        close.addActionListener(e -> dlg.dispose());
        foot.add(printBtn);
        foot.add(close);
        root.add(foot, BorderLayout.SOUTH);
        dlg.setContentPane(root);
        dlg.setVisible(true);
    }

    private void openSettleCreditDialog() {
        Strings s = store.strings();
        boolean dark = store.settings.darkMode;
        List<Customer> debtors = new ArrayList<>();
        for (Customer c : store.customers) if (c.outstandingBalance > 0.01) debtors.add(c);
        if (debtors.isEmpty()) {
            JOptionPane.showMessageDialog(this, "No customers with outstanding credit.");
            return;
        }
        JComboBox<CustomerOption> cb = new JComboBox<>();
        for (Customer c : debtors) {
            cb.addItem(new CustomerOption(c, c.displayLabel() + " — Due: Rs. " + UiTheme.money(c.outstandingBalance)));
        }
        JTextField amtF = new JTextField(String.format("%.2f", debtors.get(0).outstandingBalance));
        JTextField notesF = new JTextField();
        cb.addActionListener(e -> {
            CustomerOption opt = (CustomerOption) cb.getSelectedItem();
            if (opt != null && opt.customer != null) {
                amtF.setText(String.format("%.2f", opt.customer.outstandingBalance));
            }
        });

        JPanel form = new JPanel(new GridLayout(6, 1, 4, 6));
        form.add(new JLabel("Customer")); form.add(cb);
        form.add(new JLabel("Paid Amount (Rs.)")); form.add(amtF);
        form.add(new JLabel("Notes")); form.add(notesF);

        if (UiTheme.showThemedFormDialog(this, s.settleCredit(), form, dark, s.save(), s.cancel())) {
            CustomerOption opt = (CustomerOption) cb.getSelectedItem();
            double amt = parseDouble(amtF.getText());
            if (opt != null && opt.customer != null && amt > 0) {
                CreditPayment cp = store.recordCreditPayment(opt.customer, amt, notesF.getText().trim());
                ReceiptPrinter.showPreviewDialog(this, store,
                        ReceiptPrinter.renderCreditPaymentReceipt(cp, store.settings, s), cp.receiptNo);
            }
        }
    }

    private static JLabel lbl(String text, boolean dark) {
        JLabel l = new JLabel(text);
        l.setFont(UiTheme.uiFont(Font.BOLD, 12));
        l.setForeground(UiTheme.muted(dark));
        return l;
    }

    private static double parseDouble(String raw) {
        try { return Double.parseDouble(raw.trim()); } catch (Exception e) { return 0.0; }
    }

    private static int parseInt(String raw) {
        try { return Integer.parseInt(raw.trim()); } catch (Exception e) { return 0; }
    }

    private static DocumentListener simpleDocListener(Runnable r) {
        return new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { r.run(); }
            @Override public void removeUpdate(DocumentEvent e) { r.run(); }
            @Override public void changedUpdate(DocumentEvent e) { r.run(); }
        };
    }
}
