package com.fruitpos.desktop;

import com.fruitpos.desktop.Models.*;

import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.time.LocalDate;
import java.util.*;

/**
 * Automated verification suite for Fruit Wholesale POS (Windows .jar — v1.1.2).
 */
public final class PosDesktopTest {
    public static void main(String[] args) throws Exception {
        AppLogger.desktopNotificationsEnabled = false;
        testOfflineLicenseMatchesAndroidAndPosLicense();
        testPurchasedStockDiscountCreditSettledAndReturnedBills();
        testReceiptAndEscPosEncoding();
        testFirebaseConfigParsingAndFirestoreCodec();
        testV115Features();
        testV116Features();
        testSecurityHardening();
        testV122Features();
        testV123Features();
        testV124Features();
        testV125Features();
        System.out.println("ALL WINDOWS POS JAR TESTS PASSED (11/11)!");
    }

    private static void testOfflineLicenseMatchesAndroidAndPosLicense() {
        String deviceId = "9774d56d682e549c";
        LocalDate issued = LocalDate.of(2026, 12, 10);
        String key = LicenseEngine.generateLicenseKey(deviceId, issued);

        assertTrue(key.startsWith("FW2-20271210-"), "Expected FW2-20271210- v2 complex key prefix, got " + key);
        assertTrue(key.matches("^FW2-\\d{8}-[A-Z2-9]{4}-[A-Z2-9]{4}-[A-Z2-9]{4}-[A-Z2-9]{4}-[A-F0-9]{2}$"),
                "Invalid v2 complex key format: " + key);

        // Backward compatibility with legacy v1 key format
        String legacyV1 = LicenseEngine.generateLegacyV1LicenseKey(deviceId, issued, 365);
        assertTrue(legacyV1.matches("^20271210-[A-F0-9]{16}$"), "Invalid legacy v1 key format: " + legacyV1);
        LicenseEngine.VerificationResult legacyOk = LicenseEngine.verify(deviceId, legacyV1, issued);
        assertTrue(legacyOk.isFullAccess() && legacyOk.daysRemaining == 365, "Legacy v1 key must remain valid");

        LicenseEngine.VerificationResult ok = LicenseEngine.verify(deviceId.toUpperCase(), key.toLowerCase(), issued);
        assertTrue(ok.isFullAccess() && ok.daysRemaining == 365, "Key should be valid for 365 days");

        LicenseEngine.VerificationResult expired = LicenseEngine.verify(deviceId, key, LocalDate.of(2027, 12, 11));
        assertTrue(expired.isExpired() && !expired.isFullAccess(), "Key must expire after 365 days");

        LicenseEngine.VerificationResult wrongDev = LicenseEngine.verify("DEADBEEF12345678", key, issued);
        assertTrue(wrongDev.isInvalid(), "Key must reject wrong device ID");

        LicenseEngine.VerificationResult empty = LicenseEngine.verify(deviceId, "", issued);
        assertTrue(empty.isFreeTier(), "Empty key must be Free Tier");
    }

    private static void testPurchasedStockDiscountCreditSettledAndReturnedBills() throws Exception {
        Path tmp = Files.createTempDirectory("fruit_pos_win_test_");
        DataStore store = new DataStore(tmp);

        // Activate Full Access using generated key for this temp deviceId
        String key = LicenseEngine.generateAutoTrialKey(store.deviceId, LocalDate.now());
        LicenseEngine.VerificationResult res = store.completePhoneSignIn("0750750651", key);
        assertTrue(res.isFullAccess(), "Expected Full Access after valid sign-in");

        Vendor v = store.addVendor("Saman", "0771112222", "Dambulla");
        FruitBatch vendorBatch = store.addBatch(
                store.generateNextBatchCode(false), v.id, "අඹ / Mango", "kg", "vendor",
                0, 0, "", 100.0, "");
        FruitBatch purchasedBatch = store.addBatch(
                store.generateNextBatchCode(true), v.id, "කෙසෙල් / Banana", "kg", "purchased",
                150.0, 7500.0, "Direct Market", 50.0, "");

        assertTrue(vendorBatch.batchCode.startsWith("LOT-"), "Vendor stock must use LOT- prefix");
        assertTrue(purchasedBatch.batchCode.startsWith("PUR-"), "Purchased stock must use PUR- prefix");
        assertTrue(store.getPurchasedBatches(null).size() == 1, "Purchased history must have 1 batch");

        Customer c = store.addCustomer("Nimal", "0712223333", "Nimal Fruits", 50000.0);

        // Sale 1: Credit sale with Discount Rs. 500 on vendor stock (10% commission)
        SaleItem i1 = new SaleItem();
        i1.batchId = vendorBatch.id;
        i1.batchCode = vendorBatch.batchCode;
        i1.vendorId = v.id;
        i1.vendorName = v.name;
        i1.fruitName = vendorBatch.fruitName;
        i1.weightKg = 50.0;
        i1.unitPrice = 200.0;
        i1.lineTotal = 10000.0;
        i1.commissionAmount = 1000.0;
        i1.vendorAmount = 9000.0;

        Sale s1 = store.completeSale(c, "Walk-in", "credit", Collections.singletonList(i1), 0, 0, 0, 500.0, "");
        assertTrue(Math.abs(s1.totalAmount - 9500.0) < 0.01, "Discount should reduce total to 9500");
        assertTrue(Math.abs(s1.remainingBalance() - 9500.0) < 0.01, "Initial remaining due should be 9500");

        // Settle full credit -> Recent Bills must automatically mark bill as Settled!
        store.recordCreditPayment(c, 9500.0, "Full settlement");
        assertTrue(s1.isCreditSettled(), "Sale 1 should automatically be marked Settled after credit payment");
        assertTrue(s1.remainingBalance() <= 0.001, "Sale 1 remaining balance should be 0");

        // Simulate legacy unpaid bill (from older version) + new credit bill -> settling ongoing balance must clear Recent Bill due!
        Sale legacyOld = new Sale();
        legacyOld.id = 999;
        legacyOld.invoiceNo = "#INV-10999";
        legacyOld.customerId = c.id;
        legacyOld.customerName = c.displayLabel();
        legacyOld.paymentMode = "credit";
        legacyOld.totalAmount = 5000.0;
        legacyOld.balanceAmount = 5000.0;
        legacyOld.settledCreditAmount = 0.0; // legacy bill before settled_credit_amount existed
        legacyOld.createdAt = "2026-01-01T08:00:00";
        store.sales.add(legacyOld);
        // Customer currently owes 0 -> reconcile via another credit payment or reload
        c.outstandingBalance = 0.0;
        store.recordCreditPayment(c, 0.0, "Reconcile");
        assertTrue(legacyOld.isCreditSettled() && legacyOld.remainingBalance() <= 0.001,
                "Legacy credit bill must be marked Settled when customer ongoing balance is 0");

        // Sale 2: Purchased stock (0% commission, excluded from vendor settlement)
        SaleItem i2 = new SaleItem();
        i2.batchId = purchasedBatch.id;
        i2.batchCode = purchasedBatch.batchCode;
        i2.vendorId = v.id;
        i2.vendorName = purchasedBatch.sourceDisplayName();
        i2.fruitName = purchasedBatch.fruitName;
        i2.weightKg = 10.0;
        i2.unitPrice = 220.0;
        i2.lineTotal = 2200.0;
        i2.commissionAmount = 0.0;
        i2.vendorAmount = 0.0;

        Sale s2 = store.completeSale(null, "Walk-in", "cash", Collections.singletonList(i2), 2200.0, 0, 0, 0, "");
        assertTrue(store.getRecentBillsExcludingReturned().size() == 3, "3 bills before return");

        // Vendor unsettled summary should ONLY include vendorBatch (9000 payable), NOT purchasedBatch!
        VendorUnsettledSummary sum = store.getVendorUnsettledSummaries().get(0);
        assertTrue(Math.abs(sum.unsettledPayable - 9000.0) < 0.01, "Purchased stock must not add to vendor payable");

        // Return item from Sale 2 -> Sale 2 must automatically be removed from Recent Bills!
        store.createSaleReturn(s2, s2.items.get(0), 5.0, 0, "cash", true, "Damaged");
        assertTrue(store.getRecentBillsExcludingReturned().size() == 2, "Returned bill must be removed from Recent Bills");

        // Partially return 20 Kg from Sale 1 (vendor stock) -> unsettled item must drop to 30 Kg / Rs. 6000 gross / Rs. 5400 payable
        store.createSaleReturn(s1, s1.items.get(0), 20.0, 0, "cash", true, "Partial return");
        VendorUnsettledSummary sumAfterPartial = store.getVendorUnsettledSummaries().get(0);
        assertTrue(sumAfterPartial.unsettledItemCount == 1, "Partially returned item remains active");
        assertTrue(Math.abs(sumAfterPartial.unsettledPayable - 5400.0) < 0.01, "Payable must drop to 5400 after 20kg return");
        assertTrue(Math.abs(store.getUnsettledSaleItemsForVendor(v.id).get(0).weightKg - 30.0) < 0.01,
                "Unsettled item weight must reflect net 30 Kg");

        // Fully return remaining 30 Kg from Sale 1 -> item must be COMPLETELY removed from Vendor Settlement!
        store.createSaleReturn(s1, s1.items.get(0), 30.0, 0, "cash", true, "Full return");
        VendorUnsettledSummary sumAfterFull = store.getVendorUnsettledSummaries().get(0);
        assertTrue(sumAfterFull.unsettledItemCount == 0, "Fully returned item must be removed from unsettledItemCount");
        assertTrue(sumAfterFull.unsettledPayable <= 0.001, "Fully returned item must leave Rs. 0.00 vendor payable");
        assertTrue(store.getUnsettledSaleItemsForVendor(v.id).isEmpty(),
                "Fully returned item must be removed from unsettled vendor items list");

        // JSON backup export & restore round-trip (requires matching Phone or UID)
        Path bk = tmp.resolve("backup.json");
        store.exportBackupToFile(bk);
        DataStore store2 = new DataStore(Files.createTempDirectory("fruit_pos_win_test2_"));
        store2.settings.signedInPhone = "0750750651";
        store2.importBackupFromFile(bk);
        assertTrue(store2.vendors.size() == 1 && store2.sales.size() == 3 && store2.saleReturns.size() == 3,
                "Backup restore must preserve all records");
    }

    private static void testReceiptAndEscPosEncoding() {
        ShopSettings cfg = new ShopSettings();
        BufferedImage img = ReceiptPrinter.renderTestPrint(cfg, new Strings("si"));
        assertTrue(img.getWidth() == 576 && img.getHeight() > 100, "80mm receipt bitmap expected");
        byte[] esc = ReceiptPrinter.encodeToEscPos(img, 55);
        assertTrue(esc.length > 50 && esc[0] == 0x1B && esc[1] == 0x40, "ESC/POS header expected");
    }

    private static void testFirebaseConfigParsingAndFirestoreCodec() {
        String sampleGs = "{"
                + "\"project_info\":{\"project_id\":\"fruit-wholesale-pos\"},"
                + "\"client\":[{\"client_info\":{\"android_client_info\":{\"package_name\":\"com.fruitpos.fruit_wholesale_pos\"}},"
                + "\"api_key\":[{\"current_key\":\"AIzaTestKey123\"}]}]}";
        Map<String, String> parsed = FirebaseSyncService.parseGoogleServicesJson(sampleGs);
        assertTrue("fruit-wholesale-pos".equals(parsed.get("project_id")), "project_id mismatch");
        assertTrue("AIzaTestKey123".equals(parsed.get("api_key")), "api_key mismatch");

        String sampleOAuth = "{\"installed\":{\"client_id\":\"123.apps.googleusercontent.com\",\"client_secret\":\"sec-abc\"}}";
        Map<String, String> oauth = FirebaseSyncService.parseGoogleDesktopOAuthJson(sampleOAuth);
        assertTrue("123.apps.googleusercontent.com".equals(oauth.get("client_id")), "client_id mismatch");
        assertTrue("sec-abc".equals(oauth.get("client_secret")), "client_secret mismatch");

        Map<String, Object> doc = new LinkedHashMap<>();
        doc.put("shop", "ලංකා පළතුරු හෝල්සේල්");
        doc.put("count", 42);
        doc.put("total", 1250.75);
        doc.put("active", true);
        doc.put("note", null);
        doc.put("phones", Arrays.asList("0771234567", "0712345678"));
        Map<String, Object> nested = new LinkedHashMap<>();
        nested.put("discount", 500.0);
        doc.put("meta", nested);

        Map<String, Object> encoded = FirebaseSyncService.toFirestoreFields(doc);
        Map<String, Object> decoded = FirebaseSyncService.fromFirestoreFields(encoded);
        assertTrue("ලංකා පළතුරු හෝල්සේල්".equals(decoded.get("shop")), "Sinhala string round-trip failed");
        assertTrue(Integer.valueOf(42).equals(decoded.get("count")), "Integer round-trip failed");
        assertTrue(Math.abs(((Number) decoded.get("total")).doubleValue() - 1250.75) < 0.001, "Double round-trip failed");
        assertTrue(Boolean.TRUE.equals(decoded.get("active")), "Boolean round-trip failed");
        assertTrue(decoded.get("note") == null, "Null round-trip failed");
        assertTrue(((List<?>) decoded.get("phones")).size() == 2, "List round-trip failed");
        assertTrue(decoded.get("meta") instanceof Map<?, ?>, "Nested map round-trip failed");

        assertTrue(AppUpdateService.compareVersions("1.1.4", "1.1.3") > 0, "1.1.4 must be newer than 1.1.3");
        assertTrue(AppUpdateService.compareVersions("v1.1.3", "1.1.3") == 0, "v1.1.3 must equal 1.1.3");
        assertTrue(AppUpdateService.compareVersions("1.2.0", "1.1.9") > 0, "1.2.0 must be newer than 1.1.9");
        assertTrue(AppUpdateService.compareVersions("1.1.2", "1.1.3") < 0, "1.1.2 must be older than 1.1.3");

        // v1.1.4_patch_01 patch version comparison, AMOLED theme & Cross-Device Sync settings
        assertTrue(AppUpdateService.compareVersions("1.1.4_patch_01", "1.1.4") > 0, "1.1.4_patch_01 must be newer than 1.1.4");
        assertTrue(AppUpdateService.compareVersions("1.1.4_patch_02", "1.1.4_patch_01") > 0, "1.1.4_patch_02 must be newer than 1.1.4_patch_01");
        assertTrue(AppUpdateService.compareVersions("1.1.5", "1.1.4_patch_01") > 0, "1.1.5 must be newer than 1.1.4_patch_01");
        assertTrue(AppUpdateService.compareVersions("v1.1.4_patch_01", "1.1.4_patch_01") == 0, "v1.1.4_patch_01 must equal 1.1.4_patch_01");

        // v1.1.4 Theme, Recent Bills Limit, AMOLED & Firebase Bill-Sync Interval round-trip
        Models.ShopSettings cfg = new Models.ShopSettings();
        cfg.themeColorHex = "#0D6EFD";
        cfg.buttonRadius = 24;
        cfg.recentBillsLimit = 10;
        cfg.firebaseSyncBillInterval = 5;
        cfg.darkMode = true;
        cfg.amoledMode = true;
        cfg.crossDeviceSyncEnabled = true;
        cfg.isMainDevice = false;
        Models.ShopSettings restored = Models.ShopSettings.fromMap(cfg.toMap());
        assertTrue("#0D6EFD".equals(restored.themeColorHex), "themeColorHex round-trip failed");
        assertTrue(restored.buttonRadius == 24, "buttonRadius round-trip failed");
        assertTrue(restored.recentBillsLimit == 10, "recentBillsLimit round-trip failed");
        assertTrue(restored.firebaseSyncBillInterval == 5, "firebaseSyncBillInterval round-trip failed");
        assertTrue(restored.amoledMode, "amoledMode round-trip failed");
        assertTrue(restored.crossDeviceSyncEnabled, "crossDeviceSyncEnabled round-trip failed");
        assertTrue(!restored.isMainDevice, "isMainDevice round-trip failed");
        UiTheme.applyTheme(restored.themeColorHex, restored.buttonRadius, true);
        assertTrue(UiTheme.buttonRadius == 24, "UiTheme buttonRadius apply failed");
        assertTrue("#0D6EFD".equals(UiTheme.toHexColor(UiTheme.PRIMARY)), "UiTheme primary hex apply failed");
        assertTrue(java.awt.Color.BLACK.equals(UiTheme.bg(true)), "AMOLED bg must be pure black");
        assertTrue(java.awt.Color.BLACK.equals(UiTheme.sidebarBg(true)), "AMOLED sidebar must be pure black");
        assertTrue("Other Payments".equals(new Strings("en").laborPayment()), "Other Payments rename check failed");
    }

    private static void testV115Features() throws Exception {
        Path tmp = Files.createTempDirectory("fruit_pos_v115_test_");
        DataStore store = new DataStore(tmp);
        String key = LicenseEngine.generateAutoTrialKey(store.deviceId, LocalDate.now());
        store.completePhoneSignIn("0750750651", key);

        // 1. Batch ID format: VendorName-MM/DD-NN (e.g. UG-12/14-01, UG-12/14-02, UG-12/14-03)
        Vendor ug = store.addVendor("UG", "0770001111", "Kandy");
        String md = java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("MM/dd"));
        String b1Code = store.generateNextBatchCode(false, ug.name);
        assertTrue(("UG-" + md + "-01").equals(b1Code), "Expected UG-" + md + "-01, got " + b1Code);
        FruitBatch b1 = store.addBatch(b1Code, ug.id, "අඹ / Mango", "kg", "vendor", 0, 0, "", 50, "");
        String b2Code = store.generateNextBatchCode(false, ug.name);
        assertTrue(("UG-" + md + "-02").equals(b2Code), "Expected UG-" + md + "-02, got " + b2Code);
        FruitBatch b2 = store.addBatch(b2Code, ug.id, "පේර / Guava", "kg", "vendor", 0, 0, "", 40, "");
        String b3Code = store.generateNextBatchCode(false, ug.name);
        assertTrue(("UG-" + md + "-03").equals(b3Code), "Expected UG-" + md + "-03, got " + b3Code);

        // 2. Bank payment mode + same-day credit settlement moving Credit Given -> Cash Sales
        Customer cust = store.addCustomer("Kasun", "0711112222", "Kasun Mart", 100000);
        SaleItem si1 = new SaleItem();
        si1.batchId = b1.id; si1.batchCode = b1.batchCode; si1.vendorId = ug.id; si1.vendorName = ug.name;
        si1.fruitName = b1.fruitName; si1.weightKg = 10; si1.unitPrice = 300; si1.lineTotal = 3000;
        si1.commissionAmount = 300; si1.vendorAmount = 2700;
        store.completeSale(cust, "Walk-in", "credit", Collections.singletonList(si1), 0, 0, 0, 0, "");

        SaleItem si2 = new SaleItem();
        si2.batchId = b2.id; si2.batchCode = b2.batchCode; si2.vendorId = ug.id; si2.vendorName = ug.name;
        si2.fruitName = b2.fruitName; si2.weightKg = 10; si2.unitPrice = 400; si2.lineTotal = 4000;
        si2.commissionAmount = 400; si2.vendorAmount = 3600;
        Sale bankSale = store.completeSale(cust, "Walk-in", "bank", Collections.singletonList(si2), 4000, 0, 0, 0, "");
        assertTrue("bank".equals(bankSale.paymentMode) && bankSale.balanceAmount == 0.0, "Bank sale must have 0 balance");

        // Settle Rs. 3000 credit on SAME DAY -> Credit Given drops to 0, Cash Sales becomes 3000, Cash in Hand = 3000 (not 6000!)
        store.recordCreditPayment(cust, 3000, "Same day");
        DailyReportSummary d = store.getDailySummary(LocalDate.now());
        assertTrue(Math.abs(d.bankSales - 4000.0) < 0.01, "Expected bankSales=4000, got " + d.bankSales);
        assertTrue(Math.abs(d.creditGiven) < 0.01, "Same-day settled credit must be removed from Credit Given, got " + d.creditGiven);
        assertTrue(Math.abs(d.cashSales - 3000.0) < 0.01, "Same-day settled credit must be added to Cash Sales, got " + d.cashSales);
        assertTrue(Math.abs(d.totalCashInHand() - 3000.0) < 0.01, "Cash in hand must not double-count, got " + d.totalCashInHand());

        // 3. Split Vendor Settlement: settle ONLY si1, leave si2 unsettled!
        List<SaleItem> beforeSplit = store.getUnsettledSaleItemsForVendor(ug.id);
        assertTrue(beforeSplit.size() == 2, "Expected 2 unsettled items before split");
        VendorSettlement split1 = store.settleVendor(ug, 0, 0, "Split 1", null, Collections.singleton(beforeSplit.get(0).id));
        assertTrue(split1.items.size() == 1, "Split 1 should have 1 item");
        List<SaleItem> afterSplit = store.getUnsettledSaleItemsForVendor(ug.id);
        assertTrue(afterSplit.size() == 1, "Remaining unsettled item must stay unsettled after split");

        // 4. Non-Stock Bill rendering (no DB side effects)
        int salesBefore = store.sales.size();
        BufferedImage nsImg = ReceiptPrinter.renderNonStockBillReceipt(
                Collections.singletonList(new ReceiptPrinter.NonStockBillItem("Mango Special", 5, 450, 2)),
                "Guest Buyer", "", store.settings, store.strings());
        assertTrue(nsImg.getWidth() == 576 && nsImg.getHeight() > 100, "Non-stock bill image expected");
        assertTrue(store.sales.size() == salesBefore, "Non-stock bill must not touch sales DB");

        // 5. Patch version comparison (patch_02 -> patch_03 -> 1.1.5)
        assertTrue(AppUpdateService.compareVersions("1.1.4_patch_03", "1.1.4_patch_02") > 0, "patch_03 > patch_02");
        assertTrue(AppUpdateService.compareVersions("1.1.5", "1.1.4_patch_03") > 0, "1.1.5 > patch_03");
    }

    private static void testV116Features() throws Exception {
        Path tmp = Files.createTempDirectory("fruit_pos_v116_test_");
        DataStore store = new DataStore(tmp);
        String proKey = LicenseEngine.generateAutoTrialKey(store.deviceId, LocalDate.now());
        store.completePhoneSignIn("0750750651", proKey);

        // 1. Built-in default Firebase DB configured out of the box when firebase_defaults.properties is bundled
        assertTrue(FirebaseSyncService.DEFAULT_PROJECT_ID.equals(store.firebase.projectId),
                "Default Firebase project must be fruit-wholesale-pos");
        if (FirebaseSyncService.hasBuiltInApiKey()) {
            assertTrue(store.firebase.isConfigured(), "Firebase must be pre-configured by default when bundled");
        }

        // 2. Old Credit History entry updates customer balance & persists across backup round-trip
        Customer cust = store.addCustomer("Ruwan", "0779998888", "Ruwan Mart", 100000);
        OldCreditEntry oc = store.recordOldCreditEntry(cust, 15000.0, "Old paper ledger balance", null);
        assertTrue("#OC-1001".equals(oc.entryNo), "Expected #OC-1001, got " + oc.entryNo);
        assertTrue(Math.abs(cust.outstandingBalance - 15000.0) < 0.01, "Customer balance should include old credit");

        // 3. Cheque Credit bill + optional Previous Credit Balance + 2 distinct receipts (Shop Copy taller due to signature space)
        Vendor v = store.addVendor("UG", "0771112222", "Kandy");
        FruitBatch b = store.addBatch(store.generateNextBatchCode(false, v.name), v.id, "අඹ / Mango", "kg", "vendor", 0, 0, "", 100, "");
        SaleItem si = new SaleItem();
        si.batchId = b.id; si.batchCode = b.batchCode; si.vendorId = v.id; si.vendorName = v.name;
        si.fruitName = b.fruitName; si.weightKg = 20; si.unitPrice = 250; si.lineTotal = 5000;
        si.commissionAmount = 500; si.vendorAmount = 4500;

        Sale chqSale = store.completeSale(cust, "Walk-in", "credit", Collections.singletonList(si), 0,
                true, "CHQ-778899", true, 0, 0, 0, "Cheque credit test");
        assertTrue(chqSale.isCheque && "CHQ-778899".equals(chqSale.chequeNo), "Cheque fields must be saved");
        assertTrue(chqSale.includePreviousBalance && Math.abs(chqSale.previousCustomerBalance - 15000.0) < 0.01,
                "Previous balance snapshot must be saved as 15000");
        assertTrue(Math.abs(cust.outstandingBalance - 20000.0) < 0.01,
                "Customer total balance must be 15000 + 5000 = 20000 (no double-counting)");

        BufferedImage custCopy = ReceiptPrinter.renderSaleReceipt(chqSale, store.settings, store.strings(), false);
        BufferedImage shopCopy = ReceiptPrinter.renderSaleReceipt(chqSale, store.settings, store.strings(), true);
        assertTrue(shopCopy.getHeight() > custCopy.getHeight() + 60,
                "Shop Copy must include dedicated Signature Space between bill end and footer");

        // 4. Backup & restore preserves Old Credit History & Cheque fields
        Path bk = tmp.resolve("v116_backup.json");
        store.exportBackupToFile(bk);
        DataStore store2 = new DataStore(Files.createTempDirectory("fruit_pos_v116_test2_"));
        store2.settings.signedInPhone = "+94 75 075 0651"; // normalized phone match
        store2.importBackupFromFile(bk);
        assertTrue(store2.oldCreditEntries.size() == 1, "Old credit entries must restore from backup");
        assertTrue(store2.sales.get(0).isCheque && store2.sales.get(0).includePreviousBalance,
                "Cheque and previous balance flags must restore from backup");
        assertTrue(AppUpdateService.compareVersions("1.1.6", "1.1.5") > 0, "1.1.6 must be newer than 1.1.5");
    }

    private static void testSecurityHardening() throws Exception {
        // 1. Cross-language ECDSA P-256 verification: verify REAL Dart-signed FW3 key using Java 17!
        String dartSignedFw3 = "FW3-20281216-tZWx8Z0OOoN_FNMbAPYKhkJjWiT6PpXr4LmLfZ6MFrpTsMkk8iEXCBcfgH3M4Kqu79615S6PB3xs7IqFOv7AOg";
        LicenseEngine.VerificationResult fw3Ok = LicenseEngine.verify(
                "testdevice000001", dartSignedFw3, LocalDate.of(2027, 12, 17));
        assertTrue(fw3Ok.isFullAccess() && fw3Ok.daysRemaining == 365,
                "Java 17 must verify Dart-signed ECDSA P-256 FW3 key! Got status=" + fw3Ok.status);

        // Tampered FW3 key & wrong device must be rejected
        String tampered = dartSignedFw3.substring(0, dartSignedFw3.length() - 1) + "A";
        assertTrue(LicenseEngine.verify("TESTDEVICE000001", tampered, LocalDate.of(2027, 12, 17)).isInvalid(),
                "Tampered FW3 signature must be rejected");
        assertTrue(LicenseEngine.verify("WRONGDEVICE00001", dartSignedFw3, LocalDate.of(2027, 12, 17)).isInvalid(),
                "FW3 key for wrong device must be rejected");

        // 2. Auto-trial key strictly capped at <= 7 days & legacy cutoff after 2027-12-16
        String trial = LicenseEngine.generateAutoTrialKey("TESTDEVICE000001", LocalDate.of(2026, 12, 16));
        assertTrue(trial.startsWith("TRIAL-20261223-"), "Auto-trial key must start with TRIAL-20261223-");
        assertTrue(LicenseEngine.verify("TESTDEVICE000001", trial, LocalDate.of(2026, 12, 16)).isFullAccess(),
                "Auto-trial key must be valid within 7 days");
        String legacyAfterCutoff = LicenseEngine.generateLicenseKey("TESTDEVICE000001", LocalDate.of(2027, 1, 1), 365);
        assertTrue(LicenseEngine.verify("TESTDEVICE000001", legacyAfterCutoff, LocalDate.of(2027, 1, 1)).isInvalid(),
                "Legacy symmetric key expiring after 2027-12-16 must be rejected");

        // 3. Salted SHA-256 PIN hashing, auto-migration & backup exclusion
        Path tmp = Files.createTempDirectory("fruit_pos_sec_test_");
        DataStore store = new DataStore(tmp);
        String hashedPin = DataStore.hashPin("4826");
        assertTrue(hashedPin.startsWith(DataStore.PIN_HASH_PREFIX) && !hashedPin.contains("4826"),
                "PIN must be salted SHA-256 hashed");
        assertTrue(DataStore.verifyStoredPin("4826", hashedPin) && !DataStore.verifyStoredPin("0000", hashedPin),
                "Hashed PIN verification failed");
        store.settings.appLockEnabled = true;
        store.settings.appLockPin = "1234"; // legacy plaintext PIN
        assertTrue(store.verifyAppLockPin("1234"), "Legacy plaintext PIN must verify once");
        assertTrue(store.settings.appLockPin.startsWith(DataStore.PIN_HASH_PREFIX),
                "Legacy plaintext PIN must auto-migrate to salted hash");

        store.settings.usbPortPath = "COM3";
        @SuppressWarnings("unchecked")
        Map<String, Object> bkSettings = (Map<String, Object>) store.exportFullBackupMap(false).get("shop_settings");
        assertTrue(!bkSettings.containsKey("app_lock_pin") && !bkSettings.containsKey("app_lock_enabled"),
                "Exported backup must exclude PIN fields");
        assertTrue(!bkSettings.containsKey("usb_port_path"),
                "Exported backup must exclude local usb_port_path");

        // 4. Strict USB port validation (blocks arbitrary file overwrite!)
        assertTrue("\\\\.\\COM3".equals(ReceiptPrinter.validateAndNormalizeUsbPort("com3")), "COM3 normalization failed");
        assertTrue("\\\\localhost\\POS80".equals(ReceiptPrinter.validateAndNormalizeUsbPort("\\\\localhost\\POS80")),
                "Printer share validation failed");
        boolean rejectedArbitraryPath = false;
        try {
            ReceiptPrinter.validateAndNormalizeUsbPort("C:\\Users\\evil\\Desktop\\pwn.txt");
        } catch (IllegalArgumentException expected) {
            rejectedArbitraryPath = true;
        }
        assertTrue(rejectedArbitraryPath, "Arbitrary file path must be rejected as USB port");

        // 5. Auto-updater HTTPS host & filename sanitization
        assertTrue(AppUpdateService.isTrustedDownloadUrl("https://github.com/Kadiya99/Fruit-Wholesale-POS-Windows/releases/download/v1.1.7/app.exe"),
                "GitHub HTTPS URL must be trusted");
        assertTrue(!AppUpdateService.isTrustedDownloadUrl("http://github.com/x.jar"), "HTTP URL must be rejected");
        assertTrue(!AppUpdateService.isTrustedDownloadUrl("https://evil.example.com/app.exe"), "Untrusted host must be rejected");
        assertTrue(!AppUpdateService.sanitizeUpdateFileName("..\\..\\evil&calc.jar", "1.1.7").contains("&"),
                "Unsafe shell chars must be stripped from update filename");

        // 6. OAuth HTML escaping & CSV formula injection protection & image ext whitelist
        String escaped = FirebaseSyncService.escapeHtml("<script>alert('x')</script>");
        assertTrue(!escaped.contains("<script>") && escaped.contains("&lt;script&gt;"), "HTML XSS escaping failed");
        assertTrue("'=cmd|' /C calc'!A0".equals(ReportsPanel.csvEscape("=cmd|' /C calc'!A0")),
                "CSV formula injection must be neutralized");
        assertTrue("-1250.50".equals(ReportsPanel.csvEscape("-1250.50")),
                "Negative numbers must remain unprefixed in CSV");
        assertTrue(".png".equals(DataStore.sanitizeImageExtension(".bat")),
                "Disallowed image extension must default to .png");
        assertTrue(".webp".equals(DataStore.sanitizeImageExtension(".WEBP")),
                "Allowed image extension must pass");

        // 7. v1.2.1 features: default branding, billFontScalePercent, PDF export & Clear Shop History
        Models.ShopSettings defCfg = new Models.ShopSettings();
        assertTrue(defCfg.showBrandingFooter, "App branding must be enabled by default");
        assertTrue(defCfg.billFontScalePercent == 100, "Default billFontScalePercent must be 100");
        defCfg.billFontScalePercent = 125;
        Models.ShopSettings restoredCfg = Models.ShopSettings.fromMap(defCfg.toMap());
        assertTrue(restoredCfg.billFontScalePercent == 125, "billFontScalePercent round-trip failed");
        BufferedImage testImg = ReceiptPrinter.renderTestPrint(restoredCfg, new Strings("en"));
        Path pdfOut = tmp.resolve("test_bill.pdf");
        ReceiptPrinter.saveImageAsPdf(testImg, pdfOut.toFile());
        byte[] pdfBytes = Files.readAllBytes(pdfOut);
        assertTrue(pdfBytes.length > 200 && new String(pdfBytes, 0, 5, java.nio.charset.StandardCharsets.US_ASCII).equals("%PDF-"),
                "Pure-Java PDF export must produce valid %PDF- file");

        Vendor cv = store.addVendor("ClearTestV", "0771234567", "Kandy");
        Customer cc = store.addCustomer("ClearTestC", "0711234567", "Test Shop", 50000);
        FruitBatch cb = store.addBatch(store.generateNextBatchCode(false, cv.name), cv.id, "අඹ / Mango", "kg", "vendor", 0, 0, "", 20, "");

        // Free Tier gates: Old Credit, Clear Shop Sales History & Remove Customer must be blocked!
        boolean oldCreditBlocked = false;
        try { store.recordOldCreditEntry(cc, 5000.0, "Old credit", null); } catch (IllegalStateException expected) { oldCreditBlocked = true; }
        assertTrue(oldCreditBlocked, "Free Tier must not be allowed to record Old Credit History");

        boolean clearBlocked = false;
        try { store.clearShopSalesHistory(); } catch (IllegalStateException expected) { clearBlocked = true; }
        assertTrue(clearBlocked, "Free Tier must not be allowed to clear Shop Sales History");

        boolean blockedOnFree = false;
        try {
            store.deleteCustomer(cc.id);
        } catch (IllegalStateException expected) {
            blockedOnFree = true;
        }
        assertTrue(blockedOnFree, "Free Tier must not be allowed to remove customers");

        // Activate Full Access -> Old Credit, Clear History & Remove Customer must succeed
        String proKey = LicenseEngine.generateAutoTrialKey(store.deviceId, LocalDate.now());
        store.completePhoneSignIn("0750750651", proKey);
        store.recordOldCreditEntry(cc, 5000.0, "Old credit", null);
        assertTrue(store.batches.size() == 1 && cc.outstandingBalance == 5000.0, "Pre-clear state check failed");
        store.clearShopSalesHistory();
        assertTrue(store.batches.isEmpty() && store.sales.isEmpty() && store.oldCreditEntries.isEmpty()
                && store.vendors.size() == 1 && store.customers.size() == 1 && cc.outstandingBalance == 0.0,
                "clearShopSalesHistory must clear history while preserving vendors & customers");
        store.deleteCustomer(cc.id);
        assertTrue(store.customers.isEmpty(), "Full Access deleteCustomer must remove customer");
    }

    private static void testV122Features() throws Exception {
        // 1. Version progression & simplePosMode round-trip
        assertTrue(AppUpdateService.compareVersions("1.2.2", "1.2.1") > 0, "1.2.2 must be newer than 1.2.1");
        ShopSettings sCfg = new ShopSettings();
        assertTrue(!sCfg.simplePosMode, "simplePosMode should default to false");
        sCfg.simplePosMode = true;
        assertTrue(ShopSettings.fromMap(sCfg.toMap()).simplePosMode, "simplePosMode round-trip failed");

        // 2. Offline backup ownership check (Phone OR UID match required)
        Path tmp = Files.createTempDirectory("fruit_pos_v122_test_");
        DataStore src = new DataStore(tmp.resolve("src"));
        src.settings.signedInPhone = "0750750651";
        src.firebase.uid = "firebase_uid_owner_01";
        src.addVendor("OwnerVendor", "0770000001", "Dambulla");
        Path bkFile = tmp.resolve("owner_backup.json");
        src.exportBackupToFile(bkFile);

        // Neither phone nor UID matches -> MUST BE BLOCKED!
        DataStore intruder = new DataStore(tmp.resolve("intruder"));
        intruder.settings.signedInPhone = "0719999999";
        intruder.firebase.uid = "firebase_uid_other_99";
        boolean blocked = false;
        try {
            intruder.importBackupFromFile(bkFile);
        } catch (IllegalStateException expected) {
            blocked = true;
        }
        assertTrue(blocked, "Offline backup restore must block when neither Phone nor UID matches");

        // UID matches (even with different phone) -> ALLOWED!
        DataStore uidMatch = new DataStore(tmp.resolve("uidMatch"));
        uidMatch.settings.signedInPhone = "0719999999";
        uidMatch.firebase.uid = "firebase_uid_owner_01";
        uidMatch.importBackupFromFile(bkFile);
        assertTrue(uidMatch.vendors.size() == 1, "Backup restore must succeed when Firebase UID matches");

        // Phone matches (different format +94) -> ALLOWED!
        DataStore phoneMatch = new DataStore(tmp.resolve("phoneMatch"));
        phoneMatch.settings.signedInPhone = "+94 75 075 0651";
        phoneMatch.firebase.uid = "different_uid";
        phoneMatch.importBackupFromFile(bkFile);
        assertTrue(phoneMatch.vendors.size() == 1, "Backup restore must succeed when normalized Phone matches");

        // 3. Free Tier disables Cheque flag in completeSale
        DataStore freeStore = new DataStore(tmp.resolve("free"));
        Vendor fv = freeStore.addVendor("FV", "0771231234", "Kandy");
        Customer fc = freeStore.addCustomer("FC", "0779999999", "Shop", 50000);
        FruitBatch fb = freeStore.addBatch(freeStore.generateNextBatchCode(false, fv.name), fv.id, "අඹ / Mango", "kg", "vendor", 0, 0, "", 50, "");
        SaleItem fsi = new SaleItem();
        fsi.batchId = fb.id; fsi.batchCode = fb.batchCode; fsi.vendorId = fv.id; fsi.vendorName = fv.name;
        fsi.fruitName = fb.fruitName; fsi.weightKg = 5; fsi.unitPrice = 200; fsi.lineTotal = 1000;
        Sale freeSale = freeStore.completeSale(fc, "Walk-in", "credit", Collections.singletonList(fsi), 0,
                true, "CHQ-FREE", false, 0, 0, 0, "");
        assertTrue(!freeSale.isCheque, "Free Tier must not allow Cheque payments");

        // 4. Company Logo header for Share vs B&W Thermal Header ONLY for Print (Full Access only)
        Path logoPng = tmp.resolve("company_logo.png");
        Path thermalPng = tmp.resolve("thermal_bw.png");
        BufferedImage tallLogo = new BufferedImage(200, 140, BufferedImage.TYPE_INT_RGB);
        BufferedImage shortThermal = new BufferedImage(200, 40, BufferedImage.TYPE_INT_RGB);
        javax.imageio.ImageIO.write(tallLogo, "png", logoPng.toFile());
        javax.imageio.ImageIO.write(shortThermal, "png", thermalPng.toFile());

        ShopSettings imgCfg = new ShopSettings();
        imgCfg.companyLogoPath = logoPng.toString();
        imgCfg.thermalHeaderPath = thermalPng.toString();

        ReceiptPrinter.activeIsFullAccess = true;
        BufferedImage proPrint = ReceiptPrinter.renderTestPrint(imgCfg, new Strings("en"));
        BufferedImage proShare = ReceiptPrinter.getShareVariant(proPrint);
        assertTrue(proShare.getHeight() > proPrint.getHeight() + 80,
                "Shared bill must use Company Logo header instead of B&W thermal header");

        ReceiptPrinter.activeIsFullAccess = false;
        BufferedImage freePrint = ReceiptPrinter.renderTestPrint(imgCfg, new Strings("en"));
        BufferedImage freeShare = ReceiptPrinter.getShareVariant(freePrint);
        assertTrue(freeShare.getHeight() > freePrint.getHeight() + 120,
                "Free Tier must omit B&W thermal header on print while still using Company Logo on share");
        ReceiptPrinter.activeIsFullAccess = true;
    }

    private static void testV123Features() throws Exception {
        // 1. Version progression & Other Charge rename
        assertTrue(AppUpdateService.compareVersions("1.2.3", "1.2.2") > 0, "1.2.3 must be newer than 1.2.2");
        assertTrue("Other Charge".equals(new Strings("en").transportFee()), "transportFee must be renamed to Other Charge");
        assertTrue("වෙනත් ගාස්තු".equals(new Strings("si").transportFee()), "Sinhala transportFee must be වෙනත් ගාස්තු");

        // 2. Clear Stock (Add as Damage vs Remove) & Vendor Settlement Damage Stock inclusion
        Path tmp = Files.createTempDirectory("fruit_pos_v123_test_");
        DataStore store = new DataStore(tmp);
        String proKey = LicenseEngine.generateAutoTrialKey(store.deviceId, LocalDate.now());
        store.completePhoneSignIn("0750750651", proKey);

        Vendor v = store.addVendor("UG", "0775551111", "Dambulla");
        FruitBatch bSoldAndDmg = store.addBatch(store.generateNextBatchCode(false, v.name), v.id, "අඹ / Mango", "kg", "vendor", 0, 0, "", 50, "");
        FruitBatch bRemoveOnly = store.addBatch(store.generateNextBatchCode(false, v.name), v.id, "පේර / Guava", "kg", "vendor", 0, 0, "", 20, "");

        // Remove unused stock batch -> completely deleted
        store.clearOrRemoveBatch(bRemoveOnly.id);
        assertTrue(store.findBatch(bRemoveOnly.id) == null, "Deleted batch must no longer exist");

        // Sell 30 Kg, then Clear Remaining 20 Kg as Damage!
        SaleItem si = new SaleItem();
        si.batchId = bSoldAndDmg.id; si.batchCode = bSoldAndDmg.batchCode;
        si.vendorId = v.id; si.vendorName = v.name;
        si.fruitName = bSoldAndDmg.fruitName;
        si.weightKg = 30; si.unitPrice = 200; si.lineTotal = 6000;
        store.completeSale(null, "Walk-in", "cash", Collections.singletonList(si), 6000, 0, 0, 0, "");

        store.markBatchAsDamage(bSoldAndDmg.id, "Spoiled in rain");
        FruitBatch afterDmg = store.findBatch(bSoldAndDmg.id);
        assertTrue(afterDmg.isClosed && afterDmg.hasDamage(), "Damaged batch must be closed with hasDamage()");
        assertTrue(Math.abs(afterDmg.damagedWeightKg - 20.0) < 0.01, "Expected 20 Kg damaged, got " + afterDmg.damagedWeightKg);
        assertTrue(Math.abs(afterDmg.remainingWeightKg) < 0.01, "Remaining weight must be 0 after damage clear");

        List<FruitBatch> unsettledDmg = store.getUnsettledDamagedBatchesForVendor(v.id);
        assertTrue(unsettledDmg.size() == 1, "Vendor must have 1 unsettled damaged batch");

        // Settle vendor -> settlement must attach damagedBatches & render receipt cleanly!
        VendorSettlement vs = store.settleVendor(v, 0, 5400, "With damage", null, null);
        assertTrue(vs.damagedBatches.size() == 1, "VendorSettlement must include damaged batch");
        assertTrue(store.getUnsettledDamagedBatchesForVendor(v.id).isEmpty(), "Damaged batch must be linked to settlement");

        BufferedImage vsImg = ReceiptPrinter.renderSettlementReceipt(vs, store.settings, store.strings());
        assertTrue(vsImg.getWidth() == 576 && vsImg.getHeight() > 200, "Settlement receipt with damage stock must render");
    }

    private static void testV124Features() throws Exception {
        assertTrue(AppUpdateService.compareVersions("1.2.4", "1.2.3") > 0, "1.2.4 must be newer than 1.2.3");

        Path tmp = Files.createTempDirectory("fruit_pos_v124_test_");
        DataStore store = new DataStore(tmp);
        String proKey = LicenseEngine.generateAutoTrialKey(store.deviceId, LocalDate.now());
        store.completePhoneSignIn("0750750651", proKey);

        // 1. Non-Stock Bills history (save, date filter, remove; does NOT affect sales)
        int salesBefore = store.sales.size();
        NonStockBillRecord rec = store.saveNonStockBill("Kamal", "Quick",
                Collections.singletonList(new ReceiptPrinter.NonStockBillItem("Mango", 4, 250, 1)));
        assertTrue(store.sales.size() == salesBefore, "Non-Stock Bill must not affect sales");
        assertTrue(store.getNonStockBills(LocalDate.now()).size() == 1, "Non-Stock Bill must appear for today");
        assertTrue(store.getNonStockBills(LocalDate.now().minusDays(1)).isEmpty(), "Date filter must exclude other days");
        store.deleteNonStockBill(rec.id);
        assertTrue(store.getNonStockBills(null).isEmpty(), "Remove from History must delete record");

        // 2. Fruit quality + vendorsWithStocks filter
        Vendor vWithStock = store.addVendor("WithStock", "0771110001", "Dambulla");
        Vendor vNoStock = store.addVendor("NoStock", "0771110002", "Kandy");
        FruitBatch b = store.addBatch(store.generateNextBatchCode(false, vWithStock.name),
                vWithStock.id, "අඹ / Mango", "Grade A", "kg", "vendor", 0, 0, "", 50, "");
        assertTrue("Grade A".equals(b.quality), "Fruit quality must persist");
        assertTrue(store.vendorHasAnyStock(vWithStock.id) && !store.vendorHasAnyStock(vNoStock.id),
                "vendorHasAnyStock mismatch");
        assertTrue(store.getVendorsWithStocks().size() == 1 && store.getVendorsWithStocks().get(0).id == vWithStock.id,
                "getVendorsWithStocks must list only vendors who had stocks");

        // 3. Cash sale Rs. 10,000 -> Vendor Other Charge (Cash Rs. 500 vs Bank Rs. 800) + Vendors Labor Charge (Cash Rs. 400)
        SaleItem si = new SaleItem();
        si.batchId = b.id; si.batchCode = b.batchCode; si.vendorId = vWithStock.id; si.vendorName = vWithStock.name;
        si.fruitName = b.fruitName; si.weightKg = 20; si.unitPrice = 500; si.lineTotal = 10000;
        si.commissionAmount = 1000; si.vendorAmount = 9000;
        store.completeSale(null, "Walk-in", "cash", Collections.singletonList(si), 10000, 0, 0, 0, "");

        store.recordLaborPayment("WithStock — Ice", 500, "cash", "vendor_other_charge", vWithStock.id, vWithStock.name, "Ice");
        store.recordLaborPayment("WithStock — Fuel", 800, "bank", "vendor_other_charge", vWithStock.id, vWithStock.name, "Fuel");
        store.recordLaborPayment("Vendor Labor: WithStock", 400, "cash", "vendor_labor", vWithStock.id, vWithStock.name, "Unload");

        DailyReportSummary beforeSettle = store.getDailySummary(LocalDate.now());
        // Cash in Hand = 10000 - 500 (cash other charge) - 400 (cash vendor labor) = 9100 (Bank 800 NOT deducted!)
        assertTrue(Math.abs(beforeSettle.totalCashInHand() - 9100.0) < 0.01,
                "Expected Cash in Hand 9100 before settlement, got " + beforeSettle.totalCashInHand());

        List<LaborPayment> unsettledVL = store.getUnsettledVendorLaborCharges(vWithStock.id);
        assertTrue(unsettledVL.size() == 1 && Math.abs(unsettledVL.get(0).amount - 400.0) < 0.01,
                "Unsettled vendor labor charge must be 400");

        // 4. Settle vendor in CASH with auto-loaded 400 labor -> netPayable = 9000 - 400 = 8600 -> deducts 8600 from Cash in Hand & adds Other Payment!
        VendorSettlement stCash = store.settleVendor(vWithStock, 400, 0, "cash", "Cash settle", null, null);
        assertTrue("cash".equals(stCash.paymentMethod) && Math.abs(stCash.netPayable - 8600.0) < 0.01,
                "Expected cash settlement netPayable 8600, got " + stCash.netPayable);
        assertTrue(store.getUnsettledVendorLaborCharges(vWithStock.id).isEmpty(),
                "Vendor labor charge must be marked settled");
        DailyReportSummary afterCashSettle = store.getDailySummary(LocalDate.now());
        // Cash in Hand = 9100 - 8600 = 500!
        assertTrue(Math.abs(afterCashSettle.totalCashInHand() - 500.0) < 0.01,
                "Cash settlement must deduct netPayable from Cash in Hand (expected 500, got " + afterCashSettle.totalCashInHand() + ")");

        // 5. Second sale settled via BANK -> must NOT deduct from Cash in Hand!
        SaleItem si2 = new SaleItem();
        si2.batchId = b.id; si2.batchCode = b.batchCode; si2.vendorId = vWithStock.id; si2.vendorName = vWithStock.name;
        si2.fruitName = b.fruitName; si2.weightKg = 10; si2.unitPrice = 500; si2.lineTotal = 5000;
        si2.commissionAmount = 500; si2.vendorAmount = 4500;
        store.completeSale(null, "Walk-in", "cash", Collections.singletonList(si2), 5000, 0, 0, 0, "");
        VendorSettlement stBank = store.settleVendor(vWithStock, 0, 0, "bank", "Bank settle", null, null);
        assertTrue("bank".equals(stBank.paymentMethod), "Expected bank paymentMethod");
        DailyReportSummary afterBankSettle = store.getDailySummary(LocalDate.now());
        // Cash in Hand = 500 + 5000 = 5500 (Bank settlement 4500 NOT deducted from Cash in Hand!)
        assertTrue(Math.abs(afterBankSettle.totalCashInHand() - 5500.0) < 0.01,
                "Bank settlement must NOT deduct from Cash in Hand (expected 5500, got " + afterBankSettle.totalCashInHand() + ")");
    }

    private static void testV125Features() throws Exception {
        assertTrue("1.2.5".equals(Models.APP_VERSION), "Expected APP_VERSION 1.2.5, got " + Models.APP_VERSION);
        assertTrue(AppUpdateService.compareVersions("1.2.5", "1.2.4") > 0, "1.2.5 must be newer than 1.2.4");

        // Verify WrapLayout computes multi-row height properly when constrained in width
        javax.swing.JPanel wrapPanel = new javax.swing.JPanel(new UiTheme.WrapLayout(java.awt.FlowLayout.LEFT, 8, 8));
        wrapPanel.setSize(300, 100);
        for (int i = 0; i < 6; i++) {
            javax.swing.JButton b = UiTheme.secondaryButton("Quick Action " + i, true);
            wrapPanel.add(b);
        }
        java.awt.Dimension pref = wrapPanel.getPreferredSize();
        assertTrue(pref.height > 70, "WrapLayout must expand vertically across multiple rows, got height=" + pref.height);
    }

    private static void assertTrue(boolean cond, String msg) {
        if (!cond) throw new AssertionError(msg);
    }
}
