package com.fruitpos.desktop;

import com.fruitpos.desktop.Models.*;

import javax.imageio.ImageIO;
import javax.print.Doc;
import javax.print.DocFlavor;
import javax.print.DocPrintJob;
import javax.print.PrintService;
import javax.print.PrintServiceLookup;
import javax.print.SimpleDoc;
import javax.print.attribute.HashPrintRequestAttributeSet;
import javax.print.attribute.PrintRequestAttributeSet;
import javax.print.attribute.standard.JobName;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.awt.print.*;
import java.io.*;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.List;

/**
 * Renders Sinhala/English receipts & reports to crisp BufferedImages, encodes
 * ESC/POS GS v 0 monochrome raster bytes for Wi-Fi thermal printers, and also
 * supports native Windows System Printers (USB / LAN via PrinterJob).
 */
public final class ReceiptPrinter {
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");
    public static final String BRANDING_LINE_1 = "Fruit Wholesale POS by Harshana";
    public static final String BRANDING_LINE_2 = "Contact +94750750651";

    /** Updated automatically by DataStore.recomputeLicense(). Controls Free Tier vs Full Access footer & bank details. */
    public static volatile boolean activeIsFullAccess = true;

    public static final class NonStockBillItem {
        public final String itemName;
        public final double quantity;
        public final double unitPrice;
        public final int boxCount;

        public NonStockBillItem(String itemName, double quantity, double unitPrice, int boxCount) {
            this.itemName = itemName;
            this.quantity = quantity;
            this.unitPrice = unitPrice;
            this.boxCount = boxCount;
        }

        public double lineTotal() {
            double mul = quantity > 0 ? quantity : (boxCount > 0 ? boxCount : 1);
            return DataStore.round2(mul * unitPrice);
        }
    }

    private ReceiptPrinter() {}

    public static final class Line {
        final String left;
        final String right;
        final String[] cols; // 4-column tabular row matching Android ReceiptRenderer
        final boolean bold;
        final boolean italic;
        final boolean underline;
        final boolean center;
        final boolean divider;
        final boolean doubleDivider;
        final int spacerPx;
        final int fontSize;

        static Line text(String t, int size, boolean bold, boolean center) {
            return new Line(t, null, null, bold, false, false, center, false, false, 0, size);
        }
        static Line styledText(String t, int size, boolean bold, boolean italic, boolean underline, boolean center) {
            return new Line(t, null, null, bold, italic, underline, center, false, false, 0, size);
        }
        static Line kv(String k, String v, int size, boolean bold) {
            return new Line(k, v, null, bold, false, false, false, false, false, 0, size);
        }
        static Line row4(String c1, String c2, String c3, String c4, int size, boolean bold) {
            return new Line(null, null, new String[]{c1, c2, c3, c4}, bold, false, false, false, false, false, 0, size);
        }
        static Line hr() { return new Line(null, null, null, false, false, false, false, true, false, 0, 12); }
        static Line hrDouble() { return new Line(null, null, null, false, false, false, false, true, true, 0, 12); }
        static Line spacer(int px) { return new Line(null, null, null, false, false, false, false, false, false, px, 12); }

        Line(String l, String r, String[] cols, boolean bold, boolean italic, boolean underline,
             boolean center, boolean divider, boolean doubleDivider, int spacerPx, int size) {
            this.left = l; this.right = r; this.cols = cols;
            this.bold = bold; this.italic = italic; this.underline = underline;
            this.center = center; this.divider = divider; this.doubleDivider = doubleDivider;
            this.spacerPx = spacerPx;
            this.fontSize = size;
        }
    }

    private static String formatItemQty(double weightKg, int crates, boolean pricedByBox) {
        if (pricedByBox || (weightKg <= 0.001 && crates > 0)) {
            return crates + "Bx";
        }
        return String.format("%.1fKg", weightKg);
    }

    private static String formatItemNameWithBatch(String rawFruitName, String batchCode, String lang,
                                                  int crates, double weightKg, boolean pricedByBox) {
        String fruit = Models.resolveFruitForLang(rawFruitName, lang);
        if (crates > 0 && weightKg > 0.001) {
            String extra = pricedByBox ? String.format("%.1fKg", weightKg) : (crates + "Bx");
            return fruit + " (" + extra + ", " + batchCode + ")";
        }
        return fruit + " (" + batchCode + ")";
    }

    private static String paymentModeLabel(String mode, Strings s) {
        if ("bank".equalsIgnoreCase(mode)) return s.t("බැංකු ගෙවීම (Bank)", "Bank Transfer");
        if ("credit".equalsIgnoreCase(mode)) return s.t("ණයට (Credit)", "Credit");
        if ("partial".equalsIgnoreCase(mode)) return s.t("කොටසක් ගෙවීම (Partial)", "Partial Payment");
        return s.t("අත්පිට මුදලට (Cash)", "On Cash");
    }

    private static boolean isWalkInCustomer(Integer customerId, String customerName) {
        if (customerId == null) return true;
        String norm = customerName == null ? "" : customerName.trim().toLowerCase();
        return norm.isEmpty()
                || "walk-in customer".equals(norm)
                || "walk-in".equals(norm)
                || "සාමාන්‍ය ගැනුම්කරු".equals(norm);
    }

    /** Matches Android POS ReceiptRenderer layout (double dividers, 4-column table, bold totals, styled footer). */
    public static BufferedImage renderSaleReceipt(Sale sale, ShopSettings settings, Strings s) {
        return renderSaleReceipt(sale, settings, s, false);
    }

    public static BufferedImage renderSaleReceipt(Sale sale, ShopSettings settings, Strings s, boolean isShopCopy) {
        int width = settings.paperWidthMm == 58 ? 384 : 576;
        boolean wide = width > 400;
        int bodySize = wide ? 18 : 14;
        int tableSize = wide ? 17 : 13;
        List<Line> lines = new ArrayList<>();
        addHeader(lines, settings, s, width);

        lines.add(Line.hrDouble());
        if (sale.isCheque) {
            String copyTitle = isShopCopy
                    ? ("*** " + s.t("ආයතන පිටපත (SHOP COPY)", "SHOP COPY") + " ***")
                    : ("*** " + s.t("පාරිභෝගික පිටපත (CUSTOMER COPY)", "CUSTOMER COPY") + " ***");
            lines.add(Line.text(copyTitle, wide ? 19 : 14, true, true));
        }
        lines.add(Line.kv(s.t("බිල් අංකය", "Bill No"), sale.invoiceNo, bodySize, false));
        lines.add(Line.kv(
                s.t("දිනය", "Date") + ": " + DATE_FMT.format(Models.parseIso(sale.createdAt)),
                s.t("වේලාව", "Time") + ": " + TIME_FMT.format(Models.parseIso(sale.createdAt)),
                bodySize, false));
        if (!isWalkInCustomer(sale.customerId, sale.customerName)) {
            lines.add(Line.text(sale.customerName, wide ? 24 : 18, true, true));
        }
        lines.add(Line.hr());

        lines.add(Line.row4(
                s.t("අයිතමය", "Item"),
                s.t("ප්‍රමාණය", "Qty"),
                s.t("මිල", "Price"),
                s.t("එකතුව", "Total"),
                tableSize, true));
        lines.add(Line.hr());

        for (SaleItem it : sale.items) {
            lines.add(Line.row4(
                    formatItemNameWithBatch(it.fruitName, it.batchCode, settings.language,
                            it.crates, it.weightKg, it.pricedByBox),
                    formatItemQty(it.weightKg, it.crates, it.pricedByBox),
                    String.format("%.0f", it.unitPrice),
                    UiTheme.money(it.lineTotal),
                    tableSize, false));
        }

        lines.add(Line.hr());
        if (sale.totalBoxes() > 0) {
            lines.add(Line.kv(s.t("මිලදී ගත් පෙට්ටි ගණන", "Boxes Purchased"),
                    String.valueOf(sale.totalBoxes()), bodySize, false));
        }
        if (sale.laborCharge > 0 || sale.transportCharge > 0 || sale.discount > 0) {
            lines.add(Line.kv(s.t("අයිතම එකතුව", "Items Subtotal"),
                    "Rs. " + UiTheme.money(sale.itemsSubtotal()), bodySize, false));
            if (sale.laborCharge > 0)
                lines.add(Line.kv(s.laborFee(), "+ Rs. " + UiTheme.money(sale.laborCharge), bodySize, false));
            if (sale.transportCharge > 0)
                lines.add(Line.kv(s.transportFee(), "+ Rs. " + UiTheme.money(sale.transportCharge), bodySize, false));
            if (sale.discount > 0)
                lines.add(Line.kv(s.discount(), "- Rs. " + UiTheme.money(sale.discount), bodySize, false));
        }
        lines.add(Line.kv(s.t("මුළු එකතුව (Total)", "Grand Total"),
                "Rs. " + UiTheme.money(sale.totalAmount), wide ? 24 : 19, true));
        lines.add(Line.kv(s.t("ගෙවූ මුදල (Paid)", "Paid Amount"),
                "Rs. " + UiTheme.money(sale.effectivePaidAmount()), bodySize, false));
        if (sale.remainingBalance() > 0.001) {
            lines.add(Line.kv(s.t("ඉතිරි ණය (Balance)", "Balance Due"),
                    "Rs. " + UiTheme.money(sale.remainingBalance()), bodySize, true));
        }
        if (sale.includePreviousBalance && sale.previousCustomerBalance > 0.001) {
            lines.add(Line.hr());
            lines.add(Line.kv(s.t("පැරණි ණය ශේෂය", "Previous Credit Balance"),
                    "Rs. " + UiTheme.money(sale.previousCustomerBalance), bodySize, false));
            double combined = sale.previousCustomerBalance + sale.remainingBalance();
            lines.add(Line.kv(s.t("මුළු ණය ශේෂය", "Total Outstanding Balance"),
                    "Rs. " + UiTheme.money(combined), wide ? 22 : 17, true));
        }
        String modeLabel = sale.isCheque
                ? s.t("ණයට - චෙක්පත් (Credit - Cheque)", "Credit (Cheque)")
                : paymentModeLabel(sale.paymentMode, s);
        lines.add(Line.kv(s.t("ගෙවීම් ක්‍රමය", "Payment Mode"), modeLabel, bodySize, false));
        if (sale.isCheque && sale.chequeNo != null && !sale.chequeNo.trim().isEmpty()) {
            lines.add(Line.kv(s.t("චෙක්පත් අංකය", "Cheque No"), sale.chequeNo.trim(), bodySize, true));
        }
        if (activeIsFullAccess && settings.hasBankDetails()
                && ("bank".equalsIgnoreCase(sale.paymentMode) || settings.showBankDetailsOnBill)) {
            addBankDetails(lines, settings, s, width);
        }
        lines.add(Line.hr());
        if (isShopCopy) {
            lines.add(Line.spacer(wide ? 74 : 56));
            lines.add(Line.text("................................", wide ? 18 : 14, false, true));
            lines.add(Line.text(s.t("ගැනුම්කරුගේ අත්සන (Signature)", "Customer Signature"),
                    wide ? 18 : 14, true, true));
            lines.add(Line.spacer(8));
            lines.add(Line.hr());
        }
        addFooter(lines, settings, width);
        lines.add(Line.hrDouble());
        return composeBitmap(width, settings, lines);
    }

    /** Renders a standalone Non-Stock quick bill (NO invoice number, does NOT touch inventory/sales DB). */
    public static BufferedImage renderNonStockBillReceipt(
            List<NonStockBillItem> items, String customerName, String notes, ShopSettings settings, Strings s) {
        int width = settings.paperWidthMm == 58 ? 384 : 576;
        boolean wide = width > 400;
        int bodySize = wide ? 18 : 14;
        int tableSize = wide ? 17 : 13;
        List<Line> lines = new ArrayList<>();
        addHeader(lines, settings, s, width);

        lines.add(Line.hrDouble());
        lines.add(Line.kv(
                s.t("දිනය", "Date") + ": " + DATE_FMT.format(java.time.LocalDateTime.now()),
                s.t("වේලාව", "Time") + ": " + TIME_FMT.format(java.time.LocalDateTime.now()),
                bodySize, false));
        if (customerName != null && !customerName.trim().isEmpty()) {
            lines.add(Line.text(customerName.trim(), wide ? 24 : 18, true, true));
        }
        lines.add(Line.hr());

        lines.add(Line.row4(
                s.t("අයිතමය", "Item"),
                s.t("ප්‍රමාණය", "Qty"),
                s.t("මිල", "Price"),
                s.t("එකතුව", "Total"),
                tableSize, true));
        lines.add(Line.hr());

        double grandTotal = 0.0;
        int totalBoxes = 0;
        for (NonStockBillItem it : items) {
            grandTotal += it.lineTotal();
            totalBoxes += it.boxCount;
            String nameLabel = it.itemName.trim();
            String qtyLabel;
            if (it.quantity > 0 && it.boxCount > 0) {
                nameLabel = nameLabel + " (" + it.boxCount + "Bx)";
                qtyLabel = (it.quantity == Math.floor(it.quantity))
                        ? String.valueOf((int) it.quantity)
                        : String.format("%.2f", it.quantity);
            } else if (it.quantity > 0) {
                qtyLabel = (it.quantity == Math.floor(it.quantity))
                        ? String.valueOf((int) it.quantity)
                        : String.format("%.2f", it.quantity);
            } else {
                qtyLabel = it.boxCount + "Bx";
            }
            lines.add(Line.row4(
                    nameLabel,
                    qtyLabel,
                    String.format("%.0f", it.unitPrice),
                    UiTheme.money(it.lineTotal()),
                    tableSize, false));
        }

        lines.add(Line.hr());
        if (totalBoxes > 0) {
            lines.add(Line.kv(s.t("මුළු පෙට්ටි ගණන", "Total Boxes"), String.valueOf(totalBoxes), bodySize, false));
        }
        lines.add(Line.kv(s.t("මුළු එකතුව (Total)", "Grand Total"),
                "Rs. " + UiTheme.money(grandTotal), wide ? 24 : 19, true));
        if (notes != null && !notes.trim().isEmpty()) {
            lines.add(Line.text(s.t("සටහන්", "Notes") + ": " + notes.trim(), tableSize, false, false));
        }
        lines.add(Line.hr());
        addFooter(lines, settings, width);
        lines.add(Line.hrDouble());
        return composeBitmap(width, settings, lines);
    }

    public static BufferedImage renderLaborReceipt(LaborPayment lp, ShopSettings settings, Strings s) {
        int width = settings.paperWidthMm == 58 ? 384 : 576;
        boolean wide = width > 400;
        List<Line> lines = new ArrayList<>();
        addHeader(lines, settings, s, width);
        lines.add(Line.hrDouble());
        lines.add(Line.text(s.laborPayment(), wide ? 22 : 18, true, true));
        lines.add(Line.kv("Voucher", lp.voucherNo, wide ? 18 : 14, true));
        lines.add(Line.kv(DATE_FMT.format(Models.parseIso(lp.paidAt)),
                TIME_FMT.format(Models.parseIso(lp.paidAt)), wide ? 17 : 13, false));
        lines.add(Line.text(lp.workerName, wide ? 22 : 17, true, true));
        lines.add(Line.hr());
        lines.add(Line.kv(s.t("මුදල", "Amount"), "Rs. " + UiTheme.money(lp.amount), wide ? 24 : 19, true));
        if (!lp.notes.isEmpty()) lines.add(Line.text("Notes: " + lp.notes, wide ? 17 : 13, false, false));
        lines.add(Line.hr());
        addFooter(lines, settings, width);
        lines.add(Line.hrDouble());
        return composeBitmap(width, settings, lines);
    }

    public static BufferedImage renderCreditPaymentReceipt(CreditPayment cp, ShopSettings settings, Strings s) {
        int width = settings.paperWidthMm == 58 ? 384 : 576;
        boolean wide = width > 400;
        List<Line> lines = new ArrayList<>();
        addHeader(lines, settings, s, width);
        lines.add(Line.hrDouble());
        lines.add(Line.text(s.t("ණය ගෙවීමේ රිසිට්පත", "CREDIT PAYMENT RECEIPT"), wide ? 22 : 17, true, true));
        lines.add(Line.kv("Receipt", cp.receiptNo, wide ? 18 : 14, true));
        lines.add(Line.text(cp.customerName, wide ? 22 : 17, true, true));
        lines.add(Line.hr());
        lines.add(Line.kv(s.t("පෙර ණය ඉතිරිය", "Previous Balance"), "Rs. " + UiTheme.money(cp.previousBalance), wide ? 18 : 14, false));
        lines.add(Line.kv(s.t("ගෙවූ මුදල", "Paid Amount"), "Rs. " + UiTheme.money(cp.amount), wide ? 22 : 18, true));
        lines.add(Line.kv(s.t("නව ණය ඉතිරිය", "Remaining Balance"), "Rs. " + UiTheme.money(cp.remainingBalance), wide ? 19 : 15, true));
        lines.add(Line.hr());
        addFooter(lines, settings, width);
        lines.add(Line.hrDouble());
        return composeBitmap(width, settings, lines);
    }

    public static BufferedImage renderReturnReceipt(SaleReturn sr, ShopSettings settings, Strings s) {
        int width = settings.paperWidthMm == 58 ? 384 : 576;
        boolean wide = width > 400;
        List<Line> lines = new ArrayList<>();
        addHeader(lines, settings, s, width);
        lines.add(Line.hrDouble());
        lines.add(Line.text(s.t("භාණ්ඩ ආපසු භාරගැනීමේ රිසිට්පත", "ITEM RETURN RECEIPT"), wide ? 21 : 16, true, true));
        lines.add(Line.kv(s.t("ආපසු අංකය", "Return No"), sr.returnNo, wide ? 18 : 14, true));
        lines.add(Line.kv(s.t("මුල් බිල් අංකය", "Original Bill"), sr.invoiceNo, wide ? 17 : 13, false));
        if (!isWalkInCustomer(sr.customerId, sr.customerName)) {
            lines.add(Line.text(sr.customerName, wide ? 21 : 17, true, true));
        }
        lines.add(Line.hr());
        lines.add(Line.text(Models.resolveFruitForLang(sr.fruitName, settings.language) + " (" + sr.batchCode + ")", wide ? 18 : 14, true, false));
        lines.add(Line.kv(s.t("ආපසු මුදල", "Refund Amount"), "Rs. " + UiTheme.money(sr.returnAmount), wide ? 22 : 18, true));
        lines.add(Line.kv("Mode", sr.refundMode, wide ? 17 : 13, false));
        if (!sr.reason.isEmpty()) lines.add(Line.text("Reason: " + sr.reason, wide ? 16 : 13, false, false));
        lines.add(Line.hr());
        addFooter(lines, settings, width);
        lines.add(Line.hrDouble());
        return composeBitmap(width, settings, lines);
    }

    public static BufferedImage renderSettlementReceipt(VendorSettlement st, ShopSettings settings, Strings s) {
        int width = settings.paperWidthMm == 58 ? 384 : 576;
        boolean wide = width > 400;
        int bodySize = wide ? 18 : 14;
        int tableSize = wide ? 16 : 13;
        List<Line> lines = new ArrayList<>();
        addHeader(lines, settings, s, width);
        lines.add(Line.hrDouble());
        lines.add(Line.text(s.t("වෙන්ඩර් ගිණුම් පියවීමේ වාර්තාව", "VENDOR SETTLEMENT RECEIPT"), wide ? 21 : 16, true, true));
        lines.add(Line.kv("Settlement", st.settlementNo, bodySize, true));
        lines.add(Line.kv(
                s.t("ගෙවීම් ක්‍රමය", "Payment Mode"),
                "bank".equals(st.paymentMethod) ? s.bank() : s.cash(),
                bodySize, false));
        lines.add(Line.kv(
                s.t("දිනය", "Date") + ": " + DATE_FMT.format(Models.parseIso(st.settledAt)),
                s.t("වේලාව", "Time") + ": " + TIME_FMT.format(Models.parseIso(st.settledAt)),
                bodySize, false));
        lines.add(Line.text(st.vendorName, wide ? 23 : 18, true, true));
        lines.add(Line.hr());
        if (!st.items.isEmpty()) {
            lines.add(Line.row4(
                    s.t("අයිතමය", "Item"),
                    s.t("ප්‍රමාණය", "Qty"),
                    s.t("මිල", "Price"),
                    s.t("එකතුව", "Total"),
                    tableSize, true));
            lines.add(Line.hr());
            for (SaleItem it : st.items) {
                lines.add(Line.row4(
                        formatItemNameWithBatch(it.fruitName, it.batchCode, settings.language,
                                it.crates, it.weightKg, it.pricedByBox),
                        formatItemQty(it.weightKg, it.crates, it.pricedByBox),
                        String.format("%.0f", it.unitPrice),
                        UiTheme.money(it.lineTotal),
                        tableSize, false));
            }
            lines.add(Line.hr());
        }
        if (st.damagedBatches != null && !st.damagedBatches.isEmpty()) {
            lines.add(Line.text(s.t("නාස්ති තොග (Damage Stock)", "DAMAGE STOCK"), bodySize, true, false));
            for (FruitBatch dmg : st.damagedBatches) {
                String fruit = Models.resolveFruitForLang(dmg.fruitName, settings.language);
                String qty = dmg.isBoxes()
                        ? (dmg.damagedCrates + " " + s.t("පෙට්ටි", "Boxes"))
                        : String.format("%.1f Kg", dmg.damagedWeightKg);
                String note = (dmg.damageNotes != null && !dmg.damageNotes.trim().isEmpty())
                        ? (" (" + dmg.damageNotes.trim() + ")") : "";
                lines.add(Line.kv(fruit + " [" + dmg.batchCode + "]" + note, qty, tableSize, false));
            }
            lines.add(Line.hr());
        }
        lines.add(Line.kv(s.t("මුළු විකුණුම්", "Gross Sales"), "Rs. " + UiTheme.money(st.grossSales), bodySize, false));
        lines.add(Line.kv(s.t("කොමිස්", "Commission"), "- Rs. " + UiTheme.money(st.commissionAmount), bodySize, false));
        if (st.laborCharge > 0)
            lines.add(Line.kv(s.laborFee(), "- Rs. " + UiTheme.money(st.laborCharge), bodySize, false));
        if (st.transportCharge > 0)
            lines.add(Line.kv(s.transportFee(), "- Rs. " + UiTheme.money(st.transportCharge), bodySize, false));
        lines.add(Line.hr());
        lines.add(Line.kv(s.t("ගෙවිය යුතු ශුද්ධ මුදල", "Net Payable"), "Rs. " + UiTheme.money(st.netPayable), wide ? 24 : 19, true));
        if (st.notes != null && !st.notes.trim().isEmpty()) {
            lines.add(Line.text(s.t("සටහන්", "Notes") + ": " + st.notes.trim(), tableSize, false, false));
        }
        lines.add(Line.hr());
        addFooter(lines, settings, width);
        lines.add(Line.hrDouble());
        return composeBitmap(width, settings, lines);
    }

    public static BufferedImage renderReportReceipt(String title, String dateStr, List<String> rows, ShopSettings settings) {
        int width = settings.paperWidthMm == 58 ? 384 : 576;
        boolean wide = width > 400;
        Strings s = new Strings(settings.language);
        List<Line> lines = new ArrayList<>();
        addHeader(lines, settings, s, width);
        lines.add(Line.hrDouble());
        lines.add(Line.text(title, wide ? 21 : 17, true, true));
        lines.add(Line.kv(s.t("දිනය", "Date"), dateStr, wide ? 17 : 14, false));
        lines.add(Line.hr());
        for (String r : rows) {
            int sep = r.indexOf(": ");
            if (sep > 0 && r.length() < 48) {
                lines.add(Line.kv(r.substring(0, sep), r.substring(sep + 2), wide ? 17 : 14,
                        r.startsWith("Total") || r.contains("Cash in Hand")));
            } else {
                lines.add(Line.text(r, wide ? 16 : 13, false, false));
            }
        }
        lines.add(Line.hr());
        addFooter(lines, settings, width);
        lines.add(Line.hrDouble());
        return composeBitmap(width, settings, lines);
    }

    public static BufferedImage renderTestPrint(ShopSettings settings, Strings s) {
        String target;
        if ("usb".equals(settings.printerType)) {
            target = !settings.usbPortPath.trim().isEmpty()
                    ? "USB Port: " + settings.usbPortPath.trim()
                    : "USB RAW: " + (settings.usbPrinterName.isEmpty() ? "(Auto/Default)" : settings.usbPrinterName);
        } else if ("windows".equals(settings.printerType)) {
            target = "Windows: " + (settings.windowsPrinterName.isEmpty() ? "(Default)" : settings.windowsPrinterName);
        } else {
            target = "Wi-Fi: " + settings.printerIp + ":" + settings.printerPort;
        }
        return renderReportReceipt(
                s.t("පරීක්ෂණ මුද්‍රණය", "TEST PRINT"),
                DATE_FMT.format(java.time.LocalDate.now()),
                Arrays.asList(
                        "Printer: " + target,
                        "Paper: " + settings.paperWidthMm + "mm",
                        "Contrast: " + settings.printContrast + "%",
                        "Sinhala OK: පළතුරු හෝල්සේල් POS v" + Models.APP_VERSION
                ),
                settings
        );
    }

    private static void addHeader(List<Line> lines, ShopSettings settings, Strings s, int width) {
        if (!settings.showShopDetailsOnBill && activeIsFullAccess && !settings.thermalHeaderPath.isEmpty()) return;
        boolean wide = width > 400;
        String shop = settings.activeShopName().trim();
        if (!shop.isEmpty()) {
            lines.add(Line.text(shop, wide ? 28 : 22, true, true));
        }
        if (!settings.address.trim().isEmpty()) {
            lines.add(Line.text(settings.address.trim(), wide ? 19 : 15, false, true));
        }
        List<String> validPhones = new ArrayList<>();
        for (String p : settings.phones) {
            if (p != null && !p.trim().isEmpty()) validPhones.add(p.trim());
        }
        for (int i = 0; i < validPhones.size(); i += 2) {
            String chunk = validPhones.get(i) + (i + 1 < validPhones.size() ? " / " + validPhones.get(i + 1) : "");
            String prefix = (i == 0) ? s.t("දු.ක", "Tel") + ": " : "";
            lines.add(Line.text(prefix + chunk, wide ? 19 : 15, false, true));
        }
    }

    private static void addBankDetails(List<Line> lines, ShopSettings settings, Strings s, int width) {
        boolean wide = width > 400;
        int sz = wide ? 16 : 13;
        lines.add(Line.hr());
        lines.add(Line.text(s.t("බැංකු විස්තර (Bank Details)", "BANK DETAILS"), sz, true, true));
        if (!settings.bankName.trim().isEmpty()) {
            lines.add(Line.kv(s.t("බැංකුව", "Bank"), settings.bankName.trim(), sz, false));
        }
        if (!settings.bankAccountName.trim().isEmpty()) {
            lines.add(Line.kv(s.t("ගිණුම් හිමියා", "Account Name"), settings.bankAccountName.trim(), sz, false));
        }
        if (!settings.bankAccountNumber.trim().isEmpty()) {
            lines.add(Line.kv(s.t("ගිණුම් අංකය", "Account No"), settings.bankAccountNumber.trim(), sz, true));
        }
        if (!settings.bankBranch.trim().isEmpty()) {
            lines.add(Line.kv(s.t("ශාඛාව", "Branch"), settings.bankBranch.trim(), sz, false));
        }
    }

    private static void addFooter(List<Line> lines, ShopSettings settings, int width) {
        boolean wide = width > 400;
        int brandSize = wide ? 15 : 12;
        if (!activeIsFullAccess) {
            // Free Tier: remove custom shop footer, always print POS branding footer
            lines.add(Line.text(BRANDING_LINE_1, brandSize, true, true));
            lines.add(Line.text(BRANDING_LINE_2, brandSize, false, true));
            return;
        }
        String footer = settings.activeFooter().trim();
        if (footer.isEmpty()) footer = "Thank you! Come again.";
        double scaled = wide ? settings.footerFontSize : Math.max(11.0, Math.min(26.0, settings.footerFontSize * 0.8));
        int fSize = (int) Math.max(12, Math.min(28, Math.round(scaled)));
        for (String l : footer.split("\\r?\\n")) {
            if (!l.trim().isEmpty()) {
                lines.add(Line.styledText(l.trim(), fSize, settings.footerBold,
                        settings.footerItalic, settings.footerUnderline, true));
            }
        }
        if (settings.showBrandingFooter) {
            lines.add(Line.text(BRANDING_LINE_1, brandSize, true, true));
            lines.add(Line.text(BRANDING_LINE_2, brandSize, false, true));
        }
    }

    private static List<String> wrapText(String text, FontMetrics fm, int maxWidth) {
        List<String> out = new ArrayList<>();
        if (text == null || text.isEmpty()) { out.add(""); return out; }
        if (fm.stringWidth(text) <= maxWidth) { out.add(text); return out; }
        StringBuilder cur = new StringBuilder();
        for (String word : text.split(" ")) {
            String cand = cur.length() == 0 ? word : cur + " " + word;
            if (fm.stringWidth(cand) <= maxWidth) {
                cur = new StringBuilder(cand);
            } else {
                if (cur.length() > 0) out.add(cur.toString());
                cur = new StringBuilder(word);
            }
        }
        if (cur.length() > 0) out.add(cur.toString());
        return out;
    }

    private static final Map<BufferedImage, BufferedImage> SHARE_VARIANTS =
            Collections.synchronizedMap(new WeakHashMap<>());

    /** Returns the share-ready variant (Company Logo header, never B&W thermal header). */
    public static BufferedImage getShareVariant(BufferedImage printImg) {
        if (printImg == null) return null;
        BufferedImage share = SHARE_VARIANTS.get(printImg);
        return share != null ? share : printImg;
    }

    private static BufferedImage composeBitmap(int width, ShopSettings settings, List<Line> lines) {
        String printHeader = activeIsFullAccess ? settings.thermalHeaderPath : null;
        BufferedImage printImg = composeBitmapWithHeader(width, settings, lines, printHeader);

        String shareHeader = settings.companyLogoPath;
        boolean hasShareLogo = shareHeader != null && !shareHeader.trim().isEmpty() && new File(shareHeader).exists();
        boolean hasPrintHeader = printHeader != null && !printHeader.trim().isEmpty() && new File(printHeader).exists();
        if (hasShareLogo) {
            SHARE_VARIANTS.put(printImg, composeBitmapWithHeader(width, settings, lines, shareHeader));
        } else if (hasPrintHeader) {
            // B&W thermal header is strictly for printing only — omit it when sharing
            SHARE_VARIANTS.put(printImg, composeBitmapWithHeader(width, settings, lines, null));
        }
        return printImg;
    }

    private static BufferedImage composeBitmapWithHeader(
            int width, ShopSettings settings, List<Line> lines, String headerPath) {
        BufferedImage headerImg = null;
        int headerH = 0;
        if (headerPath != null && !headerPath.trim().isEmpty()) {
            try {
                File f = new File(headerPath);
                if (f.exists()) {
                    BufferedImage raw = ImageIO.read(f);
                    if (raw != null) {
                        int scaledW = Math.max(64, (int) Math.round(width * (settings.thermalLogoScale / 100.0)));
                        int scaledH = Math.max(24, (int) Math.round(raw.getHeight() * (scaledW / (double) raw.getWidth())));
                        headerImg = new BufferedImage(scaledW, scaledH, BufferedImage.TYPE_INT_ARGB);
                        Graphics2D hg = headerImg.createGraphics();
                        hg.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                        hg.drawImage(raw, 0, 0, scaledW, scaledH, null);
                        hg.dispose();
                        headerH = scaledH + 14;
                    }
                }
            } catch (Exception ignored) {}
        }

        double fontScale = Math.max(80, Math.min(140, settings.billFontScalePercent)) / 100.0;
        int estHeight = headerH + 80;
        for (Line l : lines) {
            if (l.spacerPx > 0) estHeight += l.spacerPx;
            else {
                int scaledFs = Math.max(10, (int) Math.round(l.fontSize * fontScale));
                estHeight += l.divider ? 18 : ((scaledFs + 22) * (l.cols != null ? 2 : 1));
            }
        }

        BufferedImage img = new BufferedImage(width, Math.max(160, estHeight), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, img.getWidth(), img.getHeight());
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        int y = 14;
        if (headerImg != null) {
            int x = (width - headerImg.getWidth()) / 2;
            g.drawImage(headerImg, x, y, null);
            y += headerImg.getHeight() + 12;
        }

        g.setColor(Color.BLACK);
        int pad = 12;
        int innerW = width - pad * 2;
        Stroke solidStroke = new BasicStroke(1.6f);
        Stroke dashedStroke = new BasicStroke(1.2f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER,
                10f, new float[]{6f, 4f}, 0f);

        for (Line l : lines) {
            if (l.spacerPx > 0) {
                y += l.spacerPx;
                continue;
            }
            if (l.divider) {
                y += 5;
                if (l.doubleDivider) {
                    g.setStroke(solidStroke);
                    g.drawLine(pad, y, width - pad, y);
                    g.drawLine(pad, y + 4, width - pad, y + 4);
                    y += 12;
                } else {
                    g.setStroke(dashedStroke);
                    g.drawLine(pad, y, width - pad, y);
                    g.setStroke(solidStroke);
                    y += 9;
                }
                continue;
            }
            int style = (l.bold ? Font.BOLD : Font.PLAIN) | (l.italic ? Font.ITALIC : 0);
            int scaledFs = Math.max(10, (int) Math.round(l.fontSize * fontScale));
            Font font = UiTheme.uiFont(style, scaledFs);
            g.setFont(font);
            FontMetrics fm = g.getFontMetrics();

            if (l.cols != null && l.cols.length == 4) {
                int c1W = (int) Math.round(innerW * 0.42);
                int c2X = pad + (int) Math.round(innerW * 0.60);
                int c3X = pad + (int) Math.round(innerW * 0.76);
                int c4X = width - pad;
                List<String> wrapped = wrapText(l.cols[0], fm, c1W - 4);
                int firstBaseline = y + fm.getAscent();
                for (int wi = 0; wi < wrapped.size(); wi++) {
                    int baseline = firstBaseline + wi * (fm.getHeight() + 1);
                    g.drawString(wrapped.get(wi), pad, baseline);
                }
                String s2 = l.cols[1] == null ? "" : l.cols[1];
                String s3 = l.cols[2] == null ? "" : l.cols[2];
                String s4 = l.cols[3] == null ? "" : l.cols[3];
                g.drawString(s2, Math.max(pad + c1W, c2X - fm.stringWidth(s2)), firstBaseline);
                g.drawString(s3, Math.max(c2X + 2, c3X - fm.stringWidth(s3)), firstBaseline);
                g.drawString(s4, Math.max(c3X + 2, c4X - fm.stringWidth(s4)), firstBaseline);
                y += wrapped.size() * (fm.getHeight() + 1) + 5;
                continue;
            }

            y += fm.getAscent();
            if (l.right != null) {
                g.drawString(l.left, pad, y);
                int rw = fm.stringWidth(l.right);
                g.drawString(l.right, Math.max(pad, width - pad - rw), y);
            } else if (l.center) {
                int tw = fm.stringWidth(l.left);
                int drawX = Math.max(pad, (width - tw) / 2);
                g.drawString(l.left, drawX, y);
                if (l.underline) {
                    g.setStroke(solidStroke);
                    g.drawLine(drawX, y + 3, drawX + Math.min(tw, innerW), y + 3);
                }
            } else {
                g.drawString(l.left, pad, y);
                if (l.underline) {
                    g.setStroke(solidStroke);
                    int tw = fm.stringWidth(l.left);
                    g.drawLine(pad, y + 3, pad + Math.min(tw, innerW), y + 3);
                }
            }
            y += fm.getDescent() + 6;
        }
        g.dispose();

        int finalH = Math.min(img.getHeight(), y + 18);
        return img.getSubimage(0, 0, width, finalH);
    }

    /** Encodes a rendered receipt image into ESC/POS GS v 0 raster bytes + paper feed & cut. */
    public static byte[] encodeToEscPos(BufferedImage img, int contrastPercent) {
        int width = img.getWidth();
        int height = img.getHeight();
        int widthBytes = (width + 7) / 8;
        int threshold = (int) Math.max(80, Math.min(240, Math.round(100 + contrastPercent * 1.4)));

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(0x1B); out.write(0x40); // ESC @ init
        out.write(0x1D); out.write(0x76); out.write(0x30); out.write(0x00); // GS v 0 m=0
        out.write(widthBytes & 0xFF);
        out.write((widthBytes >> 8) & 0xFF);
        out.write(height & 0xFF);
        out.write((height >> 8) & 0xFF);

        for (int y = 0; y < height; y++) {
            for (int bx = 0; bx < widthBytes; bx++) {
                int b = 0;
                for (int bit = 0; bit < 8; bit++) {
                    int x = bx * 8 + bit;
                    if (x < width) {
                        int rgb = img.getRGB(x, y);
                        int r = (rgb >> 16) & 0xFF;
                        int gr = (rgb >> 8) & 0xFF;
                        int bl = rgb & 0xFF;
                        int lum = (int) (0.299 * r + 0.587 * gr + 0.114 * bl);
                        if (lum < threshold) {
                            b |= (1 << (7 - bit));
                        }
                    }
                }
                out.write(b);
            }
        }
        // Feed 4 lines + partial cut
        out.write(0x1B); out.write(0x64); out.write(0x04);
        out.write(0x1D); out.write(0x56); out.write(0x42); out.write(0x00);
        return out.toByteArray();
    }

    public static void printUsingSettings(BufferedImage img, ShopSettings settings) throws Exception {
        if ("usb".equals(settings.printerType)) {
            byte[] esc = encodeToEscPos(img, settings.printContrast);
            printUsbRawEscPos(settings.usbPrinterName, settings.usbPortPath, esc);
        } else if ("windows".equals(settings.printerType)) {
            printWindowsPrinter(img, settings.windowsPrinterName);
        } else {
            byte[] esc = encodeToEscPos(img, settings.printContrast);
            printWifiTcp(settings.printerIp, settings.printerPort, esc);
        }
    }

    /**
     * Strictly validates a Windows printer port / share path so malicious settings
     * cannot overwrite arbitrary local files. Allows only:
     * COM1..COM256, LPT1..LPT9, \\.\COMn, \\.\LPTn, or \\host\share.
     */
    public static String validateAndNormalizeUsbPort(String portPath) {
        String port = portPath == null ? "" : portPath.trim();
        if (port.isEmpty()) return "";
        if (port.contains("..")) {
            throw new IllegalArgumentException("Invalid USB printer port path.");
        }
        if (port.matches("(?i)^(COM|LPT)\\d{1,3}$")) {
            return "\\\\.\\" + port.toUpperCase(Locale.ROOT);
        }
        if (port.matches("(?i)^\\\\\\\\\\.\\\\(COM|LPT)\\d{1,3}$")) {
            return "\\\\.\\" + port.substring(4).toUpperCase(Locale.ROOT);
        }
        if (port.matches("^\\\\\\\\[A-Za-z0-9._-]+\\\\[A-Za-z0-9._ -]+$")) {
            return port;
        }
        throw new IllegalArgumentException(
                "Invalid USB port path. Use a COM/LPT port (e.g. COM3, \\\\.\\COM3) or printer share (\\\\localhost\\POS80).");
    }

    /**
     * Sends raw ESC/POS raster bytes + auto-cut directly to a USB Thermal Printer:
     * 1) If portPath is provided (e.g., COM3, \\.\COM3, \\localhost\POS80), writes directly to the port.
     * 2) Otherwise sends RAW bytes via Windows USB Print Spooler (DocFlavor.BYTE_ARRAY.AUTOSENSE).
     */
    public static void printUsbRawEscPos(String printerName, String portPath, byte[] escPosBytes) throws Exception {
        String normalized = validateAndNormalizeUsbPort(portPath);
        if (!normalized.isEmpty()) {
            try (FileOutputStream fos = new FileOutputStream(normalized)) {
                int chunk = 4096;
                for (int off = 0; off < escPosBytes.length; off += chunk) {
                    int len = Math.min(chunk, escPosBytes.length - off);
                    fos.write(escPosBytes, off, len);
                    fos.flush();
                }
                Thread.sleep(150);
                AppLogger.get().info("Printer", "USB direct port print succeeded",
                        normalized + " (" + escPosBytes.length + " bytes)");
                return;
            } catch (Exception e) {
                AppLogger.get().error("Printer", "USB direct port print failed (" + normalized + ")", e);
                throw new IOException("USB port print failed (" + normalized + "): " + e.getMessage(), e);
            }
        }

        PrintService target = findPrintService(printerName);
        if (target == null) {
            throw new IllegalArgumentException(
                    "No USB thermal printer found. Select your USB printer in Settings or enter its COM port (e.g. COM3).");
        }
        try {
            DocPrintJob job = target.createPrintJob();
            Doc doc = new SimpleDoc(escPosBytes, DocFlavor.BYTE_ARRAY.AUTOSENSE, null);
            PrintRequestAttributeSet attrs = new HashPrintRequestAttributeSet();
            attrs.add(new JobName("Fruit Wholesale POS Receipt", Locale.getDefault()));
            job.print(doc, attrs);
            AppLogger.get().info("Printer", "USB RAW ESC/POS print succeeded",
                    target.getName() + " (" + escPosBytes.length + " bytes)");
        } catch (Exception e) {
            AppLogger.get().error("Printer", "USB RAW ESC/POS print failed (" + target.getName() + ")", e);
            throw e;
        }
    }

    private static PrintService findPrintService(String printerName) {
        PrintService[] services = PrintServiceLookup.lookupPrintServices(null, null);
        if (printerName != null && !printerName.trim().isEmpty()) {
            for (PrintService ps : services) {
                if (ps.getName().equalsIgnoreCase(printerName.trim())) return ps;
            }
        }
        // Auto-detect common USB thermal printer names if user left selection blank
        for (PrintService ps : services) {
            String n = ps.getName().toLowerCase();
            if (n.contains("pos") || n.contains("thermal") || n.contains("receipt")
                    || n.contains("xprinter") || n.contains("epson") || n.contains("rongta")
                    || n.contains("58") || n.contains("80")) {
                return ps;
            }
        }
        return PrintServiceLookup.lookupDefaultPrintService();
    }

    public static void printWifiTcp(String ip, int port, byte[] escPosBytes) throws Exception {
        String trimmed = ip == null ? "" : ip.trim();
        if (trimmed.isEmpty()) throw new IllegalArgumentException("Printer IP cannot be empty.");
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(trimmed, port), 5000);
            OutputStream os = socket.getOutputStream();
            os.write(escPosBytes);
            os.flush();
            Thread.sleep(200);
            AppLogger.get().info("Printer", "Wi-Fi print succeeded", trimmed + ":" + port + " (" + escPosBytes.length + " bytes)");
        } catch (Exception e) {
            AppLogger.get().error("Printer", "Wi-Fi print failed (" + trimmed + ":" + port + ")", e);
            throw e;
        }
    }

    public static void printWindowsPrinter(BufferedImage img, String printerName) throws Exception {
        PrinterJob job = PrinterJob.getPrinterJob();
        if (printerName != null && !printerName.trim().isEmpty()) {
            for (PrintService ps : PrintServiceLookup.lookupPrintServices(null, null)) {
                if (ps.getName().equalsIgnoreCase(printerName.trim())) {
                    job.setPrintService(ps);
                    break;
                }
            }
        }
        job.setPrintable((graphics, pageFormat, pageIndex) -> {
            if (pageIndex > 0) return Printable.NO_SUCH_PAGE;
            Graphics2D g2 = (Graphics2D) graphics;
            double scale = Math.min(1.0, pageFormat.getImageableWidth() / img.getWidth());
            g2.translate(pageFormat.getImageableX(), pageFormat.getImageableY());
            g2.scale(scale, scale);
            g2.drawImage(img, 0, 0, null);
            return Printable.PAGE_EXISTS;
        });
        if (printerName == null || printerName.trim().isEmpty()) {
            if (!job.printDialog()) return;
        }
        job.print();
        AppLogger.get().info("Printer", "Windows print job sent", printerName);
    }

    public static List<String> listWindowsPrinters() {
        List<String> out = new ArrayList<>();
        for (PrintService ps : PrintServiceLookup.lookupPrintServices(null, null)) {
            out.add(ps.getName());
        }
        return out;
    }

    /**
     * Pure Java 17 single-page PDF exporter (embeds JPEG receipt image with zero external JARs).
     */
    public static void saveImageAsPdf(BufferedImage img, File target) throws IOException {
        BufferedImage rgb = new BufferedImage(img.getWidth(), img.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = rgb.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, rgb.getWidth(), rgb.getHeight());
        g.drawImage(img, 0, 0, null);
        g.dispose();

        ByteArrayOutputStream jpgOut = new ByteArrayOutputStream();
        ImageIO.write(rgb, "jpg", jpgOut);
        byte[] jpg = jpgOut.toByteArray();

        // Roll-80 width (226.77 pt) scaled proportionally to image height
        double pageW = 226.77;
        double margin = 10.0;
        double drawW = pageW - margin * 2;
        double drawH = drawW * (rgb.getHeight() / (double) Math.max(1, rgb.getWidth()));
        double pageH = drawH + margin * 2;

        String content = String.format(Locale.US, "q %.2f 0 0 %.2f %.2f %.2f cm /Im0 Do Q\n",
                drawW, drawH, margin, margin);
        byte[] contentBytes = content.getBytes(java.nio.charset.StandardCharsets.US_ASCII);

        ByteArrayOutputStream pdf = new ByteArrayOutputStream();
        List<Integer> offsets = new ArrayList<>();
        pdf.write("%PDF-1.4\n%\u00E2\u00E3\u00CF\u00D3\n".getBytes(java.nio.charset.StandardCharsets.ISO_8859_1));

        offsets.add(pdf.size());
        pdf.write("1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n".getBytes(java.nio.charset.StandardCharsets.US_ASCII));

        offsets.add(pdf.size());
        pdf.write("2 0 obj\n<< /Type /Pages /Kids [3 0 R] /Count 1 >>\nendobj\n".getBytes(java.nio.charset.StandardCharsets.US_ASCII));

        offsets.add(pdf.size());
        String pObj = String.format(Locale.US,
                "3 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 %.2f %.2f] /Resources << /XObject << /Im0 4 0 R >> >> /Contents 5 0 R >>\nendobj\n",
                pageW, pageH);
        pdf.write(pObj.getBytes(java.nio.charset.StandardCharsets.US_ASCII));

        offsets.add(pdf.size());
        String imHdr = "4 0 obj\n<< /Type /XObject /Subtype /Image /Width " + rgb.getWidth()
                + " /Height " + rgb.getHeight()
                + " /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length " + jpg.length
                + " >>\nstream\n";
        pdf.write(imHdr.getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        pdf.write(jpg);
        pdf.write("\nendstream\nendobj\n".getBytes(java.nio.charset.StandardCharsets.US_ASCII));

        offsets.add(pdf.size());
        String cHdr = "5 0 obj\n<< /Length " + contentBytes.length + " >>\nstream\n";
        pdf.write(cHdr.getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        pdf.write(contentBytes);
        pdf.write("endstream\nendobj\n".getBytes(java.nio.charset.StandardCharsets.US_ASCII));

        int xrefOffset = pdf.size();
        StringBuilder xref = new StringBuilder();
        xref.append("xref\n0 ").append(offsets.size() + 1).append("\n");
        xref.append("0000000000 65535 f \n");
        for (int off : offsets) {
            xref.append(String.format(Locale.US, "%010d 00000 n \n", off));
        }
        xref.append("trailer\n<< /Size ").append(offsets.size() + 1).append(" /Root 1 0 R >>\n");
        xref.append("startxref\n").append(xrefOffset).append("\n%%EOF\n");
        pdf.write(xref.toString().getBytes(java.nio.charset.StandardCharsets.US_ASCII));

        try (FileOutputStream fos = new FileOutputStream(target)) {
            fos.write(pdf.toByteArray());
        }
    }

    public static void showPreviewDialog(Component parent, DataStore store, BufferedImage img, String title) {
        boolean dark = store.settings.darkMode;
        Window owner = SwingUtilities.getWindowAncestor(parent);
        JDialog dlg = new JDialog(owner, title, Dialog.ModalityType.APPLICATION_MODAL);
        dlg.setSize(510, 690);
        dlg.setLocationRelativeTo(parent);
        JPanel root = new JPanel(new BorderLayout(8, 8));
        root.setBackground(UiTheme.bg(dark));

        JLabel preview = new JLabel(new ImageIcon(img));
        preview.setHorizontalAlignment(SwingConstants.CENTER);
        JScrollPane sp = UiTheme.styledScroll(preview, dark);
        sp.getViewport().setBackground(dark ? new Color(0x1E, 0x26, 0x22) : new Color(0xE8, 0xEC, 0xEA));
        root.add(sp, BorderLayout.CENTER);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 8));
        actions.setOpaque(false);
        actions.setBorder(new EmptyBorder(4, 8, 4, 8));
        BufferedImage shareImg = getShareVariant(img);
        JButton savePng = UiTheme.secondaryButton("Share / Save PNG", dark);
        savePng.addActionListener(e -> {
            JFileChooser fc = new JFileChooser();
            fc.setSelectedFile(new File(title.replaceAll("[^a-zA-Z0-9_-]", "_") + ".png"));
            if (fc.showSaveDialog(dlg) == JFileChooser.APPROVE_OPTION) {
                try {
                    ImageIO.write(shareImg, "png", fc.getSelectedFile());
                    JOptionPane.showMessageDialog(dlg, "PNG saved:\n" + fc.getSelectedFile().getAbsolutePath());
                } catch (Exception ex) {
                    JOptionPane.showMessageDialog(dlg, ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
                }
            }
        });

        JButton savePdf = UiTheme.secondaryButton("Share / Save PDF", dark);
        savePdf.addActionListener(e -> {
            JFileChooser fc = new JFileChooser();
            fc.setSelectedFile(new File(title.replaceAll("[^a-zA-Z0-9_-]", "_") + ".pdf"));
            if (fc.showSaveDialog(dlg) == JFileChooser.APPROVE_OPTION) {
                try {
                    saveImageAsPdf(shareImg, fc.getSelectedFile());
                    JOptionPane.showMessageDialog(dlg, "PDF saved:\n" + fc.getSelectedFile().getAbsolutePath());
                } catch (Exception ex) {
                    JOptionPane.showMessageDialog(dlg, ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
                }
            }
        });

        JButton printBtn = UiTheme.primaryButton(store.strings().print());
        printBtn.addActionListener(e -> {
            try {
                printUsingSettings(img, store.settings);
                JOptionPane.showMessageDialog(dlg, store.strings().t("මුද්‍රණය සාර්ථකයි!", "Print sent successfully!"));
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(dlg, ex.getMessage(), "Print Error", JOptionPane.ERROR_MESSAGE);
            }
        });

        JButton closeBtn = UiTheme.secondaryButton(store.strings().close(), dark);
        closeBtn.addActionListener(e -> dlg.dispose());

        actions.add(savePng);
        actions.add(savePdf);
        actions.add(printBtn);
        actions.add(closeBtn);
        root.add(actions, BorderLayout.SOUTH);
        dlg.setContentPane(root);
        dlg.setVisible(true);
    }

    /**
     * Interactive Test Print Preview dialog with live Bill Font Size (80%-140%) & Contrast sliders.
     */
    public static void showInteractiveTestPrintDialog(Component parent, DataStore store, Strings s) {
        boolean dark = store.settings.darkMode;
        Window owner = SwingUtilities.getWindowAncestor(parent);
        JDialog dlg = new JDialog(owner, s.t("පෙරදසුන සහ පරීක්ෂණ මුද්‍රණය", "Test Print Preview & Bill Size"), Dialog.ModalityType.APPLICATION_MODAL);
        dlg.setSize(520, 740);
        dlg.setLocationRelativeTo(parent);

        JPanel root = new JPanel(new BorderLayout(8, 8));
        root.setBackground(UiTheme.bg(dark));
        root.setBorder(new EmptyBorder(10, 12, 10, 12));

        final BufferedImage[] curImg = { renderTestPrint(store.settings, s) };
        JLabel preview = new JLabel(new ImageIcon(curImg[0]));
        preview.setHorizontalAlignment(SwingConstants.CENTER);

        JPanel controls = UiTheme.cardPanel(dark);
        controls.setLayout(new GridLayout(0, 2, 10, 6));

        JLabel fontLbl = new JLabel(s.t("බිල් අකුරු ප්‍රමාණය", "Bill Font Size") + ": " + store.settings.billFontScalePercent + "%");
        fontLbl.setFont(UiTheme.uiFont(Font.BOLD, 13));
        fontLbl.setForeground(UiTheme.text(dark));
        JSlider fontSl = new JSlider(80, 140, Math.max(80, Math.min(140, store.settings.billFontScalePercent)));
        fontSl.setMajorTickSpacing(10);
        fontSl.setMinorTickSpacing(5);
        fontSl.setSnapToTicks(true);
        fontSl.setOpaque(false);

        JLabel contrastLbl = new JLabel(s.t("මුද්‍රණ තදබලය", "Print Contrast") + ": " + store.settings.printContrast + "%");
        contrastLbl.setFont(UiTheme.uiFont(Font.BOLD, 13));
        contrastLbl.setForeground(UiTheme.text(dark));
        JSlider contrastSl = new JSlider(0, 100, Math.max(0, Math.min(100, store.settings.printContrast)));
        contrastSl.setOpaque(false);

        Runnable rerender = () -> {
            store.settings.billFontScalePercent = fontSl.getValue();
            store.settings.printContrast = contrastSl.getValue();
            fontLbl.setText(s.t("බිල් අකුරු ප්‍රමාණය", "Bill Font Size") + ": " + store.settings.billFontScalePercent + "%");
            contrastLbl.setText(s.t("මුද්‍රණ තදබලය", "Print Contrast") + ": " + store.settings.printContrast + "%");
            curImg[0] = renderTestPrint(store.settings, s);
            preview.setIcon(new ImageIcon(curImg[0]));
            preview.revalidate();
            preview.repaint();
            store.save();
        };

        fontSl.addChangeListener(e -> {
            fontLbl.setText(s.t("බිල් අකුරු ප්‍රමාණය", "Bill Font Size") + ": " + fontSl.getValue() + "%");
            if (!fontSl.getValueIsAdjusting()) rerender.run();
        });
        contrastSl.addChangeListener(e -> {
            contrastLbl.setText(s.t("මුද්‍රණ තදබලය", "Print Contrast") + ": " + contrastSl.getValue() + "%");
            if (!contrastSl.getValueIsAdjusting()) rerender.run();
        });

        controls.add(fontLbl); controls.add(fontSl);
        controls.add(contrastLbl); controls.add(contrastSl);
        root.add(controls, BorderLayout.NORTH);

        JScrollPane sp = UiTheme.styledScroll(preview, dark);
        sp.getViewport().setBackground(dark ? new Color(0x1E, 0x26, 0x22) : new Color(0xE8, 0xEC, 0xEA));
        root.add(sp, BorderLayout.CENTER);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 6));
        actions.setOpaque(false);
        JButton printBtn = UiTheme.primaryButton(s.print());
        printBtn.addActionListener(e -> {
            try {
                printUsingSettings(curImg[0], store.settings);
                JOptionPane.showMessageDialog(dlg, s.t("මුද්‍රණය සාර්ථකයි!", "Test print sent successfully!"));
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(dlg, ex.getMessage(), "Print Error", JOptionPane.ERROR_MESSAGE);
            }
        });
        JButton closeBtn = UiTheme.secondaryButton(s.close(), dark);
        closeBtn.addActionListener(e -> dlg.dispose());
        actions.add(printBtn);
        actions.add(closeBtn);
        root.add(actions, BorderLayout.SOUTH);

        dlg.setContentPane(root);
        dlg.setVisible(true);
    }
}
