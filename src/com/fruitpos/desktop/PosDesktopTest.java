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
        testOfflineLicenseMatchesAndroidAndPosLicense();
        testPurchasedStockDiscountCreditSettledAndReturnedBills();
        testReceiptAndEscPosEncoding();
        testFirebaseConfigParsingAndFirestoreCodec();
        System.out.println("ALL WINDOWS POS JAR TESTS PASSED (4/4)!");
    }

    private static void testOfflineLicenseMatchesAndroidAndPosLicense() {
        String deviceId = "9774d56d682e549c";
        LocalDate issued = LocalDate.of(2026, 12, 10);
        String key = LicenseEngine.generateLicenseKey(deviceId, issued);

        assertTrue(key.startsWith("20271210-"), "Expected 20271210 expiry prefix, got " + key);
        assertTrue(key.matches("^\\d{8}-[A-F0-9]{16}$"), "Invalid key format: " + key);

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
        String key = LicenseEngine.generateLicenseKey(store.deviceId, LocalDate.now());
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

        // JSON backup export & restore round-trip
        Path bk = tmp.resolve("backup.json");
        store.exportBackupToFile(bk);
        DataStore store2 = new DataStore(Files.createTempDirectory("fruit_pos_win_test2_"));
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

    private static void assertTrue(boolean cond, String msg) {
        if (!cond) throw new AssertionError(msg);
    }
}
