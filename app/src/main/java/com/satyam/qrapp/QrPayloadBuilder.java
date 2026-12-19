package com.satyam.qrapp;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Pure Java builder for structured QR code payloads
 * (Text, URL, Email, Phone, Wi-Fi, UPI Payment, and vCard Contact).
 */
public final class QrPayloadBuilder {

    private static final Pattern SIMPLE_EMAIL_PATTERN = Pattern.compile(
            "^[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}$"
    );

    private static final Pattern SIMPLE_URL_PATTERN = Pattern.compile(
            "^https?://(?:[a-zA-Z0-9](?:[a-zA-Z0-9\\-]{0,61}[a-zA-Z0-9])?\\.)+[a-zA-Z]{2,}(?::\\d{1,5})?(?:[/?#].*)?$"
    );

    private static final Pattern UPI_ID_PATTERN = Pattern.compile(
            "^[a-zA-Z0-9._\\-]{2,256}@[a-zA-Z][a-zA-Z0-9]{1,64}$"
    );

    private QrPayloadBuilder() {
    }

    @Nullable
    public static String buildUrl(@NonNull String rawInput) {
        String trimmed = rawInput.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        String lower = trimmed.toLowerCase(Locale.ROOT);
        String normalized = (lower.startsWith("http://") || lower.startsWith("https://"))
                ? trimmed
                : "https://" + trimmed;
        return SIMPLE_URL_PATTERN.matcher(normalized).matches() ? normalized : null;
    }

    @Nullable
    public static String buildEmail(@NonNull String rawInput) {
        String trimmed = rawInput.trim();
        return SIMPLE_EMAIL_PATTERN.matcher(trimmed).matches() ? "mailto:" + trimmed : null;
    }

    @Nullable
    public static String buildPhone(@NonNull String rawInput) {
        String cleaned = rawInput.trim().replaceAll("[\\s\\-()]", "");
        if (cleaned.length() < 3 || !cleaned.matches("^\\+?\\d+$")) {
            return null;
        }
        return "tel:" + cleaned;
    }

    /**
     * Builds a standards-compliant Wi-Fi QR payload: WIFI:T:<auth>;S:<ssid>;P:<pass>;;
     */
    @Nullable
    public static String buildWifi(
            @NonNull String ssid,
            @NonNull String password,
            @NonNull String securityType
    ) {
        String cleanSsid = ssid.trim();
        if (cleanSsid.isEmpty()) {
            return null;
        }
        String normalizedSecurity = securityType.trim().toUpperCase(Locale.ROOT);
        if (!normalizedSecurity.equals("WPA")
                && !normalizedSecurity.equals("WEP")
                && !normalizedSecurity.equals("NOPASS")) {
            normalizedSecurity = "WPA";
        }
        String escapedSsid = escapeWifiField(cleanSsid);
        if (normalizedSecurity.equals("NOPASS")) {
            return "WIFI:T:nopass;S:" + escapedSsid + ";;";
        }
        String escapedPassword = escapeWifiField(password);
        return "WIFI:T:" + normalizedSecurity + ";S:" + escapedSsid + ";P:" + escapedPassword + ";;";
    }

    /**
     * Builds a UPI payment URI (upi://pay?pa=...&pn=...&am=...&cu=INR&tn=...).
     */
    @Nullable
    public static String buildUpi(
            @NonNull String upiId,
            @NonNull String payeeName,
            @NonNull String amount,
            @NonNull String note
    ) {
        String pa = upiId.trim();
        if (!UPI_ID_PATTERN.matcher(pa).matches()) {
            return null;
        }
        String pn = payeeName.trim();
        String am = amount.trim();
        if (!am.isEmpty() && !am.matches("^\\d+(?:\\.\\d{1,2})?$")) {
            return null;
        }
        String tn = note.trim();

        StringBuilder uri = new StringBuilder("upi://pay?pa=").append(encodeQueryComponent(pa));
        if (!pn.isEmpty()) {
            uri.append("&pn=").append(encodeQueryComponent(pn));
        }
        if (!am.isEmpty()) {
            uri.append("&am=").append(encodeQueryComponent(am));
        }
        uri.append("&cu=INR");
        if (!tn.isEmpty()) {
            uri.append("&tn=").append(encodeQueryComponent(tn));
        }
        return uri.toString();
    }

    /**
     * Builds a standards-compliant vCard 3.0 contact QR payload.
     */
    @Nullable
    public static String buildVCard(
            @NonNull String fullName,
            @NonNull String phone,
            @NonNull String email,
            @NonNull String company,
            @NonNull String website
    ) {
        String name = fullName.trim();
        if (name.isEmpty()) {
            return null;
        }
        StringBuilder sb = new StringBuilder();
        sb.append("BEGIN:VCARD\n");
        sb.append("VERSION:3.0\n");
        sb.append("FN:").append(escapeVCardLine(name)).append('\n');
        sb.append("N:").append(escapeVCardLine(name)).append(";;;;\n");
        if (!company.trim().isEmpty()) {
            sb.append("ORG:").append(escapeVCardLine(company.trim())).append('\n');
        }
        if (!phone.trim().isEmpty()) {
            sb.append("TEL:").append(phone.trim()).append('\n');
        }
        if (!email.trim().isEmpty()) {
            sb.append("EMAIL:").append(email.trim()).append('\n');
        }
        if (!website.trim().isEmpty()) {
            sb.append("URL:").append(website.trim()).append('\n');
        }
        sb.append("END:VCARD");
        return sb.toString();
    }

    @NonNull
    public static String escapeWifiField(@NonNull String value) {
        return value
                .replace("\\", "\\\\")
                .replace(";", "\\;")
                .replace(",", "\\,")
                .replace(":", "\\:")
                .replace("\"", "\\\"");
    }

    @NonNull
    private static String escapeVCardLine(@NonNull String value) {
        return value
                .replace("\r", " ")
                .replace("\n", " ")
                .replace(";", "\\;");
    }

    @NonNull
    private static String encodeQueryComponent(@NonNull String value) {
        StringBuilder out = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if ((c >= 'a' && c <= 'z')
                    || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9')
                    || c == '-' || c == '_' || c == '.' || c == '@' || c == '~') {
                out.append(c);
            } else if (c == ' ') {
                out.append("%20");
            } else {
                out.append(String.format(Locale.ROOT, "%%%02X", (int) c));
            }
        }
        return out.toString();
    }
}
