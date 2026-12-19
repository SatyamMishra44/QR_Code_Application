package com.satyam.qrapp.data.local;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;

@Database(entities = {QrHistoryEntity.class}, version = 1, exportSchema = true)
public abstract class QrDatabase extends RoomDatabase {

    private static final String DATABASE_NAME = "qr_studio.db";
    private static volatile QrDatabase instance;

    public abstract QrHistoryDao qrHistoryDao();

    @NonNull
    public static QrDatabase getInstance(@NonNull Context context) {
        if (instance == null) {
            synchronized (QrDatabase.class) {
                if (instance == null) {
                    instance = Room.databaseBuilder(
                            context.getApplicationContext(),
                            QrDatabase.class,
                            DATABASE_NAME
                    ).build();
                }
            }
        }
        return instance;
    }
}
