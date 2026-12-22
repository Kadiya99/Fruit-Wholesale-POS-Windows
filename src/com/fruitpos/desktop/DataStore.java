package com.fruitpos.desktop;

import com.fruitpos.desktop.Models.*;
import static com.fruitpos.desktop.Models.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Offline-first persistence & business-logic store for Fruit Wholesale POS (Windows .jar).
 * Uses the exact same JSON schema as the Android POS app so backups are 100% interchangeable.
 */
public final class DataStore {
    private static final DateTimeFormatter BATCH_DATE = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final DateTimeFormatter BATCH_MD = DateTimeFormatter.ofPattern("MM/dd");

    public final Path dataDir;
    public final Path dbFile;
    public final String deviceId;
    public final FirebaseSyncService firebase;

    public final List<FruitCatalogItem> fruits = new ArrayList<>();
    public final List<Vendor> vendors = new ArrayList<>();
    public final List<FruitBatch> batches = new ArrayList<>();
    public final List<Customer> customers = new ArrayList<>();
    public final List<Sale> sales = new ArrayList<>();
    public final List<SaleReturn> saleReturns = new ArrayList<>();
    public final List<CreditPayment> creditPayments = new ArrayList<>();
    public final List<OldCreditEntry> oldCreditEntries = new ArrayList<>();
    public final List<LaborPayment> laborPayments = new ArrayList<>();
    public final List<NonStockBillRecord> nonStockBills = new ArrayList<>();
    public final List<VendorSettlement> settlements = new ArrayList<>();
    public ShopSettings settings = new ShopSettings();
    public LicenseEngine.VerificationResult license =
            new LicenseEngine.VerificationResult(LicenseEngine.Status.NONE, null, 0, null);

    private final List<Runnable> listeners = new ArrayList<>();
    private final java.util.Timer autoSyncTimer = new java.util.Timer("FirebaseAutoSync", true);
    private java.util.TimerTask pendingAutoSync = null;
    private java.util.TimerTask pendingCrossPush = null;
    private java.util.TimerTask crossPollTask = null;
    private volatile boolean crossSyncBusy = false;
    public volatile FirebaseSyncService.CrossDeviceRoomInfo crossDeviceRoomInfo = null;
    private int billsSinceLastFirebaseSync = 0;

    public DataStore(Path dataDir) {
        this.dataDir = dataDir;
        this.dbFile = dataDir.resolve("pos_data.json");
        AppLogger.get().init(dataDir);
        this.deviceId = LicenseEngine.resolveWindowsDeviceId(dataDir);
        this.firebase = new FirebaseSyncService(dataDir);
        load();
    }

    public static Path defaultDataDir() {
        return Paths.get(System.getProperty("user.home"), ".fruit_wholesale_pos");
    }

    public void addChangeListener(Runnable r) { listeners.add(r); }
    public void notifyChanged() {
        for (Runnable r : new ArrayList<>(listeners)) {
            try { r.run(); } catch (Exception ignored) {}
        }
    }

    /** Triggers debounced background Firebase sync after issuing N bills (Full Access + Auto-Sync + Signed In). */
    private synchronized void onBillIssuedForFirebaseSync() {
        if (isFullAccess() && settings.firebaseAutoSyncEnabled && firebase.isSignedIn()) {
            billsSinceLastFirebaseSync++;
            int interval = Math.max(1, settings.firebaseSyncBillInterval);
            if (billsSinceLastFirebaseSync >= interval) {
                billsSinceLastFirebaseSync = 0;
                scheduleFirebaseAutoSyncIfEnabled();
            }
        }
        scheduleCrossDevicePushIfEnabled();
    }

    /** Debounced background cross-device push (Full Access + Cross-Device Sync ON + Phone signed in). */
    public synchronized void scheduleCrossDevicePushIfEnabled() {
        if (!isFullAccess() || !settings.crossDeviceSyncEnabled || !isPhoneSignedIn()) return;
        if (pendingCrossPush != null) pendingCrossPush.cancel();
        pendingCrossPush = new java.util.TimerTask() {
            @Override
            public void run() {
                if (crossSyncBusy) return;
                crossSyncBusy = true;
                try {
                    FirebaseSyncService.CrossDeviceSyncOutcome out =
                            firebase.pushCrossDeviceSnapshot(DataStore.this, settings.isMainDevice);
                    crossDeviceRoomInfo = out.roomInfo;
                } catch (Exception e) {
                    AppLogger.get().warn("CrossSync", "Background cross-device push failed", e.getMessage());
                } finally {
                    crossSyncBusy = false;
                }
            }
        };
        autoSyncTimer.schedule(pendingCrossPush, 2500L);
    }

    /** Periodic 30s background check to pull updates pushed by other devices logged into the same phone number. */
    public synchronized void configureCrossDevicePoll() {
        if (crossPollTask != null) {
            crossPollTask.cancel();
            crossPollTask = null;
        }
        if (!isFullAccess() || !settings.crossDeviceSyncEnabled || !isPhoneSignedIn()) return;
        crossPollTask = new java.util.TimerTask() {
            @Override
            public void run() {
                if (crossSyncBusy) return;
                crossSyncBusy = true;
                try {
                    FirebaseSyncService.CrossDeviceSyncOutcome out =
                            firebase.smartCrossDeviceSync(DataStore.this, true);
                    crossDeviceRoomInfo = out.roomInfo;
                    if (out.isMainDevice != settings.isMainDevice) {
                        settings.isMainDevice = out.isMainDevice;
                        save();
                        notifyChanged();
                    }
                } catch (Exception e) {
                    AppLogger.get().warn("CrossSync", "Background cross-device poll skipped", e.getMessage());
                } finally {
                    crossSyncBusy = false;
                }
            }
        };
        autoSyncTimer.scheduleAtFixedRate(crossPollTask, 5000L, 30_000L);
    }

    /** Debounced background Firebase sync (Full Access + Auto-Sync enabled + Signed In). */
    public synchronized void scheduleFirebaseAutoSyncIfEnabled() {
        if (!isFullAccess() || !settings.firebaseAutoSyncEnabled || !firebase.isSignedIn()) return;
        if (pendingAutoSync != null) {
            pendingAutoSync.cancel();
        }
        pendingAutoSync = new java.util.TimerTask() {
            @Override
            public void run() {
                try {
                    firebase.syncToFirebase(DataStore.this);
                } catch (Exception e) {
                    AppLogger.get().warn("Firebase", "Auto-sync failed", e.getMessage());
                }
            }
        };
        autoSyncTimer.schedule(pendingAutoSync, 4000L);
    }

    public Strings strings() { return new Strings(settings.language); }
    public boolean isFullAccess() { return license.isFullAccess(); }
    public boolean isFreeTier() { return !license.isFullAccess(); }
    public boolean isPhoneSignedIn() {
        return settings.phoneSignInCompleted && !settings.signedInPhone.trim().isEmpty();
    }

    public void recomputeLicense() {
        license = LicenseEngine.verify(deviceId, settings.licenseKey, LocalDate.now());
        ReceiptPrinter.activeIsFullAccess = isFullAccess();
    }

    public synchronized void acceptUserAgreement() {
        settings.userAgreementAccepted = true;
        save();
        notifyChanged();
    }

    public synchronized void load() {
        try {
            Files.createDirectories(dataDir);
            if (Files.exists(dbFile)) {
                String raw = Files.readString(dbFile, StandardCharsets.UTF_8);
                importFullBackupMap(MiniJson.parseObject(raw), false);
            } else {
                seedDefaultFruits();
                save();
            }
        } catch (Exception e) {
            AppLogger.get().error("Storage", "Failed to load local database", e);
            if (fruits.isEmpty()) seedDefaultFruits();
        }
        recomputeLicense();
        if (isFreeTier()) {
            settings.darkMode = false;
            settings.amoledMode = false;
            settings.themeColorHex = "#167A48";
            settings.buttonRadius = 10;
        }
        UiTheme.applyTheme(settings.themeColorHex, settings.buttonRadius, settings.amoledMode, settings.darkMode);
        configureCrossDevicePoll();
        AppLogger.get().info("System", "Windows POS started (v" + APP_VERSION + ")",
                "DeviceID: " + deviceId + " | Plan: " + (isFullAccess() ? "Full Access" : "Free Tier"));
    }

    private void seedDefaultFruits() {
        if (!fruits.isEmpty()) return;
        int id = 1;
        String now = nowIso();
        for (String raw : DEFAULT_FRUITS) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", id++);
            m.put("name", raw);
            m.put("created_at", now);
            fruits.add(FruitCatalogItem.fromMap(m));
        }
    }

    public synchronized void save() {
        try {
            Files.createDirectories(dataDir);
            String json = MiniJson.stringify(exportFullBackupMap(true), true);
            Path tmp = dataDir.resolve("pos_data.json.tmp");
            Files.writeString(tmp, json, StandardCharsets.UTF_8);
            Files.move(tmp, dbFile, StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) {
            AppLogger.get().error("Storage", "Failed to save database", e);
        }
    }

    public synchronized Map<String, Object> exportFullBackupMap(boolean includeLocalAccount) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("schema_version", 9);
        map.put("exported_at", nowIso());
        map.put("fruit_catalog", mapList(fruits, FruitCatalogItem::toMap));
        map.put("vendors", mapList(vendors, Vendor::toMap));
        map.put("fruit_batches", mapList(batches, FruitBatch::toMap));
        map.put("customers", mapList(customers, Customer::toMap));
        map.put("sales", mapList(sales, Sale::toMap));
        map.put("vendor_settlements", mapList(settlements, VendorSettlement::toMap));
        List<Map<String, Object>> allItems = new ArrayList<>();
        for (Sale s : sales) {
            for (SaleItem it : s.items) allItems.add(it.toMap());
        }
        map.put("sale_items", allItems);
        map.put("sale_returns", mapList(saleReturns, SaleReturn::toMap));
        map.put("credit_payments", mapList(creditPayments, CreditPayment::toMap));
        map.put("old_credit_entries", mapList(oldCreditEntries, OldCreditEntry::toMap));
        map.put("labor_payments", mapList(laborPayments, LaborPayment::toMap));
        map.put("non_stock_bills", mapList(nonStockBills, NonStockBillRecord::toMap));

        String ownerPhone = (settings.signedInPhone != null && !settings.signedInPhone.trim().isEmpty())
                ? settings.signedInPhone.trim()
                : (!settings.phones.isEmpty() ? settings.phones.get(0).trim() : "");
        String ownerUid = (firebase != null && firebase.uid != null) ? firebase.uid.trim() : "";
        map.put("backup_owner_phone", ownerPhone);
        map.put("backup_owner_phone_normalized", normalizePhoneForOwnership(ownerPhone));
        map.put("backup_owner_uid", ownerUid);

        Map<String, Object> settingsMap = settings.toMap();
        if (!includeLocalAccount) {
            settingsMap.remove("license_key");
            settingsMap.remove("signed_in_phone");
            settingsMap.remove("phone_sign_in_completed");
            settingsMap.remove("cross_device_sync_enabled");
            settingsMap.remove("is_main_device");
            settingsMap.remove("last_cross_device_sync_at");
            settingsMap.remove("app_lock_pin");
            settingsMap.remove("app_lock_enabled");
            settingsMap.remove("usb_port_path");
        }
        map.put("shop_settings", settingsMap);

        Map<String, Object> branding = new LinkedHashMap<>();
        branding.put("company_logo", encodeImageFile(settings.companyLogoPath));
        branding.put("thermal_header", encodeImageFile(settings.thermalHeaderPath));
        map.put("branding_images", branding);
        return map;
    }

    public synchronized void importFullBackupMap(Map<String, Object> decoded, boolean preserveDeviceLicense) {
        importFullBackupMap(decoded, preserveDeviceLicense, false);
    }

    @SuppressWarnings("unchecked")
    public synchronized void importFullBackupMap(
            Map<String, Object> decoded, boolean preserveDeviceLicense, boolean preserveLocalHardware) {
        if (!decoded.containsKey("vendors")) {
            throw new IllegalArgumentException("Invalid Fruit POS backup JSON file.");
        }
        String prevPhone = settings.signedInPhone;
        boolean prevSignedIn = settings.phoneSignInCompleted;
        boolean prevAgreement = settings.userAgreementAccepted;
        String prevLicense = settings.licenseKey;
        boolean prevCrossSync = settings.crossDeviceSyncEnabled;
        boolean prevIsMain = settings.isMainDevice;
        String prevLastCross = settings.lastCrossDeviceSyncAt;
        String prevPrType = settings.printerType;
        String prevPrIp = settings.printerIp;
        int prevPrPort = settings.printerPort;
        String prevUsbName = settings.usbPrinterName;
        String prevUsbPort = settings.usbPortPath;
        String prevWinPr = settings.windowsPrinterName;
        boolean prevAppLockEnabled = settings.appLockEnabled;
        String prevAppLockPin = settings.appLockPin;
        boolean prevDark = settings.darkMode;
        boolean prevAmoled = settings.amoledMode;

        fruits.clear();
        vendors.clear();
        batches.clear();
        customers.clear();
        sales.clear();
        saleReturns.clear();
        creditPayments.clear();
        oldCreditEntries.clear();
        laborPayments.clear();
        nonStockBills.clear();
        settlements.clear();

        for (Map<String, Object> r : readObjList(decoded.get("fruit_catalog"))) fruits.add(FruitCatalogItem.fromMap(r));
        if (fruits.isEmpty()) seedDefaultFruits();

        Map<Integer, Vendor> vendorMap = new HashMap<>();
        for (Map<String, Object> r : readObjList(decoded.get("vendors"))) {
            Vendor v = Vendor.fromMap(r);
            vendors.add(v);
            vendorMap.put(v.id, v);
        }

        for (Map<String, Object> r : readObjList(decoded.get("fruit_batches"))) {
            FruitBatch b = FruitBatch.fromMap(r);
            Vendor v = vendorMap.get(b.vendorId);
            if (v != null) {
                b.vendorName = v.name;
                b.vendorArea = v.area;
            }
            batches.add(b);
        }

        Map<Integer, Customer> custMap = new HashMap<>();
        for (Map<String, Object> r : readObjList(decoded.get("customers"))) {
            Customer c = Customer.fromMap(r);
            customers.add(c);
            custMap.put(c.id, c);
        }

        Map<Integer, Sale> saleMap = new HashMap<>();
        for (Map<String, Object> r : readObjList(decoded.get("sales"))) {
            Sale s = Sale.fromMap(r);
            sales.add(s);
            saleMap.put(s.id, s);
        }

        Map<Integer, VendorSettlement> stMap = new HashMap<>();
        for (Map<String, Object> r : readObjList(decoded.get("vendor_settlements"))) {
            VendorSettlement st = VendorSettlement.fromMap(r);
            Vendor v = vendorMap.get(st.vendorId);
            if (v != null && st.vendorName.isEmpty()) st.vendorName = v.name;
            settlements.add(st);
            stMap.put(st.id, st);
        }

        for (Map<String, Object> r : readObjList(decoded.get("sale_items"))) {
            SaleItem it = SaleItem.fromMap(r);
            Vendor v = vendorMap.get(it.vendorId);
            if (v != null && it.vendorName.isEmpty()) it.vendorName = v.name;
            Sale parent = saleMap.get(it.saleId);
            if (parent != null) parent.items.add(it);
            if (it.settlementId != null && stMap.containsKey(it.settlementId)) {
                stMap.get(it.settlementId).items.add(it);
            }
        }

        for (Map<String, Object> r : readObjList(decoded.get("sale_returns"))) {
            SaleReturn sr = SaleReturn.fromMap(r);
            Vendor v = vendorMap.get(sr.vendorId);
            if (v != null && sr.vendorName.isEmpty()) sr.vendorName = v.name;
            saleReturns.add(sr);
            if (sr.settlementId != null && stMap.containsKey(sr.settlementId)) {
                stMap.get(sr.settlementId).returns.add(sr);
            }
        }
        for (VendorSettlement st : settlements) {
            NettedVendorLedger netted = netVendorItemsAndReturns(st.items, st.returns);
            st.items.clear();
            st.items.addAll(netted.activeItems);
            st.returns.clear();
            st.returns.addAll(netted.postSettlementReturns);
            st.damagedBatches.clear();
            for (FruitBatch b : batches) {
                if (b.damageSettlementId != null && b.damageSettlementId == st.id && b.hasDamage()) {
                    st.damagedBatches.add(b);
                }
            }
        }

        for (Map<String, Object> r : readObjList(decoded.get("credit_payments"))) {
            CreditPayment cp = CreditPayment.fromMap(r);
            Customer c = custMap.get(cp.customerId);
            if (c != null && cp.customerName.isEmpty()) cp.customerName = c.displayLabel();
            creditPayments.add(cp);
        }

        for (Map<String, Object> r : readObjList(decoded.get("old_credit_entries"))) {
            OldCreditEntry oc = OldCreditEntry.fromMap(r);
            Customer c = custMap.get(oc.customerId);
            if (c != null && oc.customerName.isEmpty()) oc.customerName = c.displayLabel();
            oldCreditEntries.add(oc);
        }

        for (Map<String, Object> r : readObjList(decoded.get("labor_payments"))) {
            laborPayments.add(LaborPayment.fromMap(r));
        }

        for (Map<String, Object> r : readObjList(decoded.get("non_stock_bills"))) {
            nonStockBills.add(NonStockBillRecord.fromMap(r));
        }

        Object rawSettings = decoded.get("shop_settings");
        if (rawSettings instanceof Map<?, ?>) {
            settings = ShopSettings.fromMap((Map<String, Object>) rawSettings);
            Object rawImages = decoded.get("branding_images");
            if (rawImages instanceof Map<?, ?>) {
                Map<String, Object> imgMap = (Map<String, Object>) rawImages;
                String logo = restoreImageEntry(imgMap.get("company_logo"), "company_logo");
                if (logo != null) settings.companyLogoPath = logo;
                String header = restoreImageEntry(imgMap.get("thermal_header"), "thermal_header");
                if (header != null) settings.thermalHeaderPath = header;
            }
        }

        if (preserveDeviceLicense) {
            settings.signedInPhone = prevPhone;
            settings.phoneSignInCompleted = prevSignedIn;
            settings.licenseKey = prevLicense;
            settings.crossDeviceSyncEnabled = prevCrossSync;
            settings.isMainDevice = prevIsMain;
            settings.lastCrossDeviceSyncAt = prevLastCross;
            settings.appLockEnabled = prevAppLockEnabled;
            settings.appLockPin = prevAppLockPin;
            settings.usbPortPath = prevUsbPort;
            if (prevAgreement) settings.userAgreementAccepted = true;
        }
        if (preserveLocalHardware) {
            settings.printerType = prevPrType;
            settings.printerIp = prevPrIp;
            settings.printerPort = prevPrPort;
            settings.usbPrinterName = prevUsbName;
            settings.usbPortPath = prevUsbPort;
            settings.windowsPrinterName = prevWinPr;
            settings.darkMode = prevDark;
            settings.amoledMode = prevAmoled;
        }
        for (Customer c : customers) {
            reconcileCustomerBills(c);
        }
        recomputeLicense();
        if (isFreeTier()) {
            settings.darkMode = false;
            settings.amoledMode = false;
            settings.themeColorHex = "#167A48";
            settings.buttonRadius = 10;
        }
        UiTheme.applyTheme(settings.themeColorHex, settings.buttonRadius, settings.amoledMode, settings.darkMode);
    }

    public synchronized void exportBackupToFile(Path target) throws IOException {
        String json = MiniJson.stringify(exportFullBackupMap(false), true);
        Files.writeString(target, json, StandardCharsets.UTF_8);
        AppLogger.get().info("Backup", "Exported offline JSON backup", target.toString());
    }

    public static String normalizePhoneForOwnership(String raw) {
        if (raw == null) return "";
        String digits = raw.replaceAll("\\D", "");
        if (digits.isEmpty()) return "";
        return digits.length() > 9 ? digits.substring(digits.length() - 9) : digits;
    }

    /**
     * Verifies offline backup ownership: restores ONLY if either the Phone Number
     * OR the Firebase UID matches the current device/account.
     */
    public static boolean isBackupOwnerAuthorized(
            String backupOwnerPhone, String backupOwnerUid,
            String currentPhone, String currentUid, List<String> currentShopPhones) {
        String bPhone = normalizePhoneForOwnership(backupOwnerPhone);
        String bUid = backupOwnerUid == null ? "" : backupOwnerUid.trim();
        String cUid = currentUid == null ? "" : currentUid.trim();

        Set<String> localPhones = new HashSet<>();
        String cp = normalizePhoneForOwnership(currentPhone);
        if (!cp.isEmpty()) localPhones.add(cp);
        if (currentShopPhones != null) {
            for (String p : currentShopPhones) {
                String np = normalizePhoneForOwnership(p);
                if (!np.isEmpty()) localPhones.add(np);
            }
        }
        boolean phoneMatched = !bPhone.isEmpty() && localPhones.contains(bPhone);
        boolean uidMatched = !bUid.isEmpty() && !cUid.isEmpty() && bUid.equals(cUid);
        return phoneMatched || uidMatched;
    }

    @SuppressWarnings("unchecked")
    public static String[] extractBackupOwnerMetadata(Map<String, Object> decoded) {
        String phone = MiniJson.str(decoded, "backup_owner_phone_normalized", "").trim();
        if (phone.isEmpty()) phone = MiniJson.str(decoded, "backup_owner_phone", "").trim();
        if (phone.isEmpty() && decoded.get("shop_settings") instanceof Map<?, ?>) {
            Map<String, Object> sm = (Map<String, Object>) decoded.get("shop_settings");
            String signed = MiniJson.str(sm, "signed_in_phone", "").trim();
            if (!signed.isEmpty()) {
                phone = signed;
            } else if (sm.get("phones") instanceof Collection<?>) {
                for (Object o : (Collection<?>) sm.get("phones")) {
                    String s = o == null ? "" : o.toString().trim();
                    if (!s.isEmpty()) { phone = s; break; }
                }
            }
        }
        String uid = MiniJson.str(decoded, "backup_owner_uid", "").trim();
        return new String[]{phone, uid};
    }

    public synchronized void importBackupFromFile(Path source) throws IOException {
        String raw = Files.readString(source, StandardCharsets.UTF_8);
        Map<String, Object> decoded = MiniJson.parseObject(raw);
        String[] owner = extractBackupOwnerMetadata(decoded);
        String curUid = (firebase != null && firebase.uid != null) ? firebase.uid.trim() : "";
        if (!isBackupOwnerAuthorized(owner[0], owner[1], settings.signedInPhone, curUid, settings.phones)) {
            throw new IllegalStateException(
                    "Offline backup restore blocked: neither the Phone Number nor Firebase UID in this backup matches your account.");
        }
        importFullBackupMap(decoded, true);
        save();
        AppLogger.get().info("Backup", "Restored offline JSON backup", source.toString());
        notifyChanged();
    }

    /**
     * Clears all shop sales, stock batches, returns, settlements, payments, and resets
     * customer balances to 0 while preserving Vendors, Customers, Fruit Catalog, Settings & License.
     * Must only be invoked after POS License Admin approval.
     */
    public synchronized void clearShopSalesHistory() {
        if (!isFullAccess()) {
            throw new IllegalStateException("Clear Shop Sale History requires Full Access.");
        }
        batches.clear();
        sales.clear();
        saleReturns.clear();
        creditPayments.clear();
        oldCreditEntries.clear();
        laborPayments.clear();
        nonStockBills.clear();
        settlements.clear();
        for (Customer c : customers) {
            c.outstandingBalance = 0.0;
        }
        save();
        AppLogger.get().warn("ClearHistory", "Shop sales history cleared (Admin Approved)", "DeviceID: " + deviceId);
        notifyChanged();
        scheduleFirebaseAutoSyncIfEnabled();
        scheduleCrossDevicePushIfEnabled();
    }

    // -------------------- LICENSING & SETTINGS --------------------

    public synchronized LicenseEngine.VerificationResult completePhoneSignIn(String phone, String licenseKey) {
        String p = phone == null ? "" : phone.trim();
        String k = licenseKey == null ? "" : licenseKey.trim();
        String statusOverride = "";
        int planDays = 0;
        String planLabel = "";
        boolean markTrialUsed = settings.freeTrialUsed;

        // If License Key left empty: check Firebase for existing plan, enforce revocation,
        // or automatically activate a one-time 7-Day Free Trial for brand-new users!
        if (k.isEmpty()) {
            FirebaseSyncService.CloudLicenseLookup lookup = firebase.lookupCloudLicense(deviceId);
            Map<String, Object> cloud = lookup.record;
            String cloudStatus = cloud == null ? "" : MiniJson.str(cloud, "status", "");
            String cloudKey = cloud == null ? "" : MiniJson.str(cloud, "license_key", "").trim();
            boolean cloudTrialUsed = cloud != null && MiniJson.bool(cloud, "trial_used", false);

            if ("revoked".equalsIgnoreCase(cloudStatus)) {
                settings.freeTrialUsed = true;
                markTrialUsed = true;
            } else if (!cloudKey.isEmpty()) {
                LicenseEngine.VerificationResult cloudCheck = LicenseEngine.verify(deviceId, cloudKey, LocalDate.now());
                if (cloudCheck.isFullAccess()) {
                    k = cloudCheck.normalizedKey;
                    statusOverride = cloudStatus;
                    planDays = MiniJson.numInt(cloud, "plan_days", 0);
                    planLabel = MiniJson.str(cloud, "plan_label", "");
                    if (cloudTrialUsed) settings.freeTrialUsed = true;
                    markTrialUsed = cloudTrialUsed || settings.freeTrialUsed;
                    AppLogger.get().info("LicenseCloud", "Auto-recovered valid license from Firebase", "DeviceID: " + deviceId);
                } else {
                    settings.freeTrialUsed = true;
                    markTrialUsed = true;
                }
            } else {
                boolean eligibleForAutoTrial = !settings.freeTrialUsed
                        && !cloudTrialUsed
                        && (lookup.notFound
                            || (cloud != null && !"revoked".equalsIgnoreCase(cloudStatus))
                            || (!lookup.reachable && settings.licenseKey.isEmpty()));
                if (eligibleForAutoTrial) {
                    k = LicenseEngine.generateLicenseKey(deviceId, LocalDate.now(), LicenseEngine.FREE_TRIAL_DAYS);
                    statusOverride = "trial";
                    planDays = LicenseEngine.FREE_TRIAL_DAYS;
                    planLabel = "7-Day Free Trial";
                    settings.freeTrialUsed = true;
                    markTrialUsed = true;
                    AppLogger.get().info("License", "Automatically activated 7-Day Free Trial for new user", "Phone: " + p);
                }
            }
        }

        if (!k.isEmpty()) {
            LicenseEngine.VerificationResult res = LicenseEngine.verify(deviceId, k, LocalDate.now());
            if (!res.isFullAccess()) {
                AppLogger.get().warn("License", "Sign-in key rejected (" + res.status + ")", "Phone: " + p);
                return res;
            }
            settings.signedInPhone = p;
            settings.phoneSignInCompleted = true;
            settings.licenseKey = res.normalizedKey;
            if (settings.phones.isEmpty() || (settings.phones.size() == 1 && "077 123 4567".equals(settings.phones.get(0)))) {
                settings.phones = new ArrayList<>(Collections.singletonList(p));
            }
            recomputeLicense();
            save();
            final String expStr = res.expiryDate != null ? res.expiryDate.toString() : "";
            final String normKey = res.normalizedKey;
            final String fStatus = statusOverride;
            final int fDays = planDays;
            final String fLabel = planLabel;
            final boolean fTrial = markTrialUsed;
            runCloudLicenseAsync(() -> firebase.upsertCloudLicense(
                    deviceId, p, normKey, expStr, fStatus, fDays, fLabel, fTrial));
            AppLogger.get().info("License", "Full Access activated", "Phone: " + p + " | Days left: " + license.daysRemaining);
            notifyChanged();
            return license;
        }

        settings.signedInPhone = p;
        settings.phoneSignInCompleted = true;
        settings.licenseKey = "";
        if (settings.phones.isEmpty() || (settings.phones.size() == 1 && "077 123 4567".equals(settings.phones.get(0)))) {
            settings.phones = new ArrayList<>(Collections.singletonList(p));
        } else if (settings.phones.size() > 1) {
            settings.phones = new ArrayList<>(Collections.singletonList(settings.phones.get(0)));
        }
        settings.autoRefreshSeconds = 0;
        settings.appLockEnabled = false;
        recomputeLicense();
        save();
        runCloudLicenseAsync(() -> firebase.upsertCloudLicense(deviceId, p, "", "", "pending", 0, "", true));
        AppLogger.get().info("License", "Signed in with Free Tier mode", "Phone: " + p);
        notifyChanged();
        return license;
    }

    public synchronized void revokeLocalLicense() {
        settings.licenseKey = "";
        settings.freeTrialUsed = true;
        if (settings.phones.size() > 1) {
            settings.phones = new ArrayList<>(Collections.singletonList(settings.phones.get(0)));
        }
        settings.autoRefreshSeconds = 0;
        settings.appLockEnabled = false;
        recomputeLicense();
        save();
        AppLogger.get().warn("LicenseCloud", "License plan removed/revoked by admin", "Reverted to Free Tier");
        notifyChanged();
    }

    /** Background sync on startup: unlocks issued/upgraded plans and enforces admin revocations. */
    public boolean checkCloudLicenseSilently() {
        FirebaseSyncService.CloudLicenseLookup lookup = firebase.lookupCloudLicense(deviceId);
        if (!lookup.reachable || lookup.record == null) return false;
        String cloudStatus = MiniJson.str(lookup.record, "status", "");
        if ("revoked".equalsIgnoreCase(cloudStatus)) {
            if (!settings.licenseKey.isEmpty()) revokeLocalLicense();
            return false;
        }
        String cloudKey = MiniJson.str(lookup.record, "license_key", "").trim();
        if (cloudKey.isEmpty()) return false;
        LicenseEngine.VerificationResult res = LicenseEngine.verify(deviceId, cloudKey, LocalDate.now());
        if (!res.isFullAccess()) return false;
        synchronized (this) {
            if (res.normalizedKey.equals(settings.licenseKey) && isFullAccess()) return true;
            settings.licenseKey = res.normalizedKey;
            recomputeLicense();
            save();
        }
        AppLogger.get().info("LicenseCloud", "Synced active license from Firebase", "Days left: " + license.daysRemaining);
        notifyChanged();
        return true;
    }

    private void runCloudLicenseAsync(Runnable task) {
        Thread t = new Thread(task, "CloudLicenseSync");
        t.setDaemon(true);
        t.start();
    }

    public synchronized void updateSettings(ShopSettings updated) {
        ShopSettings prev = this.settings;
        if (prev != null && prev.userAgreementAccepted) {
            updated.userAgreementAccepted = true;
        }
        if (isFreeTier()) {
            if (updated.phones.size() > 1) {
                updated.phones = new ArrayList<>(Collections.singletonList(updated.phones.get(0)));
            }
            updated.autoRefreshSeconds = 0;
            updated.appLockEnabled = false;
            updated.crossDeviceSyncEnabled = false;
            updated.darkMode = false;
            updated.amoledMode = false;
            updated.themeColorHex = "#167A48";
            updated.buttonRadius = 10;
            updated.showBankDetailsOnBill = false;
        }
        boolean sharedProfileChanged = prev == null
                || !Objects.equals(prev.shopNameSi, updated.shopNameSi)
                || !Objects.equals(prev.shopNameEn, updated.shopNameEn)
                || !Objects.equals(prev.address, updated.address)
                || !Objects.equals(prev.phones, updated.phones)
                || Double.compare(prev.commissionPercent, updated.commissionPercent) != 0
                || !Objects.equals(prev.receiptFooterSi, updated.receiptFooterSi)
                || !Objects.equals(prev.receiptFooterEn, updated.receiptFooterEn)
                || prev.showBrandingFooter != updated.showBrandingFooter
                || !Objects.equals(prev.bankName, updated.bankName)
                || !Objects.equals(prev.bankAccountName, updated.bankAccountName)
                || !Objects.equals(prev.bankAccountNumber, updated.bankAccountNumber)
                || !Objects.equals(prev.bankBranch, updated.bankBranch)
                || prev.showBankDetailsOnBill != updated.showBankDetailsOnBill;

        this.settings = updated;
        UiTheme.applyTheme(settings.themeColorHex, settings.buttonRadius, settings.amoledMode, settings.darkMode);
        recomputeLicense();
        configureCrossDevicePoll();
        save();
        notifyChanged();
        if (sharedProfileChanged) {
            scheduleCrossDevicePushIfEnabled();
        }
    }

    // -------------------- FRUIT CATALOG --------------------

    public synchronized void addFruit(String nameSi, String nameEn) {
        FruitCatalogItem f = new FruitCatalogItem();
        f.id = nextId(fruits, x -> x.id);
        f.nameSi = nameSi.trim();
        f.nameEn = nameEn.trim();
        f.name = (!f.nameSi.isEmpty() && !f.nameEn.isEmpty()) ? f.nameSi + " / " + f.nameEn
                : (!f.nameSi.isEmpty() ? f.nameSi : f.nameEn);
        f.createdAt = nowIso();
        fruits.add(f);
        save();
        notifyChanged();
        scheduleCrossDevicePushIfEnabled();
    }

    public synchronized void deleteFruit(int id) {
        fruits.removeIf(f -> f.id == id);
        save();
        notifyChanged();
        scheduleCrossDevicePushIfEnabled();
    }

    // -------------------- VENDORS & STOCKS --------------------

    public synchronized Vendor addVendor(String name, String phone, String area) {
        Vendor v = new Vendor();
        v.id = nextId(vendors, x -> x.id);
        v.name = name.trim();
        v.phone = phone.trim();
        v.area = area.trim();
        v.createdAt = nowIso();
        vendors.add(v);
        vendors.sort(Comparator.comparing(a -> a.name.toLowerCase()));
        save();
        notifyChanged();
        scheduleCrossDevicePushIfEnabled();
        return v;
    }

    public synchronized void updateVendor(Vendor v) {
        for (FruitBatch b : batches) {
            if (b.vendorId == v.id) {
                b.vendorName = v.name;
                b.vendorArea = v.area;
            }
        }
        vendors.sort(Comparator.comparing(a -> a.name.toLowerCase()));
        save();
        notifyChanged();
        scheduleCrossDevicePushIfEnabled();
    }

    public synchronized String generateNextBatchCode(boolean purchased) {
        return generateNextBatchCode(purchased, null);
    }

    /**
     * Generates Batch ID formatted as `VendorName-MM/DD-NN` (e.g., `UG-12/14-03`).
     * Falls back to `PUR` / `LOT` when no vendor name is provided.
     */
    public synchronized String generateNextBatchCode(boolean purchased, String vendorName) {
        String cleanVendor = vendorName == null ? "" : vendorName.trim().replaceAll("\\s+", "");
        if (cleanVendor.length() > 14) cleanVendor = cleanVendor.substring(0, 14);
        String tag = cleanVendor.isEmpty() ? (purchased ? "PUR" : "LOT") : cleanVendor;
        String prefix = tag + "-" + LocalDate.now().format(BATCH_MD) + "-";
        int maxSeq = 0;
        int count = 0;
        for (FruitBatch b : batches) {
            if (b.batchCode != null && b.batchCode.startsWith(prefix)) {
                count++;
                String tail = b.batchCode.substring(prefix.length()).trim();
                try {
                    int n = Integer.parseInt(tail);
                    if (n > maxSeq) maxSeq = n;
                } catch (Exception ignored) {}
            }
        }
        int nextSeq = Math.max(maxSeq, count) + 1;
        return prefix + String.format("%02d", nextSeq);
    }

    public synchronized FruitBatch addBatch(
            String batchCode, int vendorId, String fruitName, String stockUnit,
            String stockSource, double purchaseUnitCost, double purchaseTotalCost,
            String supplierName, double quantity, String notes) {
        return addBatch(batchCode, vendorId, fruitName, "", stockUnit, stockSource,
                purchaseUnitCost, purchaseTotalCost, supplierName, quantity, notes);
    }

    public synchronized FruitBatch addBatch(
            String batchCode, int vendorId, String fruitName, String quality, String stockUnit,
            String stockSource, double purchaseUnitCost, double purchaseTotalCost,
            String supplierName, double quantity, String notes) {
        Vendor v = findVendor(vendorId);
        FruitBatch b = new FruitBatch();
        b.id = nextId(batches, x -> x.id);
        b.batchCode = batchCode.trim();
        b.vendorId = vendorId;
        b.vendorName = v != null ? v.name : "";
        b.vendorArea = v != null ? v.area : "";
        b.fruitName = fruitName.trim();
        b.quality = quality == null ? "" : quality.trim();
        b.stockUnit = "boxes".equals(stockUnit) ? "boxes" : "kg";
        b.stockSource = "purchased".equals(stockSource) ? "purchased" : "vendor";
        b.purchaseUnitCost = b.isPurchased() ? purchaseUnitCost : 0.0;
        b.purchaseTotalCost = b.isPurchased()
                ? (purchaseTotalCost > 0 ? purchaseTotalCost : round2(purchaseUnitCost * quantity)) : 0.0;
        b.supplierName = b.isPurchased() ? supplierName.trim() : "";
        if (b.isBoxes()) {
            b.initialCrates = (int) Math.round(quantity);
            b.remainingCrates = b.initialCrates;
        } else {
            b.initialWeightKg = quantity;
            b.remainingWeightKg = quantity;
        }
        b.notes = notes.trim();
        b.isClosed = false;
        b.receivedAt = nowIso();
        batches.add(0, b);
        save();
        notifyChanged();
        scheduleCrossDevicePushIfEnabled();
        return b;
    }

    public synchronized void updateBatch(FruitBatch updated) {
        Vendor v = findVendor(updated.vendorId);
        if (v != null) {
            updated.vendorName = v.name;
            updated.vendorArea = v.area;
        }
        save();
        notifyChanged();
        scheduleCrossDevicePushIfEnabled();
    }

    public synchronized void closeBatch(int batchId) {
        for (FruitBatch b : batches) {
            if (b.id == batchId) {
                b.isClosed = true;
                break;
            }
        }
        save();
        notifyChanged();
        scheduleCrossDevicePushIfEnabled();
    }

    /** Clears remaining stock in a batch as Damage Stock (printed on the Vendor Settlement Bill). */
    public synchronized void markBatchAsDamage(int batchId, String damageNotes) {
        FruitBatch b = findBatch(batchId);
        if (b == null) return;
        if (b.isBoxes()) {
            b.damagedCrates += Math.max(0, b.remainingCrates);
            b.remainingCrates = 0;
        } else {
            b.damagedWeightKg = Math.round((b.damagedWeightKg + Math.max(0.0, b.remainingWeightKg)) * 1000.0) / 1000.0;
            b.remainingWeightKg = 0.0;
        }
        String note = damageNotes == null ? "" : damageNotes.trim();
        b.damageNotes = !note.isEmpty() ? note : (b.damageNotes.isEmpty() ? "Damage" : b.damageNotes);
        b.isClosed = true;
        save();
        notifyChanged();
        scheduleCrossDevicePushIfEnabled();
    }

    /** Clears remaining stock without adding Damage (removes batch if unused, else closes at 0 remaining). */
    public synchronized void clearOrRemoveBatch(int batchId) {
        boolean referenced = false;
        for (Sale s : sales) {
            for (SaleItem si : s.items) {
                if (si.batchId == batchId) { referenced = true; break; }
            }
            if (referenced) break;
        }
        if (!referenced) {
            for (SaleReturn sr : saleReturns) {
                if (sr.batchId == batchId) { referenced = true; break; }
            }
        }
        if (!referenced) {
            batches.removeIf(b -> b.id == batchId);
        } else {
            FruitBatch b = findBatch(batchId);
            if (b != null) {
                b.remainingWeightKg = 0.0;
                b.remainingCrates = 0;
                b.isClosed = true;
            }
        }
        save();
        notifyChanged();
        scheduleCrossDevicePushIfEnabled();
    }

    public synchronized List<FruitBatch> getUnsettledDamagedBatchesForVendor(int vendorId) {
        List<FruitBatch> out = new ArrayList<>();
        for (FruitBatch b : batches) {
            if (b.vendorId == vendorId && !b.isPurchased() && b.damageSettlementId == null && b.hasDamage()) {
                out.add(b);
            }
        }
        return out;
    }

    public synchronized List<FruitBatch> getAvailableBatches() {
        List<FruitBatch> out = new ArrayList<>();
        for (FruitBatch b : batches) {
            if (b.hasRemainingStock()) out.add(b);
        }
        return out;
    }

    public synchronized List<FruitBatch> getPurchasedBatches(LocalDate filterDate) {
        List<FruitBatch> out = new ArrayList<>();
        for (FruitBatch b : batches) {
            if (!b.isPurchased()) continue;
            if (filterDate != null && !parseIso(b.receivedAt).toLocalDate().equals(filterDate)) continue;
            out.add(b);
        }
        return out;
    }

    public synchronized List<FruitBatch> getBatchesForVendor(int vendorId) {
        List<FruitBatch> out = new ArrayList<>();
        for (FruitBatch b : batches) {
            if (b.vendorId == vendorId) out.add(b);
        }
        return out;
    }

    // -------------------- CUSTOMERS & CREDIT --------------------

    public synchronized Customer addCustomer(String name, String phone, String shopName, double creditLimit) {
        Customer c = new Customer();
        c.id = nextId(customers, x -> x.id);
        c.name = name.trim();
        c.phone = phone.trim();
        c.shopName = shopName.trim();
        c.creditLimit = creditLimit;
        c.outstandingBalance = 0.0;
        c.createdAt = nowIso();
        customers.add(c);
        customers.sort(Comparator.comparing(a -> a.name.toLowerCase()));
        save();
        notifyChanged();
        scheduleCrossDevicePushIfEnabled();
        return c;
    }

    public synchronized void updateCustomer(Customer c) {
        customers.sort(Comparator.comparing(a -> a.name.toLowerCase()));
        save();
        notifyChanged();
        scheduleCrossDevicePushIfEnabled();
    }

    /** Removes a customer (Full Access only) while keeping historical bills & payments intact. */
    public synchronized void deleteCustomer(int customerId) {
        if (!isFullAccess()) {
            throw new IllegalStateException("Removing customers requires Full Access.");
        }
        customers.removeIf(c -> c.id == customerId);
        for (Sale s : sales) {
            if (s.customerId != null && s.customerId == customerId) s.customerId = null;
        }
        for (SaleReturn r : saleReturns) {
            if (r.customerId != null && r.customerId == customerId) r.customerId = null;
        }
        for (CreditPayment cp : creditPayments) {
            if (cp.customerId == customerId) cp.customerId = 0;
        }
        for (OldCreditEntry oc : oldCreditEntries) {
            if (oc.customerId == customerId) oc.customerId = 0;
        }
        save();
        notifyChanged();
        scheduleFirebaseAutoSyncIfEnabled();
        scheduleCrossDevicePushIfEnabled();
    }

    public synchronized OldCreditEntry recordOldCreditEntry(Customer customer, double amount, String notes, String recordedAtIso) {
        if (!isFullAccess()) {
            throw new IllegalStateException("Old Credit History requires Full Access.");
        }
        OldCreditEntry oc = new OldCreditEntry();
        oc.id = nextId(oldCreditEntries, x -> x.id);
        oc.entryNo = "#OC-" + (1000 + oc.id);
        oc.customerId = customer.id;
        oc.customerName = customer.displayLabel();
        oc.amount = round2(Math.max(0.0, amount));
        oc.notes = notes == null ? "" : notes.trim();
        oc.recordedAt = (recordedAtIso != null && !recordedAtIso.trim().isEmpty()) ? recordedAtIso.trim() : nowIso();
        oldCreditEntries.add(0, oc);
        customer.outstandingBalance = round2(customer.outstandingBalance + oc.amount);
        save();
        notifyChanged();
        scheduleCrossDevicePushIfEnabled();
        return oc;
    }

    public synchronized double getTotalCustomerOutstanding() {
        double sum = 0;
        for (Customer c : customers) sum += c.outstandingBalance;
        return sum;
    }

    public synchronized CreditPayment recordCreditPayment(Customer customer, double amount, String notes) {
        double prev = customer.outstandingBalance;
        double rem = Math.max(0.0, round2(prev - amount));

        CreditPayment cp = new CreditPayment();
        cp.id = nextId(creditPayments, x -> x.id);
        cp.receiptNo = "#CR-" + (1000 + cp.id);
        cp.customerId = customer.id;
        cp.customerName = customer.displayLabel();
        cp.amount = round2(amount);
        cp.previousBalance = prev;
        cp.remainingBalance = rem;
        cp.notes = notes == null ? "" : notes.trim();
        cp.paidAt = nowIso();

        customer.outstandingBalance = rem;
        creditPayments.add(0, cp);

        // Reconcile customer's credit bills against actual remaining balance
        reconcileCustomerBills(customer);

        save();
        notifyChanged();
        scheduleCrossDevicePushIfEnabled();
        return cp;
    }

    /**
     * Ensures a customer's credit bills (`settledCreditAmount`) always match their
     * actual `outstandingBalance` (newest bills keep up to remaining balance open;
     * when balance is 0, every bill is marked Settled).
     */
    private void reconcileCustomerBills(Customer customer) {
        if (customer == null) return;
        List<Sale> creditBills = new ArrayList<>();
        for (Sale s : sales) {
            if (s.customerId != null && s.customerId == customer.id && s.balanceAmount > 0.001) {
                creditBills.add(s);
            }
        }
        creditBills.sort((a, b) -> {
            int cmp = b.createdAt.compareTo(a.createdAt);
            return cmp != 0 ? cmp : Integer.compare(b.id, a.id);
        });
        double leftOpen = Math.max(0.0, customer.outstandingBalance);
        for (Sale s : creditBills) {
            double desiredOpen = Math.min(s.balanceAmount, leftOpen);
            s.settledCreditAmount = round2(Math.max(0.0, s.balanceAmount - desiredOpen));
            leftOpen = Math.max(0.0, leftOpen - desiredOpen);
        }
    }

    public synchronized boolean vendorHasAnyStock(int vendorId) {
        for (FruitBatch b : batches) {
            if (b.vendorId == vendorId) return true;
        }
        return false;
    }

    public synchronized List<Vendor> getVendorsWithStocks() {
        Set<Integer> ids = new HashSet<>();
        for (FruitBatch b : batches) ids.add(b.vendorId);
        List<Vendor> out = new ArrayList<>();
        for (Vendor v : vendors) {
            if (ids.contains(v.id)) out.add(v);
        }
        return out;
    }

    public synchronized LaborPayment recordLaborPayment(String workerName, double amount, String notes) {
        return recordLaborPayment(workerName, amount, "cash", "other", null, "", notes);
    }

    public synchronized LaborPayment recordLaborPayment(
            String workerName, double amount, String paymentMethod, String category,
            Integer vendorId, String vendorName, String notes) {
        if (!isFullAccess()) throw new IllegalStateException("Other Payments requires Full Access.");
        LaborPayment lp = new LaborPayment();
        lp.id = nextId(laborPayments, x -> x.id);
        lp.voucherNo = "#LB-" + (1000 + lp.id);
        lp.workerName = workerName.trim();
        lp.amount = round2(amount);
        lp.paymentMethod = "bank".equals(paymentMethod) ? "bank" : "cash";
        lp.category = (category == null || category.trim().isEmpty()) ? "other" : category.trim();
        lp.vendorId = vendorId;
        lp.vendorName = vendorName == null ? "" : vendorName.trim();
        lp.notes = notes == null ? "" : notes.trim();
        lp.paidAt = nowIso();
        laborPayments.add(0, lp);
        save();
        notifyChanged();
        scheduleCrossDevicePushIfEnabled();
        return lp;
    }

    public synchronized List<LaborPayment> getUnsettledVendorLaborCharges(int vendorId) {
        List<LaborPayment> out = new ArrayList<>();
        for (LaborPayment lp : laborPayments) {
            if (lp.vendorId != null && lp.vendorId == vendorId
                    && "vendor_labor".equals(lp.category)
                    && lp.settlementId == null) {
                out.add(lp);
            }
        }
        return out;
    }

    public synchronized NonStockBillRecord saveNonStockBill(
            String customerName, String notes, List<ReceiptPrinter.NonStockBillItem> items) {
        List<Map<String, Object>> encoded = new ArrayList<>();
        double total = 0.0;
        int boxes = 0;
        for (ReceiptPrinter.NonStockBillItem it : items) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("item_name", it.itemName);
            m.put("quantity", it.quantity);
            m.put("unit_price", it.unitPrice);
            m.put("boxes", it.boxCount);
            encoded.add(m);
            total += it.lineTotal();
            boxes += it.boxCount;
        }
        NonStockBillRecord rec = new NonStockBillRecord();
        rec.id = nextId(nonStockBills, x -> x.id);
        rec.customerName = customerName == null ? "" : customerName.trim();
        rec.notes = notes == null ? "" : notes.trim();
        rec.itemsJson = MiniJson.stringify(encoded, false);
        rec.totalAmount = round2(total);
        rec.totalBoxes = boxes;
        rec.createdAt = nowIso();
        nonStockBills.add(0, rec);
        save();
        notifyChanged();
        scheduleCrossDevicePushIfEnabled();
        return rec;
    }

    public synchronized List<NonStockBillRecord> getNonStockBills(LocalDate filterDate) {
        List<NonStockBillRecord> out = new ArrayList<>();
        for (NonStockBillRecord r : nonStockBills) {
            if (filterDate == null || parseIso(r.createdAt).toLocalDate().equals(filterDate)) {
                out.add(r);
            }
        }
        return out;
    }

    public synchronized void deleteNonStockBill(int id) {
        nonStockBills.removeIf(r -> r.id == id);
        save();
        notifyChanged();
        scheduleCrossDevicePushIfEnabled();
    }

    // -------------------- SALES & RETURNS --------------------

    public synchronized Sale completeSale(
            Customer customer, String walkInName, String paymentMode,
            List<SaleItem> items, double paidInput,
            double laborCharge, double transportCharge, double discount, String notes) {
        return completeSale(customer, walkInName, paymentMode, items, paidInput,
                false, "", false, laborCharge, transportCharge, discount, notes);
    }

    public synchronized Sale completeSale(
            Customer customer, String walkInName, String paymentMode,
            List<SaleItem> items, double paidInput,
            boolean isCheque, String chequeNo, boolean includePreviousBalance,
            double laborCharge, double transportCharge, double discount, String notes) {
        if (items.isEmpty()) throw new IllegalArgumentException("Bill has no items.");
        if ("bank".equals(paymentMode) && !isFullAccess()) {
            throw new IllegalStateException("Bank payment requires Full Access.");
        }

        double effLabor = isFullAccess() ? Math.max(0.0, laborCharge) : 0.0;
        double effTransport = isFullAccess() ? Math.max(0.0, transportCharge) : 0.0;

        // Validate stock first
        for (SaleItem item : items) {
            FruitBatch b = findBatch(item.batchId);
            if (b == null) throw new IllegalStateException("Batch " + item.batchCode + " not found.");
            if (b.isBoxes()) {
                if (item.crates <= 0 || item.crates > b.remainingCrates) {
                    throw new IllegalStateException("Insufficient stock in " + b.batchCode);
                }
            } else {
                if (item.weightKg > b.remainingWeightKg + 0.001) {
                    throw new IllegalStateException("Insufficient stock in " + b.batchCode);
                }
            }
        }

        // Deduct stock
        for (SaleItem item : items) {
            FruitBatch b = findBatch(item.batchId);
            if (b.isBoxes()) {
                b.remainingCrates = Math.max(0, b.remainingCrates - item.crates);
                if (b.remainingCrates <= 0) b.isClosed = true;
            } else {
                b.remainingWeightKg = Math.max(0.0, b.remainingWeightKg - item.weightKg);
                if (b.remainingWeightKg <= 0.001) {
                    b.remainingWeightKg = 0.0;
                    b.isClosed = true;
                }
            }
        }

        double itemsSub = 0;
        double commTotal = 0;
        for (SaleItem it : items) {
            itemsSub += it.lineTotal;
            commTotal += it.commissionAmount;
        }
        double gross = itemsSub + effLabor + effTransport;
        double effDiscount = Math.max(0.0, Math.min(gross, discount));
        double total = round2(Math.max(0.0, gross - effDiscount));

        double actualPaid;
        double balance;
        if ("credit".equals(paymentMode)) {
            actualPaid = 0.0;
            balance = total;
        } else if ("partial".equals(paymentMode)) {
            actualPaid = Math.max(0.0, Math.min(total, paidInput));
            balance = round2(Math.max(0.0, total - actualPaid));
        } else {
            actualPaid = total;
            balance = 0.0;
        }

        boolean effCheque = isFullAccess() && "credit".equals(paymentMode) && isCheque;
        boolean effIncludePrev = customer != null && includePreviousBalance && customer.outstandingBalance > 0.001;
        double prevBalSnapshot = effIncludePrev ? round2(customer.outstandingBalance) : 0.0;

        Sale sale = new Sale();
        sale.id = nextId(sales, x -> x.id);
        sale.invoiceNo = "#INV-" + (10000 + sale.id);
        sale.customerId = customer != null ? customer.id : null;
        sale.customerName = customer != null ? customer.displayLabel() : walkInName;
        sale.paymentMode = paymentMode;
        sale.isCheque = effCheque;
        sale.chequeNo = effCheque && chequeNo != null ? chequeNo.trim() : "";
        sale.includePreviousBalance = effIncludePrev;
        sale.previousCustomerBalance = prevBalSnapshot;
        sale.laborCharge = effLabor;
        sale.transportCharge = effTransport;
        sale.discount = effDiscount;
        sale.totalAmount = total;
        sale.paidAmount = actualPaid;
        sale.balanceAmount = balance;
        sale.commissionTotal = round2(commTotal);
        sale.notes = notes == null ? "" : notes.trim();
        sale.createdAt = nowIso();

        int nextItemId = 1;
        for (Sale s : sales) {
            for (SaleItem si : s.items) {
                if (si.id >= nextItemId) nextItemId = si.id + 1;
            }
        }
        for (SaleItem it : items) {
            it.id = nextItemId++;
            it.saleId = sale.id;
            sale.items.add(it);
        }

        sales.add(0, sale);
        if (customer != null && balance > 0) {
            customer.outstandingBalance = round2(customer.outstandingBalance + balance);
        }
        save();
        notifyChanged();
        onBillIssuedForFirebaseSync();
        AppLogger.notifyDesktop(
                "Bill Released: " + sale.invoiceNo,
                sale.customerName + " • Rs. " + String.format("%.2f", sale.totalAmount)
                        + " (" + sale.paymentMode.toUpperCase() + ")",
                false);
        return sale;
    }

    /** Recent bills for Dashboard: automatically excludes any bill that has been returned! */
    public synchronized List<Sale> getRecentBillsExcludingReturned() {
        Set<Integer> returnedSaleIds = new HashSet<>();
        for (SaleReturn r : saleReturns) returnedSaleIds.add(r.saleId);
        List<Sale> out = new ArrayList<>();
        for (Sale s : sales) {
            if (!returnedSaleIds.contains(s.id)) out.add(s);
            if (out.size() >= 500) break;
        }
        return out;
    }

    public synchronized double getReturnedWeightForItem(int saleItemId) {
        double sum = 0;
        for (SaleReturn r : saleReturns) {
            if (r.saleItemId == saleItemId) sum += r.weightKg;
        }
        return sum;
    }

    public synchronized int getReturnedCratesForItem(int saleItemId) {
        int sum = 0;
        for (SaleReturn r : saleReturns) {
            if (r.saleItemId == saleItemId) sum += r.crates;
        }
        return sum;
    }

    public synchronized SaleReturn createSaleReturn(
            Sale sale, SaleItem item, double weightKg, int crates,
            String refundMode, boolean restockBatch, String reason) {
        FruitBatch b = findBatch(item.batchId);
        boolean isPurchased = b != null && b.isPurchased();

        double returnAmt;
        if (item.pricedByBox) {
            int maxBoxes = item.crates - getReturnedCratesForItem(item.id);
            if (crates <= 0 || crates > maxBoxes) {
                throw new IllegalStateException("Return boxes exceed returnable quantity (" + maxBoxes + ").");
            }
            returnAmt = round2(crates * item.unitPrice);
        } else {
            double maxKg = item.weightKg - getReturnedWeightForItem(item.id);
            if (weightKg <= 0 || weightKg > maxKg + 0.001) {
                throw new IllegalStateException("Return weight exceeds returnable quantity (" + String.format("%.2f", maxKg) + " Kg).");
            }
            returnAmt = round2(weightKg * item.unitPrice);
        }

        double ratio = item.lineTotal > 0.0001
                ? Math.max(0.0, Math.min(1.0, returnAmt / item.lineTotal)) : 0.0;
        double commRev = isPurchased ? 0.0 : round2(item.commissionAmount * ratio);
        double vendorDed = isPurchased ? 0.0 : round2(item.vendorAmount * ratio);

        SaleReturn sr = new SaleReturn();
        sr.id = nextId(saleReturns, x -> x.id);
        sr.returnNo = "#RET-" + (1000 + sr.id);
        sr.saleId = sale.id;
        sr.invoiceNo = sale.invoiceNo;
        sr.saleItemId = item.id;
        sr.batchId = item.batchId;
        sr.batchCode = item.batchCode;
        sr.vendorId = item.vendorId;
        sr.vendorName = item.vendorName;
        sr.customerId = sale.customerId;
        sr.customerName = sale.customerName;
        sr.fruitName = item.fruitName;
        sr.weightKg = weightKg;
        sr.crates = crates;
        sr.unitPrice = item.unitPrice;
        sr.returnAmount = returnAmt;
        sr.commissionReversed = commRev;
        sr.vendorDeducted = vendorDed;
        sr.refundMode = refundMode;
        sr.restockBatch = restockBatch;
        sr.reason = reason == null ? "" : reason.trim();
        sr.createdAt = nowIso();
        saleReturns.add(0, sr);

        if (restockBatch && b != null) {
            if (b.isBoxes()) {
                b.remainingCrates += crates;
            } else {
                b.remainingWeightKg = round2(b.remainingWeightKg + weightKg);
                b.remainingCrates += crates;
            }
            b.isClosed = false;
        }

        if ("reduce_credit".equals(refundMode) && sale.customerId != null) {
            Customer c = findCustomer(sale.customerId);
            if (c != null) {
                c.outstandingBalance = Math.max(0.0, round2(c.outstandingBalance - returnAmt));
                reconcileCustomerBills(c);
            }
        }

        save();
        notifyChanged();
        scheduleCrossDevicePushIfEnabled();
        return sr;
    }

    // -------------------- VENDOR SETTLEMENTS --------------------

    private static final class NettedVendorLedger {
        final List<SaleItem> activeItems = new ArrayList<>();
        final List<SaleReturn> postSettlementReturns = new ArrayList<>();
    }

    /**
     * Nets unsettled sale items against their returns so fully returned items are
     * completely removed from Vendor Settlement & Vendor Statement, partially returned
     * items show only their net remaining qty/amount, and returns against previously
     * settled items remain in postSettlementReturns.
     */
    private NettedVendorLedger netVendorItemsAndReturns(List<SaleItem> rawItems, List<SaleReturn> rawReturns) {
        NettedVendorLedger out = new NettedVendorLedger();
        Map<Integer, List<SaleReturn>> retByItemId = new HashMap<>();
        Set<Integer> itemIds = new HashSet<>();
        for (SaleItem si : rawItems) itemIds.add(si.id);

        for (SaleReturn sr : rawReturns) {
            if (itemIds.contains(sr.saleItemId)) {
                retByItemId.computeIfAbsent(sr.saleItemId, k -> new ArrayList<>()).add(sr);
            } else {
                out.postSettlementReturns.add(sr);
            }
        }

        for (SaleItem si : rawItems) {
            List<SaleReturn> itemRets = retByItemId.get(si.id);
            if (itemRets == null || itemRets.isEmpty()) {
                out.activeItems.add(si);
                continue;
            }
            double retKg = 0, retAmt = 0, retComm = 0, retVend = 0;
            int retCrates = 0;
            for (SaleReturn r : itemRets) {
                retKg += r.weightKg;
                retCrates += r.crates;
                retAmt += r.returnAmount;
                retComm += r.commissionReversed;
                retVend += r.vendorDeducted;
            }
            double netKg = Math.max(0.0, si.weightKg - retKg);
            int netCrates = Math.max(0, si.crates - retCrates);
            double netLine = Math.max(0.0, round2(si.lineTotal - retAmt));
            double netComm = Math.max(0.0, round2(si.commissionAmount - retComm));
            double netVend = Math.max(0.0, round2(si.vendorAmount - retVend));

            boolean fullyReturned = si.pricedByBox
                    ? (netCrates <= 0 || netLine <= 0.01)
                    : (netKg <= 0.001 || netLine <= 0.01);
            if (fullyReturned) continue;

            SaleItem net = new SaleItem();
            net.id = si.id;
            net.saleId = si.saleId;
            net.batchId = si.batchId;
            net.batchCode = si.batchCode;
            net.vendorId = si.vendorId;
            net.vendorName = si.vendorName;
            net.fruitName = si.fruitName;
            net.weightKg = Math.round(netKg * 1000.0) / 1000.0;
            net.crates = netCrates;
            net.pricedByBox = si.pricedByBox;
            net.unitPrice = si.unitPrice;
            net.lineTotal = netLine;
            net.commissionAmount = netComm;
            net.vendorAmount = netVend;
            net.settlementId = si.settlementId;
            out.activeItems.add(net);
        }
        return out;
    }

    private List<SaleItem> getRawUnsettledSaleItemsForVendor(int vendorId) {
        List<SaleItem> out = new ArrayList<>();
        for (Sale s : sales) {
            for (SaleItem it : s.items) {
                FruitBatch b = findBatch(it.batchId);
                if (b != null && b.isPurchased()) continue;
                if (it.vendorId == vendorId && it.settlementId == null) {
                    out.add(it);
                }
            }
        }
        return out;
    }

    private List<SaleReturn> getRawUnsettledReturnsForVendor(int vendorId) {
        List<SaleReturn> out = new ArrayList<>();
        for (SaleReturn r : saleReturns) {
            FruitBatch b = findBatch(r.batchId);
            if (b != null && b.isPurchased()) continue;
            if (r.vendorId == vendorId && r.settlementId == null) {
                out.add(r);
            }
        }
        return out;
    }

    public synchronized List<VendorUnsettledSummary> getVendorUnsettledSummaries() {
        List<VendorUnsettledSummary> list = new ArrayList<>();
        for (Vendor v : vendors) {
            VendorUnsettledSummary sum = new VendorUnsettledSummary();
            sum.vendor = v;
            NettedVendorLedger netted = netVendorItemsAndReturns(
                    getRawUnsettledSaleItemsForVendor(v.id),
                    getRawUnsettledReturnsForVendor(v.id));

            double gross = 0, comm = 0, payable = 0;
            for (SaleItem it : netted.activeItems) {
                gross += it.lineTotal;
                comm += it.commissionAmount;
                payable += it.vendorAmount;
            }
            for (SaleReturn r : netted.postSettlementReturns) {
                gross -= r.returnAmount;
                comm -= r.commissionReversed;
                payable -= r.vendorDeducted;
            }
            for (FruitBatch b : batches) {
                if (b.vendorId == v.id && !b.isClosed && !b.isPurchased()) {
                    if (b.isBoxes()) sum.remainingStockBoxes += b.remainingCrates;
                    else sum.remainingStockKg += b.remainingWeightKg;
                }
            }
            sum.unsettledGrossSales = Math.max(0, round2(gross));
            sum.unsettledCommission = Math.max(0, round2(comm));
            sum.unsettledPayable = Math.max(0, round2(payable));
            sum.unsettledItemCount = netted.activeItems.size();
            list.add(sum);
        }
        return list;
    }

    public synchronized List<SaleItem> getUnsettledSaleItemsForVendor(int vendorId) {
        return netVendorItemsAndReturns(
                getRawUnsettledSaleItemsForVendor(vendorId),
                getRawUnsettledReturnsForVendor(vendorId)).activeItems;
    }

    public synchronized List<VendorSettlement> getSettlementsForVendor(int vendorId) {
        List<VendorSettlement> out = new ArrayList<>();
        for (VendorSettlement st : settlements) {
            if (st.vendorId == vendorId) out.add(st);
        }
        return out;
    }

    public synchronized VendorSettlement settleVendor(Vendor vendor, double laborCharge, double transportCharge, String notes) {
        return settleVendor(vendor, laborCharge, transportCharge, notes, null, null);
    }

    public synchronized VendorSettlement settleVendor(
            Vendor vendor, double laborCharge, double transportCharge, String notes, List<SaleItem> editedItems) {
        return settleVendor(vendor, laborCharge, transportCharge, notes, editedItems, null);
    }

    public synchronized VendorSettlement settleVendor(
            Vendor vendor, double laborCharge, double transportCharge, String notes,
            List<SaleItem> editedItems, Set<Integer> onlyItemIds) {
        return settleVendor(vendor, laborCharge, transportCharge, "cash", notes, editedItems, onlyItemIds);
    }

    public synchronized VendorSettlement settleVendor(
            Vendor vendor, double laborCharge, double transportCharge, String paymentMethod, String notes,
            List<SaleItem> editedItems, Set<Integer> onlyItemIds) {
        if (!isFullAccess()) throw new IllegalStateException("Vendor Settlement requires Full Access.");
        String method = "bank".equals(paymentMethod) ? "bank" : "cash";
        List<SaleItem> allRawItems = getRawUnsettledSaleItemsForVendor(vendor.id);
        List<SaleReturn> allRawReturns = getRawUnsettledReturnsForVendor(vendor.id);
        boolean isSplit = onlyItemIds != null && !onlyItemIds.isEmpty();
        List<SaleItem> rawItems = new ArrayList<>();
        for (SaleItem si : allRawItems) {
            if (!isSplit || onlyItemIds.contains(si.id)) rawItems.add(si);
        }
        List<SaleReturn> rawReturns = new ArrayList<>();
        for (SaleReturn sr : allRawReturns) {
            if (!isSplit || onlyItemIds.contains(sr.saleItemId)) rawReturns.add(sr);
        }
        NettedVendorLedger netted = netVendorItemsAndReturns(rawItems, rawReturns);
        boolean useEdited = editedItems != null && !editedItems.isEmpty();
        List<SaleItem> activeItems = useEdited ? editedItems : netted.activeItems;
        List<SaleReturn> postReturns = useEdited ? Collections.emptyList() : netted.postSettlementReturns;
        if (activeItems.isEmpty()) throw new IllegalStateException("No unsettled sales for this vendor.");

        if (useEdited) {
            Map<Integer, SaleItem> byId = new HashMap<>();
            for (SaleItem ed : editedItems) byId.put(ed.id, ed);
            for (SaleItem raw : rawItems) {
                SaleItem ed = byId.get(raw.id);
                if (ed != null) {
                    raw.weightKg = ed.weightKg;
                    raw.crates = ed.crates;
                    raw.unitPrice = ed.unitPrice;
                    raw.lineTotal = ed.lineTotal;
                    raw.commissionAmount = ed.commissionAmount;
                    raw.vendorAmount = ed.vendorAmount;
                }
            }
        }

        double gross = 0, comm = 0, share = 0;
        for (SaleItem it : activeItems) {
            gross += it.lineTotal;
            comm += it.commissionAmount;
            share += it.vendorAmount;
        }
        for (SaleReturn r : postReturns) {
            gross -= r.returnAmount;
            comm -= r.commissionReversed;
            share -= r.vendorDeducted;
        }

        VendorSettlement st = new VendorSettlement();
        st.id = nextId(settlements, x -> x.id);
        st.settlementNo = "#VS-" + (1000 + st.id);
        st.vendorId = vendor.id;
        st.vendorName = vendor.name;
        st.grossSales = Math.max(0, round2(gross));
        st.commissionAmount = Math.max(0, round2(comm));
        st.laborCharge = Math.max(0, round2(laborCharge));
        st.transportCharge = Math.max(0, round2(transportCharge));
        st.netPayable = Math.max(0, round2(share - st.laborCharge - st.transportCharge));
        st.paymentMethod = method;
        st.notes = notes == null ? "" : notes.trim();
        st.settledAt = nowIso();
        st.items.addAll(activeItems);
        st.returns.addAll(postReturns);

        for (SaleItem it : rawItems) it.settlementId = st.id;
        for (SaleReturn r : rawReturns) r.settlementId = st.id;

        // Mark unsettled Vendors Labor Charges as settled with this settlement
        for (LaborPayment lp : laborPayments) {
            if (lp.vendorId != null && lp.vendorId == vendor.id
                    && "vendor_labor".equals(lp.category)
                    && lp.settlementId == null) {
                lp.settlementId = st.id;
            }
        }

        // If settled in CASH, deduct from Cash in Hand & record in Other Payments
        if ("cash".equals(method) && st.netPayable > 0.001) {
            LaborPayment cashOut = new LaborPayment();
            cashOut.id = nextId(laborPayments, x -> x.id);
            cashOut.voucherNo = "#LB-" + (1000 + cashOut.id);
            cashOut.workerName = "Vendor Settlement: " + vendor.name + " (" + st.settlementNo + ")";
            cashOut.amount = st.netPayable;
            cashOut.paymentMethod = "cash";
            cashOut.category = "vendor_settlement";
            cashOut.vendorId = vendor.id;
            cashOut.vendorName = vendor.name;
            cashOut.settlementId = st.id;
            cashOut.notes = st.notes;
            cashOut.paidAt = nowIso();
            laborPayments.add(0, cashOut);
        }

        Set<Integer> settledBatchIds = new HashSet<>();
        for (SaleItem it : activeItems) settledBatchIds.add(it.batchId);
        for (FruitBatch dmg : getUnsettledDamagedBatchesForVendor(vendor.id)) {
            if (!isSplit || settledBatchIds.contains(dmg.id)) {
                dmg.damageSettlementId = st.id;
                st.damagedBatches.add(dmg);
            }
        }
        settlements.add(0, st);
        save();
        notifyChanged();
        scheduleCrossDevicePushIfEnabled();
        return st;
    }

    // -------------------- REPORTS --------------------

    public synchronized DailyReportSummary getDailySummary(LocalDate date) {
        DailyReportSummary d = new DailyReportSummary();
        d.date = date;
        double grossSales = 0, grossComm = 0;
        Map<Integer, Double> creditGivenByCustomer = new HashMap<>();
        for (Sale s : getSalesForDate(date)) {
            d.invoiceCount++;
            grossSales += s.totalAmount;
            grossComm += s.commissionTotal;
            if ("cash".equals(s.paymentMode)) d.cashSales += s.paidAmount;
            else if ("bank".equals(s.paymentMode)) d.bankSales += s.paidAmount;
            else if ("partial".equals(s.paymentMode)) d.partialCashCollected += s.paidAmount;
            d.creditGiven += s.balanceAmount;
            if (s.customerId != null && s.balanceAmount > 0.001) {
                creditGivenByCustomer.merge(s.customerId, s.balanceAmount, Double::sum);
            }
        }
        Map<Integer, Double> creditPaidByCustomer = new HashMap<>();
        for (CreditPayment cp : getCreditPaymentsForDate(date)) {
            d.creditPaymentsCollected += cp.amount;
            creditPaidByCustomer.merge(cp.customerId, cp.amount, Double::sum);
        }
        // v1.1.5 rule: Credit settled on the same day moves from Credit Given -> Cash Sales
        // (and is deducted from Credit Collected so Cash in Hand is never double-counted).
        double sameDaySettled = 0.0;
        for (Map.Entry<Integer, Double> entry : creditGivenByCustomer.entrySet()) {
            double paidToday = creditPaidByCustomer.getOrDefault(entry.getKey(), 0.0);
            if (paidToday > 0.001) {
                sameDaySettled += Math.min(entry.getValue(), paidToday);
            }
        }
        if (sameDaySettled > 0.001) {
            sameDaySettled = round2(sameDaySettled);
            d.creditGiven = Math.max(0.0, round2(d.creditGiven - sameDaySettled));
            d.cashSales = round2(d.cashSales + sameDaySettled);
            d.creditPaymentsCollected = Math.max(0.0, round2(d.creditPaymentsCollected - sameDaySettled));
        }
        double commRev = 0;
        for (SaleReturn r : getSaleReturnsForDate(date)) {
            d.totalReturns += r.returnAmount;
            commRev += r.commissionReversed;
            if ("cash".equals(r.refundMode)) d.cashRefunds += r.returnAmount;
        }
        for (LaborPayment lp : getLaborPaymentsForDate(date)) {
            if (lp.isCash()) {
                d.laborPaymentsTotal += lp.amount;
            }
        }
        d.totalSales = Math.max(0, round2(grossSales - d.totalReturns));
        d.totalCommission = Math.max(0, round2(grossComm - commRev));
        return d;
    }

    public synchronized List<Sale> getSalesForDate(LocalDate date) {
        List<Sale> out = new ArrayList<>();
        for (Sale s : sales) {
            if (parseIso(s.createdAt).toLocalDate().equals(date)) out.add(s);
        }
        return out;
    }

    public synchronized List<CreditPayment> getCreditPaymentsForDate(LocalDate date) {
        List<CreditPayment> out = new ArrayList<>();
        for (CreditPayment cp : creditPayments) {
            if (parseIso(cp.paidAt).toLocalDate().equals(date)) out.add(cp);
        }
        return out;
    }

    public synchronized List<SaleReturn> getSaleReturnsForDate(LocalDate date) {
        List<SaleReturn> out = new ArrayList<>();
        for (SaleReturn r : saleReturns) {
            if (parseIso(r.createdAt).toLocalDate().equals(date)) out.add(r);
        }
        return out;
    }

    public synchronized List<LaborPayment> getLaborPaymentsForDate(LocalDate date) {
        List<LaborPayment> out = new ArrayList<>();
        for (LaborPayment lp : laborPayments) {
            if (parseIso(lp.paidAt).toLocalDate().equals(date)) out.add(lp);
        }
        return out;
    }

    public synchronized List<Map<String, Object>> getCommissionBreakdownForDate(LocalDate date) {
        Map<String, Map<String, Object>> grouped = new LinkedHashMap<>();
        for (Sale s : getSalesForDate(date)) {
            for (SaleItem it : s.items) {
                FruitBatch b = findBatch(it.batchId);
                if (b != null && b.isPurchased()) continue;
                String key = it.batchId + "|" + it.batchCode;
                Map<String, Object> row = grouped.computeIfAbsent(key, k -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("batch_code", it.batchCode);
                    m.put("fruit_name", it.fruitName);
                    m.put("vendor_name", it.vendorName);
                    m.put("total_kg", 0.0);
                    m.put("gross_sales", 0.0);
                    m.put("commission_amount", 0.0);
                    m.put("vendor_amount", 0.0);
                    return m;
                });
                row.put("total_kg", ((Double) row.get("total_kg")) + it.weightKg);
                row.put("gross_sales", ((Double) row.get("gross_sales")) + it.lineTotal);
                row.put("commission_amount", ((Double) row.get("commission_amount")) + it.commissionAmount);
                row.put("vendor_amount", ((Double) row.get("vendor_amount")) + it.vendorAmount);
            }
        }
        return new ArrayList<>(grouped.values());
    }

    // -------------------- HELPERS --------------------

    public Vendor findVendor(int id) {
        for (Vendor v : vendors) if (v.id == id) return v;
        return null;
    }

    public FruitBatch findBatch(int id) {
        for (FruitBatch b : batches) if (b.id == id) return b;
        return null;
    }

    public Customer findCustomer(int id) {
        for (Customer c : customers) if (c.id == id) return c;
        return null;
    }

    public static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    private interface IdGetter<T> { int get(T item); }
    private interface MapConv<T> { Map<String, Object> toMap(T item); }

    private static <T> int nextId(List<T> list, IdGetter<T> g) {
        int max = 0;
        for (T item : list) {
            int v = g.get(item);
            if (v > max) max = v;
        }
        return max + 1;
    }

    private static <T> List<Map<String, Object>> mapList(List<T> list, MapConv<T> conv) {
        List<Map<String, Object>> out = new ArrayList<>(list.size());
        for (T item : list) out.add(conv.toMap(item));
        return out;
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> readObjList(Object raw) {
        List<Map<String, Object>> out = new ArrayList<>();
        if (raw instanceof Collection<?>) {
            for (Object o : (Collection<?>) raw) {
                if (o instanceof Map<?, ?>) out.add((Map<String, Object>) o);
            }
        }
        return out;
    }

    private Map<String, Object> encodeImageFile(String pathStr) {
        if (pathStr == null || pathStr.trim().isEmpty()) return null;
        try {
            Path p = Paths.get(pathStr);
            if (!Files.exists(p)) return null;
            byte[] bytes = Files.readAllBytes(p);
            String name = p.getFileName().toString();
            int dot = name.lastIndexOf('.');
            String ext = dot >= 0 ? name.substring(dot) : ".png";
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("ext", ext);
            m.put("base64", Base64.getEncoder().encodeToString(bytes));
            return m;
        } catch (Exception e) {
            return null;
        }
    }

    public static final String PIN_HASH_PREFIX = "sha256_pin:";
    private static final Set<String> ALLOWED_IMAGE_EXTS = new HashSet<>(
            Arrays.asList(".png", ".jpg", ".jpeg", ".webp"));

    public static String hashPin(String pin) {
        try {
            byte[] salt = new byte[8];
            new java.security.SecureRandom().nextBytes(salt);
            StringBuilder saltHex = new StringBuilder(16);
            for (byte b : salt) saltHex.append(String.format("%02x", b));
            byte[] digest = java.security.MessageDigest.getInstance("SHA-256")
                    .digest(("POS_PIN:" + saltHex + ":" + pin).getBytes(StandardCharsets.UTF_8));
            StringBuilder digestHex = new StringBuilder(64);
            for (byte b : digest) digestHex.append(String.format("%02x", b));
            return PIN_HASH_PREFIX + saltHex + ":" + digestHex;
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    public static boolean isPinConfigured(String stored) {
        if (stored == null || stored.isEmpty()) return false;
        return stored.startsWith(PIN_HASH_PREFIX) || stored.matches("^\\d{4}$");
    }

    public static boolean verifyStoredPin(String entered, String stored) {
        if (entered == null || stored == null || stored.isEmpty()) return false;
        if (stored.startsWith(PIN_HASH_PREFIX)) {
            String[] parts = stored.substring(PIN_HASH_PREFIX.length()).split(":");
            if (parts.length != 2) return false;
            try {
                byte[] digest = java.security.MessageDigest.getInstance("SHA-256")
                        .digest(("POS_PIN:" + parts[0] + ":" + entered).getBytes(StandardCharsets.UTF_8));
                StringBuilder hex = new StringBuilder(64);
                for (byte b : digest) hex.append(String.format("%02x", b));
                return java.security.MessageDigest.isEqual(
                        hex.toString().getBytes(StandardCharsets.UTF_8),
                        parts[1].getBytes(StandardCharsets.UTF_8));
            } catch (Exception e) {
                return false;
            }
        }
        return java.security.MessageDigest.isEqual(
                entered.getBytes(StandardCharsets.UTF_8),
                stored.getBytes(StandardCharsets.UTF_8));
    }

    public synchronized boolean verifyAppLockPin(String entered) {
        if (!verifyStoredPin(entered, settings.appLockPin)) return false;
        if (!settings.appLockPin.startsWith(PIN_HASH_PREFIX)) {
            settings.appLockPin = hashPin(entered);
            save();
        }
        return true;
    }

    public static String sanitizeImageExtension(String rawExt) {
        if (rawExt == null) return ".png";
        String lower = rawExt.trim().toLowerCase(Locale.ROOT);
        return ALLOWED_IMAGE_EXTS.contains(lower) ? lower : ".png";
    }

    @SuppressWarnings("unchecked")
    private String restoreImageEntry(Object raw, String targetBase) {
        if (!(raw instanceof Map<?, ?>)) return null;
        Map<String, Object> m = (Map<String, Object>) raw;
        String b64 = MiniJson.str(m, "base64", "");
        if (b64.isEmpty()) return null;
        String ext = sanitizeImageExtension(MiniJson.str(m, "ext", ".png"));
        String safeBase = targetBase.replaceAll("[^A-Za-z0-9_-]", "_");
        try {
            Path dir = dataDir.resolve("branding");
            Files.createDirectories(dir);
            Path dest = dir.resolve(safeBase + ext).normalize();
            if (!dest.startsWith(dir.normalize())) return null;
            Files.write(dest, Base64.getDecoder().decode(b64));
            return dest.toString();
        } catch (Exception e) {
            return null;
        }
    }
}
