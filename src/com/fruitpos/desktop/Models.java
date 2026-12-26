package com.fruitpos.desktop;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Domain models matching the exact schema of Fruit Wholesale POS (Android v1.1.2)
 * so JSON backups are 100% portable between Android and Windows (.jar).
 */
public final class Models {
    private Models() {}

    public static final String APP_VERSION = "1.2.5";

    public static String nowIso() {
        return LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
    }

    public static LocalDateTime parseIso(String raw) {
        if (raw == null || raw.trim().isEmpty()) return LocalDateTime.now();
        try {
            String clean = raw.trim();
            if (clean.endsWith("Z")) clean = clean.substring(0, clean.length() - 1);
            int plus = clean.indexOf('+');
            if (plus > 10) clean = clean.substring(0, plus);
            return LocalDateTime.parse(clean);
        } catch (Exception e) {
            return LocalDateTime.now();
        }
    }

    public static String resolveFruitForLang(String combined, String lang) {
        if (combined == null) return "";
        String[] parts = combined.split(" / ");
        if (parts.length >= 2) {
            return "en".equals(lang) ? parts[1].trim() : parts[0].trim();
        }
        return combined.trim();
    }

    public static final List<String> DEFAULT_FRUITS = Arrays.asList(
        "අඹ (කර්තකොලොම්බන්) / Mango (Karthakolomban)",
        "අඹ (විලාඩ්) / Mango (Willard)",
        "කෙසෙල් (ඇඹුල්) / Banana (Ambul)",
        "කෙසෙල් (කෝලිකුට්ටු) / Banana (Kolikuttu)",
        "කෙසෙල් (සීනි) / Banana (Seeni)",
        "ගස්ලබු (රෙඩ් ලේඩි) / Papaya (Red Lady)",
        "අන්නාසි / Pineapple",
        "දොඩම් / Orange",
        "කොමඩු / Watermelon",
        "අලිගැටපේර / Avocado",
        "පේර / Guava"
    );

    public static final class FruitCatalogItem {
        public int id;
        public String name;
        public String nameSi;
        public String nameEn;
        public String createdAt;

        public Map<String, Object> toMap() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", id);
            m.put("name", name);
            m.put("name_si", nameSi);
            m.put("name_en", nameEn);
            m.put("created_at", createdAt);
            return m;
        }

        public static FruitCatalogItem fromMap(Map<String, Object> m) {
            FruitCatalogItem f = new FruitCatalogItem();
            f.id = MiniJson.numInt(m, "id", 0);
            f.name = MiniJson.str(m, "name", "");
            f.nameSi = MiniJson.str(m, "name_si", "");
            f.nameEn = MiniJson.str(m, "name_en", "");
            if (f.nameSi.isEmpty() && f.nameEn.isEmpty() && !f.name.isEmpty()) {
                String[] parts = f.name.split(" / ");
                f.nameSi = parts[0].trim();
                f.nameEn = parts.length > 1 ? parts[1].trim() : parts[0].trim();
            }
            f.createdAt = MiniJson.str(m, "created_at", nowIso());
            return f;
        }
    }

    public static final class Vendor {
        public int id;
        public String name = "";
        public String phone = "";
        public String area = "";
        public String createdAt = nowIso();

        public String displayNameWithArea() {
            return area != null && !area.trim().isEmpty() ? name + " (" + area.trim() + ")" : name;
        }

        public Map<String, Object> toMap() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", id);
            m.put("name", name);
            m.put("phone", phone);
            m.put("area", area);
            m.put("created_at", createdAt);
            return m;
        }

        public static Vendor fromMap(Map<String, Object> m) {
            Vendor v = new Vendor();
            v.id = MiniJson.numInt(m, "id", 0);
            v.name = MiniJson.str(m, "name", "");
            v.phone = MiniJson.str(m, "phone", "");
            v.area = MiniJson.str(m, "area", "");
            v.createdAt = MiniJson.str(m, "created_at", nowIso());
            return v;
        }
    }

    public static final class FruitBatch {
        public int id;
        public String batchCode = "";
        public int vendorId;
        public String vendorName = "";
        public String vendorArea = "";
        public String fruitName = "";
        public String quality = "";
        public String stockUnit = "kg"; // kg | boxes
        public String stockSource = "vendor"; // vendor | purchased
        public double purchaseUnitCost;
        public double purchaseTotalCost;
        public String supplierName = "";
        public double initialWeightKg;
        public double remainingWeightKg;
        public int initialCrates;
        public int remainingCrates;
        public String notes = "";
        public boolean isClosed;
        public double damagedWeightKg;
        public int damagedCrates;
        public String damageNotes = "";
        public Integer damageSettlementId;
        public String receivedAt = nowIso();

        public boolean isBoxes() { return "boxes".equals(stockUnit); }
        public boolean isPurchased() { return "purchased".equals(stockSource); }
        public boolean hasDamage() {
            return isBoxes() ? damagedCrates > 0 : damagedWeightKg > 0.001;
        }
        public boolean hasRemainingStock() {
            return !isClosed && (isBoxes() ? remainingCrates > 0 : remainingWeightKg > 0.001);
        }
        public String vendorDisplayName() {
            return vendorArea != null && !vendorArea.trim().isEmpty()
                    ? vendorName + " (" + vendorArea.trim() + ")" : vendorName;
        }
        public String sourceDisplayName() {
            return supplierName != null && !supplierName.trim().isEmpty()
                    ? supplierName.trim() : vendorDisplayName();
        }

        public Map<String, Object> toMap() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", id);
            m.put("batch_code", batchCode);
            m.put("vendor_id", vendorId);
            m.put("fruit_name", fruitName);
            m.put("quality", quality);
            m.put("stock_unit", stockUnit);
            m.put("stock_source", stockSource);
            m.put("purchase_unit_cost", purchaseUnitCost);
            m.put("purchase_total_cost", purchaseTotalCost);
            m.put("supplier_name", supplierName);
            m.put("initial_weight_kg", initialWeightKg);
            m.put("remaining_weight_kg", remainingWeightKg);
            m.put("initial_crates", initialCrates);
            m.put("remaining_crates", remainingCrates);
            m.put("notes", notes);
            m.put("is_closed", isClosed ? 1 : 0);
            m.put("damaged_weight_kg", damagedWeightKg);
            m.put("damaged_crates", damagedCrates);
            m.put("damage_notes", damageNotes);
            m.put("damage_settlement_id", damageSettlementId);
            m.put("received_at", receivedAt);
            return m;
        }

        public static FruitBatch fromMap(Map<String, Object> m) {
            FruitBatch b = new FruitBatch();
            b.id = MiniJson.numInt(m, "id", 0);
            b.batchCode = MiniJson.str(m, "batch_code", "");
            b.vendorId = MiniJson.numInt(m, "vendor_id", 0);
            b.vendorName = MiniJson.str(m, "vendor_name", "");
            b.vendorArea = MiniJson.str(m, "vendor_area", "");
            b.fruitName = MiniJson.str(m, "fruit_name", "");
            b.quality = MiniJson.str(m, "quality", "");
            b.stockUnit = MiniJson.str(m, "stock_unit", "kg");
            b.stockSource = MiniJson.str(m, "stock_source", "vendor");
            b.purchaseUnitCost = MiniJson.numDouble(m, "purchase_unit_cost", 0.0);
            b.purchaseTotalCost = MiniJson.numDouble(m, "purchase_total_cost", 0.0);
            b.supplierName = MiniJson.str(m, "supplier_name", "");
            b.initialWeightKg = MiniJson.numDouble(m, "initial_weight_kg", 0.0);
            b.remainingWeightKg = MiniJson.numDouble(m, "remaining_weight_kg", 0.0);
            b.initialCrates = MiniJson.numInt(m, "initial_crates", 0);
            b.remainingCrates = MiniJson.numInt(m, "remaining_crates", 0);
            b.notes = MiniJson.str(m, "notes", "");
            b.isClosed = MiniJson.bool(m, "is_closed", false);
            b.damagedWeightKg = MiniJson.numDouble(m, "damaged_weight_kg", 0.0);
            b.damagedCrates = MiniJson.numInt(m, "damaged_crates", 0);
            b.damageNotes = MiniJson.str(m, "damage_notes", "");
            b.damageSettlementId = MiniJson.numIntNullable(m, "damage_settlement_id");
            b.receivedAt = MiniJson.str(m, "received_at", nowIso());
            return b;
        }
    }

    public static final class Customer {
        public int id;
        public String name = "";
        public String phone = "";
        public String shopName = "";
        public double creditLimit;
        public double outstandingBalance;
        public String createdAt = nowIso();

        public String displayLabel() {
            return shopName != null && !shopName.trim().isEmpty()
                    ? name + " (" + shopName.trim() + ")" : name;
        }

        public boolean isOverLimit() {
            return creditLimit > 0 && outstandingBalance > creditLimit;
        }

        public Map<String, Object> toMap() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", id);
            m.put("name", name);
            m.put("phone", phone);
            m.put("shop_name", shopName);
            m.put("credit_limit", creditLimit);
            m.put("outstanding_balance", outstandingBalance);
            m.put("created_at", createdAt);
            return m;
        }

        public static Customer fromMap(Map<String, Object> m) {
            Customer c = new Customer();
            c.id = MiniJson.numInt(m, "id", 0);
            c.name = MiniJson.str(m, "name", "");
            c.phone = MiniJson.str(m, "phone", "");
            c.shopName = MiniJson.str(m, "shop_name", "");
            c.creditLimit = MiniJson.numDouble(m, "credit_limit", 0.0);
            c.outstandingBalance = MiniJson.numDouble(m, "outstanding_balance", 0.0);
            c.createdAt = MiniJson.str(m, "created_at", nowIso());
            return c;
        }
    }

    public static final class SaleItem {
        public int id;
        public int saleId;
        public int batchId;
        public String batchCode = "";
        public int vendorId;
        public String vendorName = "";
        public String fruitName = "";
        public double weightKg;
        public int crates;
        public boolean pricedByBox;
        public double unitPrice;
        public double lineTotal;
        public double commissionAmount;
        public double vendorAmount;
        public Integer settlementId;

        public Map<String, Object> toMap() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", id);
            m.put("sale_id", saleId);
            m.put("batch_id", batchId);
            m.put("batch_code", batchCode);
            m.put("vendor_id", vendorId);
            m.put("fruit_name", fruitName);
            m.put("weight_kg", weightKg);
            m.put("crates", crates);
            m.put("priced_by_box", pricedByBox ? 1 : 0);
            m.put("unit_price", unitPrice);
            m.put("line_total", lineTotal);
            m.put("commission_amount", commissionAmount);
            m.put("vendor_amount", vendorAmount);
            m.put("settlement_id", settlementId);
            return m;
        }

        public static SaleItem fromMap(Map<String, Object> m) {
            SaleItem it = new SaleItem();
            it.id = MiniJson.numInt(m, "id", 0);
            it.saleId = MiniJson.numInt(m, "sale_id", 0);
            it.batchId = MiniJson.numInt(m, "batch_id", 0);
            it.batchCode = MiniJson.str(m, "batch_code", "");
            it.vendorId = MiniJson.numInt(m, "vendor_id", 0);
            it.vendorName = MiniJson.str(m, "vendor_name", "");
            it.fruitName = MiniJson.str(m, "fruit_name", "");
            it.weightKg = MiniJson.numDouble(m, "weight_kg", 0.0);
            it.crates = MiniJson.numInt(m, "crates", 0);
            it.pricedByBox = MiniJson.bool(m, "priced_by_box", it.weightKg <= 0.001 && it.crates > 0);
            it.unitPrice = MiniJson.numDouble(m, "unit_price", 0.0);
            it.lineTotal = MiniJson.numDouble(m, "line_total", 0.0);
            it.commissionAmount = MiniJson.numDouble(m, "commission_amount", 0.0);
            it.vendorAmount = MiniJson.numDouble(m, "vendor_amount", 0.0);
            it.settlementId = MiniJson.numIntNullable(m, "settlement_id");
            return it;
        }
    }

    public static final class Sale {
        public int id;
        public String invoiceNo = "";
        public Integer customerId;
        public String customerName = "";
        public String paymentMode = "cash"; // cash | bank | credit | partial
        public boolean isCheque;
        public String chequeNo = "";
        public boolean includePreviousBalance;
        public double previousCustomerBalance;
        public double laborCharge;
        public double transportCharge;
        public double discount;
        public double totalAmount;
        public double paidAmount;
        public double balanceAmount;
        public double settledCreditAmount;
        public double commissionTotal;
        public String notes = "";
        public String createdAt = nowIso();
        public List<SaleItem> items = new ArrayList<>();

        public double itemsSubtotal() {
            double s = 0;
            for (SaleItem i : items) s += i.lineTotal;
            return s;
        }

        public int totalBoxes() {
            int c = 0;
            for (SaleItem i : items) c += i.crates;
            return c;
        }

        public double remainingBalance() {
            return Math.max(0.0, Math.min(balanceAmount, balanceAmount - settledCreditAmount));
        }

        public double effectivePaidAmount() {
            return Math.max(0.0, Math.min(totalAmount, paidAmount + settledCreditAmount));
        }

        public boolean isCreditSettled() {
            return balanceAmount > 0.001 && remainingBalance() <= 0.001;
        }

        public Map<String, Object> toMap() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", id);
            m.put("invoice_no", invoiceNo);
            m.put("customer_id", customerId);
            m.put("customer_name", customerName);
            m.put("payment_mode", paymentMode);
            m.put("is_cheque", isCheque ? 1 : 0);
            m.put("cheque_no", chequeNo);
            m.put("include_previous_balance", includePreviousBalance ? 1 : 0);
            m.put("previous_customer_balance", previousCustomerBalance);
            m.put("labor_charge", laborCharge);
            m.put("transport_charge", transportCharge);
            m.put("discount", discount);
            m.put("total_amount", totalAmount);
            m.put("paid_amount", paidAmount);
            m.put("balance_amount", balanceAmount);
            m.put("settled_credit_amount", settledCreditAmount);
            m.put("commission_total", commissionTotal);
            m.put("notes", notes);
            m.put("created_at", createdAt);
            return m;
        }

        public static Sale fromMap(Map<String, Object> m) {
            Sale s = new Sale();
            s.id = MiniJson.numInt(m, "id", 0);
            s.invoiceNo = MiniJson.str(m, "invoice_no", "");
            s.customerId = MiniJson.numIntNullable(m, "customer_id");
            s.customerName = MiniJson.str(m, "customer_name", "");
            s.paymentMode = MiniJson.str(m, "payment_mode", "cash");
            s.isCheque = MiniJson.bool(m, "is_cheque", false);
            s.chequeNo = MiniJson.str(m, "cheque_no", "");
            s.includePreviousBalance = MiniJson.bool(m, "include_previous_balance", false);
            s.previousCustomerBalance = MiniJson.numDouble(m, "previous_customer_balance", 0.0);
            s.laborCharge = MiniJson.numDouble(m, "labor_charge", 0.0);
            s.transportCharge = MiniJson.numDouble(m, "transport_charge", 0.0);
            s.discount = MiniJson.numDouble(m, "discount", 0.0);
            s.totalAmount = MiniJson.numDouble(m, "total_amount", 0.0);
            s.paidAmount = MiniJson.numDouble(m, "paid_amount", 0.0);
            s.balanceAmount = MiniJson.numDouble(m, "balance_amount", 0.0);
            s.settledCreditAmount = MiniJson.numDouble(m, "settled_credit_amount", 0.0);
            s.commissionTotal = MiniJson.numDouble(m, "commission_total", 0.0);
            s.notes = MiniJson.str(m, "notes", "");
            s.createdAt = MiniJson.str(m, "created_at", nowIso());
            return s;
        }
    }

    public static final class SaleReturn {
        public int id;
        public String returnNo = "";
        public int saleId;
        public String invoiceNo = "";
        public int saleItemId;
        public int batchId;
        public String batchCode = "";
        public int vendorId;
        public String vendorName = "";
        public Integer customerId;
        public String customerName = "";
        public String fruitName = "";
        public double weightKg;
        public int crates;
        public double unitPrice;
        public double returnAmount;
        public double commissionReversed;
        public double vendorDeducted;
        public String refundMode = "cash"; // cash | reduce_credit
        public boolean restockBatch = true;
        public String reason = "";
        public Integer settlementId;
        public String createdAt = nowIso();

        public Map<String, Object> toMap() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", id);
            m.put("return_no", returnNo);
            m.put("sale_id", saleId);
            m.put("invoice_no", invoiceNo);
            m.put("sale_item_id", saleItemId);
            m.put("batch_id", batchId);
            m.put("batch_code", batchCode);
            m.put("vendor_id", vendorId);
            m.put("customer_id", customerId);
            m.put("customer_name", customerName);
            m.put("fruit_name", fruitName);
            m.put("weight_kg", weightKg);
            m.put("crates", crates);
            m.put("unit_price", unitPrice);
            m.put("return_amount", returnAmount);
            m.put("commission_reversed", commissionReversed);
            m.put("vendor_deducted", vendorDeducted);
            m.put("refund_mode", refundMode);
            m.put("restock_batch", restockBatch ? 1 : 0);
            m.put("reason", reason);
            m.put("settlement_id", settlementId);
            m.put("created_at", createdAt);
            return m;
        }

        public static SaleReturn fromMap(Map<String, Object> m) {
            SaleReturn r = new SaleReturn();
            r.id = MiniJson.numInt(m, "id", 0);
            r.returnNo = MiniJson.str(m, "return_no", "");
            r.saleId = MiniJson.numInt(m, "sale_id", 0);
            r.invoiceNo = MiniJson.str(m, "invoice_no", "");
            r.saleItemId = MiniJson.numInt(m, "sale_item_id", 0);
            r.batchId = MiniJson.numInt(m, "batch_id", 0);
            r.batchCode = MiniJson.str(m, "batch_code", "");
            r.vendorId = MiniJson.numInt(m, "vendor_id", 0);
            r.vendorName = MiniJson.str(m, "vendor_name", "");
            r.customerId = MiniJson.numIntNullable(m, "customer_id");
            r.customerName = MiniJson.str(m, "customer_name", "");
            r.fruitName = MiniJson.str(m, "fruit_name", "");
            r.weightKg = MiniJson.numDouble(m, "weight_kg", 0.0);
            r.crates = MiniJson.numInt(m, "crates", 0);
            r.unitPrice = MiniJson.numDouble(m, "unit_price", 0.0);
            r.returnAmount = MiniJson.numDouble(m, "return_amount", 0.0);
            r.commissionReversed = MiniJson.numDouble(m, "commission_reversed", 0.0);
            r.vendorDeducted = MiniJson.numDouble(m, "vendor_deducted", 0.0);
            r.refundMode = MiniJson.str(m, "refund_mode", "cash");
            r.restockBatch = MiniJson.bool(m, "restock_batch", true);
            r.reason = MiniJson.str(m, "reason", "");
            r.settlementId = MiniJson.numIntNullable(m, "settlement_id");
            r.createdAt = MiniJson.str(m, "created_at", nowIso());
            return r;
        }
    }

    public static final class CreditPayment {
        public int id;
        public String receiptNo = "";
        public int customerId;
        public String customerName = "";
        public double amount;
        public double previousBalance;
        public double remainingBalance;
        public String notes = "";
        public String paidAt = nowIso();

        public Map<String, Object> toMap() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", id);
            m.put("receipt_no", receiptNo);
            m.put("customer_id", customerId);
            m.put("amount", amount);
            m.put("previous_balance", previousBalance);
            m.put("remaining_balance", remainingBalance);
            m.put("notes", notes);
            m.put("paid_at", paidAt);
            return m;
        }

        public static CreditPayment fromMap(Map<String, Object> m) {
            CreditPayment p = new CreditPayment();
            p.id = MiniJson.numInt(m, "id", 0);
            p.receiptNo = MiniJson.str(m, "receipt_no", "");
            p.customerId = MiniJson.numInt(m, "customer_id", 0);
            p.customerName = MiniJson.str(m, "customer_name", "");
            p.amount = MiniJson.numDouble(m, "amount", 0.0);
            p.previousBalance = MiniJson.numDouble(m, "previous_balance", 0.0);
            p.remainingBalance = MiniJson.numDouble(m, "remaining_balance", 0.0);
            p.notes = MiniJson.str(m, "notes", "");
            p.paidAt = MiniJson.str(m, "paid_at", nowIso());
            return p;
        }
    }

    public static final class OldCreditEntry {
        public int id;
        public String entryNo = "";
        public int customerId;
        public String customerName = "";
        public double amount;
        public String notes = "";
        public String recordedAt = nowIso();

        public Map<String, Object> toMap() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", id);
            m.put("entry_no", entryNo);
            m.put("customer_id", customerId);
            m.put("amount", amount);
            m.put("notes", notes);
            m.put("recorded_at", recordedAt);
            return m;
        }

        public static OldCreditEntry fromMap(Map<String, Object> m) {
            OldCreditEntry oc = new OldCreditEntry();
            oc.id = MiniJson.numInt(m, "id", 0);
            oc.entryNo = MiniJson.str(m, "entry_no", "");
            oc.customerId = MiniJson.numInt(m, "customer_id", 0);
            oc.customerName = MiniJson.str(m, "customer_name", "");
            oc.amount = MiniJson.numDouble(m, "amount", 0.0);
            oc.notes = MiniJson.str(m, "notes", "");
            oc.recordedAt = MiniJson.str(m, "recorded_at", nowIso());
            return oc;
        }
    }

    public static final class LaborPayment {
        public int id;
        public String voucherNo = "";
        public String workerName = "";
        public double amount;
        public String paymentMethod = "cash"; // cash | bank
        public String category = "other"; // other | vendor_labor | vendor_other_charge | vendor_settlement
        public Integer vendorId;
        public String vendorName = "";
        public Integer settlementId;
        public String notes = "";
        public String paidAt = nowIso();

        public boolean isBank() { return "bank".equals(paymentMethod); }
        public boolean isCash() { return !"bank".equals(paymentMethod); }

        public Map<String, Object> toMap() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", id);
            m.put("voucher_no", voucherNo);
            m.put("worker_name", workerName);
            m.put("amount", amount);
            m.put("payment_method", paymentMethod);
            m.put("category", category);
            m.put("vendor_id", vendorId);
            m.put("vendor_name", vendorName);
            m.put("settlement_id", settlementId);
            m.put("notes", notes);
            m.put("paid_at", paidAt);
            return m;
        }

        public static LaborPayment fromMap(Map<String, Object> m) {
            LaborPayment p = new LaborPayment();
            p.id = MiniJson.numInt(m, "id", 0);
            p.voucherNo = MiniJson.str(m, "voucher_no", "");
            p.workerName = MiniJson.str(m, "worker_name", "");
            p.amount = MiniJson.numDouble(m, "amount", 0.0);
            p.paymentMethod = MiniJson.str(m, "payment_method", "cash");
            p.category = MiniJson.str(m, "category", "other");
            p.vendorId = MiniJson.numIntNullable(m, "vendor_id");
            p.vendorName = MiniJson.str(m, "vendor_name", "");
            p.settlementId = MiniJson.numIntNullable(m, "settlement_id");
            p.notes = MiniJson.str(m, "notes", "");
            p.paidAt = MiniJson.str(m, "paid_at", nowIso());
            return p;
        }
    }

    public static final class NonStockBillRecord {
        public int id;
        public String customerName = "";
        public String notes = "";
        public String itemsJson = "[]";
        public double totalAmount;
        public int totalBoxes;
        public String createdAt = nowIso();

        public Map<String, Object> toMap() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", id);
            m.put("customer_name", customerName);
            m.put("notes", notes);
            m.put("items_json", itemsJson);
            m.put("total_amount", totalAmount);
            m.put("total_boxes", totalBoxes);
            m.put("created_at", createdAt);
            return m;
        }

        public static NonStockBillRecord fromMap(Map<String, Object> m) {
            NonStockBillRecord r = new NonStockBillRecord();
            r.id = MiniJson.numInt(m, "id", 0);
            r.customerName = MiniJson.str(m, "customer_name", "");
            r.notes = MiniJson.str(m, "notes", "");
            r.itemsJson = MiniJson.str(m, "items_json", "[]");
            r.totalAmount = MiniJson.numDouble(m, "total_amount", 0.0);
            r.totalBoxes = MiniJson.numInt(m, "total_boxes", 0);
            r.createdAt = MiniJson.str(m, "created_at", nowIso());
            return r;
        }
    }

    public static final List<String> QUALITY_OPTIONS = Arrays.asList(
            "", "Grade A", "Grade B", "Grade C", "Ripe", "Raw"
    );

    public static final class VendorSettlement {
        public int id;
        public String settlementNo = "";
        public int vendorId;
        public String vendorName = "";
        public Integer batchId;
        public String batchCode;
        public double grossSales;
        public double commissionAmount;
        public double laborCharge;
        public double transportCharge;
        public double netPayable;
        public String paymentMethod = "cash"; // cash | bank
        public String notes = "";
        public String settledAt = nowIso();
        public List<SaleItem> items = new ArrayList<>();
        public List<SaleReturn> returns = new ArrayList<>();
        public List<FruitBatch> damagedBatches = new ArrayList<>();

        public Map<String, Object> toMap() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", id);
            m.put("settlement_no", settlementNo);
            m.put("vendor_id", vendorId);
            m.put("batch_id", batchId);
            m.put("gross_sales", grossSales);
            m.put("commission_amount", commissionAmount);
            m.put("labor_charge", laborCharge);
            m.put("transport_charge", transportCharge);
            m.put("net_payable", netPayable);
            m.put("payment_method", paymentMethod);
            m.put("notes", notes);
            m.put("settled_at", settledAt);
            return m;
        }

        public static VendorSettlement fromMap(Map<String, Object> m) {
            VendorSettlement s = new VendorSettlement();
            s.id = MiniJson.numInt(m, "id", 0);
            s.settlementNo = MiniJson.str(m, "settlement_no", "");
            s.vendorId = MiniJson.numInt(m, "vendor_id", 0);
            s.vendorName = MiniJson.str(m, "vendor_name", "");
            s.batchId = MiniJson.numIntNullable(m, "batch_id");
            s.batchCode = m.get("batch_code") == null ? null : String.valueOf(m.get("batch_code"));
            s.grossSales = MiniJson.numDouble(m, "gross_sales", 0.0);
            s.commissionAmount = MiniJson.numDouble(m, "commission_amount", 0.0);
            s.laborCharge = MiniJson.numDouble(m, "labor_charge", 0.0);
            s.transportCharge = MiniJson.numDouble(m, "transport_charge", 0.0);
            s.netPayable = MiniJson.numDouble(m, "net_payable", 0.0);
            s.paymentMethod = MiniJson.str(m, "payment_method", "cash");
            s.notes = MiniJson.str(m, "notes", "");
            s.settledAt = MiniJson.str(m, "settled_at", nowIso());
            return s;
        }
    }

    public static final class ShopSettings {
        public String shopNameSi = "ලංකා පළතුරු හෝල්සේල්";
        public String shopNameEn = "Lanka Fruit Wholesale";
        public String address = "Dambulla Dedicated Economic Centre";
        public List<String> phones = new ArrayList<>(Collections.singletonList("077 123 4567"));
        public double commissionPercent = 10.0;
        public String companyLogoPath = "";
        public String thermalHeaderPath = "";
        public int thermalLogoScale = 100;
        public boolean showShopDetailsOnBill = true;
        public String receiptFooterSi = "ස්තූතියි! නැවත එන්න.";
        public String receiptFooterEn = "Thank you! Come again.";
        public double footerFontSize = 20.0;
        public boolean footerBold = true;
        public boolean footerItalic = false;
        public boolean footerUnderline = false;
        public String printerType = "wifi"; // usb | wifi | windows
        public String printerIp = "192.168.1.100";
        public int printerPort = 9100;
        public String usbPrinterName = "";
        public String usbPortPath = "";
        public String windowsPrinterName = "";
        public int paperWidthMm = 80; // 58 | 80
        public int printContrast = 55;
        public int billFontScalePercent = 100; // 80..140 (100 = normal)
        public String language = "en"; // si | en
        public boolean appLockEnabled = false;
        public String appLockPin = "";
        public boolean darkMode = false;
        public boolean amoledMode = false;
        public String themeColorHex = "#167A48";
        public int buttonRadius = 10; // 2=Square, 10=Soft, 16=Rounded, 24=Pill
        public int recentBillsLimit = 5; // 5, 10, 20, or 0 = Today's Full Bills
        public int firebaseSyncBillInterval = 1; // 1, 3, 5, or custom >= 1
        public boolean crossDeviceSyncEnabled = false;
        public boolean isMainDevice = true;
        public String lastCrossDeviceSyncAt = "";
        public List<String> quickActions = new ArrayList<>(Arrays.asList(
                "new_sale", "non_stock_bill", "stock_in", "settle_credit", "vendor_settlement", "return_item", "reports"));
        public int autoRefreshSeconds = 0;
        public String signedInPhone = "";
        public boolean phoneSignInCompleted = false;
        public String licenseKey = "";
        public boolean freeTrialUsed = false;
        public boolean firebaseAutoSyncEnabled = false;
        public String lastFirebaseSyncAt = "";
        public boolean userAgreementAccepted = false;
        public boolean showBrandingFooter = true;
        public String bankName = "";
        public String bankAccountName = "";
        public String bankAccountNumber = "";
        public String bankBranch = "";
        public boolean showBankDetailsOnBill = false;
        public boolean simplePosMode = false;

        public boolean hasBankDetails() {
            return (bankName != null && !bankName.trim().isEmpty())
                    || (bankAccountName != null && !bankAccountName.trim().isEmpty())
                    || (bankAccountNumber != null && !bankAccountNumber.trim().isEmpty())
                    || (bankBranch != null && !bankBranch.trim().isEmpty());
        }

        public String activeShopName() {
            return "si".equals(language) && !shopNameSi.trim().isEmpty() ? shopNameSi : shopNameEn;
        }

        public String activeFooter() {
            return "si".equals(language) ? receiptFooterSi : receiptFooterEn;
        }

        public String formattedPhones() {
            List<String> valid = new ArrayList<>();
            for (String p : phones) {
                if (p != null && !p.trim().isEmpty()) valid.add(p.trim());
            }
            return String.join(" / ", valid);
        }

        public Map<String, Object> toMap() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("shop_name_si", shopNameSi);
            m.put("shop_name_en", shopNameEn);
            m.put("address", address);
            m.put("phones", new ArrayList<>(phones));
            m.put("commission_percent", commissionPercent);
            m.put("company_logo_path", companyLogoPath);
            m.put("thermal_header_path", thermalHeaderPath);
            m.put("thermal_logo_scale", thermalLogoScale);
            m.put("show_shop_details_on_bill", showShopDetailsOnBill);
            m.put("receipt_footer_si", receiptFooterSi);
            m.put("receipt_footer_en", receiptFooterEn);
            m.put("footer_font_size", footerFontSize);
            m.put("footer_bold", footerBold);
            m.put("footer_italic", footerItalic);
            m.put("footer_underline", footerUnderline);
            m.put("printer_type", printerType);
            m.put("printer_ip", printerIp);
            m.put("printer_port", printerPort);
            m.put("usb_printer_name", usbPrinterName);
            m.put("usb_port_path", usbPortPath);
            m.put("windows_printer_name", windowsPrinterName);
            m.put("paper_width_mm", paperWidthMm);
            m.put("print_contrast", printContrast);
            m.put("bill_font_scale_percent", billFontScalePercent);
            m.put("language", language);
            m.put("app_lock_enabled", appLockEnabled);
            m.put("app_lock_pin", appLockPin);
            m.put("dark_mode", darkMode);
            m.put("amoled_mode", amoledMode);
            m.put("theme_color_hex", themeColorHex);
            m.put("button_radius", buttonRadius);
            m.put("recent_bills_limit", recentBillsLimit);
            m.put("firebase_sync_bill_interval", firebaseSyncBillInterval);
            m.put("cross_device_sync_enabled", crossDeviceSyncEnabled);
            m.put("is_main_device", isMainDevice);
            m.put("last_cross_device_sync_at", lastCrossDeviceSyncAt);
            m.put("quick_actions", new ArrayList<>(quickActions));
            m.put("auto_refresh_seconds", autoRefreshSeconds);
            m.put("signed_in_phone", signedInPhone);
            m.put("phone_sign_in_completed", phoneSignInCompleted);
            m.put("license_key", licenseKey);
            m.put("free_trial_used", freeTrialUsed);
            m.put("firebase_auto_sync_enabled", firebaseAutoSyncEnabled);
            m.put("last_firebase_sync_at", lastFirebaseSyncAt);
            m.put("user_agreement_accepted", userAgreementAccepted);
            m.put("show_branding_footer", showBrandingFooter);
            m.put("bank_name", bankName);
            m.put("bank_account_name", bankAccountName);
            m.put("bank_account_number", bankAccountNumber);
            m.put("bank_branch", bankBranch);
            m.put("show_bank_details_on_bill", showBankDetailsOnBill);
            m.put("simple_pos_mode", simplePosMode);
            return m;
        }

        public static ShopSettings fromMap(Map<String, Object> m) {
            ShopSettings s = new ShopSettings();
            if (m == null) return s;
            s.shopNameSi = MiniJson.str(m, "shop_name_si", s.shopNameSi);
            s.shopNameEn = MiniJson.str(m, "shop_name_en", s.shopNameEn);
            s.address = MiniJson.str(m, "address", s.address);
            Object rawPhones = m.get("phones");
            if (rawPhones instanceof Collection<?>) {
                s.phones = new ArrayList<>();
                for (Object o : (Collection<?>) rawPhones) {
                    String p = String.valueOf(o).trim();
                    if (!p.isEmpty()) s.phones.add(p);
                }
                if (s.phones.isEmpty()) s.phones.add("077 123 4567");
            }
            s.commissionPercent = MiniJson.numDouble(m, "commission_percent", 10.0);
            s.companyLogoPath = MiniJson.str(m, "company_logo_path", "");
            s.thermalHeaderPath = MiniJson.str(m, "thermal_header_path", "");
            int sc = MiniJson.numInt(m, "thermal_logo_scale", 100);
            s.thermalLogoScale = (sc == 50 || sc == 75 || sc == 100) ? sc : 100;
            s.showShopDetailsOnBill = MiniJson.bool(m, "show_shop_details_on_bill", true);
            s.receiptFooterSi = MiniJson.str(m, "receipt_footer_si", s.receiptFooterSi);
            s.receiptFooterEn = MiniJson.str(m, "receipt_footer_en", s.receiptFooterEn);
            s.footerFontSize = MiniJson.numDouble(m, "footer_font_size", 20.0);
            s.footerBold = MiniJson.bool(m, "footer_bold", true);
            s.footerItalic = MiniJson.bool(m, "footer_italic", false);
            s.footerUnderline = MiniJson.bool(m, "footer_underline", false);
            s.printerType = MiniJson.str(m, "printer_type", "wifi");
            s.printerIp = MiniJson.str(m, "printer_ip", "192.168.1.100");
            s.printerPort = MiniJson.numInt(m, "printer_port", 9100);
            s.usbPrinterName = MiniJson.str(m, "usb_printer_name", "");
            s.usbPortPath = MiniJson.str(m, "usb_port_path", "");
            s.windowsPrinterName = MiniJson.str(m, "windows_printer_name", "");
            s.paperWidthMm = MiniJson.numInt(m, "paper_width_mm", 80) == 58 ? 58 : 80;
            s.printContrast = Math.max(0, Math.min(100, MiniJson.numInt(m, "print_contrast", 55)));
            s.billFontScalePercent = Math.max(80, Math.min(140, MiniJson.numInt(m, "bill_font_scale_percent", 100)));
            s.language = "si".equals(MiniJson.str(m, "language", "en")) ? "si" : "en";
            s.appLockEnabled = MiniJson.bool(m, "app_lock_enabled", false);
            s.appLockPin = MiniJson.str(m, "app_lock_pin", "");
            s.darkMode = MiniJson.bool(m, "dark_mode", false);
            s.amoledMode = MiniJson.bool(m, "amoled_mode", false);
            s.themeColorHex = MiniJson.str(m, "theme_color_hex", "#167A48");
            s.buttonRadius = Math.max(0, Math.min(28, MiniJson.numInt(m, "button_radius", 10)));
            int rawLimit = MiniJson.numInt(m, "recent_bills_limit", 5);
            s.recentBillsLimit = (rawLimit == 0 || rawLimit == 5 || rawLimit == 10 || rawLimit == 20)
                    ? rawLimit
                    : (rawLimit <= 5 ? 5 : (rawLimit <= 10 ? 10 : 20));
            s.firebaseSyncBillInterval = Math.max(1, Math.min(1000, MiniJson.numInt(m, "firebase_sync_bill_interval", 1)));
            s.crossDeviceSyncEnabled = MiniJson.bool(m, "cross_device_sync_enabled", false);
            s.isMainDevice = MiniJson.bool(m, "is_main_device", true);
            s.lastCrossDeviceSyncAt = MiniJson.str(m, "last_cross_device_sync_at", "");
            Object rawQa = m.get("quick_actions");
            if (rawQa instanceof Collection<?>) {
                s.quickActions = new ArrayList<>();
                for (Object o : (Collection<?>) rawQa) {
                    String q = String.valueOf(o).trim();
                    if (!q.isEmpty()) s.quickActions.add(q);
                }
            }
            s.autoRefreshSeconds = MiniJson.numInt(m, "auto_refresh_seconds", 0);
            s.signedInPhone = MiniJson.str(m, "signed_in_phone", "");
            s.phoneSignInCompleted = MiniJson.bool(m, "phone_sign_in_completed", false);
            s.licenseKey = MiniJson.str(m, "license_key", "");
            s.freeTrialUsed = MiniJson.bool(m, "free_trial_used", false);
            s.firebaseAutoSyncEnabled = MiniJson.bool(m, "firebase_auto_sync_enabled", false);
            s.lastFirebaseSyncAt = MiniJson.str(m, "last_firebase_sync_at", "");
            s.userAgreementAccepted = MiniJson.bool(m, "user_agreement_accepted", false);
            s.showBrandingFooter = MiniJson.bool(m, "show_branding_footer", true);
            s.bankName = MiniJson.str(m, "bank_name", "");
            s.bankAccountName = MiniJson.str(m, "bank_account_name", "");
            s.bankAccountNumber = MiniJson.str(m, "bank_account_number", "");
            s.bankBranch = MiniJson.str(m, "bank_branch", "");
            s.showBankDetailsOnBill = MiniJson.bool(m, "show_bank_details_on_bill", false);
            s.simplePosMode = MiniJson.bool(m, "simple_pos_mode", false);
            return s;
        }
    }

    public static final class VendorUnsettledSummary {
        public Vendor vendor;
        public double unsettledGrossSales;
        public double unsettledCommission;
        public double unsettledPayable;
        public double remainingStockKg;
        public int remainingStockBoxes;
        public int unsettledItemCount;
    }

    public static final class DailyReportSummary {
        public java.time.LocalDate date;
        public int invoiceCount;
        public double totalSales;
        public double cashSales;
        public double bankSales;
        public double partialCashCollected;
        public double creditGiven;
        public double creditPaymentsCollected;
        public double totalCommission;
        public double totalReturns;
        public double cashRefunds;
        public double laborPaymentsTotal;

        public double totalCashInHand() {
            return cashSales + partialCashCollected + creditPaymentsCollected - cashRefunds - laborPaymentsTotal;
        }
    }
}
