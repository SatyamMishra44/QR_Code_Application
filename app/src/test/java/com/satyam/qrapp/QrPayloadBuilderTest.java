package com.satyam.qrapp;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class QrPayloadBuilderTest {

    @Test
    public void buildsAndNormalizesUrls() {
        assertEquals("https://example.com/path", QrPayloadBuilder.buildUrl("example.com/path"));
        assertEquals("http://example.org", QrPayloadBuilder.buildUrl("http://example.org"));
        assertNull(QrPayloadBuilder.buildUrl(""));
        assertNull(QrPayloadBuilder.buildUrl("not a url"));
    }

    @Test
    public void buildsEmails() {
        assertEquals("mailto:user@example.com", QrPayloadBuilder.buildEmail(" user@example.com "));
        assertNull(QrPayloadBuilder.buildEmail("invalid-email"));
    }

    @Test
    public void buildsPhones() {
        assertEquals("tel:+15551234567", QrPayloadBuilder.buildPhone("+1 (555) 123-4567"));
        assertNull(QrPayloadBuilder.buildPhone("12"));
        assertNull(QrPayloadBuilder.buildPhone("abc123"));
    }

    @Test
    public void buildsWifiAndRoundTripsThroughParser() {
        String wifi = QrPayloadBuilder.buildWifi("My;Cafe:5G", "p\\a;ss,123", "WPA");
        assertEquals("WIFI:T:WPA;S:My\\;Cafe\\:5G;P:p\\\\a\\;ss\\,123;;", wifi);

        QrResultParser.ParsedResult parsed = QrResultParser.parse(wifi);
        assertEquals(QrResultParser.Type.WIFI, parsed.type);
        assertEquals("p\\a;ss,123", parsed.secondaryCopyValue);

        String openWifi = QrPayloadBuilder.buildWifi("GuestNet", "ignored", "nopass");
        assertEquals("WIFI:T:nopass;S:GuestNet;;", openWifi);

        assertNull(QrPayloadBuilder.buildWifi("   ", "secret", "WPA"));
    }

    @Test
    public void buildsUpiAndRoundTripsThroughParser() {
        String upi = QrPayloadBuilder.buildUpi("satyam@okaxis", "Satyam Studio", "250.50", "Logo design");
        assertEquals("upi://pay?pa=satyam@okaxis&pn=Satyam%20Studio&am=250.50&cu=INR&tn=Logo%20design", upi);

        QrResultParser.ParsedResult parsed = QrResultParser.parse(upi);
        assertEquals(QrResultParser.Type.UPI, parsed.type);
        assertTrue(parsed.displayValue.contains("Satyam Studio"));
        assertTrue(parsed.displayValue.contains("250.50"));

        assertNull(QrPayloadBuilder.buildUpi("invalid-upi", "Test", "", ""));
        assertNull(QrPayloadBuilder.buildUpi("satyam@okaxis", "Test", "abc", ""));
    }

    @Test
    public void buildsVCardAndRoundTripsThroughParser() {
        String vcard = QrPayloadBuilder.buildVCard(
                "Satyam Kumar",
                "+919876543210",
                "satyam@example.com",
                "SafeQR",
                "https://example.com"
        );
        QrResultParser.ParsedResult parsed = QrResultParser.parse(vcard);
        assertEquals(QrResultParser.Type.VCARD, parsed.type);
        assertTrue(parsed.displayValue.contains("Satyam Kumar"));
        assertTrue(parsed.displayValue.contains("SafeQR"));
        assertTrue(parsed.displayValue.contains("+919876543210"));
        assertEquals("satyam@example.com", QrResultParser.extractVCardField(vcard, "EMAIL"));

        assertNull(QrPayloadBuilder.buildVCard("   ", "123", "", "", ""));
    }
}
