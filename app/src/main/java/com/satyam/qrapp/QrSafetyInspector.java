package com.satyam.qrapp;

import androidx.annotation.NonNull;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Pure Java, 100% offline safety and phishing inspector for scanned QR payloads.
 * Flags common structural red flags before a user opens an external link or app.
 */
public final class QrSafetyInspector {

    public enum RiskLevel {
        SAFE,
        CAUTION,
        HIGH_RISK
    }

    public static final class SafetyReport {
        @NonNull
        public final RiskLevel level;
        @NonNull
        public final String headline;
        @NonNull
        public final List<String> reasons;

        public SafetyReport(
                @NonNull RiskLevel level,
                @NonNull String headline,
                @NonNull List<String> reasons
        ) {
            this.level = level;
            this.headline = headline;
            this.reasons = reasons;
        }
    }

    private static final Pattern IPV4_PATTERN = Pattern.compile(
            "^(?:\\d{1,3}\\.){3}\\d{1,3}$"
    );

    private static final Set<String> URL_SHORTENERS = new HashSet<>(Arrays.asList(
            "bit.ly", "tinyurl.com", "t.co", "goo.gl", "rb.gy", "is.gd",
            "cutt.ly", "ow.ly", "shorturl.at", "tiny.cc", "buff.ly", "rebrand.ly"
    ));

    private static final Set<String> HIGH_RISK_TLDS = new HashSet<>(Arrays.asList(
            "tk", "ml", "ga", "cf", "gq", "zip", "mov", "xyz",
            "top", "click", "loan", "buzz", "work", "rest"
    ));

    private static final List<String> RISKY_DOWNLOAD_EXTENSIONS = Arrays.asList(
            ".apk", ".xapk", ".exe", ".msi", ".bat", ".sh", ".scr", ".zip"
    );

    private QrSafetyInspector() {
    }

    @NonNull
    public static SafetyReport inspect(@NonNull QrResultParser.ParsedResult parsed) {
        switch (parsed.type) {
            case URL:
                return inspectUrl(parsed.actionUri != null ? parsed.actionUri : parsed.rawValue);
            case WIFI:
                return inspectWifi(parsed.rawValue);
            case UPI:
                return inspectUpi(parsed.rawValue);
            case VCARD:
                return new SafetyReport(
                        RiskLevel.SAFE,
                        "Contact Card (vCard)",
                        singleItem("Opens your Contacts app pre-filled so you can review before saving.")
                );
            case EMAIL:
                return new SafetyReport(
                        RiskLevel.SAFE,
                        "Email Draft Only",
                        singleItem("Opens your email app with a draft — nothing is sent automatically.")
                );
            case PHONE:
                return new SafetyReport(
                        RiskLevel.SAFE,
                        "Dialer Preview Only",
                        singleItem("Opens the dialer with the number filled in — no call is placed automatically.")
                );
            case SMS:
                return new SafetyReport(
                        RiskLevel.CAUTION,
                        "Check Number Before Sending",
                        singleItem("Verify the recipient and message text before sending any SMS.")
                );
            case TEXT:
            default:
                return inspectPlainText(parsed.rawValue);
        }
    }

    @NonNull
    private static SafetyReport inspectPlainText(@NonNull String raw) {
        String lower = raw.trim().toLowerCase(Locale.ROOT);
        if (lower.startsWith("javascript:")
                || lower.startsWith("file:")
                || lower.startsWith("data:")
                || lower.startsWith("intent:")) {
            return new SafetyReport(
                    RiskLevel.HIGH_RISK,
                    "Unsafe Scheme Blocked",
                    singleItem("Contains a potentially dangerous scheme (" + lower.split(":", 2)[0] + ":). It will not be opened automatically.")
            );
        }
        return new SafetyReport(
                RiskLevel.SAFE,
                "Plain Text Content",
                singleItem("No external link or executable action was detected in this QR code.")
        );
    }

    @NonNull
    private static SafetyReport inspectUrl(@NonNull String url) {
        String trimmed = url.trim();
        String lower = trimmed.toLowerCase(Locale.ROOT);
        List<String> reasons = new ArrayList<>();
        int score = 0;

        if (!QrResultParser.isSafeWebUrl(trimmed)) {
            reasons.add("Uses an unsupported or unsafe link scheme.");
            return new SafetyReport(RiskLevel.HIGH_RISK, "High Risk — Blocked Scheme", reasons);
        }

        if (lower.startsWith("http://")) {
            score += 2;
            reasons.add("Uses unencrypted HTTP instead of HTTPS.");
        }

        String host = QrResultParser.extractHostSafely(trimmed);
        String authority = extractAuthority(trimmed);

        if (authority.contains("@")) {
            score += 4;
            reasons.add("Hidden redirect trick (@) detected — real destination is \"" + host + "\".");
        }

        if (IPV4_PATTERN.matcher(host).matches()) {
            score += 3;
            reasons.add("Links directly to a raw IP address (" + host + ") instead of a named domain.");
        }

        if (host.contains("xn--")) {
            score += 3;
            reasons.add("Uses punycode (xn--) characters that can imitate trusted brand names.");
        }

        if (URL_SHORTENERS.contains(host)) {
            score += 2;
            reasons.add("Shortened link (" + host + ") hides the final destination website.");
        }

        String tld = extractTld(host);
        if (HIGH_RISK_TLDS.contains(tld)) {
            score += 2;
            reasons.add("Uses a commonly abused domain ending (." + tld + ").");
        }

        int dotCount = countDots(host);
        if (dotCount >= 4) {
            score += 2;
            reasons.add("Unusually many subdomains in \"" + host + "\" — check the real domain carefully.");
        }

        String pathWithoutQuery = extractPathLower(lower);
        for (String ext : RISKY_DOWNLOAD_EXTENSIONS) {
            if (pathWithoutQuery.endsWith(ext)) {
                score += 3;
                reasons.add("Direct file download detected (" + ext + ") — avoid installing unknown files.");
                break;
            }
        }

        if (trimmed.length() > 180) {
            score += 1;
            reasons.add("Very long URL — may contain hidden tracking or redirect parameters.");
        }

        if (score >= 3) {
            return new SafetyReport(RiskLevel.HIGH_RISK, "High Risk — Check Before Opening", reasons);
        }
        if (score >= 1) {
            return new SafetyReport(RiskLevel.CAUTION, "Caution — Verify This Link", reasons);
        }

        reasons.add("Uses HTTPS with destination \"" + host + "\".");
        reasons.add("No common phishing or download red flags detected.");
        return new SafetyReport(RiskLevel.SAFE, "No Obvious Red Flags", reasons);
    }

    @NonNull
    private static SafetyReport inspectWifi(@NonNull String raw) {
        String body = raw.length() > 5 ? raw.substring(5) : "";
        String security = QrResultParser.extractWifiField(body, "T").toUpperCase(Locale.ROOT);
        List<String> reasons = new ArrayList<>();

        if (security.isEmpty() || security.equals("NOPASS")) {
            reasons.add("Open unencrypted Wi-Fi network — avoid banking or sensitive logins.");
            return new SafetyReport(RiskLevel.CAUTION, "Unencrypted Wi-Fi Network", reasons);
        }
        if (security.equals("WEP")) {
            reasons.add("Uses outdated WEP security, which offers weak protection.");
            return new SafetyReport(RiskLevel.HIGH_RISK, "Weak Wi-Fi Security (WEP)", reasons);
        }
        reasons.add("Password-protected network (" + security + ").");
        return new SafetyReport(RiskLevel.SAFE, "Standard Secured Wi-Fi", reasons);
    }

    @NonNull
    private static SafetyReport inspectUpi(@NonNull String raw) {
        String pa = QrResultParser.extractQueryParam(raw, "pa");
        String pn = QrResultParser.extractQueryParam(raw, "pn");
        String am = QrResultParser.extractQueryParam(raw, "am");
        List<String> reasons = new ArrayList<>();

        if (pa.isEmpty()) {
            reasons.add("Missing UPI ID — do not proceed with this payment code.");
            return new SafetyReport(RiskLevel.HIGH_RISK, "Incomplete UPI Payment Code", reasons);
        }
        if (pn.isEmpty()) {
            reasons.add("No payee name is included — verify the recipient carefully before paying.");
        } else {
            reasons.add("Verify that payee \"" + pn + "\" (" + pa + ") matches the intended recipient.");
        }
        if (!am.isEmpty()) {
            reasons.add("Pre-filled amount (" + am + ") — double-check it before entering your PIN.");
        }
        reasons.add("Offline apps cannot verify who owns a bank QR or confirm payment settlement.");
        return new SafetyReport(RiskLevel.CAUTION, "Verify Recipient Before Paying", reasons);
    }

    @NonNull
    private static String extractAuthority(@NonNull String url) {
        int schemeIdx = url.indexOf("://");
        String rest = schemeIdx == -1 ? url : url.substring(schemeIdx + 3);
        int slashIdx = rest.indexOf('/');
        return slashIdx == -1 ? rest : rest.substring(0, slashIdx);
    }

    @NonNull
    private static String extractPathLower(@NonNull String lowerUrl) {
        int qIdx = lowerUrl.indexOf('?');
        String clean = qIdx == -1 ? lowerUrl : lowerUrl.substring(0, qIdx);
        int hashIdx = clean.indexOf('#');
        return hashIdx == -1 ? clean : clean.substring(0, hashIdx);
    }

    @NonNull
    private static String extractTld(@NonNull String host) {
        int lastDot = host.lastIndexOf('.');
        if (lastDot == -1 || lastDot + 1 >= host.length()) {
            return "";
        }
        return host.substring(lastDot + 1);
    }

    private static int countDots(@NonNull String host) {
        int count = 0;
        for (int i = 0; i < host.length(); i++) {
            if (host.charAt(i) == '.') {
                count++;
            }
        }
        return count;
    }

    @NonNull
    private static List<String> singleItem(@NonNull String message) {
        List<String> list = new ArrayList<>(1);
        list.add(message);
        return list;
    }
}
