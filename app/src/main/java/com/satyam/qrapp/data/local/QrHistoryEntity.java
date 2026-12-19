package com.satyam.qrapp.data.local;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

/**
 * Local Room entity storing scanned and created QR/barcode records.
 */
@Entity(tableName = "qr_history")
public class QrHistoryEntity {

    public static final String ACTION_SCANNED = "SCANNED";
    public static final String ACTION_CREATED = "CREATED";

    @PrimaryKey(autoGenerate = true)
    public long id;

    @NonNull
    @ColumnInfo(name = "action_type")
    public String actionType;

    @NonNull
    @ColumnInfo(name = "payload_type")
    public String payloadType;

    @NonNull
    @ColumnInfo(name = "raw_value")
    public String rawValue;

    @NonNull
    @ColumnInfo(name = "display_value")
    public String displayValue;

    @ColumnInfo(name = "timestamp_ms")
    public long timestampMs;

    @ColumnInfo(name = "is_favorite")
    public boolean isFavorite;

    public QrHistoryEntity(
            @NonNull String actionType,
            @NonNull String payloadType,
            @NonNull String rawValue,
            @NonNull String displayValue,
            long timestampMs,
            boolean isFavorite
    ) {
        this.actionType = actionType;
        this.payloadType = payloadType;
        this.rawValue = rawValue;
        this.displayValue = displayValue;
        this.timestampMs = timestampMs;
        this.isFavorite = isFavorite;
    }
}
