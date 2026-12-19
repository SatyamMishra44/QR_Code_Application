package com.satyam.qrapp;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class QrResultParserTest {

    @Test
    public void parsesHttpsUrl() {
        QrResultParser.ParsedResult result = QrResultParser.parse("https://developer.android.com/training");
        assertEquals(QrResultParser.Type.URL, result.type);
        assertEquals("https://developer.android.com/training", result.actionUri);
        assertTrue(QrResultParser.isSafeWebUrl(result.actionUri));
    }

    @Test
    public void normalizesBareDomainToHttps() {
        QrResultParser.ParsedResult result = QrResultParser.parse("example.com/docs");
        assertEquals(QrResultParser.Type.URL, result.type);
        assertEquals("https://example.com/docs", result.actionUri);
    }

    @Test
    public void rejectsUnsafeWebSchemes() {
        assertFalse(QrResultParser.isSafeWebUrl("javascript:alert(1)"));
        assertFalse(QrResultParser.isSafeWebUrl("file:///etc/passwd"));
        assertFalse(QrResultParser.isSafeWebUrl("content://media/external/images/1"));
        assertFalse(QrResultParser.isSafeWebUrl(null));
    }

    @Test
    public void parsesWifiPayloadWithEscapedChars() {
        QrResultParser.ParsedResult result = QrResultParser.parse("WIFI:T:WPA;S:My\\;Cafe;P:secret123;;");
        assertEquals(QrResultParser.Type.WIFI, result.type);
        assertTrue(result.displayValue.contains("My;Cafe"));
        assertTrue(result.displayValue.contains("WPA"));
        assertEquals("secret123", result.secondaryCopyValue);
        assertNull(result.actionUri);
    }

    @Test
    public void parsesEmailPhoneSmsAndPlainText() {
        QrResultParser.ParsedResult email = QrResultParser.parse("mailto:hello@example.com?subject=Hi");
        assertEquals(QrResultParser.Type.EMAIL, email.type);
        assertEquals("hello@example.com", email.displayValue);

        QrResultParser.ParsedResult phone = QrResultParser.parse("tel:+15551234567");
        assertEquals(QrResultParser.Type.PHONE, phone.type);
        assertEquals("tel:+15551234567", phone.actionUri);

        QrResultParser.ParsedResult sms = QrResultParser.parse("SMSTO:+15551234567:Hello world");
        assertEquals(QrResultParser.Type.SMS, sms.type);
        assertNotNull(sms.actionUri);
        assertTrue(sms.actionUri.startsWith("smsto:+15551234567?body=Hello%20world"));

        QrResultParser.ParsedResult text = QrResultParser.parse("Just a normal note");
        assertEquals(QrResultParser.Type.TEXT, text.type);
        assertNull(text.actionUri);
    }
}
