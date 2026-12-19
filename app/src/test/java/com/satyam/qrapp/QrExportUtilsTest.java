package com.satyam.qrapp;

import com.satyam.qrapp.data.local.QrHistoryEntity;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class QrExportUtilsTest {

    @Test
    public void exportsRfc4180CsvWithProperEscaping() {
        QrHistoryEntity e1 = new QrHistoryEntity(
                QrHistoryEntity.ACTION_SCANNED,
                "TEXT",
                "Hello, \"World\"\nLine 2",
                "Hello, \"World\"\nLine 2",
                1700000000000L,
                true
        );
        String csv = QrExportUtils.toCsv(Arrays.asList(e1));
        assertTrue(csv.startsWith("action_type,payload_type,display_value,raw_value,timestamp_iso,is_favorite\n"));
        assertTrue(csv.contains("\"Hello, \"\"World\"\"\nLine 2\""));
        assertTrue(csv.contains(",true\n"));
    }

    @Test
    public void jsonBackupRoundTripsCleanly() {
        QrHistoryEntity e1 = new QrHistoryEntity(
                QrHistoryEntity.ACTION_SCANNED,
                "URL",
                "https://example.com/a?x=1&y=2",
                "https://example.com/a?x=1&y=2",
                1700000000123L,
                true
        );
        QrHistoryEntity e2 = new QrHistoryEntity(
                QrHistoryEntity.ACTION_CREATED,
                "WIFI",
                "WIFI:T:WPA;S:Cafe;P:secret;;",
                "Network: Cafe\nSecurity: WPA\nPassword: secret",
                1700000005000L,
                false
        );

        String json = QrExportUtils.toJson(Arrays.asList(e1, e2));
        List<QrHistoryEntity> restored = QrExportUtils.parseJsonBackup(json);

        assertEquals(2, restored.size());
        assertEquals("https://example.com/a?x=1&y=2", restored.get(0).rawValue);
        assertEquals(1700000000123L, restored.get(0).timestampMs);
        assertTrue(restored.get(0).isFavorite);
        assertEquals(QrHistoryEntity.ACTION_CREATED, restored.get(1).actionType);
        assertEquals("WIFI:T:WPA;S:Cafe;P:secret;;", restored.get(1).rawValue);
        assertEquals("Network: Cafe\nSecurity: WPA\nPassword: secret", restored.get(1).displayValue);
    }
}
