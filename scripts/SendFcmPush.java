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
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Zero-dependency FCM HTTP v1 topic push sender using JDK standard library only.
 * Usage:
 *   java scripts/SendFcmPush.java --title "..." --body "..." [--type announcement|update]
 */
public final class SendFcmPush {

    private static final String OAUTH_TOKEN_URL = "https://oauth2.googleapis.com/token";
    private static final String FCM_SCOPE = "https://www.googleapis.com/auth/firebase.messaging";

    public static void main(String[] args) throws Exception {
        String serviceAccountPath = "keystore/firebase-service-account.json";
        String topic = "all_users";
        String title = "";
        String body = "";
        String titleEn = "";
        String bodyEn = "";
        String type = "announcement";
        boolean dryRun = false;
        boolean printOnly = false;

        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--service-account" -> serviceAccountPath = requireArg(args, ++i, "--service-account");
                case "--topic" -> topic = requireArg(args, ++i, "--topic");
                case "--title" -> title = requireArg(args, ++i, "--title");
                case "--body" -> body = requireArg(args, ++i, "--body");
                case "--title-en" -> titleEn = requireArg(args, ++i, "--title-en");
                case "--body-en" -> bodyEn = requireArg(args, ++i, "--body-en");
                case "--type" -> type = requireArg(args, ++i, "--type");
                case "--dry-run" -> dryRun = true;
                case "--print-only" -> printOnly = true;
                default -> {
                    System.err.println("Unknown option: " + args[i]);
                    System.exit(2);
                }
            }
        }

        if (!"update".equalsIgnoreCase(type) && (title.isBlank() || body.isBlank())) {
            System.err.println("Error: --title and --body are required when --type is not 'update'.");
            System.exit(2);
        }

        Map<String, String> data = new LinkedHashMap<>();
        data.put("type", type);
        if (!title.isBlank()) {
            data.put("title", title);
            data.put("titleTr", title);
        }
        if (!body.isBlank()) {
            data.put("body", body);
            data.put("bodyTr", body);
        }
        if (!titleEn.isBlank()) {
            data.put("titleEn", titleEn);
        } else if (!title.isBlank()) {
            data.put("titleEn", title);
        }
        if (!bodyEn.isBlank()) {
            data.put("bodyEn", bodyEn);
        } else if (!body.isBlank()) {
            data.put("bodyEn", body);
        }
        if ("update".equalsIgnoreCase(type)) {
            data.put("action", "check_update");
        }

        String fcmPayload = buildFcmPayload(topic, data, dryRun);
        if (printOnly) {
            System.out.println(fcmPayload);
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
        String endpoint = "https://fcm.googleapis.com/v1/projects/" + projectId + "/messages:send";

        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create(endpoint))
            .timeout(Duration.ofSeconds(20))
            .header("Authorization", "Bearer " + accessToken)
            .header("Content-Type", "application/json; charset=utf-8")
            .POST(HttpRequest.BodyPublishers.ofString(fcmPayload, StandardCharsets.UTF_8))
            .build();

        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        System.out.println("HTTP " + response.statusCode());
        System.out.println(response.body());

        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            System.exit(1);
        }
    }

    private static String requireArg(String[] args, int index, String flag) {
        if (index >= args.length) {
            System.err.println("Missing value for " + flag);
            System.exit(2);
        }
        return args[index];
    }

    private static String exchangeJwtForAccessToken(HttpClient client, String jwt) throws Exception {
        String form = "grant_type=" + URLEncoder.encode("urn:ietf:params:oauth:grant-type:jwt-bearer", StandardCharsets.UTF_8)
            + "&assertion=" + URLEncoder.encode(jwt, StandardCharsets.UTF_8);

        HttpRequest req = HttpRequest.newBuilder()
            .uri(URI.create(OAUTH_TOKEN_URL))
            .timeout(Duration.ofSeconds(15))
            .header("Content-Type", "application/x-www-form-urlencoded")
            .POST(HttpRequest.BodyPublishers.ofString(form, StandardCharsets.UTF_8))
            .build();

        HttpResponse<String> resp = client.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
            throw new IllegalStateException("OAuth token exchange failed (" + resp.statusCode() + "): " + resp.body());
        }
        String token = extractJsonString(resp.body(), "access_token");
        if (token.isBlank()) {
            throw new IllegalStateException("OAuth response missing access_token: " + resp.body());
        }
        return token;
    }

    private static String createSignedJwt(String clientEmail, PrivateKey privateKey) throws Exception {
        long now = Instant.now().getEpochSecond();
        long exp = now + 3600L;

        String headerJson = "{\"alg\":\"RS256\",\"typ\":\"JWT\"}";
        String claimsJson = "{"
            + "\"iss\":\"" + escapeJson(clientEmail) + "\","
            + "\"scope\":\"" + FCM_SCOPE + "\","
            + "\"aud\":\"" + OAUTH_TOKEN_URL + "\","
            + "\"iat\":" + now + ","
            + "\"exp\":" + exp
            + "}";

        Base64.Encoder urlEncoder = Base64.getUrlEncoder().withoutPadding();
        String signingInput = urlEncoder.encodeToString(headerJson.getBytes(StandardCharsets.UTF_8))
            + "."
            + urlEncoder.encodeToString(claimsJson.getBytes(StandardCharsets.UTF_8));

        Signature signature = Signature.getInstance("SHA256withRSA");
        signature.initSign(privateKey);
        signature.update(signingInput.getBytes(StandardCharsets.UTF_8));
        byte[] sigBytes = signature.sign();

        return signingInput + "." + urlEncoder.encodeToString(sigBytes);
    }

    private static PrivateKey parsePkcs8PrivateKey(String pem) throws Exception {
        String normalized = pem
            .replace("-----BEGIN PRIVATE KEY-----", "")
            .replace("-----END PRIVATE KEY-----", "")
            .replaceAll("\\s+", "");
        byte[] keyBytes = Base64.getDecoder().decode(normalized);
        PKCS8EncodedKeySpec spec = new PKCS8EncodedKeySpec(keyBytes);
        return KeyFactory.getInstance("RSA").generatePrivate(spec);
    }

    private static String buildFcmPayload(String topic, Map<String, String> data, boolean dryRun) {
        StringBuilder sb = new StringBuilder();
        sb.append("{\n");
        if (dryRun) {
            sb.append("  \"validate_only\": true,\n");
        }
        sb.append("  \"message\": {\n");
        sb.append("    \"topic\": \"").append(escapeJson(topic)).append("\",\n");
        sb.append("    \"android\": {\n");
        sb.append("      \"priority\": \"HIGH\",\n");
        sb.append("      \"ttl\": \"86400s\"\n");
        sb.append("    },\n");
        sb.append("    \"data\": {\n");
        int idx = 0;
        for (Map.Entry<String, String> entry : data.entrySet()) {
            sb.append("      \"").append(escapeJson(entry.getKey())).append("\": \"")
              .append(escapeJson(entry.getValue())).append("\"");
            if (++idx < data.size()) sb.append(",");
            sb.append("\n");
        }
        sb.append("    }\n");
        sb.append("  }\n");
        sb.append("}");
        return sb.toString();
    }

    private static String extractJsonString(String json, String key) {
        String needle = "\"" + key + "\"";
        int idx = 0;
        while (true) {
            idx = json.indexOf(needle, idx);
            if (idx < 0) return "";
            int pos = idx + needle.length();
            while (pos < json.length() && Character.isWhitespace(json.charAt(pos))) pos++;
            if (pos < json.length() && json.charAt(pos) == ':') {
                pos++;
                while (pos < json.length() && Character.isWhitespace(json.charAt(pos))) pos++;
                if (pos < json.length() && json.charAt(pos) == '"') {
                    pos++;
                    StringBuilder raw = new StringBuilder();
                    while (pos < json.length()) {
                        char c = json.charAt(pos++);
                        if (c == '"') {
                            return unescapeJson(raw.toString());
                        }
                        if (c == '\\' && pos < json.length()) {
                            raw.append(c).append(json.charAt(pos++));
                        } else {
                            raw.append(c);
                        }
                    }
                    return "";
                }
            }
            idx += needle.length();
        }
    }

    private static String unescapeJson(String s) {
        StringBuilder out = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                char next = s.charAt(++i);
                switch (next) {
                    case '"' -> out.append('"');
                    case '\\' -> out.append('\\');
                    case '/' -> out.append('/');
                    case 'b' -> out.append('\b');
                    case 'f' -> out.append('\f');
                    case 'n' -> out.append('\n');
                    case 'r' -> out.append('\r');
                    case 't' -> out.append('\t');
                    case 'u' -> {
                        if (i + 4 < s.length()) {
                            String hex = s.substring(i + 1, i + 5);
                            out.append((char) Integer.parseInt(hex, 16));
                            i += 4;
                        }
                    }
                    default -> out.append(next);
                }
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }

    private static String escapeJson(String s) {
        StringBuilder out = new StringBuilder(s.length() + 8);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\b' -> out.append("\\b");
                case '\f' -> out.append("\\f");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (c < 0x20) {
                        out.append(String.format("\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        return out.toString();
    }
}
