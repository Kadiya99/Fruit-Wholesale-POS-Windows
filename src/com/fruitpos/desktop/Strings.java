package com.fruitpos.desktop;

/**
 * Bilingual Sinhala / English string helper for Fruit Wholesale POS Desktop (v1.1.2).
 */
public final class Strings {
    private final boolean si;

    public Strings(String lang) {
        this.si = "si".equals(lang);
    }

    public String t(String sinhala, String english) {
        return si ? sinhala : english;
    }

    public String appTitle() { return t("පළතුරු හෝල්සේල් POS", "Fruit Wholesale POS"); }
    public String navDashboard() { return t("මුල් පිටුව", "Dashboard"); }
    public String navPos() { return t("බිල්පත් (POS)", "POS Billing"); }
    public String navVendors() { return t("වෙන්ඩර්වරු", "Vendors"); }
    public String navCustomers() { return t("ගැනුම්කරුවන්", "Customers"); }
    public String navReports() { return t("වාර්තා", "Reports"); }
    public String navSettings() { return t("සැකසුම්", "Settings"); }
    public String navLogs() { return t("පද්ධති ලොග්", "App Logs"); }

    public String currency() { return "Rs."; }
    public String save() { return t("සුරකින්න", "Save"); }
    public String cancel() { return t("අවලංගු කරන්න", "Cancel"); }
    public String close() { return t("වසන්න", "Close"); }
    public String confirm() { return t("තහවුරු කරන්න", "Confirm"); }
    public String search() { return t("සොයන්න...", "Search..."); }
    public String noData() { return t("දත්ත නොමැත", "No records found"); }
    public String print() { return t("මුද්‍රණය කරන්න", "Print"); }
    public String printReport() { return t("වාර්තාව මුද්‍රණය", "Print Report"); }
    public String history() { return t("ඉතිහාසය", "History"); }
    public String briefHistory() { return t("කෙටි ඉතිහාසය", "Brief History"); }

    public String todaySales() { return t("අද මුළු විකුණුම්", "Today's Sales"); }
    public String todayCommission() { return t("අද කොමිස් ආදායම", "Today's Commission"); }
    public String cashInHand() { return t("අතේ ඇති මුදල්", "Cash in Hand"); }
    public String totalOutstanding() { return t("මුළු ණය ඉතිරිය", "Total Outstanding"); }
    public String recentBills() { return t("මෑත බිල්පත්", "Recent Bills"); }
    public String newSale() { return t("නව බිලක්", "New Bill"); }
    public String stockIn() { return t("බඩු භාරගැනීම", "Stock In"); }
    public String settleCredit() { return t("ණය පියවීම", "Settle Credit"); }
    public String returnItem() { return t("ආපසු භාරගැනීම", "Return Item"); }
    public String laborPayment() { return t("වෙනත් ගෙවීම්", "Other Payments"); }
    public String laborHistory() { return t("වෙනත් ගෙවීම් ඉතිහාසය", "Other Payments History"); }
    public String walkInCustomer() { return t("සාමාන්‍ය ගැනුම්කරු", "Walk-in Customer"); }

    public String stocks() { return t("තොග (Stocks)", "Stocks"); }
    public String vendorStock() { return t("වෙන්ඩර් තොග", "Vendor Stock"); }
    public String purchasedStock() { return t("මිලදී ගත් තොග", "Purchased Stock"); }
    public String settlementHistory() { return t("ගිණුම් පියවීම් ඉතිහාසය", "Settlement History"); }
    public String vendorSettlement() { return t("වෙන්ඩර් ගිණුම් පියවීම", "Vendor Settlement"); }
    public String purchasedHistory() { return t("මිලදී ගත් ඉතිහාසය", "Purchased History"); }
    public String discount() { return t("වට්ටම (Discount)", "Discount"); }
    public String laborFee() { return t("කම්කරු කුලී", "Labor Charge"); }
    public String transportFee() { return t("වෙනත් ගාස්තු", "Other Charge"); }
    public String cash() { return t("මුදල් (Cash)", "Cash"); }
    public String bank() { return t("බැංකු (Bank)", "Bank"); }
    public String fullAccess() { return t("Full Access", "Full Access"); }
    public String freeTier() { return t("Free Tier", "Free Tier"); }
    public String fullAccessRequired() {
        return t("මෙම විශේෂාංගය Full Access සඳහා පමණි. +94750750651 ට Device ID එක SMS කර වාර්ෂික බලපත්‍ර යතුර ලබාගන්න.",
                "This feature requires Full Access. Send your Device ID via SMS to +94750750651 to receive an annual license key.");
    }
}
