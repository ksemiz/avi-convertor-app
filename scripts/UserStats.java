import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Zero-dependency CLI that queries Firestore `app_installations` via REST API
 * and prints active device counts grouped by app version and language.
 */
public final class UserStats {

    private static final String OAUTH_TOKEN_URL = "https://oauth2.googleapis.com/token";
    private static final String DATASTORE_SCOPE = "https://www.googleapis.com/auth/datastore";
    private static final String COLLECTION = "app_installations";

    static final class DeviceRecord {
        final String versionName;
        final int versionCode;
        final String language;
        final Instant updatedAt;

        DeviceRecord(String versionName, int versionCode, String language, Instant updatedAt) {
            this.versionName = versionName;
            this.versionCode = versionCode;
            this.language = language;
            this.updatedAt = updatedAt;
        }
    }

    static final class VersionBucket {
        final String versionName;
        final int versionCode;
        int totalCount;
        int active24h;
        int active7d;

        VersionBucket(String versionName, int versionCode) {
            this.versionName = versionName;
            this.versionCode = versionCode;
        }
    }

    public static void main(String[] args) throws Exception {
        String serviceAccountPath = "keystore/firebase-service-account.json";
        boolean selfTest = false;

        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--service-account" -> {
                    if (i + 1 >= args.length) {
                        System.err.println("Missing value for --service-account");
                        System.exit(2);
                    }
                    serviceAccountPath = args[++i];
                }
                case "--self-test" -> selfTest = true;
                default -> {
                    System.err.println("Unknown option: " + args[i]);
                    System.exit(2);
                }
            }
        }

        if (selfTest) {
            runSelfTest();
            return;
        }

        Path saFile = Path.of(serviceAccountPath);
        if (!Files.exists(saFile)) {
            System.err.println("Service account file not found: " + saFile.toAbsolutePath());
            System.exit(1);
        }

        String saJson = Files.readString(saFile, StandardCharsets.UTF_8);
        String projectId = extractJsonString(saJson, "project_id");
        String clientEmail = extractJsonString(saJson, "client_email");
        String privateKeyPem = extractJsonString(saJson, "private_key");

        if (projectId.isBlank() || clientEmail.isBlank() || privateKeyPem.isBlank()) {
            System.err.println("Invalid service account JSON: missing project_id, client_email, or private_key.");
            System.exit(1);
        }

        PrivateKey privateKey = parsePkcs8PrivateKey(privateKeyPem);
        String jwt = createSignedJwt(clientEmail, privateKey);

        HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .build();

        String accessToken = exchangeJwtForAccessToken(client, jwt);
        List<DeviceRecord> records = new ArrayList<>();
        String nextPageToken = "";

        do {
            StringBuilder url = new StringBuilder("https://firestore.googleapis.com/v1/projects/")
                .append(projectId)
                .append("/databases/(default)/documents/")
                .append(COLLECTION)
                .append("?pageSize=300");
            if (!nextPageToken.isBlank()) {
                url.append("&pageToken=").append(URLEncoder.encode(nextPageToken, StandardCharsets.UTF_8));
            }

            HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url.toString()))
                .timeout(Duration.ofSeconds(20))
                .header("Authorization", "Bearer " + accessToken)
                .GET()
                .build();

            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() == 403 || response.statusCode() == 404) {
                printFirestoreSetupGuide(projectId, response.statusCode(), response.body());
                System.exit(3);
            }
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                System.err.println("Firestore HTTP " + response.statusCode() + ": " + response.body());
                System.exit(1);
            }

            records.addAll(parseDocumentsFromResponse(response.body()));
            nextPageToken = extractTopLevelString(response.body(), "nextPageToken");
        } while (!nextPageToken.isBlank());

        printSummary(projectId, records, Instant.now());
    }

    private static void printFirestoreSetupGuide(String projectId, int statusCode, String body) {
        System.out.println();
        System.out.println("[!] Firestore veritabani henuz aktif degil veya olusturulmamis (HTTP " + statusCode + ").");
        System.out.println("    Proje: " + projectId);
        System.out.println();
        System.out.println("Tek seferlik kurulum (1 dakika):");
        System.out.println("  1. Firebase Console -> Firestore Database'i acin:");
        System.out.println("     https://console.firebase.google.com/project/" + projectId + "/firestore");
        System.out.println("  2. 'Create database' -> Standard edition -> Location secin (orn. europe-west3) -> Next.");
        System.out.println("  3. 'Rules' sekmesine gecin, projedeki 'firestore.rules' dosyasinin icerigini yapistirip 'Publish' deyin.");
        System.out.println();
        if (body != null && !body.isBlank()) {
            String msg = extractJsonString(body, "message");
            if (!msg.isBlank()) {
                System.out.println("Detay: " + msg);
            }
        }
    }

    static List<DeviceRecord> parseDocumentsFromResponse(String json) {
        List<DeviceRecord> out = new ArrayList<>();
        int docsIdx = json.indexOf("\"documents\"");
        if (docsIdx < 0) {
            return out;
        }
        int arrStart = json.indexOf('[', docsIdx);
        if (arrStart < 0) {
            return out;
        }
        int arrEnd = findMatchingBracket(json, arrStart, '[', ']');
        if (arrEnd < 0) {
            return out;
        }

        int pos = arrStart + 1;
        while (pos < arrEnd) {
            int objStart = json.indexOf('{', pos);
            if (objStart < 0 || objStart >= arrEnd) break;
            int objEnd = findMatchingBracket(json, objStart, '{', '}');
            if (objEnd < 0) break;

            String docJson = json.substring(objStart, objEnd + 1);
            DeviceRecord rec = parseSingleDocument(docJson);
            if (rec != null) {
                out.add(rec);
            }
            pos = objEnd + 1;
        }
        return out;
    }

    private static DeviceRecord parseSingleDocument(String docJson) {
        int fieldsIdx = docJson.indexOf("\"fields\"");
        if (fieldsIdx < 0) return null;
        int fieldsStart = docJson.indexOf('{', fieldsIdx);
        if (fieldsStart < 0) return null;
        int fieldsEnd = findMatchingBracket(docJson, fieldsStart, '{', '}');
        if (fieldsEnd < 0) return null;

        String fieldsJson = docJson.substring(fieldsStart, fieldsEnd + 1);
        String versionName = extractFieldValue(fieldsJson, "versionName", "stringValue");
        if (versionName.isBlank()) versionName = "unknown";

        String versionCodeStr = extractFieldValue(fieldsJson, "versionCode", "integerValue");
        int versionCode = 0;
        try {
            if (!versionCodeStr.isBlank()) {
                versionCode = Integer.parseInt(versionCodeStr);
            }
        } catch (NumberFormatException ignored) {
        }

        String language = extractFieldValue(fieldsJson, "language", "stringValue");
        if (language.isBlank()) language = "unknown";

        String updatedStr = extractFieldValue(fieldsJson, "updatedAt", "timestampValue");
        Instant updatedAt = null;
        if (!updatedStr.isBlank()) {
            try {
                updatedAt = Instant.parse(updatedStr);
            } catch (Exception ignored) {
            }
        }

        return new DeviceRecord(versionName, versionCode, language, updatedAt);
    }

    private static String extractFieldValue(String fieldsJson, String fieldName, String valueKey) {
        String needle = "\"" + fieldName + "\"";
        int idx = fieldsJson.indexOf(needle);
        if (idx < 0) return "";
        int objStart = fieldsJson.indexOf('{', idx + needle.length());
        if (objStart < 0) return "";
        int objEnd = findMatchingBracket(fieldsJson, objStart, '{', '}');
        if (objEnd < 0) return "";
        String sub = fieldsJson.substring(objStart, objEnd + 1);
        return extractJsonString(sub, valueKey);
    }

    static void printSummary(String projectId, List<DeviceRecord> records, Instant now) {
        int total = records.size();
        Instant cutoff24h = now.minus(Duration.ofHours(24));
        Instant cutoff7d = now.minus(Duration.ofDays(7));
        Instant cutoff30d = now.minus(Duration.ofDays(30));

        int total24h = 0;
        int total7d = 0;
        int total30d = 0;
        Map<String, VersionBucket> byVersion = new LinkedHashMap<>();
        Map<String, Integer> byLang = new LinkedHashMap<>();

        for (DeviceRecord r : records) {
            boolean is24h = r.updatedAt != null && !r.updatedAt.isBefore(cutoff24h);
            boolean is7d = r.updatedAt != null && !r.updatedAt.isBefore(cutoff7d);
            boolean is30d = r.updatedAt != null && !r.updatedAt.isBefore(cutoff30d);
            if (is24h) total24h++;
            if (is7d) total7d++;
            if (is30d) total30d++;

            String key = r.versionName + "|" + r.versionCode;
            VersionBucket bucket = byVersion.computeIfAbsent(key, k -> new VersionBucket(r.versionName, r.versionCode));
            bucket.totalCount++;
            if (is24h) bucket.active24h++;
            if (is7d) bucket.active7d++;

            String langKey = r.language.toUpperCase(Locale.ROOT);
            byLang.merge(langKey, 1, Integer::sum);
        }

        List<VersionBucket> sorted = new ArrayList<>(byVersion.values());
        sorted.sort(
            Comparator.comparingInt((VersionBucket b) -> b.versionCode).reversed()
                .thenComparingInt((VersionBucket b) -> b.totalCount).reversed()
        );

        System.out.println();
        System.out.println("=== NeLazim? / MediaKnife Kullanici & Surum Dagilimi ===");
        System.out.println("Proje           : " + projectId);
        System.out.println("Toplam Cihaz    : " + total);
        System.out.println("Son 24 Saat     : " + total24h);
        System.out.println("Son 7 Gun       : " + total7d);
        System.out.println("Son 30 Gun      : " + total30d);
        System.out.println();

        if (sorted.isEmpty()) {
            System.out.println("Henuz hic cihaz raporu ulasmamis.");
            System.out.println("Not: Yalnızca telemetri ozelligini iceren surum ve sonrasindaki cihazlar burada gorunur.");
            return;
        }

        System.out.println("Surume Gore Dagilim:");
        for (VersionBucket b : sorted) {
            double pct = total > 0 ? (b.totalCount * 100.0 / total) : 0.0;
            System.out.printf(
                Locale.US,
                "  - v%-10s (code %-3d): %4d cihaz (%5.1f%%) | 24s: %d | 7g: %d%n",
                b.versionName,
                b.versionCode,
                b.totalCount,
                pct,
                b.active24h,
                b.active7d
            );
        }

        System.out.println();
        System.out.println("Dile Gore Dagilim:");
        for (Map.Entry<String, Integer> entry : byLang.entrySet()) {
            System.out.printf(Locale.US, "  - %-8s: %d cihaz%n", entry.getKey(), entry.getValue());
        }
        System.out.println();
    }

    private static void runSelfTest() {
        Instant now = Instant.parse("2026-12-17T16:30:00Z");
        String sampleResponse = """
            {
              "documents": [
                {
                  "name": "projects/p/databases/(default)/documents/app_installations/id-1",
                  "fields": {
                    "versionName": { "stringValue": "1.5.1" },
                    "versionCode": { "integerValue": "7" },
                    "language": { "stringValue": "tr" },
                    "updatedAt": { "timestampValue": "2026-12-17T15:00:00Z" }
                  }
                },
                {
                  "name": "projects/p/databases/(default)/documents/app_installations/id-2",
                  "fields": {
                    "versionName": { "stringValue": "1.5.1" },
                    "versionCode": { "integerValue": "7" },
                    "language": { "stringValue": "en" },
                    "updatedAt": { "timestampValue": "2026-12-16T10:00:00Z" }
                  }
                },
                {
                  "name": "projects/p/databases/(default)/documents/app_installations/id-3",
                  "fields": {
                    "versionName": { "stringValue": "1.5.0" },
                    "versionCode": { "integerValue": "6" },
                    "language": { "stringValue": "tr" },
                    "updatedAt": { "timestampValue": "2026-12-01T10:00:00Z" }
                  }
                }
              ]
            }
            """;

        List<DeviceRecord> records = parseDocumentsFromResponse(sampleResponse);
        if (records.size() != 3) {
            throw new AssertionError("Expected 3 records, got " + records.size());
        }
        if (records.get(0).versionCode != 7 || !"1.5.1".equals(records.get(0).versionName)) {
            throw new AssertionError("Unexpected first record: " + records.get(0).versionName);
        }
        printSummary("self-test", records, now);
    }

    private static int findMatchingBracket(String text, int openIndex, char openChar, char closeChar) {
        int depth = 0;
        boolean inString = false;
        boolean escaped = false;
        for (int i = openIndex; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (inString) {
                if (escaped) {
                    escaped = false;
                } else if (ch == '\\') {
                    escaped = true;
                } else if (ch == '"') {
                    inString = false;
                }
                continue;
            }
            if (ch == '"') {
                inString = true;
            } else if (ch == openChar) {
                depth++;
            } else if (ch == closeChar) {
                depth--;
                if (depth == 0) {
                    return i;
                }
            }
        }
        return -1;
    }

    private static String extractTopLevelString(String json, String key) {
        int docsIdx = json.indexOf("\"documents\"");
        int searchFrom = 0;
        if (docsIdx >= 0) {
            int arrStart = json.indexOf('[', docsIdx);
            if (arrStart >= 0) {
                int arrEnd = findMatchingBracket(json, arrStart, '[', ']');
                if (arrEnd > 0) {
                    searchFrom = arrEnd + 1;
                }
            }
        }
        String tail = json.substring(searchFrom);
        return extractJsonString(tail, key);
    }

    private static String exchangeJwtForAccessToken(HttpClient client, String jwt) throws Exception {
        String form = "grant_type=" + URLEncoder.encode("urn:ietf:params:oauth:grant-type:jwt-bearer", StandardCharsets.UTF_8)
            + "&assertion=" + URLEncoder.encode(jwt, StandardCharsets.UTF_8);

        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create(OAUTH_TOKEN_URL))
            .timeout(Duration.ofSeconds(15))
            .header("Content-Type", "application/x-www-form-urlencoded")
            .POST(HttpRequest.BodyPublishers.ofString(form))
            .build();

        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (response.statusCode() != 200) {
            throw new IllegalStateException("OAuth token exchange failed (" + response.statusCode() + "): " + response.body());
        }
        String token = extractJsonString(response.body(), "access_token");
        if (token.isBlank()) {
            throw new IllegalStateException("access_token missing from OAuth response: " + response.body());
        }
        return token;
    }

    private static String createSignedJwt(String clientEmail, PrivateKey privateKey) throws Exception {
        long nowSec = Instant.now().getEpochSecond();
        long expSec = nowSec + 3600L;

        String headerJson = "{\"alg\":\"RS256\",\"typ\":\"JWT\"}";
        String claimsJson = "{"
            + "\"iss\":\"" + escapeJson(clientEmail) + "\","
            + "\"scope\":\"" + DATASTORE_SCOPE + "\","
            + "\"aud\":\"" + OAUTH_TOKEN_URL + "\","
            + "\"iat\":" + nowSec + ","
            + "\"exp\":" + expSec
            + "}";

        Base64.Encoder b64Url = Base64.getUrlEncoder().withoutPadding();
        String signingInput = b64Url.encodeToString(headerJson.getBytes(StandardCharsets.UTF_8))
            + "."
            + b64Url.encodeToString(claimsJson.getBytes(StandardCharsets.UTF_8));

        Signature signature = Signature.getInstance("SHA256withRSA");
        signature.initSign(privateKey);
        signature.update(signingInput.getBytes(StandardCharsets.UTF_8));
        String sigEncoded = b64Url.encodeToString(signature.sign());

        return signingInput + "." + sigEncoded;
    }

    private static PrivateKey parsePkcs8PrivateKey(String pem) throws Exception {
        String normalized = pem
            .replace("-----BEGIN PRIVATE KEY-----", "")
            .replace("-----END PRIVATE KEY-----", "")
            .replace("\\n", "")
            .replaceAll("\\s+", "");
        byte[] decoded = Base64.getDecoder().decode(normalized);
        PKCS8EncodedKeySpec spec = new PKCS8EncodedKeySpec(decoded);
        return KeyFactory.getInstance("RSA").generatePrivate(spec);
    }

    private static String extractJsonString(String json, String key) {
        String quotedKey = "\"" + key + "\"";
        int keyIdx = json.indexOf(quotedKey);
        if (keyIdx < 0) return "";
        int colonIdx = json.indexOf(':', keyIdx + quotedKey.length());
        if (colonIdx < 0) return "";
        int pos = colonIdx + 1;
        while (pos < json.length() && Character.isWhitespace(json.charAt(pos))) {
            pos++;
        }
        if (pos >= json.length() || json.charAt(pos) != '"') return "";
        pos++;
        StringBuilder sb = new StringBuilder();
        boolean escaped = false;
        while (pos < json.length()) {
            char c = json.charAt(pos++);
            if (escaped) {
                switch (c) {
                    case 'n' -> sb.append('\n');
                    case 'r' -> sb.append('\r');
                    case 't' -> sb.append('\t');
                    case '\\' -> sb.append('\\');
                    case '"' -> sb.append('"');
                    case 'u' -> {
                        if (pos + 4 <= json.length()) {
                            String hex = json.substring(pos, pos + 4);
                            sb.append((char) Integer.parseInt(hex, 16));
                            pos += 4;
                        }
                    }
                    default -> sb.append(c);
                }
                escaped = false;
            } else if (c == '\\') {
                escaped = true;
            } else if (c == '"') {
                break;
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private static String escapeJson(String value) {
        StringBuilder sb = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> sb.append(c);
            }
        }
        return sb.toString();
    }
}
