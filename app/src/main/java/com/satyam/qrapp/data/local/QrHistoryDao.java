package com.satyam.qrapp.data.local;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import java.util.List;

@Dao
public interface QrHistoryDao {

    @Query("SELECT * FROM qr_history ORDER BY timestamp_ms DESC")
    LiveData<List<QrHistoryEntity>> getAll();

    @Query("SELECT COUNT(*) FROM qr_history")
    LiveData<Integer> getTotalCount();

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    long insert(QrHistoryEntity entity);

    @Query("UPDATE qr_history SET is_favorite = :favorite WHERE id = :id")
    void setFavorite(long id, boolean favorite);

    @Delete
    void delete(QrHistoryEntity entity);

    @Query("DELETE FROM qr_history")
    void deleteAll();
}
