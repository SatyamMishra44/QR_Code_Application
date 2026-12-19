package com.satyam.qrapp;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class QrSafetyInspectorTest {

    @Test
    public void safeHttpsUrlHasNoRedFlags() {
        QrResultParser.ParsedResult parsed = QrResultParser.parse("https://developer.android.com/docs");
        QrSafetyInspector.SafetyReport report = QrSafetyInspector.inspect(parsed);
        assertEquals(QrSafetyInspector.RiskLevel.SAFE, report.level);
        assertTrue(report.reasons.get(0).contains("developer.android.com"));
    }

    @Test
    public void detectsAtRedirectPhishingUrl() {
        QrResultParser.ParsedResult parsed = QrResultParser.parse("https://zomato-order.com@fake-site.tk/menu");
        QrSafetyInspector.SafetyReport report = QrSafetyInspector.inspect(parsed);
        assertEquals(QrSafetyInspector.RiskLevel.HIGH_RISK, report.level);
        assertTrue(report.reasons.stream().anyMatch(r -> r.contains("fake-site.tk")));
        assertTrue(report.reasons.stream().anyMatch(r -> r.contains(".tk")));
    }

    @Test
    public void detectsHttpAndShortenedUrls() {
        QrSafetyInspector.SafetyReport httpReport =
                QrSafetyInspector.inspect(QrResultParser.parse("http://example.com/menu"));
        assertEquals(QrSafetyInspector.RiskLevel.CAUTION, httpReport.level);

        QrSafetyInspector.SafetyReport shortenerReport =
                QrSafetyInspector.inspect(QrResultParser.parse("https://bit.ly/3abc123"));
        assertEquals(QrSafetyInspector.RiskLevel.CAUTION, shortenerReport.level);
        assertTrue(shortenerReport.reasons.stream().anyMatch(r -> r.contains("Shortened")));
    }

    @Test
    public void detectsRawIpPunycodeAndApkDownload() {
        QrSafetyInspector.SafetyReport ipReport =
                QrSafetyInspector.inspect(QrResultParser.parse("https://103.21.4.5/login"));
        assertEquals(QrSafetyInspector.RiskLevel.HIGH_RISK, ipReport.level);

        QrSafetyInspector.SafetyReport punyReport =
                QrSafetyInspector.inspect(QrResultParser.parse("https://xn--paytm-9ve.com/kyc"));
        assertEquals(QrSafetyInspector.RiskLevel.HIGH_RISK, punyReport.level);

        QrSafetyInspector.SafetyReport apkReport =
                QrSafetyInspector.inspect(QrResultParser.parse("https://example.com/cafe-app.apk"));
        assertEquals(QrSafetyInspector.RiskLevel.HIGH_RISK, apkReport.level);
    }

    @Test
    public void blocksUnsafeJavascriptScheme() {
        QrSafetyInspector.SafetyReport report =
                QrSafetyInspector.inspect(QrResultParser.parse("javascript:alert(1)"));
        assertEquals(QrSafetyInspector.RiskLevel.HIGH_RISK, report.level);
    }

    @Test
    public void inspectsWifiSecurityLevels() {
        assertEquals(
                QrSafetyInspector.RiskLevel.SAFE,
                QrSafetyInspector.inspect(QrResultParser.parse("WIFI:T:WPA;S:Home;P:secret123;;")).level
        );
        assertEquals(
                QrSafetyInspector.RiskLevel.CAUTION,
                QrSafetyInspector.inspect(QrResultParser.parse("WIFI:T:nopass;S:FreeCafe;;")).level
        );
        assertEquals(
                QrSafetyInspector.RiskLevel.HIGH_RISK,
                QrSafetyInspector.inspect(QrResultParser.parse("WIFI:T:WEP;S:OldNet;P:12345;;")).level
        );
    }

    @Test
    public void inspectsUpiPayloadsHonestly() {
        QrResultParser.ParsedResult upi = QrResultParser.parse(
                "upi://pay?pa=cafe@okaxis&pn=Brew%20House&am=250&cu=INR"
        );
        assertEquals(QrResultParser.Type.UPI, upi.type);
        assertTrue(upi.displayValue.contains("Brew House"));
        assertTrue(upi.displayValue.contains("cafe@okaxis"));

        QrSafetyInspector.SafetyReport report = QrSafetyInspector.inspect(upi);
        assertEquals(QrSafetyInspector.RiskLevel.CAUTION, report.level);
        assertTrue(report.reasons.stream().anyMatch(r -> r.contains("Brew House")));

        QrSafetyInspector.SafetyReport missingPa =
                QrSafetyInspector.inspect(QrResultParser.parse("upi://pay?pn=Unknown"));
        assertEquals(QrSafetyInspector.RiskLevel.HIGH_RISK, missingPa.level);
    }
}
