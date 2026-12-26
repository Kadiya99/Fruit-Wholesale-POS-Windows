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

        // Top inline quick actions (Mode Toggle + Other Payments / Non-Stock Bills / Settle Credit)
        JPanel topBar = new JPanel(new BorderLayout(8, 0));
        topBar.setOpaque(false);
        JPanel topLeft = new JPanel(new UiTheme.WrapLayout(FlowLayout.LEFT, 8, 4));
        topLeft.setOpaque(false);
        boolean simpleMode = store.settings.simplePosMode;
        JButton modeToggleBtn = simpleMode
                ? UiTheme.primaryButton(s.t("සරල බිල්පත් ක්‍රමය (Simple Mode)", "Simple Mode (Click for Classic)"))
                : UiTheme.secondaryButton(s.t("සරල බිල්පත් ක්‍රමය (Simple Mode)", "Switch to Simple Mode"), dark);
        modeToggleBtn.addActionListener(e -> {
            ShopSettings next = ShopSettings.fromMap(store.settings.toMap());
            next.simplePosMode = !store.settings.simplePosMode;
            store.updateSettings(next);
            rebuild();
        });
        topLeft.add(modeToggleBtn);

        JButton laborBtn = UiTheme.accentButton(
                (store.isFreeTier() ? "[Pro] " : "+ ") + s.laborPayment(), UiTheme.ACCENT_INDIGO);
        laborBtn.addActionListener(e -> {
            if (store.isFreeTier()) {
                UiTheme.showFullAccessRequired(this, store, s.laborPayment(), this::rebuild);
                return;
            }
            openLaborPaymentDialog();
        });
        JButton nonStockBtn = UiTheme.accentButton("+ " + s.t("තොග-රහිත බිල්පත්", "Non-Stock Bills"), UiTheme.ACCENT_TEAL);
        nonStockBtn.addActionListener(e -> new NonStockBillDialog(SwingUtilities.getWindowAncestor(this), store).setVisible(true));
        JButton settleCreditBtn = UiTheme.accentButton(s.settleCredit(), UiTheme.ACCENT_AMBER);
        settleCreditBtn.addActionListener(e -> openSettleCreditDialog());
        topLeft.add(laborBtn);
        topLeft.add(nonStockBtn);
        topLeft.add(settleCreditBtn);
        topBar.add(topLeft, BorderLayout.WEST);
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
        priceBasisCombo.setSelectedIndex(1); // Default to KG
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
        chequeCheck = new JCheckBox(
                store.isFullAccess()
                        ? s.t("චෙක්පත් ගෙවීම (බිල්පත් 2ක්: පාරිභෝගික + ආයතන අත්සන)", "Cheque Payment (2 Bills: Customer + Shop Signature)")
                        : s.t("චෙක්පත් ගෙවීම [Pro]", "Cheque Payment [Pro — Full Access Only]"));
        chequeCheck.setOpaque(false);
        chequeCheck.setFont(UiTheme.uiFont(Font.BOLD, 12));
        chequeCheck.setForeground(UiTheme.text(dark));
        chequeCheck.setVisible(false);
        chequeNoLabel = lbl(s.t("චෙක්පත් අංකය / බැංකුව (විකල්ප)", "Cheque No / Bank (Optional)"), dark);
        chequeNoLabel.setVisible(false);
        chequeNoField.setVisible(false);
        chequeCheck.addActionListener(e -> {
            if (!store.isFullAccess()) {
                chequeCheck.setSelected(false);
                UiTheme.showFullAccessRequired(this, store, "Cheque Payments", this::rebuild);
                return;
            }
            boolean showNo = chequeCheck.isVisible() && chequeCheck.isSelected();
            chequeNoLabel.setVisible(showNo);
            chequeNoField.setVisible(showNo);
            Container p = chequeCheck.getParent();
            if (p != null) { p.revalidate(); p.repaint(); }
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

        if (simpleMode) {
            // Simple Mode POS Billing: Popup Batch Picker (Vendor -> Fruit), Price By (Default KG),
            // Cart, Additional Charges Popup & Pay Now Popup (4 Payment Mode Tiles + Select Customer)
            JPanel simpleRoot = new JPanel(new BorderLayout(12, 12));
            simpleRoot.setOpaque(false);

            JPanel simpleEntry = UiTheme.cardPanel(dark);
            simpleEntry.setLayout(new GridBagLayout());
            GridBagConstraints sg = new GridBagConstraints();
            sg.insets = new Insets(5, 6, 5, 6);
            sg.fill = GridBagConstraints.HORIZONTAL;
            sg.weightx = 1.0;

            JButton pickBatchBtn = UiTheme.accentButton(
                    selectedBatch == null
                            ? s.t("📦 තොගය තෝරන්න (Select Batch — Vendor → Fruit)", "Select Batch (Vendor → Fruit)")
                            : ("📦 " + Models.resolveFruitForLang(selectedBatch.fruitName, store.settings.language)
                                    + " • " + selectedBatch.sourceDisplayName()
                                    + " [" + selectedBatch.batchCode + "]  —  Change Batch"),
                    UiTheme.ACCENT_TEAL);
            pickBatchBtn.setFont(UiTheme.uiFont(Font.BOLD, 14));
            pickBatchBtn.addActionListener(e -> openSimpleBatchPickerPopup(dark, pickBatchBtn));

            sg.gridx = 0; sg.gridy = 0; sg.gridwidth = 4;
            simpleEntry.add(pickBatchBtn, sg);

            sg.gridy = 1;
            simpleEntry.add(selectedBatchInfoLbl, sg);

            sg.gridy = 2; sg.gridwidth = 1;
            sg.gridx = 0; simpleEntry.add(lbl("Price By (Default: KG)", dark), sg);
            sg.gridx = 1; simpleEntry.add(lbl("Boxes", dark), sg);
            sg.gridx = 2; simpleEntry.add(lbl("Weight (Kg)", dark), sg);
            sg.gridx = 3; simpleEntry.add(lbl("Unit Price (Rs.) [Enter]", dark), sg);

            sg.gridy = 3;
            sg.gridx = 0; simpleEntry.add(priceBasisCombo, sg);
            sg.gridx = 1; simpleEntry.add(boxesField, sg);
            sg.gridx = 2; simpleEntry.add(weightField, sg);
            sg.gridx = 3; simpleEntry.add(priceField, sg);

            sg.gridy = 4;
            sg.gridx = 0; sg.gridwidth = 2;
            simpleEntry.add(liveLineLabel, sg);
            sg.gridx = 2; sg.gridwidth = 2;
            JButton addSimpleBtn = UiTheme.primaryButton("+ " + s.t("බිලට එක් කරන්න", "Add to Bill"));
            addSimpleBtn.addActionListener(e -> addItemToCart());
            simpleEntry.add(addSimpleBtn, sg);

            simpleRoot.add(simpleEntry, BorderLayout.NORTH);
            simpleRoot.add(cartCard, BorderLayout.CENTER);

            JPanel simpleBottom = UiTheme.cardPanel(dark);
            simpleBottom.setLayout(new BorderLayout(12, 8));
            JPanel totBox = new JPanel();
            totBox.setOpaque(false);
            totBox.setLayout(new BoxLayout(totBox, BoxLayout.Y_AXIS));
            totBox.add(breakdownLabel);
            totBox.add(Box.createVerticalStrut(2));
            totBox.add(grandTotalLabel);
            simpleBottom.add(totBox, BorderLayout.WEST);

            JPanel payActions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 4));
            payActions.setOpaque(false);
            JButton chargesPopupBtn = UiTheme.secondaryButton(
                    s.t("අමතර ගාස්තු / වට්ටම්", "Additional Charges / Discount"), dark);
            chargesPopupBtn.addActionListener(e -> openAdditionalChargesPopup(dark));
            JButton payNowBtn = UiTheme.primaryButton(s.t("දැන් ගෙවන්න (Pay Now)", "Pay Now"));
            payNowBtn.setFont(UiTheme.uiFont(Font.BOLD, 15));
            payNowBtn.addActionListener(e -> openPayNowPopup(dark));
            payActions.add(chargesPopupBtn);
            payActions.add(payNowBtn);
            simpleBottom.add(payActions, BorderLayout.EAST);

            simpleRoot.add(simpleBottom, BorderLayout.SOUTH);
            add(simpleRoot, BorderLayout.CENTER);
        } else {
            split.setLeftComponent(left);
            split.setRightComponent(UiTheme.styledScroll(rightCard, dark));
            add(split, BorderLayout.CENTER);
        }

        refreshCartTable();
        revalidate();
        repaint();
    }

    private void openSimpleBatchPickerPopup(boolean dark, JButton triggerBtn) {
        Strings s = store.strings();
        List<FruitBatch> avail = store.getAvailableBatches();
        if (avail.isEmpty()) {
            JOptionPane.showMessageDialog(this, "No available stock batches. Add Stock In from Vendors first.");
            return;
        }
        Map<String, List<FruitBatch>> groups = new LinkedHashMap<>();
        for (FruitBatch b : avail) {
            groups.computeIfAbsent(b.sourceDisplayName(), k -> new ArrayList<>()).add(b);
        }

        JDialog dlg = new JDialog(SwingUtilities.getWindowAncestor(this),
                s.t("වෙන්ඩර් සහ පළතුරු තෝරන්න", "Select Batch — Vendor → Fruit Type"),
                Dialog.ModalityType.APPLICATION_MODAL);
        dlg.setSize(640, 440);
        dlg.setLocationRelativeTo(this);
        JPanel root = new JPanel(new BorderLayout(10, 10));
        root.setBackground(UiTheme.bg(dark));
        root.setBorder(new EmptyBorder(14, 16, 14, 16));

        JLabel titleLbl = new JLabel(s.t("1. වෙන්ඩර් තෝරන්න", "1. Select Vendor"));
        titleLbl.setFont(UiTheme.uiFont(Font.BOLD, 16));
        titleLbl.setForeground(UiTheme.text(dark));

        JButton backBtn = UiTheme.secondaryButton("← Vendors", dark);
        backBtn.setVisible(false);

        JPanel hdr = new JPanel(new BorderLayout(8, 0));
        hdr.setOpaque(false);
        hdr.add(backBtn, BorderLayout.WEST);
        hdr.add(titleLbl, BorderLayout.CENTER);
        root.add(hdr, BorderLayout.NORTH);

        JPanel tilesWrap = new JPanel(new GridLayout(0, 3, 10, 10));
        tilesWrap.setOpaque(false);
        JScrollPane sp = UiTheme.styledScroll(tilesWrap, dark);
        sp.setBorder(null);
        root.add(sp, BorderLayout.CENTER);

        final Runnable[] showVendors = new Runnable[1];
        java.util.function.Consumer<FruitBatch> pickAndClose = b -> {
            selectedVendorSource = b.sourceDisplayName();
            selectedBatch = b;
            boxesField.setText("");
            weightField.setText("");
            priceField.setText("");
            priceBasisCombo.setSelectedIndex(1); // Default to Per KG
            refreshBatchTiles(dark);
            triggerBtn.setText("📦 " + Models.resolveFruitForLang(b.fruitName, store.settings.language)
                    + " • " + b.sourceDisplayName() + " [" + b.batchCode + "]  —  Change Batch");
            dlg.dispose();
        };

        showVendors[0] = () -> {
            tilesWrap.removeAll();
            backBtn.setVisible(false);
            titleLbl.setText(s.t("1. වෙන්ඩර් තෝරන්න", "1. Select Vendor"));
            for (Map.Entry<String, List<FruitBatch>> entry : groups.entrySet()) {
                String vendorKey = entry.getKey();
                List<FruitBatch> vList = entry.getValue();
                String sub = vList.size() == 1
                        ? Models.resolveFruitForLang(vList.get(0).fruitName, store.settings.language)
                        : (vList.size() + " stock types");
                JButton tile = UiTheme.secondaryButton("<html><center><b>" + vendorKey + "</b><br>" + sub + "</center></html>", dark);
                tile.setPreferredSize(new Dimension(170, 70));
                tile.addActionListener(e -> {
                    if (vList.size() == 1) {
                        pickAndClose.accept(vList.get(0));
                    } else {
                        tilesWrap.removeAll();
                        backBtn.setVisible(true);
                        titleLbl.setText("2. " + vendorKey + " — " + s.t("පළතුරු වර්ගය තෝරන්න", "Select Fruit Type"));
                        for (FruitBatch fb : vList) {
                            String fruit = Models.resolveFruitForLang(fb.fruitName, store.settings.language);
                            String rem = fb.isBoxes() ? (fb.remainingCrates + " Boxes") : String.format("%.1f Kg", fb.remainingWeightKg);
                            JButton ft = UiTheme.accentButton("<html><center><b>" + fruit + "</b><br>" + fb.batchCode + " • " + rem + "</center></html>", UiTheme.ACCENT_TEAL);
                            ft.setPreferredSize(new Dimension(170, 70));
                            ft.addActionListener(ev -> pickAndClose.accept(fb));
                            tilesWrap.add(ft);
                        }
                        tilesWrap.revalidate();
                        tilesWrap.repaint();
                    }
                });
                tilesWrap.add(tile);
            }
            tilesWrap.revalidate();
            tilesWrap.repaint();
        };
        backBtn.addActionListener(e -> showVendors[0].run());
        showVendors[0].run();

        JButton closeBtn = UiTheme.secondaryButton(s.close(), dark);
        closeBtn.addActionListener(e -> dlg.dispose());
        JPanel foot = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        foot.setOpaque(false);
        foot.add(closeBtn);
        root.add(foot, BorderLayout.SOUTH);
        dlg.setContentPane(root);
        dlg.setVisible(true);
    }

    private void openAdditionalChargesPopup(boolean dark) {
        Strings s = store.strings();
        JDialog dlg = new JDialog(SwingUtilities.getWindowAncestor(this),
                s.t("අමතර ගාස්තු සහ වට්ටම්", "Additional Charges & Discount"),
                Dialog.ModalityType.APPLICATION_MODAL);
        dlg.setSize(420, store.isFullAccess() ? 330 : 210);
        dlg.setLocationRelativeTo(this);
        JPanel root = new JPanel(new BorderLayout(10, 10));
        root.setBackground(UiTheme.bg(dark));
        root.setBorder(new EmptyBorder(14, 16, 14, 16));

        JTextField tmpLabor = new JTextField(laborField.getText());
        UiTheme.styleField(tmpLabor, dark);
        JTextField tmpTrans = new JTextField(transportField.getText());
        UiTheme.styleField(tmpTrans, dark);
        JTextField tmpDisc = new JTextField(discountField.getText());
        UiTheme.styleField(tmpDisc, dark);

        JPanel form = new JPanel(new GridLayout(0, 1, 4, 6));
        form.setOpaque(false);
        if (store.isFullAccess()) {
            form.add(lbl(s.laborFee() + " (Rs.)", dark));
            form.add(tmpLabor);
            form.add(lbl(s.transportFee() + " (Rs.)", dark));
            form.add(tmpTrans);
        }
        form.add(lbl(s.discount() + " (Rs.)", dark));
        form.add(tmpDisc);
        root.add(form, BorderLayout.CENTER);

        JPanel foot = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        foot.setOpaque(false);
        JButton clearBtn = UiTheme.secondaryButton("Clear", dark);
        clearBtn.addActionListener(e -> {
            laborField.setText("");
            transportField.setText("");
            discountField.setText("");
            updateGrandTotals();
            dlg.dispose();
        });
        JButton applyBtn = UiTheme.primaryButton(s.save());
        applyBtn.addActionListener(e -> {
            if (store.isFullAccess()) {
                laborField.setText(tmpLabor.getText().trim());
                transportField.setText(tmpTrans.getText().trim());
            }
            discountField.setText(tmpDisc.getText().trim());
            updateGrandTotals();
            dlg.dispose();
        });
        foot.add(clearBtn);
        foot.add(applyBtn);
        root.add(foot, BorderLayout.SOUTH);
        dlg.setContentPane(root);
        dlg.setVisible(true);
    }

    private void openPayNowPopup(boolean dark) {
        Strings s = store.strings();
        if (cart.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Add at least one item to the bill first.");
            return;
        }
        JDialog dlg = new JDialog(SwingUtilities.getWindowAncestor(this),
                s.t("දැන් ගෙවන්න (Pay Now)", "Pay Now — Complete Bill"),
                Dialog.ModalityType.APPLICATION_MODAL);
        dlg.setSize(560, 620);
        dlg.setLocationRelativeTo(this);
        JPanel root = new JPanel(new BorderLayout(10, 10));
        root.setBackground(UiTheme.bg(dark));
        root.setBorder(new EmptyBorder(14, 16, 14, 16));

        // Header with Grand Total
        JPanel top = UiTheme.accentCardPanel(dark, UiTheme.PRIMARY);
        top.setLayout(new BorderLayout());
        JLabel hdrLbl = new JLabel(s.t("මුළු එකතුව (Grand Total)", "Grand Total"));
        hdrLbl.setFont(UiTheme.uiFont(Font.BOLD, 14));
        hdrLbl.setForeground(UiTheme.muted(dark));
        JLabel totVal = new JLabel("Rs. " + UiTheme.money(computeGrandTotal()));
        totVal.setFont(UiTheme.uiFont(Font.BOLD, 22));
        totVal.setForeground(UiTheme.PRIMARY);
        top.add(hdrLbl, BorderLayout.WEST);
        top.add(totVal, BorderLayout.EAST);
        root.add(top, BorderLayout.NORTH);

        JPanel body = new JPanel();
        body.setOpaque(false);
        body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));

        // 4 Payment Mode Tiles (2x2 Grid): Cash, Bank, Credit, Partial
        JLabel pmLbl = lbl(s.t("ගෙවීම් ක්‍රමය (Payment Mode)", "Select Payment Mode"), dark);
        pmLbl.setAlignmentX(Component.LEFT_ALIGNMENT);
        body.add(pmLbl);
        body.add(Box.createVerticalStrut(6));

        JPanel tilesGrid = new JPanel(new GridLayout(2, 2, 10, 10));
        tilesGrid.setOpaque(false);
        tilesGrid.setAlignmentX(Component.LEFT_ALIGNMENT);
        tilesGrid.setMaximumSize(new Dimension(Integer.MAX_VALUE, 118));

        final String[] modeKeys = {"Cash", store.isFullAccess() ? "Bank" : "Bank (Pro)", "Credit", "Partial"};
        final JButton[] modeBtns = new JButton[4];

        JPanel chequeWrap = new JPanel();
        chequeWrap.setOpaque(false);
        chequeWrap.setLayout(new BoxLayout(chequeWrap, BoxLayout.Y_AXIS));
        chequeWrap.setAlignmentX(Component.LEFT_ALIGNMENT);
        chequeWrap.add(chequeCheck);
        chequeWrap.add(chequeNoLabel);
        chequeWrap.add(chequeNoField);

        JPanel partialWrap = new JPanel(new BorderLayout(6, 4));
        partialWrap.setOpaque(false);
        partialWrap.setAlignmentX(Component.LEFT_ALIGNMENT);
        partialWrap.setMaximumSize(new Dimension(Integer.MAX_VALUE, 58));
        partialWrap.add(lbl(s.t("ගෙවූ මුදල (Partial)", "Paid Amount (Partial Rs.)"), dark), BorderLayout.NORTH);
        partialWrap.add(paidField, BorderLayout.CENTER);

        Runnable syncModeUi = () -> {
            int selIdx = Math.max(0, paymentModeCombo.getSelectedIndex());
            for (int i = 0; i < 4; i++) {
                boolean active = (i == selIdx);
                modeBtns[i].setBackground(active ? UiTheme.PRIMARY : UiTheme.card(dark));
                modeBtns[i].setForeground(active ? Color.WHITE : UiTheme.text(dark));
            }
            boolean isCredit = selIdx == 2;
            boolean isPartial = selIdx == 3;
            chequeCheck.setVisible(isCredit);
            if (!isCredit) {
                chequeCheck.setSelected(false);
                chequeNoField.setText("");
            }
            boolean showChqNo = isCredit && store.isFullAccess() && chequeCheck.isSelected();
            chequeNoLabel.setVisible(showChqNo);
            chequeNoField.setVisible(showChqNo);
            chequeWrap.setVisible(isCredit);
            partialWrap.setVisible(isPartial);
            paidField.setEnabled(isPartial);
            updateGrandTotals();
            body.revalidate();
            body.repaint();
        };

        for (int i = 0; i < 4; i++) {
            final int idx = i;
            JButton btn = UiTheme.secondaryButton(modeKeys[i], dark);
            btn.setFont(UiTheme.uiFont(Font.BOLD, 14));
            btn.setPreferredSize(new Dimension(180, 50));
            btn.addActionListener(e -> {
                if (idx == 1 && !store.isFullAccess()) {
                    UiTheme.showFullAccessRequired(dlg, store, "Bank Payment & Bank Details", () -> { dlg.dispose(); rebuild(); });
                    return;
                }
                paymentModeCombo.setSelectedIndex(idx);
                syncModeUi.run();
            });
            modeBtns[i] = btn;
            tilesGrid.add(btn);
        }
        body.add(tilesGrid);
        body.add(Box.createVerticalStrut(8));
        body.add(chequeWrap);
        body.add(partialWrap);
        body.add(Box.createVerticalStrut(10));

        // Select Customer section
        JLabel custLbl = lbl(s.t("ගැනුම්කරු තෝරන්න", "Select Customer"), dark);
        custLbl.setAlignmentX(Component.LEFT_ALIGNMENT);
        body.add(custLbl);
        body.add(Box.createVerticalStrut(4));

        JPanel custSearchRow = new JPanel(new BorderLayout(6, 0));
        custSearchRow.setOpaque(false);
        custSearchRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        custSearchRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 36));
        custSearchRow.add(customerFilterField, BorderLayout.CENTER);
        JButton addNewBtn = UiTheme.secondaryButton("+ " + s.t("නව ගැනුම්කරු", "Add New"), dark);
        addNewBtn.addActionListener(e -> openQuickAddCustomerDialog(dark));
        custSearchRow.add(addNewBtn, BorderLayout.EAST);
        body.add(custSearchRow);
        body.add(Box.createVerticalStrut(6));

        customerCombo.setAlignmentX(Component.LEFT_ALIGNMENT);
        customerCombo.setMaximumSize(new Dimension(Integer.MAX_VALUE, 36));
        body.add(customerCombo);
        body.add(Box.createVerticalStrut(4));

        includePrevBalCheck.setAlignmentX(Component.LEFT_ALIGNMENT);
        body.add(includePrevBalCheck);
        body.add(Box.createVerticalStrut(6));

        balanceLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        creditWarningLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        body.add(balanceLabel);
        body.add(creditWarningLabel);
        body.add(Box.createVerticalStrut(8));

        JLabel nLbl = lbl(s.t("සටහන්", "Notes"), dark);
        nLbl.setAlignmentX(Component.LEFT_ALIGNMENT);
        body.add(nLbl);
        notesField.setAlignmentX(Component.LEFT_ALIGNMENT);
        notesField.setMaximumSize(new Dimension(Integer.MAX_VALUE, 36));
        body.add(notesField);

        syncModeUi.run();

        JScrollPane bodySc = UiTheme.styledScroll(body, dark);
        bodySc.setBorder(null);
        root.add(bodySc, BorderLayout.CENTER);

        JPanel foot = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 2));
        foot.setOpaque(false);
        JButton cancelBtn = UiTheme.secondaryButton(s.cancel(), dark);
        cancelBtn.addActionListener(e -> dlg.dispose());
        JButton previewBtn = UiTheme.secondaryButton(s.t("සුරැක බලන්න", "Save & Preview"), dark);
        previewBtn.addActionListener(e -> {
            dlg.dispose();
            submitSale(false);
        });
        JButton printBtn = UiTheme.primaryButton(s.t("සුරැක මුද්‍රණය", "Save & Print"));
        printBtn.addActionListener(e -> {
            dlg.dispose();
            submitSale(true);
        });
        foot.add(cancelBtn);
        foot.add(previewBtn);
        foot.add(printBtn);
        root.add(foot, BorderLayout.SOUTH);

        dlg.setContentPane(root);
        dlg.setVisible(true);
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
        // Auto-select automatically when there is only ONE active stock batch in total
        if (avail.size() == 1) {
            selectedBatch = avail.get(0);
            selectedVendorSource = selectedBatch.sourceDisplayName();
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
                String label = (isSel ? "* " : "") + fruit + " [" + b.batchCode + " • " + rem + "]";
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
            boolean isCheque = store.isFullAccess() && "credit".equals(modeDb) && chequeCheck.isSelected();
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

    public void openLaborPaymentDialog() {
        Strings s = store.strings();
        boolean dark = store.settings.darkMode;
        List<Vendor> stockVendors = store.getVendorsWithStocks();

        JDialog dlg = new JDialog(SwingUtilities.getWindowAncestor(this), s.laborPayment(), Dialog.ModalityType.APPLICATION_MODAL);
        dlg.setSize(520, 440);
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

        JRadioButton vLaborRb = new JRadioButton(
                s.t("වෙන්ඩර් කම්කරු ගාස්තු (Vendors Labor Charge)", "Vendors Labor Charge (Auto-added to Settlement)"),
                !stockVendors.isEmpty());
        JRadioButton otherRb = new JRadioButton(s.t("වෙනත් (Others)", "Others"), stockVendors.isEmpty());
        vLaborRb.setOpaque(false); otherRb.setOpaque(false);
        vLaborRb.setForeground(UiTheme.text(dark)); otherRb.setForeground(UiTheme.text(dark));
        vLaborRb.setFont(UiTheme.uiFont(Font.BOLD, 12)); otherRb.setFont(UiTheme.uiFont(Font.BOLD, 12));
        ButtonGroup catBg = new ButtonGroup();
        catBg.add(vLaborRb); catBg.add(otherRb);

        JRadioButton cashRb = new JRadioButton(s.cash(), true);
        JRadioButton bankRb = new JRadioButton(s.bank(), false);
        cashRb.setOpaque(false); bankRb.setOpaque(false);
        cashRb.setForeground(UiTheme.text(dark)); bankRb.setForeground(UiTheme.text(dark));
        ButtonGroup methodBg = new ButtonGroup();
        methodBg.add(cashRb); methodBg.add(bankRb);

        JComboBox<String> vendorCb = new JComboBox<>();
        UiTheme.styleCombo(vendorCb, dark);
        for (Vendor v : stockVendors) vendorCb.addItem(v.displayNameWithArea());
        JLabel vendorLbl = lbl(s.t("වෙන්ඩර් තෝරන්න (තොග ඇති අය):", "Select Vendor (Only Vendors With Stocks):"), dark);
        JLabel noStockVendLbl = new JLabel(s.t("තොග ඇති වෙන්ඩර්වරුන් නොමැත.", "No vendors with stocks found."));
        noStockVendLbl.setForeground(UiTheme.ACCENT_AMBER);

        JLabel workerLbl = lbl("Description / Payee", dark);
        JTextField workerF = new JTextField(); UiTheme.styleField(workerF, dark);
        JTextField amtF = new JTextField(); UiTheme.styleField(amtF, dark);
        JTextField notesF = new JTextField(); UiTheme.styleField(notesF, dark);

        JPanel catRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        catRow.setOpaque(false);
        catRow.add(vLaborRb); catRow.add(otherRb);

        JPanel methodRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        methodRow.setOpaque(false);
        methodRow.add(lbl("Payment Method:", dark));
        methodRow.add(cashRb); methodRow.add(bankRb);

        JPanel form = new JPanel();
        form.setOpaque(false);
        form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));
        catRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        vendorLbl.setAlignmentX(Component.LEFT_ALIGNMENT);
        vendorCb.setAlignmentX(Component.LEFT_ALIGNMENT);
        noStockVendLbl.setAlignmentX(Component.LEFT_ALIGNMENT);
        workerLbl.setAlignmentX(Component.LEFT_ALIGNMENT);
        workerF.setAlignmentX(Component.LEFT_ALIGNMENT);
        methodRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        amtF.setAlignmentX(Component.LEFT_ALIGNMENT);
        notesF.setAlignmentX(Component.LEFT_ALIGNMENT);

        form.add(catRow);
        form.add(Box.createVerticalStrut(6));
        form.add(vendorLbl);
        form.add(vendorCb);
        form.add(noStockVendLbl);
        form.add(workerLbl);
        form.add(workerF);
        form.add(Box.createVerticalStrut(8));
        form.add(methodRow);
        form.add(Box.createVerticalStrut(6));
        JLabel aLbl = lbl("Amount (Rs.)", dark); aLbl.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel nLbl = lbl("Notes", dark); nLbl.setAlignmentX(Component.LEFT_ALIGNMENT);
        form.add(aLbl); form.add(amtF);
        form.add(Box.createVerticalStrut(6));
        form.add(nLbl); form.add(notesF);

        Runnable syncCategory = () -> {
            boolean isVL = vLaborRb.isSelected();
            vendorLbl.setVisible(isVL);
            vendorCb.setVisible(isVL && !stockVendors.isEmpty());
            noStockVendLbl.setVisible(isVL && stockVendors.isEmpty());
            workerLbl.setVisible(!isVL);
            workerF.setVisible(!isVL);
            form.revalidate();
            form.repaint();
        };
        vLaborRb.addActionListener(e -> syncCategory.run());
        otherRb.addActionListener(e -> syncCategory.run());
        syncCategory.run();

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
            if (amt <= 0) return;
            String payMethod = bankRb.isSelected() ? "bank" : "cash";
            LaborPayment lp;
            if (vLaborRb.isSelected()) {
                int vIdx = vendorCb.getSelectedIndex();
                if (vIdx < 0 || vIdx >= stockVendors.size()) return;
                Vendor v = stockVendors.get(vIdx);
                lp = store.recordLaborPayment(
                        "Vendor Labor: " + v.name, amt, payMethod, "vendor_labor", v.id, v.name, notesF.getText().trim());
            } else {
                if (workerF.getText().trim().isEmpty()) return;
                lp = store.recordLaborPayment(
                        workerF.getText().trim(), amt, payMethod, "other", null, "", notesF.getText().trim());
            }
            dlg.dispose();
            JOptionPane.showMessageDialog(this,
                    s.t("ගෙවීම සුරකින ලදී (" + lp.voucherNo + "). මුද්‍රණය කිරීමට ඉතිහාසය (History) විවෘත කරන්න.",
                        "Payment saved (" + lp.voucherNo + "). Open History to print the voucher."));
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
                tm.addRow(new Object[]{
                    lp.voucherNo + " [" + (lp.isBank() ? "BANK" : "CASH") + "]",
                    lp.workerName,
                    DT_FMT.format(Models.parseIso(lp.paidAt)),
                    UiTheme.money(lp.amount),
                    lp.notes
                });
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
        table.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override public void mouseClicked(java.awt.event.MouseEvent e) {
                int row = table.getSelectedRow();
                if (e.getClickCount() == 2 && row >= 0 && row < shown.size()) {
                    LaborPayment lp = shown.get(row);
                    ReceiptPrinter.showPreviewDialog(dlg, store,
                            ReceiptPrinter.renderLaborReceipt(lp, store.settings, s), lp.voucherNo);
                }
            }
        });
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

    public void openSettleCreditDialog() {
        Strings s = store.strings();
        boolean dark = store.settings.darkMode;
        List<Customer> allDebtors = new ArrayList<>();
        for (Customer c : store.customers) {
            if (c.outstandingBalance > 0.01) allDebtors.add(c);
        }
        if (allDebtors.isEmpty()) {
            JOptionPane.showMessageDialog(this,
                    s.t("හිඟ ණය ඇති ගැනුම්කරුවන් නොමැත.", "No customers with an outstanding balance."));
            return;
        }
        allDebtors.sort((a, b) -> Double.compare(b.outstandingBalance, a.outstandingBalance));

        JDialog dlg = new JDialog(SwingUtilities.getWindowAncestor(this),
                s.t("ණය පියවීම — ණය ඇති ගැනුම්කරුවන්", "Settle Credit — Outstanding Customers"),
                Dialog.ModalityType.APPLICATION_MODAL);
        dlg.setSize(680, 500);
        dlg.setLocationRelativeTo(this);
        JPanel root = new JPanel(new BorderLayout(10, 10));
        root.setBackground(UiTheme.bg(dark));
        root.setBorder(new EmptyBorder(14, 16, 14, 16));

        JPanel top = new JPanel(new BorderLayout(8, 6));
        top.setOpaque(false);
        JLabel hdr = new JLabel(s.t("හිඟ ණය ඇති ගැනුම්කරුවන් පමණි", "Customers With Outstanding Balance Only")
                + " (" + allDebtors.size() + ")");
        hdr.setFont(UiTheme.uiFont(Font.BOLD, 15));
        hdr.setForeground(UiTheme.text(dark));
        JTextField searchF = new JTextField();
        UiTheme.styleField(searchF, dark);
        searchF.setToolTipText(s.t("ගැනුම්කරු සොයන්න...", "Search outstanding customers..."));
        top.add(hdr, BorderLayout.NORTH);
        top.add(searchF, BorderLayout.CENTER);
        root.add(top, BorderLayout.NORTH);

        String[] cols = {"Customer", "Shop", "Phone", "Outstanding (Rs.)"};
        DefaultTableModel tm = new DefaultTableModel(cols, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        List<Customer> shown = new ArrayList<>();
        JTable tbl = new JTable(tm);
        UiTheme.styleTable(tbl, dark, 3);
        tbl.setRowHeight(32);
        tbl.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);

        JLabel selCustLbl = new JLabel("");
        selCustLbl.setFont(UiTheme.uiFont(Font.BOLD, 13));
        selCustLbl.setForeground(UiTheme.ACCENT_AMBER);
        JTextField amtF = new JTextField(); UiTheme.styleField(amtF, dark);
        JTextField notesF = new JTextField(); UiTheme.styleField(notesF, dark);

        Runnable syncSelected = () -> {
            int row = tbl.getSelectedRow();
            if (row >= 0 && row < shown.size()) {
                Customer c = shown.get(row);
                selCustLbl.setText(c.displayLabel() + "  •  Due: Rs. " + UiTheme.money(c.outstandingBalance));
                amtF.setText(String.format("%.2f", c.outstandingBalance));
            } else {
                selCustLbl.setText(s.t("කරුණාකර ගැනුම්කරුවෙකු තෝරන්න", "Select a customer from the list above"));
                amtF.setText("");
            }
        };

        Runnable reload = () -> {
            tm.setRowCount(0);
            shown.clear();
            String q = searchF.getText().trim().toLowerCase();
            for (Customer c : allDebtors) {
                if (!q.isEmpty()
                        && !c.name.toLowerCase().contains(q)
                        && !c.shopName.toLowerCase().contains(q)
                        && !c.phone.toLowerCase().contains(q)) {
                    continue;
                }
                shown.add(c);
                tm.addRow(new Object[]{c.name, c.shopName, c.phone, UiTheme.money(c.outstandingBalance)});
            }
            if (!shown.isEmpty()) {
                tbl.setRowSelectionInterval(0, 0);
            }
            syncSelected.run();
        };
        searchF.getDocument().addDocumentListener(simpleDocListener(reload));
        tbl.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) syncSelected.run();
        });
        reload.run();

        root.add(UiTheme.styledScroll(tbl, dark), BorderLayout.CENTER);

        JPanel south = UiTheme.cardPanel(dark);
        south.setLayout(new BoxLayout(south, BoxLayout.Y_AXIS));
        selCustLbl.setAlignmentX(Component.LEFT_ALIGNMENT);
        south.add(selCustLbl);
        south.add(Box.createVerticalStrut(8));

        JPanel fields = new JPanel(new GridLayout(1, 2, 10, 0));
        fields.setOpaque(false);
        fields.setAlignmentX(Component.LEFT_ALIGNMENT);
        JPanel amtBox = new JPanel(new BorderLayout(0, 4)); amtBox.setOpaque(false);
        amtBox.add(lbl(s.t("ගෙවන මුදල (Rs.)", "Paid Amount (Rs.)"), dark), BorderLayout.NORTH);
        amtBox.add(amtF, BorderLayout.CENTER);
        JPanel noteBox = new JPanel(new BorderLayout(0, 4)); noteBox.setOpaque(false);
        noteBox.add(lbl(s.t("සටහන් (Notes)", "Notes"), dark), BorderLayout.NORTH);
        noteBox.add(notesF, BorderLayout.CENTER);
        fields.add(amtBox);
        fields.add(noteBox);
        south.add(fields);
        south.add(Box.createVerticalStrut(10));

        JPanel btns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        btns.setOpaque(false);
        btns.setAlignmentX(Component.LEFT_ALIGNMENT);
        JButton cancelBtn = UiTheme.secondaryButton(s.cancel(), dark);
        cancelBtn.addActionListener(e -> dlg.dispose());
        JButton settleBtn = UiTheme.primaryButton(s.t("ගෙවීම තහවුරු කරන්න", "Settle & Preview Receipt"));
        settleBtn.addActionListener(e -> {
            int row = tbl.getSelectedRow();
            if (row < 0 || row >= shown.size()) return;
            Customer chosen = shown.get(row);
            double amt = parseDouble(amtF.getText());
            if (amt <= 0) return;
            CreditPayment cp = store.recordCreditPayment(chosen, amt, notesF.getText().trim());
            dlg.dispose();
            ReceiptPrinter.showPreviewDialog(this, store,
                    ReceiptPrinter.renderCreditPaymentReceipt(cp, store.settings, s), cp.receiptNo);
        });
        btns.add(cancelBtn);
        btns.add(settleBtn);
        south.add(btns);

        root.add(south, BorderLayout.SOUTH);
        dlg.setContentPane(root);
        dlg.setVisible(true);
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
