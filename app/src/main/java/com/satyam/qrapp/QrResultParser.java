package com.satyam.qrapp;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.net.URI;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Pure Java utility that classifies raw QR code payloads and extracts safe,
 * structured display details and action URIs.
 */
public final class QrResultParser {

    public enum Type {
        URL,
        UPI,
        VCARD,
        EMAIL,
        PHONE,
        SMS,
        WIFI,
        TEXT
    }

    private static final Pattern STRICT_DOMAIN_PATTERN = Pattern.compile(
            "^(?:[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?\\.)+[a-zA-Z]{2,}(?::\\d{1,5})?(?:[/?#].*)?$"
    );

    public static final class ParsedResult {
        @NonNull
        public final Type type;
        @NonNull
        public final String rawValue;
        @NonNull
        public final String displayValue;
        @Nullable
        public final String actionUri;
        @Nullable
        public final String secondaryCopyValue;

        public ParsedResult(
                @NonNull Type type,
                @NonNull String rawValue,
                @NonNull String displayValue,
                @Nullable String actionUri,
                @Nullable String secondaryCopyValue
        ) {
            this.type = type;
            this.rawValue = rawValue;
            this.displayValue = displayValue;
            this.actionUri = actionUri;
            this.secondaryCopyValue = secondaryCopyValue;
        }
    }

    private QrResultParser() {
    }

    @NonNull
    public static ParsedResult parse(@NonNull String raw) {
        String trimmed = raw.trim();
        String lower = trimmed.toLowerCase(Locale.ROOT);

        if (lower.startsWith("wifi:")) {
            return parseWifi(trimmed);
        }

        if (lower.startsWith("begin:vcard")) {
            return parseVCard(trimmed);
        }

        if (lower.startsWith("upi://pay")) {
            return parseUpi(trimmed);
        }

        if (lower.startsWith("mailto:")) {
            String emailAddress = trimmed.substring(7).split("\\?")[0];
            return new ParsedResult(
                    Type.EMAIL,
                    trimmed,
                    emailAddress.isEmpty() ? trimmed : emailAddress,
                    trimmed,
                    emailAddress.isEmpty() ? null : emailAddress
            );
        }

        if (lower.startsWith("tel:")) {
            String number = trimmed.substring(4).trim();
            return new ParsedResult(
                    Type.PHONE,
                    trimmed,
                    number.isEmpty() ? trimmed : number,
                    "tel:" + number,
                    number.isEmpty() ? null : number
            );
        }

        if (lower.startsWith("smsto:") || lower.startsWith("sms:")) {
            String rest = lower.startsWith("smsto:") ? trimmed.substring(6) : trimmed.substring(4);
            String[] parts = rest.split(":", 2);
            String number = parts[0].trim();
            String message = parts.length > 1 ? parts[1].trim() : "";
            String display = message.isEmpty() ? number : number + "\n" + message;
            String uri = "smsto:" + number + (message.isEmpty() ? "" : "?body=" + encodeQueryValue(message));
            return new ParsedResult(Type.SMS, trimmed, display.isEmpty() ? trimmed : display, uri, number);
        }

        if (lower.startsWith("http://") || lower.startsWith("https://")) {
            return new ParsedResult(Type.URL, trimmed, trimmed, trimmed, trimmed);
        }

        if (STRICT_DOMAIN_PATTERN.matcher(trimmed).matches()) {
            String normalized = "https://" + trimmed;
            return new ParsedResult(Type.URL, trimmed, normalized, normalized, normalized);
        }

        return new ParsedResult(Type.TEXT, trimmed, trimmed, null, trimmed);
    }

    /**
     * Checks whether a URI string uses a safe HTTP/HTTPS web scheme.
     */
    public static boolean isSafeWebUrl(@Nullable String uri) {
        if (uri == null || uri.trim().isEmpty()) {
            return false;
        }
        String lower = uri.trim().toLowerCase(Locale.ROOT);
        return lower.startsWith("http://") || lower.startsWith("https://");
    }

    @NonNull
    public static String extractQueryParam(@NonNull String uri, @NonNull String key) {
        try {
            int qIndex = uri.indexOf('?');
            if (qIndex == -1 || qIndex + 1 >= uri.length()) {
                return "";
            }
            String query = uri.substring(qIndex + 1);
            int hashIndex = query.indexOf('#');
            if (hashIndex != -1) {
                query = query.substring(0, hashIndex);
            }
            for (String pair : query.split("&")) {
                int eq = pair.indexOf('=');
                if (eq > 0) {
                    String k = pair.substring(0, eq);
                    if (k.equalsIgnoreCase(key)) {
                        return decodePercent(pair.substring(eq + 1));
                    }
                }
            }
        } catch (Exception ignored) {
            return "";
        }
        return "";
    }

    @NonNull
    public static String extractHostSafely(@NonNull String rawUrl) {
        try {
            URI parsed = new URI(rawUrl);
            if (parsed.getHost() != null && !parsed.getHost().isEmpty()) {
                return parsed.getHost().toLowerCase(Locale.ROOT);
            }
        } catch (Exception ignored) {
            // Fallback below for malformed URLs containing spaces or @ tricks
        }
        String withoutScheme = rawUrl;
        int schemeIdx = rawUrl.indexOf("://");
        if (schemeIdx != -1) {
            withoutScheme = rawUrl.substring(schemeIdx + 3);
        }
        int slashIdx = withoutScheme.indexOf('/');
        String authority = slashIdx == -1 ? withoutScheme : withoutScheme.substring(0, slashIdx);
        int atIdx = authority.lastIndexOf('@');
        String hostPort = atIdx == -1 ? authority : authority.substring(atIdx + 1);
        int colonIdx = hostPort.indexOf(':');
        return (colonIdx == -1 ? hostPort : hostPort.substring(0, colonIdx)).toLowerCase(Locale.ROOT);
    }

    @NonNull
    public static String extractVCardField(@NonNull String raw, @NonNull String key) {
        String upperPrefix = key.toUpperCase(Locale.ROOT);
        for (String line : raw.split("\\r?\\n")) {
            String trimmedLine = line.trim();
            int colon = trimmedLine.indexOf(':');
            if (colon <= 0) {
                continue;
            }
            String fieldName = trimmedLine.substring(0, colon).toUpperCase(Locale.ROOT);
            if (fieldName.equals(upperPrefix) || fieldName.startsWith(upperPrefix + ";")) {
                return trimmedLine.substring(colon + 1).replace("\\;", ";").trim();
            }
        }
        return "";
    }

    @NonNull
    private static ParsedResult parseVCard(@NonNull String raw) {
        String name = extractVCardField(raw, "FN");
        String org = extractVCardField(raw, "ORG");
        String phone = extractVCardField(raw, "TEL");
        String email = extractVCardField(raw, "EMAIL");
        String url = extractVCardField(raw, "URL");

        StringBuilder display = new StringBuilder();
        display.append("Name: ").append(name.isEmpty() ? "(Not provided)" : name);
        if (!org.isEmpty()) {
            display.append("\nCompany: ").append(org);
        }
        if (!phone.isEmpty()) {
            display.append("\nPhone: ").append(phone);
        }
        if (!email.isEmpty()) {
            display.append("\nEmail: ").append(email);
        }
        if (!url.isEmpty()) {
            display.append("\nWebsite: ").append(url);
        }

        return new ParsedResult(
                Type.VCARD,
                raw,
                display.toString(),
                null,
                phone.isEmpty() ? (email.isEmpty() ? name : email) : phone
        );
    }

    @NonNull
    private static ParsedResult parseUpi(@NonNull String raw) {
        String pa = extractQueryParam(raw, "pa");
        String pn = extractQueryParam(raw, "pn");
        String am = extractQueryParam(raw, "am");
        String cu = extractQueryParam(raw, "cu");
        String tn = extractQueryParam(raw, "tn");

        StringBuilder display = new StringBuilder();
        display.append("Payee: ").append(pn.isEmpty() ? "(Not provided)" : pn);
        display.append("\nUPI ID: ").append(pa.isEmpty() ? "(Not provided)" : pa);
        if (!am.isEmpty()) {
            display.append("\nAmount: ").append(cu.isEmpty() ? "INR " : cu + " ").append(am);
        }
        if (!tn.isEmpty()) {
            display.append("\nNote: ").append(tn);
        }

        return new ParsedResult(
                Type.UPI,
                raw,
                display.toString(),
                pa.isEmpty() ? null : raw,
                pa.isEmpty() ? raw : pa
        );
    }

    @NonNull
    private static ParsedResult parseWifi(@NonNull String raw) {
        String body = raw.substring(5);
        String ssid = extractWifiField(body, "S");
        String password = extractWifiField(body, "P");
        String encryption = extractWifiField(body, "T");

        StringBuilder display = new StringBuilder();
        display.append("Network: ").append(ssid.isEmpty() ? "(Unknown)" : ssid);
        if (!encryption.isEmpty()) {
            display.append("\nSecurity: ").append(encryption);
        }
        if (!password.isEmpty()) {
            display.append("\nPassword: ").append(password);
        }

        return new ParsedResult(
                Type.WIFI,
                raw,
                display.toString(),
                null,
                password.isEmpty() ? ssid : password
        );
    }

    @NonNull
    public static String extractWifiField(@NonNull String body, @NonNull String key) {
        String prefix = key + ":";
        int idx = 0;
        while (idx < body.length()) {
            int match = body.indexOf(prefix, idx);
            if (match == -1) {
                return "";
            }
            if (match == 0 || body.charAt(match - 1) == ';') {
                StringBuilder value = new StringBuilder();
                int i = match + prefix.length();
                while (i < body.length()) {
                    char c = body.charAt(i);
                    if (c == '\\' && i + 1 < body.length()) {
                        value.append(body.charAt(i + 1));
                        i += 2;
                    } else if (c == ';') {
                        break;
                    } else {
                        value.append(c);
                        i++;
                    }
                }
                return value.toString();
            }
            idx = match + 1;
        }
        return "";
    }

    @NonNull
    private static String encodeQueryValue(@NonNull String value) {
        return value.replace(" ", "%20").replace("&", "%26").replace("#", "%23");
    }

    @NonNull
    private static String decodePercent(@NonNull String value) {
        StringBuilder out = new StringBuilder(value.length());
        int i = 0;
        while (i < value.length()) {
            char c = value.charAt(i);
            if (c == '+') {
                out.append(' ');
                i++;
            } else if (c == '%' && i + 2 < value.length()) {
                int hi = Character.digit(value.charAt(i + 1), 16);
                int lo = Character.digit(value.charAt(i + 2), 16);
                if (hi >= 0 && lo >= 0) {
                    out.append((char) ((hi << 4) + lo));
                    i += 3;
                    continue;
                }
                out.append(c);
                i++;
            } else {
                out.append(c);
                i++;
            }
        }
        return out.toString();
    }
}
