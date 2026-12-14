package com.fruitpos.desktop;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Offline SHA-256 license verifier & Windows Device ID provider.
 * Uses the exact same SecretSalt and YYYYMMDD-SIGNATURE format as the Android
 * POS app (v1.1.2) and the companion POS License generator app (v1.0.0).
 */
public final class LicenseEngine {
    public static final String SECRET_SALT = "FRUIT_WHOLESALE_POS_2026_LK_SALT_94750750651";
    public static final String SECRET_SALT_V2 = "FWPOS_V2_PRO_94750750651_HARSHANA_SHA256_LOCK_2026";
    private static final String V2_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    public static final String LICENSE_SMS_NUMBER = "+94750750651";
    public static final int VALIDITY_DAYS = 365;
    public static final int FREE_TRIAL_DAYS = 7;
    private static final Pattern KEY_PATTERN_V1 = Pattern.compile("^(\\d{8})-([A-F0-9]{16})$");
    private static final Pattern KEY_PATTERN_V2 = Pattern.compile("^FW2-(\\d{8})-([A-Z2-9]{4}-[A-Z2-9]{4}-[A-Z2-9]{4}-[A-Z2-9]{4}-[A-F0-9]{2})$");
    private static final DateTimeFormatter YYYYMMDD = DateTimeFormatter.ofPattern("yyyyMMdd");

    public enum Status { NONE, VALID, EXPIRED, INVALID }

    public static final class VerificationResult {
        public final Status status;
        public final LocalDate expiryDate;
        public final long daysRemaining;
        public final String normalizedKey;

        public VerificationResult(Status status, LocalDate expiryDate, long daysRemaining, String normalizedKey) {
            this.status = status;
            this.expiryDate = expiryDate;
            this.daysRemaining = daysRemaining;
            this.normalizedKey = normalizedKey;
        }

        public boolean isFullAccess() { return status == Status.VALID; }
        public boolean isExpired() { return status == Status.EXPIRED; }
        public boolean isInvalid() { return status == Status.INVALID; }
        public boolean isFreeTier() { return !isFullAccess(); }
    }

    private LicenseEngine() {}

    public static String normalizeDeviceId(String raw) {
        return raw == null ? "" : raw.trim().toUpperCase();
    }

    public static String computeSignature(String deviceId, String expiryYyyymmdd) {
        try {
            String payload = normalizeDeviceId(deviceId) + expiryYyyymmdd + SECRET_SALT;
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(payload.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(64);
            for (byte b : hash) {
                hex.append(String.format("%02X", b));
            }
            return hex.substring(0, 16);
        } catch (Exception e) {
            throw new RuntimeException("SHA-256 unavailable", e);
        }
    }

    public static String computeComplexV2Body(String deviceId, String expiryYyyymmdd) {
        try {
            String normId = normalizeDeviceId(deviceId);
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] r1Bytes = md.digest(("V2|" + normId + "|" + expiryYyyymmdd + "|" + SECRET_SALT + "|" + SECRET_SALT_V2)
                    .getBytes(StandardCharsets.UTF_8));
            StringBuilder r1Hex = new StringBuilder(64);
            for (byte b : r1Bytes) r1Hex.append(String.format("%02x", b));

            md.reset();
            byte[] r2Bytes = md.digest((SECRET_SALT_V2 + "::" + r1Hex + "::" + normId + "::" + expiryYyyymmdd)
                    .getBytes(StandardCharsets.UTF_8));
            StringBuilder grouped = new StringBuilder(19);
            for (int i = 0; i < 16; i++) {
                if (i > 0 && i % 4 == 0) grouped.append('-');
                int idx = ((r2Bytes[i] & 0xFF) ^ (r2Bytes[i + 16] & 0xFF)) & 0x1F;
                grouped.append(V2_ALPHABET.charAt(idx));
            }

            md.reset();
            byte[] chkBytes = md.digest(("CHK:" + expiryYyyymmdd + ":" + grouped + ":" + SECRET_SALT_V2)
                    .getBytes(StandardCharsets.UTF_8));
            String chk = String.format("%02X", chkBytes[0]);
            return grouped + "-" + chk;
        } catch (Exception e) {
            throw new RuntimeException("SHA-256 unavailable", e);
        }
    }

    public static String generateLicenseKey(String deviceId, LocalDate referenceDate) {
        return generateLicenseKey(deviceId, referenceDate, VALIDITY_DAYS);
    }

    public static String generateLicenseKey(String deviceId, LocalDate referenceDate, int durationDays) {
        LocalDate base = referenceDate != null ? referenceDate : LocalDate.now();
        LocalDate expiry = base.plusDays(durationDays);
        String yyyymmdd = expiry.format(YYYYMMDD);
        return "FW2-" + yyyymmdd + "-" + computeComplexV2Body(deviceId, yyyymmdd);
    }

    /** Legacy v1 key generator (YYYYMMDD-16HEX) retained for backward-compatibility tests. */
    public static String generateLegacyV1LicenseKey(String deviceId, LocalDate referenceDate, int durationDays) {
        LocalDate base = referenceDate != null ? referenceDate : LocalDate.now();
        LocalDate expiry = base.plusDays(durationDays);
        String yyyymmdd = expiry.format(YYYYMMDD);
        return yyyymmdd + "-" + computeSignature(deviceId, yyyymmdd);
    }

    public static VerificationResult verify(String deviceId, String licenseKey, LocalDate today) {
        String trimmed = licenseKey == null ? "" : licenseKey.trim().toUpperCase();
        if (trimmed.isEmpty()) {
            return new VerificationResult(Status.NONE, null, 0, null);
        }
        String normId = normalizeDeviceId(deviceId);
        if (normId.isEmpty()) {
            return new VerificationResult(Status.INVALID, null, 0, null);
        }

        String yyyymmdd;
        boolean sigMatches;
        Matcher m2 = KEY_PATTERN_V2.matcher(trimmed);
        if (m2.matches()) {
            yyyymmdd = m2.group(1);
            String providedBody = m2.group(2);
            String expectedBody = computeComplexV2Body(normId, yyyymmdd);
            sigMatches = constantTimeEquals(providedBody, expectedBody);
        } else {
            Matcher m1 = KEY_PATTERN_V1.matcher(trimmed);
            if (!m1.matches()) {
                return new VerificationResult(Status.INVALID, null, 0, null);
            }
            yyyymmdd = m1.group(1);
            String providedSig = m1.group(2);
            String expected = computeSignature(normId, yyyymmdd);
            sigMatches = constantTimeEquals(providedSig, expected);
        }

        LocalDate parsed;
        try {
            int y = Integer.parseInt(yyyymmdd.substring(0, 4));
            int mo = Integer.parseInt(yyyymmdd.substring(4, 6));
            int d = Integer.parseInt(yyyymmdd.substring(6, 8));
            parsed = LocalDate.of(y, mo, d);
        } catch (Exception ex) {
            return new VerificationResult(Status.INVALID, null, 0, null);
        }

        if (!sigMatches) {
            return new VerificationResult(Status.INVALID, null, 0, null);
        }

        LocalDate ref = today != null ? today : LocalDate.now();
        long days = ChronoUnit.DAYS.between(ref, parsed);
        if (days < 0) {
            return new VerificationResult(Status.EXPIRED, parsed, 0, trimmed);
        }
        return new VerificationResult(Status.VALID, parsed, days, trimmed);
    }

    private static boolean constantTimeEquals(String a, String b) {
        if (a.length() != b.length()) return false;
        int diff = 0;
        for (int i = 0; i < a.length(); i++) {
            diff |= a.charAt(i) ^ b.charAt(i);
        }
        return diff == 0;
    }

    /**
     * Produces a stable 16-character uppercase hex Device ID for this Windows PC
     * using Windows Registry MachineGuid (with persisted fallback file).
     */
    public static String resolveWindowsDeviceId(Path dataDir) {
        Path idFile = dataDir.resolve("device_id.txt");
        try {
            if (Files.exists(idFile)) {
                String saved = Files.readString(idFile, StandardCharsets.UTF_8).trim().toUpperCase();
                if (saved.length() >= 8) return saved;
            }
        } catch (Exception ignored) {}

        String seed = readWindowsMachineGuid();
        String deviceId;
        if (seed != null && !seed.isEmpty()) {
            deviceId = sha256Hex16("WIN_MACHINE_" + seed);
        } else {
            deviceId = UUID.randomUUID().toString().replace("-", "").substring(0, 16).toUpperCase();
        }
        try {
            Files.createDirectories(dataDir);
            Files.writeString(idFile, deviceId, StandardCharsets.UTF_8);
        } catch (Exception ignored) {}
        return deviceId;
    }

    private static String readWindowsMachineGuid() {
        try {
            if (!System.getProperty("os.name", "").toLowerCase().contains("win")) return null;
            Process p = new ProcessBuilder(
                "reg", "query", "HKLM\\SOFTWARE\\Microsoft\\Cryptography", "/v", "MachineGuid"
            ).redirectErrorStream(true).start();
            String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            p.waitFor();
            for (String line : out.split("\\r?\\n")) {
                if (line.contains("MachineGuid")) {
                    String[] parts = line.trim().split("\\s+");
                    if (parts.length >= 3) return parts[parts.length - 1].trim();
                }
            }
        } catch (Exception ignored) {}
        return null;
    }

    private static String sha256Hex16(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(16);
            for (int i = 0; i < 8; i++) sb.append(String.format("%02X", hash[i]));
            return sb.toString();
        } catch (Exception e) {
            return "WINPOS0000000001";
        }
    }
}
