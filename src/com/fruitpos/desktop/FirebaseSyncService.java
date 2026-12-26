package com.fruitpos.desktop;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.awt.Desktop;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.AclEntry;
import java.nio.file.attribute.AclEntryPermission;
import java.nio.file.attribute.AclEntryType;
import java.nio.file.attribute.AclFileAttributeView;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.UserPrincipal;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * Pure Java 17 Firebase Authentication + Cloud Firestore REST v1 backup/restore client.
 * Zero external JAR dependencies.
 *
 * Strictly isolates every customer under `pos_accounts/{uid}` (matching Android POS v1.1.2
 * and `firestore.rules`), supporting:
 * 1. Email & Password Sign-In / Sign-Up (works immediately with `google-services.json`).
 * 2. Google Sign-In via System Browser (OAuth 2.0 + PKCE + Firebase `signInWithIdp`),
 *    sharing the exact same Firebase UID as Android Google Sign-In for cross-device sync!
 */
public final class FirebaseSyncService {
    private static final String ANDROID_PACKAGE = "com.fruitpos.fruit_wholesale_pos";
    private static final Properties BUILT_IN_DEFAULTS = loadBuiltInDefaults();
    public static final String DEFAULT_PROJECT_ID =
            BUILT_IN_DEFAULTS.getProperty("project_id", "fruit-wholesale-pos").trim();
    private static final String DEFAULT_API_KEY =
            BUILT_IN_DEFAULTS.getProperty("api_key", "").trim();
    private static final String DEFAULT_LICENSE_PROJECT_ID = DEFAULT_PROJECT_ID;

    private static Properties loadBuiltInDefaults() {
        Properties props = new Properties();
        try (java.io.InputStream is = FirebaseSyncService.class.getResourceAsStream("firebase_defaults.properties")) {
            if (is != null) {
                props.load(new java.io.InputStreamReader(is, StandardCharsets.UTF_8));
            }
        } catch (Exception ignored) {}
        return props;
    }

    public static boolean hasBuiltInApiKey() {
        return !DEFAULT_API_KEY.isEmpty();
    }
    private static final int ROWS_PER_CHUNK = 250;
    private static final String[] TABLES = {
            "fruit_catalog",
            "vendors",
            "fruit_batches",
            "customers",
            "sales",
            "vendor_settlements",
            "sale_items",
            "sale_returns",
            "credit_payments",
            "old_credit_entries",
            "labor_payments",
            "non_stock_bills"
    };

    private final Path configFile;
    private final HttpClient http;

    public String projectId = DEFAULT_PROJECT_ID;
    public String apiKey = DEFAULT_API_KEY;
    public String googleClientId = "";
    public String googleClientSecret = "";

    public String uid = "";
    public String email = "";
    public String authProvider = ""; // password | google
    private String idToken = "";
    private String refreshToken = "";
    private long tokenExpiresAtMs = 0L;

    public FirebaseSyncService(Path dataDir) {
        this.configFile = dataDir.resolve("firebase_config.json");
        this.http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(15))
                .build();
        loadConfig();
    }

    public boolean isConfigured() {
        return !projectId.trim().isEmpty() && !apiKey.trim().isEmpty();
    }

    public boolean hasGoogleDesktopOAuth() {
        return !googleClientId.trim().isEmpty() && !googleClientSecret.trim().isEmpty();
    }

    public boolean isSignedIn() {
        return isConfigured() && !uid.trim().isEmpty() && !refreshToken.trim().isEmpty();
    }

    public synchronized void loadConfig() {
        try {
            if (!Files.exists(configFile)) return;
            String raw = Files.readString(configFile, StandardCharsets.UTF_8);
            Map<String, Object> m = MiniJson.parseObject(raw);
            projectId = MiniJson.str(m, "project_id", DEFAULT_PROJECT_ID).trim();
            apiKey = MiniJson.str(m, "api_key", DEFAULT_API_KEY).trim();
            if (projectId.isEmpty()) projectId = DEFAULT_PROJECT_ID;
            if (apiKey.isEmpty()) apiKey = DEFAULT_API_KEY;
            googleClientId = MiniJson.str(m, "google_client_id", "");
            googleClientSecret = MiniJson.str(m, "google_client_secret", "");
            uid = MiniJson.str(m, "uid", "");
            email = MiniJson.str(m, "email", "");
            authProvider = MiniJson.str(m, "auth_provider", "");
            idToken = MiniJson.str(m, "id_token", "");
            refreshToken = MiniJson.str(m, "refresh_token", "");
            Object exp = m.get("token_expires_at_ms");
            if (exp instanceof Number) tokenExpiresAtMs = ((Number) exp).longValue();
        } catch (Exception e) {
            AppLogger.get().warn("Firebase", "Could not read saved firebase_config.json", e.getMessage());
        }
    }

    public synchronized void saveConfig() {
        try {
            Files.createDirectories(configFile.getParent());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("project_id", projectId);
            m.put("api_key", apiKey);
            m.put("google_client_id", googleClientId);
            m.put("google_client_secret", googleClientSecret);
            m.put("uid", uid);
            m.put("email", email);
            m.put("auth_provider", authProvider);
            m.put("id_token", idToken);
            m.put("refresh_token", refreshToken);
            m.put("token_expires_at_ms", tokenExpiresAtMs);
            Files.writeString(configFile, MiniJson.stringify(m, true), StandardCharsets.UTF_8);
            restrictFileToCurrentUser(configFile);
        } catch (Exception e) {
            AppLogger.get().error("Firebase", "Failed to save firebase_config.json", e);
        }
    }

    /** Restricts sensitive token/credential files to the current OS user only (NTFS ACL / POSIX 0600). */
    public static void restrictFileToCurrentUser(Path file) {
        try {
            AclFileAttributeView aclView = Files.getFileAttributeView(file, AclFileAttributeView.class);
            if (aclView != null) {
                UserPrincipal owner = Files.getOwner(file);
                if (owner != null) {
                    AclEntry entry = AclEntry.newBuilder()
                            .setType(AclEntryType.ALLOW)
                            .setPrincipal(owner)
                            .setPermissions(EnumSet.allOf(AclEntryPermission.class))
                            .build();
                    aclView.setAcl(Collections.singletonList(entry));
                }
                return;
            }
            Set<PosixFilePermission> perms = EnumSet.of(
                    PosixFilePermission.OWNER_READ,
                    PosixFilePermission.OWNER_WRITE
            );
            Files.setPosixFilePermissions(file, perms);
        } catch (Exception ignored) {
            // Non-fatal on filesystems that don't support ACLs or POSIX permissions
        }
    }

    public synchronized void signOut() {
        uid = "";
        email = "";
        authProvider = "";
        idToken = "";
        refreshToken = "";
        tokenExpiresAtMs = 0L;
        saveConfig();
        AppLogger.get().info("FirebaseAuth", "Signed out from Firebase");
    }

    /** Parses an Android `google-services.json` and extracts project_id + api_key. */
    @SuppressWarnings("unchecked")
    public static Map<String, String> parseGoogleServicesJson(String rawJson) {
        Map<String, Object> root = MiniJson.parseObject(rawJson);
        Object pInfoObj = root.get("project_info");
        if (!(pInfoObj instanceof Map<?, ?>)) {
            throw new IllegalArgumentException("Missing project_info in google-services.json");
        }
        Map<String, Object> projectInfo = (Map<String, Object>) pInfoObj;
        String projId = MiniJson.str(projectInfo, "project_id", "").trim();

        Object clientsObj = root.get("client");
        if (!(clientsObj instanceof List<?>) || ((List<?>) clientsObj).isEmpty()) {
            throw new IllegalArgumentException("No client entries found in google-services.json");
        }
        List<?> clients = (List<?>) clientsObj;
        Map<String, Object> chosen = null;
        for (Object o : clients) {
            if (o instanceof Map<?, ?>) {
                Map<String, Object> c = (Map<String, Object>) o;
                Object ci = c.get("client_info");
                if (ci instanceof Map<?, ?>) {
                    Object ai = ((Map<String, Object>) ci).get("android_client_info");
                    if (ai instanceof Map<?, ?>) {
                        String pkg = MiniJson.str((Map<String, Object>) ai, "package_name", "");
                        if (ANDROID_PACKAGE.equals(pkg)) {
                            chosen = c;
                            break;
                        }
                    }
                }
            }
        }
        if (chosen == null) {
            for (Object o : clients) {
                if (o instanceof Map<?, ?>) {
                    chosen = (Map<String, Object>) o;
                    break;
                }
            }
        }
        String key = "";
        if (chosen != null && chosen.get("api_key") instanceof List<?>) {
            List<?> keys = (List<?>) chosen.get("api_key");
            if (!keys.isEmpty() && keys.get(0) instanceof Map<?, ?>) {
                key = MiniJson.str((Map<String, Object>) keys.get(0), "current_key", "").trim();
            }
        }
        if (projId.isEmpty() || key.isEmpty()) {
            throw new IllegalArgumentException("google-services.json is missing project_id or api_key.");
        }
        Map<String, String> res = new LinkedHashMap<>();
        res.put("project_id", projId);
        res.put("api_key", key);
        return res;
    }

    public synchronized void importGoogleServicesJson(Path jsonFile) throws IOException {
        String raw = Files.readString(jsonFile, StandardCharsets.UTF_8);
        Map<String, String> parsed = parseGoogleServicesJson(raw);
        this.projectId = parsed.get("project_id");
        this.apiKey = parsed.get("api_key");
        saveConfig();
        AppLogger.get().info("Firebase", "Imported google-services.json", "Project: " + projectId);
    }

    public synchronized void resetToDefaultFirebase() {
        this.projectId = DEFAULT_PROJECT_ID;
        this.apiKey = DEFAULT_API_KEY;
        saveConfig();
        AppLogger.get().info("Firebase", "Reset to built-in Firebase project", "Project: " + projectId);
    }

    /** Parses a Google Cloud Console Desktop OAuth JSON file (`client_secret_*.json`). */
    @SuppressWarnings("unchecked")
    public static Map<String, String> parseGoogleDesktopOAuthJson(String rawJson) {
        Map<String, Object> root = MiniJson.parseObject(rawJson);
        Object sectionObj = root.get("installed");
        if (!(sectionObj instanceof Map<?, ?>)) {
            sectionObj = root.get("web");
        }
        if (!(sectionObj instanceof Map<?, ?>)) {
            throw new IllegalArgumentException("Expected 'installed' or 'web' OAuth client object in JSON.");
        }
        Map<String, Object> section = (Map<String, Object>) sectionObj;
        String cid = MiniJson.str(section, "client_id", "").trim();
        String csec = MiniJson.str(section, "client_secret", "").trim();
        if (cid.isEmpty() || csec.isEmpty()) {
            throw new IllegalArgumentException("OAuth JSON is missing client_id or client_secret.");
        }
        Map<String, String> res = new LinkedHashMap<>();
        res.put("client_id", cid);
        res.put("client_secret", csec);
        return res;
    }

    public synchronized void importGoogleDesktopOAuthJson(Path jsonFile) throws IOException {
        String raw = Files.readString(jsonFile, StandardCharsets.UTF_8);
        Map<String, String> parsed = parseGoogleDesktopOAuthJson(raw);
        this.googleClientId = parsed.get("client_id");
        this.googleClientSecret = parsed.get("client_secret");
        saveConfig();
        AppLogger.get().info("FirebaseAuth", "Imported Google Desktop OAuth client JSON");
    }

    public synchronized void saveGoogleDesktopOAuth(String clientId, String clientSecret) {
        this.googleClientId = clientId == null ? "" : clientId.trim();
        this.googleClientSecret = clientSecret == null ? "" : clientSecret.trim();
        saveConfig();
    }

    // ==================== AUTHENTICATION ====================

    public void signInWithEmail(String emailInput, String password) throws Exception {
        emailPasswordAuth("accounts:signInWithPassword", emailInput, password);
    }

    public void signUpWithEmail(String emailInput, String password) throws Exception {
        emailPasswordAuth("accounts:signUp", emailInput, password);
    }

    private void emailPasswordAuth(String endpoint, String emailInput, String password) throws Exception {
        if (!isConfigured()) {
            throw new IllegalStateException("Firebase is not configured yet. Import google-services.json first.");
        }
        String cleanEmail = emailInput == null ? "" : emailInput.trim();
        if (cleanEmail.isEmpty() || !cleanEmail.contains("@")) {
            throw new IllegalArgumentException("Please enter a valid email address.");
        }
        if (password == null || password.length() < 6) {
            throw new IllegalArgumentException("Password must be at least 6 characters.");
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("email", cleanEmail);
        body.put("password", password);
        body.put("returnSecureToken", true);

        URI uri = URI.create("https://identitytoolkit.googleapis.com/v1/" + endpoint + "?key=" + urlEnc(apiKey));
        Map<String, Object> resp = sendJson("POST", uri, body, null);
        applyAuthResponse(resp, "password");
        AppLogger.get().info("FirebaseAuth", "Signed in via Email/Password", "UID: " + uid + " | Email: " + email);
    }

    /**
     * Signs in via Google Account in the system browser (OAuth 2.0 Loopback + PKCE)
     * and exchanges the Google ID token with Firebase Auth (`signInWithIdp`).
     * Produces the exact same Firebase UID as Android Google Sign-In!
     */
    public void signInWithGoogleBrowser() throws Exception {
        if (!isConfigured()) {
            throw new IllegalStateException("Firebase is not configured yet. Import google-services.json first.");
        }
        if (!hasGoogleDesktopOAuth()) {
            throw new IllegalStateException(
                    "Google Desktop OAuth Client ID & Secret are required for browser Google Sign-In.");
        }
        if (!Desktop.isDesktopSupported() || !Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
            throw new IllegalStateException("System browser launch is not supported on this machine.");
        }

        String state = randomUrlSafe(24);
        String codeVerifier = randomUrlSafe(48);
        String codeChallenge = sha256Base64Url(codeVerifier);

        CompletableFuture<String> codeFuture = new CompletableFuture<>();
        HttpServer server;
        try {
            // Prefer fixed loopback port 8765 so BOTH Desktop OAuth clients (automatic)
            // and Web OAuth clients (with http://127.0.0.1:8765/callback whitelisted) work cleanly.
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 8765), 0);
        } catch (IOException portBusy) {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        }
        int port = server.getAddress().getPort();
        String redirectUri = "http://127.0.0.1:" + port + "/callback";

        server.createContext("/callback", (HttpExchange exchange) -> {
            try {
                Map<String, String> params = parseQuery(exchange.getRequestURI().getRawQuery());
                String err = params.get("error");
                String retState = params.get("state");
                String code = params.get("code");
                String html;
                if (err != null && !err.isEmpty()) {
                    html = htmlPage("Sign-In Cancelled", "Google Sign-In returned: " + err + ". You may close this tab.");
                    codeFuture.completeExceptionally(new IOException("Google Sign-In error: " + err));
                } else if (!state.equals(retState) || code == null || code.isEmpty()) {
                    html = htmlPage("Sign-In Error", "Invalid OAuth callback state. Please try again.");
                    codeFuture.completeExceptionally(new IOException("OAuth state mismatch."));
                } else {
                    html = htmlPage("Signed In Successfully!", "You are signed in to Fruit Wholesale POS. You may close this browser tab.");
                    codeFuture.complete(code);
                }
                byte[] out = html.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "text/html; charset=UTF-8");
                exchange.sendResponseHeaders(200, out.length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(out);
                }
            } catch (Exception ex) {
                codeFuture.completeExceptionally(ex);
            }
        });
        server.start();

        try {
            String authUrl = "https://accounts.google.com/o/oauth2/v2/auth"
                    + "?client_id=" + urlEnc(googleClientId)
                    + "&redirect_uri=" + urlEnc(redirectUri)
                    + "&response_type=code"
                    + "&scope=" + urlEnc("openid email profile")
                    + "&state=" + urlEnc(state)
                    + "&code_challenge=" + urlEnc(codeChallenge)
                    + "&code_challenge_method=S256"
                    + "&prompt=select_account";
            Desktop.getDesktop().browse(URI.create(authUrl));

            String authCode = codeFuture.get(120, TimeUnit.SECONDS);

            // 1. Exchange authorization code for Google id_token
            String form = "code=" + urlEnc(authCode)
                    + "&client_id=" + urlEnc(googleClientId)
                    + "&client_secret=" + urlEnc(googleClientSecret)
                    + "&redirect_uri=" + urlEnc(redirectUri)
                    + "&code_verifier=" + urlEnc(codeVerifier)
                    + "&grant_type=authorization_code";
            HttpRequest tokenReq = HttpRequest.newBuilder(URI.create("https://oauth2.googleapis.com/token"))
                    .timeout(Duration.ofSeconds(20))
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(form, StandardCharsets.UTF_8))
                    .build();
            HttpResponse<String> tokenRes = http.send(tokenReq, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            Map<String, Object> tokenMap = MiniJson.parseObject(tokenRes.body());
            if (tokenRes.statusCode() >= 400) {
                throw new IOException("Google token exchange failed: " + MiniJson.str(tokenMap, "error_description", tokenRes.body()));
            }
            String googleIdToken = MiniJson.str(tokenMap, "id_token", "");
            if (googleIdToken.isEmpty()) {
                throw new IOException("Google OAuth did not return an id_token.");
            }

            // 2. Exchange Google id_token with Firebase Auth signInWithIdp
            Map<String, Object> idpBody = new LinkedHashMap<>();
            idpBody.put("postBody", "id_token=" + urlEnc(googleIdToken) + "&providerId=google.com");
            idpBody.put("requestUri", "http://localhost");
            idpBody.put("returnIdpCredential", true);
            idpBody.put("returnSecureToken", true);

            URI fbUri = URI.create("https://identitytoolkit.googleapis.com/v1/accounts:signInWithIdp?key=" + urlEnc(apiKey));
            Map<String, Object> fbResp = sendJson("POST", fbUri, idpBody, null);
            applyAuthResponse(fbResp, "google");
            AppLogger.get().info("FirebaseAuth", "Signed in via Google Browser OAuth", "UID: " + uid + " | Email: " + email);
        } finally {
            server.stop(1);
        }
    }

    private synchronized void applyAuthResponse(Map<String, Object> resp, String provider) {
        String newUid = MiniJson.str(resp, "localId", "");
        String newIdToken = MiniJson.str(resp, "idToken", "");
        String newRefresh = MiniJson.str(resp, "refreshToken", "");
        String newEmail = MiniJson.str(resp, "email", "");
        long expiresInSec = MiniJson.numInt(resp, "expiresIn", 3600);
        if (newUid.isEmpty() || newIdToken.isEmpty()) {
            throw new IllegalStateException("Firebase Auth response missing user token.");
        }
        this.uid = newUid;
        this.email = newEmail;
        this.authProvider = provider;
        this.idToken = newIdToken;
        if (!newRefresh.isEmpty()) this.refreshToken = newRefresh;
        this.tokenExpiresAtMs = System.currentTimeMillis() + expiresInSec * 1000L;
        saveConfig();
    }

    private synchronized String ensureValidIdToken() throws Exception {
        if (!isSignedIn()) {
            throw new IllegalStateException("Please sign in to Firebase first.");
        }
        if (!idToken.isEmpty() && System.currentTimeMillis() < tokenExpiresAtMs - 120_000L) {
            return idToken;
        }
        String form = "grant_type=refresh_token&refresh_token=" + urlEnc(refreshToken);
        HttpRequest req = HttpRequest.newBuilder(
                        URI.create("https://securetoken.googleapis.com/v1/token?key=" + urlEnc(apiKey)))
                .timeout(Duration.ofSeconds(20))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form, StandardCharsets.UTF_8))
                .build();
        HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        Map<String, Object> m = MiniJson.parseObject(res.body());
        if (res.statusCode() >= 400) {
            throw new IOException("Session expired. Please sign in to Firebase again. (" + extractFirebaseError(m, res.body()) + ")");
        }
        idToken = MiniJson.str(m, "id_token", "");
        String nextRef = MiniJson.str(m, "refresh_token", "");
        if (!nextRef.isEmpty()) refreshToken = nextRef;
        String nextUid = MiniJson.str(m, "user_id", "");
        if (!nextUid.isEmpty()) uid = nextUid;
        long expSec = MiniJson.numInt(m, "expires_in", 3600);
        tokenExpiresAtMs = System.currentTimeMillis() + expSec * 1000L;
        saveConfig();
        return idToken;
    }

    // ==================== FIRESTORE SYNC & RESTORE ====================

    /**
     * Uploads local POS database & settings to Firestore under `pos_accounts/{uid}`
     * using the exact same chunked schema as Android POS v1.1.2.
     */
    @SuppressWarnings("unchecked")
    public String syncToFirebase(DataStore store) throws Exception {
        if (!store.isFullAccess()) {
            throw new IllegalStateException("Firebase Cloud Sync requires Full Access.");
        }
        String token = ensureValidIdToken();
        String baseDoc = firestoreBaseUrl() + "/pos_accounts/" + urlEnc(uid);

        Map<String, Object> backup = store.exportFullBackupMap(false);
        String syncedAt = LocalDateTime.now().withNano(0).toString();

        AppLogger.get().info("Firebase", "Starting Firestore sync", "UID: " + uid + " | Project: " + projectId);

        Map<String, Object> accountDoc = new LinkedHashMap<>();
        accountDoc.put("uid", uid);
        accountDoc.put("email", email);
        accountDoc.put("phone", store.settings.signedInPhone.trim());
        accountDoc.put("device_id", store.deviceId.trim().toUpperCase());
        accountDoc.put("app_version", Models.APP_VERSION);
        accountDoc.put("schema_version", backup.get("schema_version"));
        accountDoc.put("updated_at", syncedAt);
        accountDoc.put("shop_settings", backup.get("shop_settings"));
        patchFirestoreDoc(baseDoc, accountDoc, token);

        for (String table : TABLES) {
            Object raw = backup.get(table);
            List<Map<String, Object>> rows = new ArrayList<>();
            if (raw instanceof List<?>) {
                for (Object item : (List<?>) raw) {
                    if (item instanceof Map<?, ?>) rows.add((Map<String, Object>) item);
                }
            }
            int totalChunks = rows.isEmpty() ? 0 : ((rows.size() - 1) / ROWS_PER_CHUNK) + 1;
            String tableDocUrl = baseDoc + "/tables/" + table;

            Map<String, Object> meta = new LinkedHashMap<>();
            meta.put("table_name", table);
            meta.put("row_count", rows.size());
            meta.put("chunk_count", totalChunks);
            meta.put("updated_at", syncedAt);
            patchFirestoreDoc(tableDocUrl, meta, token);

            for (int c = 0; c < totalChunks; c++) {
                int start = c * ROWS_PER_CHUNK;
                int end = Math.min(rows.size(), start + ROWS_PER_CHUNK);
                Map<String, Object> chunkDoc = new LinkedHashMap<>();
                chunkDoc.put("index", c);
                chunkDoc.put("rows", rows.subList(start, end));
                patchFirestoreDoc(tableDocUrl + "/chunks/chunk_" + c, chunkDoc, token);
            }

            // Clean up any stale chunks if table shrunk
            List<String> existingNames = listChunkDocumentIds(tableDocUrl + "/chunks", token);
            for (String docId : existingNames) {
                if (docId.startsWith("chunk_")) {
                    try {
                        int idx = Integer.parseInt(docId.substring("chunk_".length()));
                        if (idx >= totalChunks) {
                            deleteFirestoreDoc(tableDocUrl + "/chunks/" + docId, token);
                        }
                    } catch (NumberFormatException ignored) {}
                }
            }
        }

        store.settings.lastFirebaseSyncAt = syncedAt;
        store.save();
        AppLogger.get().info("Firebase", "Firestore sync completed", "UID: " + uid + " | At: " + syncedAt);
        return syncedAt;
    }

    /**
     * Restores the full POS database & settings from `pos_accounts/{uid}` in Firestore.
     * Seamlessly restores backups uploaded from either Android POS or Windows POS!
     */
    @SuppressWarnings("unchecked")
    public String restoreFromFirebase(DataStore store) throws Exception {
        if (!store.isFullAccess()) {
            throw new IllegalStateException("Firebase Cloud Restore requires Full Access.");
        }
        String token = ensureValidIdToken();
        String baseDoc = firestoreBaseUrl() + "/pos_accounts/" + urlEnc(uid);

        AppLogger.get().info("Firebase", "Starting Firestore restore", "UID: " + uid + " | Project: " + projectId);
        Map<String, Object> accountData = getFirestoreDoc(baseDoc, token);
        if (accountData == null) {
            throw new IllegalStateException("No Firebase cloud backup found for " + (email.isEmpty() ? uid : email) + ".");
        }

        Map<String, Object> assembled = new LinkedHashMap<>();
        assembled.put("schema_version", accountData.getOrDefault("schema_version", 6));
        String updatedAt = MiniJson.str(accountData, "updated_at", Models.nowIso());
        assembled.put("exported_at", updatedAt);
        if (accountData.get("shop_settings") instanceof Map<?, ?>) {
            assembled.put("shop_settings", accountData.get("shop_settings"));
        }

        for (String table : TABLES) {
            String chunksUrl = baseDoc + "/tables/" + table + "/chunks";
            List<Map<String, Object>> chunkDocs = listFirestoreDocs(chunksUrl, token);
            chunkDocs.sort(Comparator.comparingInt(m -> MiniJson.numInt(m, "index", 0)));
            List<Map<String, Object>> allRows = new ArrayList<>();
            for (Map<String, Object> cd : chunkDocs) {
                Object rawRows = cd.get("rows");
                if (rawRows instanceof List<?>) {
                    for (Object r : (List<?>) rawRows) {
                        if (r instanceof Map<?, ?>) allRows.add((Map<String, Object>) r);
                    }
                }
            }
            assembled.put(table, allRows);
        }

        store.importFullBackupMap(assembled, true);
        store.settings.lastFirebaseSyncAt = updatedAt;
        store.save();
        store.notifyChanged();
        AppLogger.get().info("Firebase", "Firestore restore completed", "UID: " + uid + " | Snapshot: " + updatedAt);
        return updatedAt;
    }

    // ==================== CROSS-DEVICE SYNC (pos_phone_sync/{phoneNormalized}) ====================

    public static final class LinkedDeviceInfo {
        public final String deviceId;
        public final String platform;
        public final boolean isMain;
        public final String lastSeen;

        public LinkedDeviceInfo(String deviceId, String platform, boolean isMain, String lastSeen) {
            this.deviceId = deviceId;
            this.platform = platform;
            this.isMain = isMain;
            this.lastSeen = lastSeen;
        }
    }

    public static final class CrossDeviceRoomInfo {
        public final String phoneNormalized;
        public final String mainDeviceId;
        public final String mainDevicePlatform;
        public final String updatedAt;
        public final String updatedByDeviceId;
        public final String updatedByPlatform;
        public final List<LinkedDeviceInfo> linkedDevices;

        public CrossDeviceRoomInfo(String phoneNormalized, String mainDeviceId, String mainDevicePlatform,
                                   String updatedAt, String updatedByDeviceId, String updatedByPlatform,
                                   List<LinkedDeviceInfo> linkedDevices) {
            this.phoneNormalized = phoneNormalized;
            this.mainDeviceId = mainDeviceId;
            this.mainDevicePlatform = mainDevicePlatform;
            this.updatedAt = updatedAt;
            this.updatedByDeviceId = updatedByDeviceId;
            this.updatedByPlatform = updatedByPlatform;
            this.linkedDevices = linkedDevices;
        }
    }

    public static final class CrossDeviceSyncOutcome {
        public final String action; // pushed | pulled | up_to_date
        public final boolean isMainDevice;
        public final String syncedAt;
        public final CrossDeviceRoomInfo roomInfo;

        public CrossDeviceSyncOutcome(String action, boolean isMainDevice, String syncedAt, CrossDeviceRoomInfo roomInfo) {
            this.action = action;
            this.isMainDevice = isMainDevice;
            this.syncedAt = syncedAt;
            this.roomInfo = roomInfo;
        }
    }

    private String phoneSyncBaseUrl(String phoneKey) {
        return "https://firestore.googleapis.com/v1/projects/" + urlEnc(licenseProjectId())
                + "/databases/(default)/documents/pos_phone_sync/" + urlEnc(phoneKey);
    }

    public CrossDeviceRoomInfo fetchCrossDeviceRoom(String phone) throws Exception {
        String phoneKey = normalizePhoneDigits(phone);
        if (phoneKey.isEmpty()) return null;
        String token = ensureValidIdToken();
        Map<String, Object> doc = getFirestoreDoc(phoneSyncBaseUrl(phoneKey), token);
        if (doc == null) return null;
        return parseCrossDeviceRoom(doc, phoneKey);
    }

    public CrossDeviceSyncOutcome enableCrossDeviceSync(DataStore store, boolean forceClaimMain) throws Exception {
        if (!store.isFullAccess()) {
            throw new IllegalStateException("Cross-Device Sync requires Full Access.");
        }
        String phone = store.settings.signedInPhone;
        String phoneKey = normalizePhoneDigits(phone);
        String normId = LicenseEngine.normalizeDeviceId(store.deviceId);
        if (phoneKey.isEmpty()) {
            throw new IllegalStateException("Sign in with a valid phone number first.");
        }
        CrossDeviceRoomInfo existing = fetchCrossDeviceRoom(phone);
        if (forceClaimMain || existing == null || existing.mainDeviceId.isEmpty() || existing.mainDeviceId.equals(normId)) {
            return pushCrossDeviceSnapshot(store, true);
        }
        return pullCrossDeviceSnapshot(store);
    }

    public CrossDeviceSyncOutcome smartCrossDeviceSync(DataStore store, boolean pullOnlyIfNewer) throws Exception {
        if (!store.isFullAccess()) {
            throw new IllegalStateException("Cross-Device Sync requires Full Access.");
        }
        String phone = store.settings.signedInPhone;
        String phoneKey = normalizePhoneDigits(phone);
        String normId = LicenseEngine.normalizeDeviceId(store.deviceId);
        if (phoneKey.isEmpty()) {
            throw new IllegalStateException("Sign in with a valid phone number first.");
        }

        CrossDeviceRoomInfo remote = fetchCrossDeviceRoom(phone);
        if (remote == null) {
            if (pullOnlyIfNewer) {
                return new CrossDeviceSyncOutcome("up_to_date", store.settings.isMainDevice,
                        store.settings.lastCrossDeviceSyncAt, null);
            }
            return pushCrossDeviceSnapshot(store, true);
        }

        boolean isStillMain = remote.mainDeviceId.isEmpty() || remote.mainDeviceId.equals(normId);
        boolean updatedByOther = !remote.updatedByDeviceId.isEmpty() && !remote.updatedByDeviceId.equals(normId);
        boolean remoteNewer = isRemoteNewerIso(remote.updatedAt, store.settings.lastCrossDeviceSyncAt);

        if (updatedByOther && remoteNewer) {
            return pullCrossDeviceSnapshot(store);
        }
        if (pullOnlyIfNewer) {
            return new CrossDeviceSyncOutcome("up_to_date", isStillMain,
                    store.settings.lastCrossDeviceSyncAt, remote);
        }
        return pushCrossDeviceSnapshot(store, isStillMain && store.settings.isMainDevice);
    }

    @SuppressWarnings("unchecked")
    public CrossDeviceSyncOutcome pushCrossDeviceSnapshot(DataStore store, boolean claimMainDevice) throws Exception {
        if (!store.isFullAccess()) {
            throw new IllegalStateException("Cross-Device Sync requires Full Access.");
        }
        String phone = store.settings.signedInPhone;
        String phoneKey = normalizePhoneDigits(phone);
        String normId = LicenseEngine.normalizeDeviceId(store.deviceId);
        if (phoneKey.isEmpty()) {
            throw new IllegalStateException("Sign in with a valid phone number first.");
        }

        String token = ensureValidIdToken();
        String baseDoc = phoneSyncBaseUrl(phoneKey);
        Map<String, Object> existingDoc = getFirestoreDoc(baseDoc, token);
        CrossDeviceRoomInfo existingInfo = existingDoc != null ? parseCrossDeviceRoom(existingDoc, phoneKey) : null;

        String nowUtc = Instant.now().toString();
        String effMainId = (claimMainDevice || existingInfo == null || existingInfo.mainDeviceId.isEmpty())
                ? normId : existingInfo.mainDeviceId;
        String effMainPlatform = effMainId.equals(normId)
                ? "windows"
                : (existingInfo != null && !existingInfo.mainDevicePlatform.isEmpty() ? existingInfo.mainDevicePlatform : "windows");

        Map<String, Object> linkedMap = mergeLinkedDevices(
                existingDoc != null ? existingDoc.get("linked_devices") : null,
                normId, "windows", effMainId, nowUtc);

        Map<String, Object> backup = store.exportFullBackupMap(false);
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("owner_uid", uid);
        root.put("phone", phone.trim());
        root.put("phone_normalized", phoneKey);
        root.put("main_device_id", effMainId);
        root.put("main_device_platform", effMainPlatform);
        root.put("updated_at", nowUtc);
        root.put("updated_by_device_id", normId);
        root.put("updated_by_platform", "windows");
        root.put("app_version", Models.APP_VERSION);
        root.put("schema_version", backup.get("schema_version"));
        root.put("shop_settings", backup.get("shop_settings"));
        root.put("linked_devices", linkedMap);
        patchFirestoreDoc(baseDoc, root, token);

        for (String table : TABLES) {
            Object raw = backup.get(table);
            List<Map<String, Object>> rows = new ArrayList<>();
            if (raw instanceof List<?>) {
                for (Object item : (List<?>) raw) {
                    if (item instanceof Map<?, ?>) rows.add((Map<String, Object>) item);
                }
            }
            int totalChunks = rows.isEmpty() ? 0 : ((rows.size() - 1) / ROWS_PER_CHUNK) + 1;
            String tableDocUrl = baseDoc + "/tables/" + table;

            Map<String, Object> meta = new LinkedHashMap<>();
            meta.put("table_name", table);
            meta.put("row_count", rows.size());
            meta.put("chunk_count", totalChunks);
            meta.put("updated_at", nowUtc);
            patchFirestoreDoc(tableDocUrl, meta, token);

            for (int c = 0; c < totalChunks; c++) {
                int start = c * ROWS_PER_CHUNK;
                int end = Math.min(rows.size(), start + ROWS_PER_CHUNK);
                Map<String, Object> chunkDoc = new LinkedHashMap<>();
                chunkDoc.put("index", c);
                chunkDoc.put("rows", rows.subList(start, end));
                patchFirestoreDoc(tableDocUrl + "/chunks/chunk_" + c, chunkDoc, token);
            }

            List<String> existingNames = listChunkDocumentIds(tableDocUrl + "/chunks", token);
            for (String docId : existingNames) {
                if (docId.startsWith("chunk_")) {
                    try {
                        int idx = Integer.parseInt(docId.substring("chunk_".length()));
                        if (idx >= totalChunks) {
                            deleteFirestoreDoc(tableDocUrl + "/chunks/" + docId, token);
                        }
                    } catch (NumberFormatException ignored) {}
                }
            }
        }

        boolean isMain = effMainId.equals(normId);
        store.settings.isMainDevice = isMain;
        store.settings.lastCrossDeviceSyncAt = nowUtc;
        store.save();
        CrossDeviceRoomInfo info = parseCrossDeviceRoom(root, phoneKey);
        AppLogger.get().info("CrossSync", "Pushed cross-device database snapshot",
                "Phone: " + phoneKey + " | Main: " + isMain + " | Devices: " + info.linkedDevices.size());
        return new CrossDeviceSyncOutcome("pushed", isMain, nowUtc, info);
    }

    @SuppressWarnings("unchecked")
    public CrossDeviceSyncOutcome pullCrossDeviceSnapshot(DataStore store) throws Exception {
        if (!store.isFullAccess()) {
            throw new IllegalStateException("Cross-Device Sync requires Full Access.");
        }
        String phone = store.settings.signedInPhone;
        String phoneKey = normalizePhoneDigits(phone);
        String normId = LicenseEngine.normalizeDeviceId(store.deviceId);
        if (phoneKey.isEmpty()) {
            throw new IllegalStateException("Sign in with a valid phone number first.");
        }

        String token = ensureValidIdToken();
        String baseDoc = phoneSyncBaseUrl(phoneKey);
        Map<String, Object> accountData = getFirestoreDoc(baseDoc, token);
        if (accountData == null) {
            throw new IllegalStateException("No shared cross-device database found yet for phone " + phone + ".");
        }

        String remoteUpdatedAt = MiniJson.str(accountData, "updated_at", Instant.now().toString());
        Map<String, Object> assembled = new LinkedHashMap<>();
        assembled.put("schema_version", accountData.getOrDefault("schema_version", 6));
        assembled.put("exported_at", remoteUpdatedAt);
        if (accountData.get("shop_settings") instanceof Map<?, ?>) {
            assembled.put("shop_settings", accountData.get("shop_settings"));
        }

        for (String table : TABLES) {
            String chunksUrl = baseDoc + "/tables/" + table + "/chunks";
            List<Map<String, Object>> chunkDocs = listFirestoreDocs(chunksUrl, token);
            chunkDocs.sort(Comparator.comparingInt(m -> MiniJson.numInt(m, "index", 0)));
            List<Map<String, Object>> allRows = new ArrayList<>();
            for (Map<String, Object> cd : chunkDocs) {
                Object rawRows = cd.get("rows");
                if (rawRows instanceof List<?>) {
                    for (Object r : (List<?>) rawRows) {
                        if (r instanceof Map<?, ?>) allRows.add((Map<String, Object>) r);
                    }
                }
            }
            assembled.put(table, allRows);
        }

        CrossDeviceRoomInfo roomInfo = parseCrossDeviceRoom(accountData, phoneKey);
        boolean isMain = roomInfo.mainDeviceId.equals(normId);

        store.importFullBackupMap(assembled, true, true);
        store.settings.isMainDevice = isMain;
        store.settings.lastCrossDeviceSyncAt = remoteUpdatedAt;
        store.save();

        // Register this device in linked_devices without modifying updated_at or main_device_id
        String nowUtc = Instant.now().toString();
        Map<String, Object> updatedLinked = mergeLinkedDevices(
                accountData.get("linked_devices"), normId, "windows", roomInfo.mainDeviceId, nowUtc);
        try {
            Map<String, Object> maskDoc = new LinkedHashMap<>();
            maskDoc.put("linked_devices", updatedLinked);
            patchFirestoreDoc(baseDoc + "?updateMask.fieldPaths=linked_devices", maskDoc, token);
        } catch (Exception ignored) {}

        CrossDeviceRoomInfo refreshed = new CrossDeviceRoomInfo(
                phoneKey, roomInfo.mainDeviceId, roomInfo.mainDevicePlatform,
                remoteUpdatedAt, roomInfo.updatedByDeviceId, roomInfo.updatedByPlatform,
                parseLinkedDevices(updatedLinked, roomInfo.mainDeviceId));
        store.notifyChanged();
        AppLogger.get().info("CrossSync", "Pulled cross-device database snapshot",
                "Phone: " + phoneKey + " | Main: " + roomInfo.mainDeviceId + " | Snapshot: " + remoteUpdatedAt);
        return new CrossDeviceSyncOutcome("pulled", isMain, remoteUpdatedAt, refreshed);
    }

    private static boolean isRemoteNewerIso(String remoteIso, String localIso) {
        if (remoteIso == null || remoteIso.trim().isEmpty()) return false;
        if (localIso == null || localIso.trim().isEmpty()) return true;
        try {
            Instant r = Instant.parse(remoteIso.trim());
            Instant l = Instant.parse(localIso.trim());
            return r.isAfter(l.plusSeconds(1));
        } catch (Exception e) {
            return remoteIso.trim().compareTo(localIso.trim()) > 0;
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> mergeLinkedDevices(
            Object existingRaw, String thisDeviceId, String thisPlatform, String mainDeviceId, String nowUtc) {
        Map<String, Object> merged = new LinkedHashMap<>();
        if (existingRaw instanceof Map<?, ?>) {
            for (Map.Entry<?, ?> e : ((Map<?, ?>) existingRaw).entrySet()) {
                if (e.getValue() instanceof Map<?, ?>) {
                    String id = String.valueOf(e.getKey());
                    Map<String, Object> copy = new LinkedHashMap<>((Map<String, Object>) e.getValue());
                    copy.put("is_main", id.equals(mainDeviceId));
                    merged.put(id, copy);
                }
            }
        }
        Map<String, Object> self = new LinkedHashMap<>();
        self.put("device_id", thisDeviceId);
        self.put("platform", thisPlatform);
        self.put("is_main", thisDeviceId.equals(mainDeviceId));
        self.put("last_seen", nowUtc);
        merged.put(thisDeviceId, self);
        return merged;
    }

    @SuppressWarnings("unchecked")
    private static List<LinkedDeviceInfo> parseLinkedDevices(Object raw, String mainDeviceId) {
        List<LinkedDeviceInfo> list = new ArrayList<>();
        if (raw instanceof Map<?, ?>) {
            for (Map.Entry<?, ?> e : ((Map<?, ?>) raw).entrySet()) {
                if (e.getValue() instanceof Map<?, ?>) {
                    Map<String, Object> m = (Map<String, Object>) e.getValue();
                    String id = MiniJson.str(m, "device_id", String.valueOf(e.getKey()));
                    String plat = MiniJson.str(m, "platform", "unknown");
                    boolean main = id.equals(mainDeviceId) || MiniJson.bool(m, "is_main", false);
                    String seen = MiniJson.str(m, "last_seen", "");
                    list.add(new LinkedDeviceInfo(id, plat, main, seen));
                }
            }
        }
        list.sort((a, b) -> {
            if (a.isMain != b.isMain) return a.isMain ? -1 : 1;
            return b.lastSeen.compareTo(a.lastSeen);
        });
        return list;
    }

    private static CrossDeviceRoomInfo parseCrossDeviceRoom(Map<String, Object> doc, String phoneKey) {
        String mainId = MiniJson.str(doc, "main_device_id", "").trim().toUpperCase();
        return new CrossDeviceRoomInfo(
                phoneKey,
                mainId,
                MiniJson.str(doc, "main_device_platform", ""),
                MiniJson.str(doc, "updated_at", ""),
                MiniJson.str(doc, "updated_by_device_id", "").trim().toUpperCase(),
                MiniJson.str(doc, "updated_by_platform", ""),
                parseLinkedDevices(doc.get("linked_devices"), mainId)
        );
    }

    // ==================== CLOUD LICENSE REGISTRY (pos_licenses/{deviceId}) ====================

    private String licenseProjectId() {
        return !projectId.trim().isEmpty() ? projectId.trim() : DEFAULT_LICENSE_PROJECT_ID;
    }

    private String licenseDocUrl(String deviceId) {
        String norm = LicenseEngine.normalizeDeviceId(deviceId);
        return "https://firestore.googleapis.com/v1/projects/" + urlEnc(licenseProjectId())
                + "/databases/(default)/documents/pos_licenses/" + urlEnc(norm);
    }

    private static String normalizePhoneDigits(String phone) {
        if (phone == null) return "";
        String digits = phone.replaceAll("\\D", "");
        return digits.length() > 9 ? digits.substring(digits.length() - 9) : digits;
    }

    public static final class CloudLicenseLookup {
        public final Map<String, Object> record;
        public final boolean notFound;
        public final boolean reachable;

        public CloudLicenseLookup(Map<String, Object> record, boolean notFound, boolean reachable) {
            this.record = record;
            this.notFound = notFound;
            this.reachable = reachable;
        }
    }

    /**
     * Detailed lookup distinguishing 404 (brand-new user), existing record, and offline.
     */
    @SuppressWarnings("unchecked")
    public CloudLicenseLookup lookupCloudLicense(String deviceId) {
        String norm = LicenseEngine.normalizeDeviceId(deviceId);
        if (norm.isEmpty()) return new CloudLicenseLookup(null, false, false);
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(licenseDocUrl(norm)))
                    .timeout(Duration.ofSeconds(6))
                    .GET()
                    .build();
            HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (res.statusCode() == 404) return new CloudLicenseLookup(null, true, true);
            if (res.statusCode() >= 400) return new CloudLicenseLookup(null, false, false);
            Map<String, Object> root = MiniJson.parseObject(res.body());
            Object fieldsObj = root.get("fields");
            if (fieldsObj instanceof Map<?, ?>) {
                return new CloudLicenseLookup(fromFirestoreFields((Map<String, Object>) fieldsObj), false, true);
            }
            return new CloudLicenseLookup(null, true, true);
        } catch (Exception e) {
            AppLogger.get().warn("LicenseCloud", "Cloud license lookup skipped/offline", e.getMessage());
            return new CloudLicenseLookup(null, false, false);
        }
    }

    public Map<String, Object> fetchCloudLicenseRecord(String deviceId) {
        return lookupCloudLicense(deviceId).record;
    }

    public String fetchCloudLicenseKey(String deviceId) {
        Map<String, Object> plain = fetchCloudLicenseRecord(deviceId);
        return plain == null ? "" : MiniJson.str(plain, "license_key", "").trim();
    }

    public void upsertCloudLicense(String deviceId, String phone, String licenseKey, String expiryDate) {
        upsertCloudLicense(deviceId, phone, licenseKey, expiryDate, "", 0, "", false);
    }

    /**
     * Saves an active license, 7-day trial, or pending request in `pos_licenses/{deviceId}`
     * while preserving admin `comment` and `trial_used` flags.
     */
    public void upsertCloudLicense(
            String deviceId, String phone, String licenseKey, String expiryDate,
            String statusOverride, int planDays, String planLabel, boolean trialUsed) {
        String norm = LicenseEngine.normalizeDeviceId(deviceId);
        if (norm.isEmpty()) return;
        String trimmedKey = licenseKey == null ? "" : licenseKey.trim();
        String cleanKey = trimmedKey.toUpperCase().startsWith("FW3-")
                ? "FW3-" + trimmedKey.substring(4)
                : trimmedKey.toUpperCase();
        boolean isIssued = !cleanKey.isEmpty();
        String nowIso = LocalDateTime.now().withNano(0).toString();
        try {
            Map<String, Object> existing = fetchCloudLicenseRecord(norm);

            // Never overwrite a revoked or active issued license with an empty pending record
            if (!isIssued && existing != null) {
                if ("revoked".equalsIgnoreCase(MiniJson.str(existing, "status", ""))) return;
                String existingKey = MiniJson.str(existing, "license_key", "").trim();
                if (!existingKey.isEmpty()
                        && LicenseEngine.verify(norm, existingKey, java.time.LocalDate.now()).isFullAccess()) {
                    return;
                }
            }

            String effStatus = (statusOverride != null && !statusOverride.isEmpty())
                    ? statusOverride : (isIssued ? "issued" : "pending");
            boolean effTrialUsed = trialUsed
                    || "trial".equals(effStatus)
                    || (existing != null && MiniJson.bool(existing, "trial_used", false));
            int effPlanDays = planDays > 0
                    ? planDays
                    : (existing != null ? MiniJson.numInt(existing, "plan_days", 0) : 0);
            String effPlanLabel = (planLabel != null && !planLabel.isEmpty())
                    ? planLabel
                    : (existing != null ? MiniJson.str(existing, "plan_label", "") : "");
            String preservedComment = existing != null ? MiniJson.str(existing, "comment", "") : "";
            String prevReq = existing != null ? MiniJson.str(existing, "requested_at", "") : "";
            String prevIss = existing != null ? MiniJson.str(existing, "issued_at", "") : "";

            Map<String, Object> doc = new LinkedHashMap<>();
            doc.put("device_id", norm);
            doc.put("phone", phone == null ? "" : phone.trim());
            doc.put("phone_normalized", normalizePhoneDigits(phone));
            doc.put("platform", "windows");
            doc.put("app_version", Models.APP_VERSION);
            doc.put("license_key", cleanKey);
            doc.put("status", effStatus);
            doc.put("plan_days", effPlanDays);
            doc.put("plan_label", effPlanLabel);
            doc.put("trial_used", effTrialUsed);
            doc.put("comment", preservedComment);
            doc.put("expiry_date", expiryDate == null ? "" : expiryDate);
            doc.put("requested_at", !prevReq.isEmpty() ? prevReq : nowIso);
            doc.put("issued_at", isIssued ? (!prevIss.isEmpty() ? prevIss : nowIso) : "");
            doc.put("updated_at", nowIso);

            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("fields", toFirestoreFields(doc));
            HttpRequest patchReq = HttpRequest.newBuilder(URI.create(licenseDocUrl(norm)))
                    .timeout(Duration.ofSeconds(7))
                    .header("Content-Type", "application/json; charset=UTF-8")
                    .method("PATCH", HttpRequest.BodyPublishers.ofString(MiniJson.stringify(payload, false), StandardCharsets.UTF_8))
                    .build();
            HttpResponse<String> patchRes = http.send(patchReq, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (patchRes.statusCode() < 400) {
                AppLogger.get().info("LicenseCloud",
                        "Saved license status '" + effStatus + "' to Firebase",
                        "DeviceID: " + norm);
            }
        } catch (Exception e) {
            AppLogger.get().warn("LicenseCloud", "Could not update cloud license", e.getMessage());
        }
    }

    // ==================== CLEAR SHOP HISTORY AUTHORIZATION (pos_clear_requests/{deviceId}) ====================

    private String clearRequestDocUrl(String deviceId) {
        String norm = LicenseEngine.normalizeDeviceId(deviceId);
        return "https://firestore.googleapis.com/v1/projects/" + urlEnc(licenseProjectId())
                + "/databases/(default)/documents/pos_clear_requests/" + urlEnc(norm);
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> fetchClearHistoryRequest(String deviceId) {
        String norm = LicenseEngine.normalizeDeviceId(deviceId);
        if (norm.isEmpty()) return null;
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(clearRequestDocUrl(norm)))
                    .timeout(Duration.ofSeconds(7))
                    .GET()
                    .build();
            HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (res.statusCode() == 404 || res.statusCode() >= 400) return null;
            Map<String, Object> root = MiniJson.parseObject(res.body());
            Object fieldsObj = root.get("fields");
            if (fieldsObj instanceof Map<?, ?>) {
                return fromFirestoreFields((Map<String, Object>) fieldsObj);
            }
            return null;
        } catch (Exception e) {
            AppLogger.get().warn("ClearHistory", "Could not fetch clear history approval status", e.getMessage());
            return null;
        }
    }

    public void submitClearHistoryRequest(String deviceId, String phone, String shopName, String reason) throws Exception {
        String norm = LicenseEngine.normalizeDeviceId(deviceId);
        if (norm.isEmpty()) throw new IllegalStateException("Device ID is unavailable.");
        String nowIso = LocalDateTime.now().withNano(0).toString();
        Map<String, Object> doc = new LinkedHashMap<>();
        doc.put("device_id", norm);
        doc.put("phone", phone == null ? "" : phone.trim());
        doc.put("shop_name", shopName == null ? "" : shopName.trim());
        doc.put("platform", "windows");
        doc.put("reason", reason == null ? "" : reason.trim());
        doc.put("status", "pending");
        doc.put("requested_at", nowIso);
        doc.put("resolved_at", "");
        doc.put("updated_at", nowIso);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("fields", toFirestoreFields(doc));
        HttpRequest req = HttpRequest.newBuilder(URI.create(clearRequestDocUrl(norm)))
                .timeout(Duration.ofSeconds(8))
                .header("Content-Type", "application/json; charset=UTF-8")
                .method("PATCH", HttpRequest.BodyPublishers.ofString(MiniJson.stringify(payload, false), StandardCharsets.UTF_8))
                .build();
        HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (res.statusCode() >= 400) {
            throw new IOException("Could not send clear history request (HTTP " + res.statusCode() + "). Make sure pos_clear_requests rules are published.");
        }
        AppLogger.get().info("ClearHistory", "Submitted Clear Shop History approval request", "DeviceID: " + norm);
    }

    public void markClearHistoryCompleted(String deviceId, Map<String, Object> current) {
        String norm = LicenseEngine.normalizeDeviceId(deviceId);
        if (norm.isEmpty()) return;
        try {
            String nowIso = LocalDateTime.now().withNano(0).toString();
            Map<String, Object> doc = new LinkedHashMap<>();
            doc.put("device_id", norm);
            doc.put("phone", current == null ? "" : MiniJson.str(current, "phone", ""));
            doc.put("shop_name", current == null ? "" : MiniJson.str(current, "shop_name", ""));
            doc.put("platform", "windows");
            doc.put("reason", current == null ? "" : MiniJson.str(current, "reason", ""));
            doc.put("status", "completed");
            doc.put("requested_at", current == null ? nowIso : MiniJson.str(current, "requested_at", nowIso));
            doc.put("resolved_at", current == null ? "" : MiniJson.str(current, "resolved_at", ""));
            doc.put("updated_at", nowIso);
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("fields", toFirestoreFields(doc));
            HttpRequest req = HttpRequest.newBuilder(URI.create(clearRequestDocUrl(norm)))
                    .timeout(Duration.ofSeconds(7))
                    .header("Content-Type", "application/json; charset=UTF-8")
                    .method("PATCH", HttpRequest.BodyPublishers.ofString(MiniJson.stringify(payload, false), StandardCharsets.UTF_8))
                    .build();
            http.send(req, HttpResponse.BodyHandlers.discarding());
        } catch (Exception ignored) {}
    }

    private String firestoreBaseUrl() {
        return "https://firestore.googleapis.com/v1/projects/" + urlEnc(projectId) + "/databases/(default)/documents";
    }

    private void patchFirestoreDoc(String url, Map<String, Object> fields, String token) throws Exception {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("fields", toFirestoreFields(fields));
        sendJson("PATCH", URI.create(url), payload, token);
    }

    private void deleteFirestoreDoc(String url, String token) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(20))
                .DELETE();
        if (token != null && !token.isEmpty()) b.header("Authorization", "Bearer " + token);
        http.send(b.build(), HttpResponse.BodyHandlers.discarding());
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> getFirestoreDoc(String url, String token) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(25))
                .GET();
        if (token != null && !token.isEmpty()) b.header("Authorization", "Bearer " + token);
        HttpResponse<String> res = http.send(b.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (res.statusCode() == 404) return null;
        Map<String, Object> root = MiniJson.parseObject(res.body());
        if (res.statusCode() == 403) {
            throw new IOException("Firestore permission denied (403). Publish the updated firestore.rules (pos_phone_sync) in Firebase Console.");
        }
        if (res.statusCode() >= 400) {
            throw new IOException("Firestore error (" + res.statusCode() + "): " + extractFirebaseError(root, res.body()));
        }
        Object fieldsObj = root.get("fields");
        if (fieldsObj instanceof Map<?, ?>) {
            return fromFirestoreFields((Map<String, Object>) fieldsObj);
        }
        return new LinkedHashMap<>();
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> listFirestoreDocs(String colUrl, String token) throws Exception {
        List<Map<String, Object>> out = new ArrayList<>();
        String pageToken = null;
        do {
            String url = colUrl + "?pageSize=200" + (pageToken != null ? "&pageToken=" + urlEnc(pageToken) : "");
            HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(25))
                    .GET();
            if (token != null && !token.isEmpty()) b.header("Authorization", "Bearer " + token);
            HttpResponse<String> res = http.send(b.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (res.statusCode() == 404) break;
            Map<String, Object> root = MiniJson.parseObject(res.body());
            if (res.statusCode() >= 400) {
                throw new IOException("Firestore list error (" + res.statusCode() + "): " + extractFirebaseError(root, res.body()));
            }
            Object docsObj = root.get("documents");
            if (docsObj instanceof List<?>) {
                for (Object d : (List<?>) docsObj) {
                    if (d instanceof Map<?, ?>) {
                        Object fieldsObj = ((Map<String, Object>) d).get("fields");
                        if (fieldsObj instanceof Map<?, ?>) {
                            out.add(fromFirestoreFields((Map<String, Object>) fieldsObj));
                        }
                    }
                }
            }
            String next = MiniJson.str(root, "nextPageToken", "");
            pageToken = next.isEmpty() ? null : next;
        } while (pageToken != null);
        return out;
    }

    @SuppressWarnings("unchecked")
    private List<String> listChunkDocumentIds(String colUrl, String token) throws Exception {
        List<String> ids = new ArrayList<>();
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(colUrl + "?pageSize=200&mask.fieldPaths=index"))
                .timeout(Duration.ofSeconds(20))
                .GET();
        if (token != null && !token.isEmpty()) b.header("Authorization", "Bearer " + token);
        HttpResponse<String> res = http.send(b.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (res.statusCode() == 404 || res.statusCode() >= 400) return ids;
        Map<String, Object> root = MiniJson.parseObject(res.body());
        Object docsObj = root.get("documents");
        if (docsObj instanceof List<?>) {
            for (Object d : (List<?>) docsObj) {
                if (d instanceof Map<?, ?>) {
                    String fullName = MiniJson.str((Map<String, Object>) d, "name", "");
                    int slash = fullName.lastIndexOf('/');
                    if (slash >= 0) ids.add(fullName.substring(slash + 1));
                }
            }
        }
        return ids;
    }

    // ==================== FIRESTORE VALUE CODEC ====================

    public static Map<String, Object> toFirestoreFields(Map<String, Object> plain) {
        Map<String, Object> out = new LinkedHashMap<>();
        if (plain == null) return out;
        for (Map.Entry<String, Object> e : plain.entrySet()) {
            out.put(e.getKey(), toFirestoreValue(e.getValue()));
        }
        return out;
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> toFirestoreValue(Object val) {
        Map<String, Object> m = new LinkedHashMap<>();
        if (val == null) {
            m.put("nullValue", null);
        } else if (val instanceof Boolean) {
            m.put("booleanValue", val);
        } else if (val instanceof Integer || val instanceof Long) {
            m.put("integerValue", String.valueOf(((Number) val).longValue()));
        } else if (val instanceof Number) {
            double d = ((Number) val).doubleValue();
            if (Double.isNaN(d) || Double.isInfinite(d)) d = 0.0;
            m.put("doubleValue", d);
        } else if (val instanceof String) {
            m.put("stringValue", val);
        } else if (val instanceof Map<?, ?>) {
            Map<String, Object> mv = new LinkedHashMap<>();
            mv.put("fields", toFirestoreFields((Map<String, Object>) val));
            m.put("mapValue", mv);
        } else if (val instanceof Collection<?>) {
            List<Object> arr = new ArrayList<>();
            for (Object item : (Collection<?>) val) arr.add(toFirestoreValue(item));
            Map<String, Object> av = new LinkedHashMap<>();
            if (!arr.isEmpty()) av.put("values", arr);
            m.put("arrayValue", av);
        } else {
            m.put("stringValue", String.valueOf(val));
        }
        return m;
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> fromFirestoreFields(Map<String, Object> fields) {
        Map<String, Object> out = new LinkedHashMap<>();
        if (fields == null) return out;
        for (Map.Entry<String, Object> e : fields.entrySet()) {
            if (e.getValue() instanceof Map<?, ?>) {
                out.put(e.getKey(), fromFirestoreValue((Map<String, Object>) e.getValue()));
            }
        }
        return out;
    }

    @SuppressWarnings("unchecked")
    public static Object fromFirestoreValue(Map<String, Object> fv) {
        if (fv == null || fv.containsKey("nullValue")) return null;
        if (fv.containsKey("stringValue")) return fv.get("stringValue");
        if (fv.containsKey("booleanValue")) return fv.get("booleanValue");
        if (fv.containsKey("integerValue")) {
            Object v = fv.get("integerValue");
            try {
                long lv = Long.parseLong(String.valueOf(v));
                if (lv >= Integer.MIN_VALUE && lv <= Integer.MAX_VALUE) return (int) lv;
                return lv;
            } catch (Exception ignored) {
                return 0;
            }
        }
        if (fv.containsKey("doubleValue")) {
            Object v = fv.get("doubleValue");
            if (v instanceof Number) return ((Number) v).doubleValue();
            try { return Double.parseDouble(String.valueOf(v)); } catch (Exception ignored) { return 0.0; }
        }
        if (fv.containsKey("timestampValue")) return fv.get("timestampValue");
        if (fv.containsKey("mapValue")) {
            Object mv = fv.get("mapValue");
            if (mv instanceof Map<?, ?>) {
                Object inner = ((Map<String, Object>) mv).get("fields");
                if (inner instanceof Map<?, ?>) {
                    return fromFirestoreFields((Map<String, Object>) inner);
                }
            }
            return new LinkedHashMap<String, Object>();
        }
        if (fv.containsKey("arrayValue")) {
            List<Object> list = new ArrayList<>();
            Object av = fv.get("arrayValue");
            if (av instanceof Map<?, ?>) {
                Object vals = ((Map<String, Object>) av).get("values");
                if (vals instanceof List<?>) {
                    for (Object item : (List<?>) vals) {
                        if (item instanceof Map<?, ?>) {
                            list.add(fromFirestoreValue((Map<String, Object>) item));
                        }
                    }
                }
            }
            return list;
        }
        return null;
    }

    // ==================== HTTP & CRYPTO HELPERS ====================

    private Map<String, Object> sendJson(String method, URI uri, Map<String, Object> body, String bearerToken) throws Exception {
        String json = MiniJson.stringify(body, false);
        HttpRequest.Builder b = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(30))
                .header("Content-Type", "application/json; charset=UTF-8")
                .method(method, HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8));
        if (bearerToken != null && !bearerToken.isEmpty()) {
            b.header("Authorization", "Bearer " + bearerToken);
        }
        HttpResponse<String> res = http.send(b.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        Map<String, Object> parsed = res.body() != null && !res.body().trim().isEmpty()
                ? MiniJson.parseObject(res.body()) : new LinkedHashMap<>();
        if (res.statusCode() >= 400) {
            throw new IOException(friendlyFirebaseError(extractFirebaseError(parsed, res.body())));
        }
        return parsed;
    }

    @SuppressWarnings("unchecked")
    private static String extractFirebaseError(Map<String, Object> parsed, String fallback) {
        Object err = parsed.get("error");
        if (err instanceof Map<?, ?>) {
            String msg = MiniJson.str((Map<String, Object>) err, "message", "");
            if (!msg.isEmpty()) return msg;
        } else if (err instanceof String && !((String) err).isEmpty()) {
            return (String) err;
        }
        return fallback == null ? "Unknown error" : fallback;
    }

    private static String friendlyFirebaseError(String raw) {
        if (raw == null) return "Firebase request failed.";
        if (raw.contains("OPERATION_NOT_ALLOWED")) {
            return "Email/Password sign-in is disabled in Firebase Console. Enable Authentication -> Sign-in method -> Email/Password.";
        }
        if (raw.contains("INVALID_LOGIN_CREDENTIALS") || raw.contains("INVALID_PASSWORD") || raw.contains("EMAIL_NOT_FOUND")) {
            return "Incorrect email or password. (If you haven't created an account yet, click 'Create Account'.)";
        }
        if (raw.contains("EMAIL_EXISTS")) {
            return "An account with this email already exists. Click 'Sign In' instead.";
        }
        if (raw.contains("WEAK_PASSWORD")) {
            return "Password is too weak. Use at least 6 characters.";
        }
        if (raw.contains("PERMISSION_DENIED")) {
            return "Firestore permission denied. Verify your firestore.rules allow pos_accounts/{uid} for authenticated users.";
        }
        return raw;
    }

    private static String urlEnc(String s) {
        return URLEncoder.encode(s == null ? "" : s, StandardCharsets.UTF_8);
    }

    private static Map<String, String> parseQuery(String q) {
        Map<String, String> m = new LinkedHashMap<>();
        if (q == null || q.isEmpty()) return m;
        for (String pair : q.split("&")) {
            int eq = pair.indexOf('=');
            if (eq > 0) {
                String k = URLDecoder.decode(pair.substring(0, eq), StandardCharsets.UTF_8);
                String v = URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8);
                m.put(k, v);
            }
        }
        return m;
    }

    private static String randomUrlSafe(int byteLen) {
        byte[] b = new byte[byteLen];
        new SecureRandom().nextBytes(b);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }

    private static String sha256Base64Url(String text) throws Exception {
        byte[] hash = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
        return Base64.getUrlEncoder().withoutPadding().encodeToString(hash);
    }

    public static String escapeHtml(String text) {
        if (text == null) return "";
        StringBuilder sb = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case '&' -> sb.append("&amp;");
                case '<' -> sb.append("&lt;");
                case '>' -> sb.append("&gt;");
                case '"' -> sb.append("&quot;");
                case '\'' -> sb.append("&#x27;");
                default -> sb.append(c);
            }
        }
        return sb.toString();
    }

    static String htmlPage(String title, String message) {
        String safeTitle = escapeHtml(title);
        String safeMessage = escapeHtml(message);
        return "<!doctype html><html><head><meta charset='utf-8'><title>" + safeTitle + "</title>"
                + "<style>body{font-family:Segoe UI,sans-serif;background:#f1f5f3;display:flex;align-items:center;"
                + "justify-content:center;height:100vh;margin:0}.card{background:#fff;padding:32px 40px;border-radius:14px;"
                + "box-shadow:0 8px 28px rgba(0,0,0,.08);text-align:center;max-width:440px}h2{color:#167a48;margin-top:0}</style>"
                + "</head><body><div class='card'><h2>" + safeTitle + "</h2><p>" + safeMessage + "</p></div></body></html>";
    }
}
