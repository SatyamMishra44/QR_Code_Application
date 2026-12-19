package com.satyam.qrapp.ui.history;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;

import com.satyam.qrapp.data.QrHistoryRepository;
import com.satyam.qrapp.data.local.QrHistoryEntity;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * MVVM ViewModel backing HistoryActivity with reactive search and filter chips.
 */
public class HistoryViewModel extends AndroidViewModel {

    public enum FilterMode {
        ALL,
        SCANNED,
        CREATED,
        FAVORITES
    }

    private final QrHistoryRepository repository;
    private final LiveData<List<QrHistoryEntity>> sourceItems;
    private final MediatorLiveData<List<QrHistoryEntity>> filteredItems = new MediatorLiveData<>();

    private FilterMode currentFilter = FilterMode.ALL;
    private String currentQuery = "";

    public HistoryViewModel(@NonNull Application application) {
        super(application);
        repository = new QrHistoryRepository(application);
        sourceItems = repository.observeAll();
        filteredItems.addSource(sourceItems, items -> applyFilters(items));
    }

    @NonNull
    public LiveData<List<QrHistoryEntity>> getFilteredItems() {
        return filteredItems;
    }

    public void setFilter(@NonNull FilterMode mode) {
        if (currentFilter == mode) {
            return;
        }
        currentFilter = mode;
        applyFilters(sourceItems.getValue());
    }

    public void setSearchQuery(@NonNull String query) {
        String normalized = query.trim().toLowerCase(Locale.ROOT);
        if (currentQuery.equals(normalized)) {
            return;
        }
        currentQuery = normalized;
        applyFilters(sourceItems.getValue());
    }

    public void toggleFavorite(@NonNull QrHistoryEntity entity) {
        repository.setFavorite(entity.id, !entity.isFavorite);
    }

    public void deleteItem(@NonNull QrHistoryEntity entity) {
        repository.delete(entity);
    }

    public void restoreItem(@NonNull QrHistoryEntity entity) {
        repository.restoreEntity(entity);
    }

    public void restoreAll(@NonNull List<QrHistoryEntity> entities) {
        repository.restoreAll(entities);
    }

    @NonNull
    public List<QrHistoryEntity> getAllSnapshot() {
        List<QrHistoryEntity> value = sourceItems.getValue();
        return value != null ? new ArrayList<>(value) : new ArrayList<>();
    }

    public void clearAll() {
        repository.clearAll();
    }

    private void applyFilters(List<QrHistoryEntity> items) {
        if (items == null) {
            filteredItems.setValue(new ArrayList<>());
            return;
        }

        List<QrHistoryEntity> result = new ArrayList<>();
        for (QrHistoryEntity item : items) {
            if (!matchesFilter(item)) {
                continue;
            }
            if (!matchesQuery(item)) {
                continue;
            }
            result.add(item);
        }
        filteredItems.setValue(result);
    }

    private boolean matchesFilter(@NonNull QrHistoryEntity item) {
        switch (currentFilter) {
            case SCANNED:
                return QrHistoryEntity.ACTION_SCANNED.equals(item.actionType);
            case CREATED:
                return QrHistoryEntity.ACTION_CREATED.equals(item.actionType);
            case FAVORITES:
                return item.isFavorite;
            case ALL:
            default:
                return true;
        }
    }

    private boolean matchesQuery(@NonNull QrHistoryEntity item) {
        if (currentQuery.isEmpty()) {
            return true;
        }
        return item.displayValue.toLowerCase(Locale.ROOT).contains(currentQuery)
                || item.rawValue.toLowerCase(Locale.ROOT).contains(currentQuery)
                || item.payloadType.toLowerCase(Locale.ROOT).contains(currentQuery);
    }
}
