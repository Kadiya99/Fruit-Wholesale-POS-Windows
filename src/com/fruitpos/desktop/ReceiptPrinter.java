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

    private ReceiptPrinter() {}

    public static final class Line {
        final String left;
        final String right;
        final boolean bold;
        final boolean center;
        final boolean divider;
        final int fontSize;

        static Line text(String t, int size, boolean bold, boolean center) {
            return new Line(t, null, bold, center, false, size);
        }
        static Line kv(String k, String v, int size, boolean bold) {
            return new Line(k, v, bold, false, false, size);
        }
        static Line hr() { return new Line(null, null, false, false, true, 12); }

        Line(String l, String r, boolean bold, boolean center, boolean divider, int size) {
            this.left = l; this.right = r; this.bold = bold; this.center = center;
            this.divider = divider; this.fontSize = size;
        }
    }

    private static boolean isWalkInCustomer(Integer customerId, String customerName) {
        if (customerId == null) return true;
        String norm = customerName == null ? "" : customerName.trim().toLowerCase();
        return norm.isEmpty()
                || "walk-in customer".equals(norm)
                || "walk-in".equals(norm)
                || "සාමාන්‍ය ගැනුම්කරු".equals(norm);
    }

    public static BufferedImage renderSaleReceipt(Sale sale, ShopSettings settings, Strings s) {
        int width = settings.paperWidthMm == 58 ? 384 : 576;
        List<Line> lines = new ArrayList<>();
        addHeader(lines, settings, width);
        lines.add(Line.hr());
        lines.add(Line.kv(s.t("බිල් අංකය", "Bill No"), sale.invoiceNo, 18, true));
        lines.add(Line.kv(DATE_FMT.format(Models.parseIso(sale.createdAt)),
                TIME_FMT.format(Models.parseIso(sale.createdAt)), 16, false));
        if (!isWalkInCustomer(sale.customerId, sale.customerName)) {
            lines.add(Line.text(sale.customerName, 20, true, true));
        }
        lines.add(Line.hr());

        for (SaleItem it : sale.items) {
            String fruit = Models.resolveFruitForLang(it.fruitName, settings.language);
            String qty = it.pricedByBox ? (it.crates + "Bx") : (String.format("%.1fKg", it.weightKg));
            lines.add(Line.text(fruit + " (" + it.batchCode + ")", 16, true, false));
            lines.add(Line.kv("  " + qty + " x Rs." + String.format("%.0f", it.unitPrice),
                    "Rs. " + UiTheme.money(it.lineTotal), 16, false));
        }
        lines.add(Line.hr());
        if (sale.totalBoxes() > 0) {
            lines.add(Line.kv(s.t("පෙට්ටි ගණන", "Boxes"), String.valueOf(sale.totalBoxes()), 16, false));
        }
        if (sale.laborCharge > 0 || sale.transportCharge > 0 || sale.discount > 0) {
            lines.add(Line.kv(s.t("අයිතම එකතුව", "Items Subtotal"), "Rs. " + UiTheme.money(sale.itemsSubtotal()), 16, false));
            if (sale.laborCharge > 0)
                lines.add(Line.kv(s.laborFee(), "+ Rs. " + UiTheme.money(sale.laborCharge), 16, false));
            if (sale.transportCharge > 0)
                lines.add(Line.kv(s.transportFee(), "+ Rs. " + UiTheme.money(sale.transportCharge), 16, false));
            if (sale.discount > 0)
                lines.add(Line.kv(s.discount(), "- Rs. " + UiTheme.money(sale.discount), 16, false));
        }
        lines.add(Line.kv(s.t("මුළු එකතුව", "Grand Total"), "Rs. " + UiTheme.money(sale.totalAmount), 22, true));
        lines.add(Line.kv(s.t("ගෙවූ මුදල", "Paid"), "Rs. " + UiTheme.money(sale.effectivePaidAmount()), 17, false));
        if (sale.remainingBalance() > 0.001) {
            lines.add(Line.kv(s.t("ඉතිරි ණය", "Balance Due"), "Rs. " + UiTheme.money(sale.remainingBalance()), 18, true));
        }
        lines.add(Line.kv(s.t("ගෙවීම් ක්‍රමය", "Payment Mode"), sale.paymentMode.toUpperCase(), 16, false));
        lines.add(Line.hr());
        addFooter(lines, settings);
        return composeBitmap(width, settings, lines);
    }

    public static BufferedImage renderLaborReceipt(LaborPayment lp, ShopSettings settings, Strings s) {
        int width = settings.paperWidthMm == 58 ? 384 : 576;
        List<Line> lines = new ArrayList<>();
        addHeader(lines, settings, width);
        lines.add(Line.hr());
        lines.add(Line.text(s.laborPayment(), 20, true, true));
        lines.add(Line.kv("Voucher", lp.voucherNo, 17, true));
        lines.add(Line.kv(DATE_FMT.format(Models.parseIso(lp.paidAt)),
                TIME_FMT.format(Models.parseIso(lp.paidAt)), 16, false));
        lines.add(Line.text(lp.workerName, 20, true, true));
        lines.add(Line.hr());
        lines.add(Line.kv(s.t("මුදල", "Amount"), "Rs. " + UiTheme.money(lp.amount), 22, true));
        if (!lp.notes.isEmpty()) lines.add(Line.text("Notes: " + lp.notes, 16, false, false));
        lines.add(Line.hr());
        addFooter(lines, settings);
        return composeBitmap(width, settings, lines);
    }

    public static BufferedImage renderCreditPaymentReceipt(CreditPayment cp, ShopSettings settings, Strings s) {
        int width = settings.paperWidthMm == 58 ? 384 : 576;
        List<Line> lines = new ArrayList<>();
        addHeader(lines, settings, width);
        lines.add(Line.hr());
        lines.add(Line.text(s.t("ණය ගෙවීමේ රිසිට්පත", "CREDIT PAYMENT RECEIPT"), 20, true, true));
        lines.add(Line.kv("Receipt", cp.receiptNo, 17, true));
        lines.add(Line.text(cp.customerName, 19, true, true));
        lines.add(Line.hr());
        lines.add(Line.kv(s.t("පෙර ණය", "Prev Balance"), "Rs. " + UiTheme.money(cp.previousBalance), 17, false));
        lines.add(Line.kv(s.t("ගෙවූ මුදල", "Paid Amount"), "Rs. " + UiTheme.money(cp.amount), 20, true));
        lines.add(Line.kv(s.t("ඉතිරි ණය", "Remaining"), "Rs. " + UiTheme.money(cp.remainingBalance), 18, true));
        lines.add(Line.hr());
        addFooter(lines, settings);
        return composeBitmap(width, settings, lines);
    }

    public static BufferedImage renderReturnReceipt(SaleReturn sr, ShopSettings settings, Strings s) {
        int width = settings.paperWidthMm == 58 ? 384 : 576;
        List<Line> lines = new ArrayList<>();
        addHeader(lines, settings, width);
        lines.add(Line.hr());
        lines.add(Line.text(s.t("භාණ්ඩ ආපසු රිසිට්පත", "ITEM RETURN RECEIPT"), 20, true, true));
        lines.add(Line.kv("Return No", sr.returnNo, 17, true));
        lines.add(Line.kv("Original Bill", sr.invoiceNo, 16, false));
        if (!isWalkInCustomer(sr.customerId, sr.customerName)) {
            lines.add(Line.text(sr.customerName, 18, true, true));
        }
        lines.add(Line.hr());
        lines.add(Line.text(Models.resolveFruitForLang(sr.fruitName, settings.language) + " (" + sr.batchCode + ")", 17, true, false));
        lines.add(Line.kv("Refund", "Rs. " + UiTheme.money(sr.returnAmount), 20, true));
        lines.add(Line.kv("Mode", sr.refundMode, 16, false));
        if (!sr.reason.isEmpty()) lines.add(Line.text("Reason: " + sr.reason, 15, false, false));
        lines.add(Line.hr());
        addFooter(lines, settings);
        return composeBitmap(width, settings, lines);
    }

    public static BufferedImage renderSettlementReceipt(VendorSettlement st, ShopSettings settings, Strings s) {
        int width = settings.paperWidthMm == 58 ? 384 : 576;
        List<Line> lines = new ArrayList<>();
        addHeader(lines, settings, width);
        lines.add(Line.hr());
        lines.add(Line.text(s.t("වෙන්ඩර් ගිණුම් පියවීම", "VENDOR SETTLEMENT"), 20, true, true));
        lines.add(Line.kv("Settlement", st.settlementNo, 17, true));
        lines.add(Line.text(st.vendorName, 20, true, true));
        lines.add(Line.hr());
        lines.add(Line.kv(s.t("මුළු විකුණුම්", "Gross Sales"), "Rs. " + UiTheme.money(st.grossSales), 17, false));
        lines.add(Line.kv(s.t("කොමිස්", "Commission"), "- Rs. " + UiTheme.money(st.commissionAmount), 17, false));
        if (st.laborCharge > 0)
            lines.add(Line.kv(s.laborFee(), "- Rs. " + UiTheme.money(st.laborCharge), 16, false));
        if (st.transportCharge > 0)
            lines.add(Line.kv(s.transportFee(), "- Rs. " + UiTheme.money(st.transportCharge), 16, false));
        lines.add(Line.hr());
        lines.add(Line.kv(s.t("ශුද්ධ මුදල", "Net Payable"), "Rs. " + UiTheme.money(st.netPayable), 22, true));
        lines.add(Line.hr());
        addFooter(lines, settings);
        return composeBitmap(width, settings, lines);
    }

    public static BufferedImage renderReportReceipt(String title, String dateStr, List<String> rows, ShopSettings settings) {
        int width = settings.paperWidthMm == 58 ? 384 : 576;
        List<Line> lines = new ArrayList<>();
        addHeader(lines, settings, width);
        lines.add(Line.hr());
        lines.add(Line.text(title, 20, true, true));
        lines.add(Line.kv("Date", dateStr, 16, false));
        lines.add(Line.hr());
        for (String r : rows) {
            int sep = r.indexOf(": ");
            if (sep > 0 && r.length() < 48) {
                lines.add(Line.kv(r.substring(0, sep), r.substring(sep + 2), 16, r.startsWith("Total") || r.contains("Cash in Hand")));
            } else {
                lines.add(Line.text(r, 15, false, false));
            }
        }
        lines.add(Line.hr());
        addFooter(lines, settings);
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

    private static void addHeader(List<Line> lines, ShopSettings settings, int width) {
        if (!settings.showShopDetailsOnBill && !settings.thermalHeaderPath.isEmpty()) return;
        lines.add(Line.text(settings.activeShopName(), width > 400 ? 24 : 19, true, true));
        if (!settings.address.trim().isEmpty()) {
            lines.add(Line.text(settings.address.trim(), width > 400 ? 16 : 13, false, true));
        }
        String tel = settings.formattedPhones();
        if (!tel.isEmpty()) {
            lines.add(Line.text("Tel: " + tel, width > 400 ? 16 : 13, false, true));
        }
    }

    private static void addFooter(List<Line> lines, ShopSettings settings) {
        String footer = settings.activeFooter().trim();
        if (footer.isEmpty()) footer = "Thank you! Come again.";
        for (String l : footer.split("\\r?\\n")) {
            if (!l.trim().isEmpty()) {
                lines.add(Line.text(l.trim(), (int) Math.max(13, Math.min(26, settings.footerFontSize)), settings.footerBold, true));
            }
        }
    }

    private static BufferedImage composeBitmap(int width, ShopSettings settings, List<Line> lines) {
        BufferedImage headerImg = null;
        int headerH = 0;
        if (settings.thermalHeaderPath != null && !settings.thermalHeaderPath.trim().isEmpty()) {
            try {
                File f = new File(settings.thermalHeaderPath);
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

        int estHeight = headerH + 40;
        for (Line l : lines) {
            estHeight += l.divider ? 14 : (l.fontSize + 14);
        }

        BufferedImage img = new BufferedImage(width, Math.max(120, estHeight), BufferedImage.TYPE_INT_RGB);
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
        for (Line l : lines) {
            if (l.divider) {
                y += 4;
                g.drawLine(pad, y, width - pad, y);
                y += 10;
                continue;
            }
            Font font = UiTheme.uiFont(l.bold ? Font.BOLD : Font.PLAIN, l.fontSize);
            g.setFont(font);
            FontMetrics fm = g.getFontMetrics();
            y += fm.getAscent();
            if (l.right != null) {
                g.drawString(l.left, pad, y);
                int rw = fm.stringWidth(l.right);
                g.drawString(l.right, Math.max(pad, width - pad - rw), y);
            } else if (l.center) {
                int tw = fm.stringWidth(l.left);
                g.drawString(l.left, Math.max(pad, (width - tw) / 2), y);
            } else {
                g.drawString(l.left, pad, y);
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
     * Sends raw ESC/POS raster bytes + auto-cut directly to a USB Thermal Printer:
     * 1) If portPath is provided (e.g., COM3, \\.\COM3, \\localhost\POS80), writes directly to the port.
     * 2) Otherwise sends RAW bytes via Windows USB Print Spooler (DocFlavor.BYTE_ARRAY.AUTOSENSE).
     */
    public static void printUsbRawEscPos(String printerName, String portPath, byte[] escPosBytes) throws Exception {
        String port = portPath == null ? "" : portPath.trim();
        if (!port.isEmpty()) {
            String normalized = port.matches("(?i)^COM\\d+$") ? ("\\\\.\\" + port.toUpperCase()) : port;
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

    public static void showPreviewDialog(Component parent, DataStore store, BufferedImage img, String title) {
        boolean dark = store.settings.darkMode;
        Window owner = SwingUtilities.getWindowAncestor(parent);
        JDialog dlg = new JDialog(owner, title, Dialog.ModalityType.APPLICATION_MODAL);
        dlg.setSize(480, 680);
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
        JButton savePng = UiTheme.secondaryButton("Save PNG", dark);
        savePng.addActionListener(e -> {
            JFileChooser fc = new JFileChooser();
            fc.setSelectedFile(new File(title.replaceAll("[^a-zA-Z0-9_-]", "_") + ".png"));
            if (fc.showSaveDialog(dlg) == JFileChooser.APPROVE_OPTION) {
                try {
                    ImageIO.write(img, "png", fc.getSelectedFile());
                    JOptionPane.showMessageDialog(dlg, "Saved: " + fc.getSelectedFile().getAbsolutePath());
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
        actions.add(printBtn);
        actions.add(closeBtn);
        root.add(actions, BorderLayout.SOUTH);
        dlg.setContentPane(root);
        dlg.setVisible(true);
    }
}
