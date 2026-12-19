package com.satyam.qrapp.data;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;

import com.satyam.qrapp.QrResultParser;
import com.satyam.qrapp.data.local.QrDatabase;
import com.satyam.qrapp.data.local.QrHistoryDao;
import com.satyam.qrapp.data.local.QrHistoryEntity;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Single repository coordinating Room persistence off the main thread.
 */
public class QrHistoryRepository {

    private final QrHistoryDao dao;
    private final ExecutorService ioExecutor = Executors.newSingleThreadExecutor();

    public QrHistoryRepository(@NonNull Context context) {
        this.dao = QrDatabase.getInstance(context).qrHistoryDao();
    }

    @NonNull
    public LiveData<List<QrHistoryEntity>> observeAll() {
        return dao.getAll();
    }

    @NonNull
    public LiveData<Integer> observeTotalCount() {
        return dao.getTotalCount();
    }

    public void saveRecord(@NonNull String actionType, @NonNull String rawValue) {
        String trimmed = rawValue.trim();
        if (trimmed.isEmpty()) {
            return;
        }
        QrResultParser.ParsedResult parsed = QrResultParser.parse(trimmed);
        QrHistoryEntity entity = new QrHistoryEntity(
                actionType,
                parsed.type.name(),
                parsed.rawValue,
                parsed.displayValue,
                System.currentTimeMillis(),
                false
        );
        ioExecutor.execute(() -> dao.insert(entity));
    }

    public void restoreEntity(@NonNull QrHistoryEntity entity) {
        ioExecutor.execute(() -> dao.insert(entity));
    }

    public void restoreAll(@NonNull List<QrHistoryEntity> entities) {
        ioExecutor.execute(() -> {
            for (QrHistoryEntity entity : entities) {
                dao.insert(entity);
            }
        });
    }

    public void setFavorite(long id, boolean favorite) {
        ioExecutor.execute(() -> dao.setFavorite(id, favorite));
    }

    public void delete(@NonNull QrHistoryEntity entity) {
        ioExecutor.execute(() -> dao.delete(entity));
    }

    public void clearAll() {
        ioExecutor.execute(dao::deleteAll);
    }
}
