package com.fruitpos.desktop;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Offline cryptographic license verifier & Windows Device ID provider.
 * Supports:
 * - v3 Asymmetric ECDSA P-256 (`FW3-YYYYMMDD-<86-char Base64URL>`): unforgeable public-key verification.
 * - Auto 7-Day Free Trial (`TRIAL-YYYYMMDD-8HEX`): capped strictly to 7 days.
 * - Legacy v1 / v2 keys: backward-compatible ONLY for already-issued keys expiring on or before 2027-12-16.
 */
public final class LicenseEngine {
    /** Embedded ECDSA P-256 X.509 SPKI Public Key (verify-only; safe in public repos). */
    public static final String PUBLIC_KEY_SPKI_B64 =
            "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEKkXjXRL8cUXZbV+rMNtYnkRXGMpdyZxJdtIwM3VBY8FPE3EwDJl373PS67o4qGJR1mN7ZJ4FTxcwVlcQIJxNxA==";

    public static final String SECRET_SALT = "FRUIT_WHOLESALE_POS_2026_LK_SALT_94750750651";
    public static final String SECRET_SALT_V2 = "FWPOS_V2_PRO_94750750651_HARSHANA_SHA256_LOCK_2026";
    private static final String V2_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    public static final String LICENSE_SMS_NUMBER = "+94750750651";
    public static final int VALIDITY_DAYS = 365;
    public static final int FREE_TRIAL_DAYS = 7;
    private static final LocalDate LEGACY_CUTOFF_DATE = LocalDate.of(2027, 12, 16);
    private static final Pattern KEY_PATTERN_V3 = Pattern.compile("^[fF][wW]3-(\\d{8})-([A-Za-z0-9_-]{86})$");
    private static final Pattern KEY_PATTERN_TRIAL = Pattern.compile("^TRIAL-(\\d{8})-([A-F0-9]{8})$");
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

    public static String generateAutoTrialKey(String deviceId, LocalDate referenceDate) {
        LocalDate base = referenceDate != null ? referenceDate : LocalDate.now();
        LocalDate expiry = base.plusDays(FREE_TRIAL_DAYS);
        String yyyymmdd = expiry.format(YYYYMMDD);
        return "TRIAL-" + yyyymmdd + "-" + computeSignature(deviceId, "TRIAL" + yyyymmdd).substring(0, 8);
    }

    public static String generateLicenseKey(String deviceId, LocalDate referenceDate) {
        return generateLicenseKey(deviceId, referenceDate, VALIDITY_DAYS);
    }

    public static String generateLicenseKey(String deviceId, LocalDate referenceDate, int durationDays) {
        if (durationDays <= FREE_TRIAL_DAYS) {
            return generateAutoTrialKey(deviceId, referenceDate);
        }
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

    public static boolean verifyEcdsaP256(String message, byte[] sig64, String spkiBase64) {
        if (sig64 == null || sig64.length != 64) return false;
        try {
            byte[] keyBytes = Base64.getDecoder().decode(spkiBase64);
            PublicKey pub = KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(keyBytes));
            Signature verifier = Signature.getInstance("SHA256withECDSAinP1363Format");
            verifier.initVerify(pub);
            verifier.update(message.getBytes(StandardCharsets.UTF_8));
            return verifier.verify(sig64);
        } catch (Exception e) {
            return false;
        }
    }

    public static VerificationResult verify(String deviceId, String licenseKey, LocalDate today) {
        return verify(deviceId, licenseKey, today, PUBLIC_KEY_SPKI_B64);
    }

    public static VerificationResult verify(String deviceId, String licenseKey, LocalDate today, String spkiBase64) {
        String rawTrimmed = licenseKey == null ? "" : licenseKey.trim();
        if (rawTrimmed.isEmpty()) {
            return new VerificationResult(Status.NONE, null, 0, null);
        }
        String normId = normalizeDeviceId(deviceId);
        if (normId.isEmpty()) {
            return new VerificationResult(Status.INVALID, null, 0, null);
        }

        String yyyymmdd;
        boolean sigMatches = false;
        boolean isLegacySymmetric = false;
        boolean isAutoTrial = false;
        String normalizedKeyOut;

        Matcher m3 = KEY_PATTERN_V3.matcher(rawTrimmed);
        if (m3.matches()) {
            yyyymmdd = m3.group(1);
            String sigB64 = m3.group(2);
            normalizedKeyOut = "FW3-" + yyyymmdd + "-" + sigB64;
            try {
                byte[] sigBytes = Base64.getUrlDecoder().decode(sigB64);
                sigMatches = verifyEcdsaP256("FW3|" + normId + "|" + yyyymmdd, sigBytes, spkiBase64);
            } catch (Exception ignored) {
                sigMatches = false;
            }
        } else {
            String upper = rawTrimmed.toUpperCase();
            normalizedKeyOut = upper;
            Matcher mt = KEY_PATTERN_TRIAL.matcher(upper);
            if (mt.matches()) {
                isAutoTrial = true;
                yyyymmdd = mt.group(1);
                String providedTag = mt.group(2);
                String expectedTag = computeSignature(normId, "TRIAL" + yyyymmdd).substring(0, 8);
                sigMatches = constantTimeEquals(providedTag, expectedTag);
            } else {
                isLegacySymmetric = true;
                Matcher m2 = KEY_PATTERN_V2.matcher(upper);
                if (m2.matches()) {
                    yyyymmdd = m2.group(1);
                    String providedBody = m2.group(2);
                    String expectedBody = computeComplexV2Body(normId, yyyymmdd);
                    sigMatches = constantTimeEquals(providedBody, expectedBody);
                } else {
                    Matcher m1 = KEY_PATTERN_V1.matcher(upper);
                    if (!m1.matches()) {
                        return new VerificationResult(Status.INVALID, null, 0, null);
                    }
                    yyyymmdd = m1.group(1);
                    String providedSig = m1.group(2);
                    String expected = computeSignature(normId, yyyymmdd);
                    sigMatches = constantTimeEquals(providedSig, expected);
                }
            }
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
        if (isLegacySymmetric && parsed.isAfter(LEGACY_CUTOFF_DATE)) {
            return new VerificationResult(Status.INVALID, null, 0, null);
        }

        LocalDate ref = today != null ? today : LocalDate.now();
        long days = ChronoUnit.DAYS.between(ref, parsed);
        if (isAutoTrial && days > FREE_TRIAL_DAYS) {
            return new VerificationResult(Status.INVALID, null, 0, null);
        }
        if (days < 0) {
            return new VerificationResult(Status.EXPIRED, parsed, 0, normalizedKeyOut);
        }
        return new VerificationResult(Status.VALID, parsed, days, normalizedKeyOut);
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
