# 🥭 Fruit Wholesale POS — Windows Desktop Edition (`.jar`)

![Version](https://img.shields.io/badge/version-1.1.2-1B7F4B)
![Platform](https://img.shields.io/badge/platform-Windows%20%7C%20macOS%20%7C%20Linux-0078D6)
![Java](https://img.shields.io/badge/Java-17%2B-ED8B00)
![Languages](https://img.shields.io/badge/UI-%E0%B7%83%E0%B7%92%E0%B6%82%E0%B7%84%E0%B6%BD%20%7C%20English-orange)

Self-contained, zero-dependency executable Java `.jar` desktop edition of **Fruit Wholesale POS (v1.1.2)**—designed for Sri Lankan wholesale fruit markets with full **Sinhala & English** UI, **Wi-Fi ESC/POS & Windows printing**, **100% Android-compatible offline JSON backups**, and **shared offline 365-day annual licensing**.

---

## ✨ Key Features

- **Dashboard & Live Recent Bills**: Today's Sales, 10% Commission, Cash in Hand, Total Credit Outstanding, Quick Actions, and Recent Bills (automatically updates settled credit status and removes returned bills).
- **POS Billing & Returns**:
  - Inline **Labor Payment** (with **History** viewer) & **Settle Credit** actions *(Full Access)*.
  - KG & Boxes lots, Price per Box or per KG, **Discount (Rs.)**, Additional Charges *(Full Access)*, Cash / Credit / Partial payment modes, and Item Returns.
- **Vendors, Stocks & Customers**:
  - Simplified click-to-view Vendors list.
  - **Stocks** tab supporting both **Vendor Stock** (`LOT-...`, consignment commission) and **Purchased Stock** (`PUR-...`, direct purchase cost tracking, 0% commission).
  - Customer Credit Ledger with automatic settlement allocation across unpaid bills.
- **Reports & Thermal Printing** *(Full Access)*:
  - Clickable **Daily Sales Report** Brief History, Commission Breakdown, simplified **Vendor Statement** Brief History, Customer Outstanding, and **Purchased History** (`All Dates` / `Selected Date`).
  - Direct **Wi-Fi ESC/POS (`GS v 0` Sinhala bitmap)** thermal printing **and** native **Windows System Printer** support, plus receipt preview & PNG export.
- **Offline Licensing & Diagnostics**:
  - Compatible with the companion **POS License (v1.0.0)** Android app (`YYYYMMDD-SIGNATURE`, SHA-256, 365-day offline validation) and Free Tier vs. Full Access rules.
  - Portable JSON backup & restore interchangeable with the Android POS app.
  - Built-in **App Logs & Diagnostics** viewer, Day/Night theme, `සිංහල / English` toggle, PIN App Lock, and Auto-Refresh.

---

## 🚀 Quick Run

1. Install **Java 17+** ([Adoptium Temurin](https://adoptium.net/) or Oracle JDK).
2. Download `FruitWholesalePOS-v1.1.2.jar` and `Run-POS.bat` from **GitHub Actions Artifacts** (or build locally using `build.bat`).
3. Double-click **`Run-POS.bat`** or **`FruitWholesalePOS-v1.1.2.jar`**, or run:
   ```powershell
   java -jar FruitWholesalePOS-v1.1.2.jar
   ```

Data is stored locally in `%USERPROFILE%\.fruit_wholesale_pos\pos_data.json`.

---

## 🛠️ Build & Test From Source

### Windows
```cmd
build.bat
```

### Linux / macOS
```bash
mkdir -p build/classes dist
javac --release 17 -encoding UTF-8 -d build/classes src/com/fruitpos/desktop/*.java
java -Djava.awt.headless=true -cp build/classes com.fruitpos.desktop.PosDesktopTest
jar cfe dist/FruitWholesalePOS-v1.1.2.jar com.fruitpos.desktop.MainFrame -C build/classes .
```

Pushing to `main` automatically runs [`.github/workflows/build-jar.yml`](.github/workflows/build-jar.yml), executes all automated tests, and uploads `FruitWholesalePOS-v1.1.2.jar` + `Run-POS.bat` as downloadable build artifacts.
