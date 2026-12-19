package com.satyam.qrapp.ui.history;

import android.text.format.DateUtils;
import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.satyam.qrapp.R;
import com.satyam.qrapp.data.local.QrHistoryEntity;
import com.satyam.qrapp.databinding.ItemHistoryBinding;

import java.util.Objects;

public class QrHistoryAdapter extends ListAdapter<QrHistoryEntity, QrHistoryAdapter.HistoryViewHolder> {

    public interface OnHistoryActionListener {
        void onItemClick(@NonNull QrHistoryEntity item);
        void onFavoriteToggle(@NonNull QrHistoryEntity item);
        void onDeleteClick(@NonNull QrHistoryEntity item);
    }

    private final OnHistoryActionListener listener;

    public QrHistoryAdapter(@NonNull OnHistoryActionListener listener) {
        super(DIFF_CALLBACK);
        this.listener = listener;
    }

    private static final DiffUtil.ItemCallback<QrHistoryEntity> DIFF_CALLBACK =
            new DiffUtil.ItemCallback<QrHistoryEntity>() {
                @Override
                public boolean areItemsTheSame(@NonNull QrHistoryEntity oldItem, @NonNull QrHistoryEntity newItem) {
                    return oldItem.id == newItem.id;
                }

                @Override
                public boolean areContentsTheSame(@NonNull QrHistoryEntity oldItem, @NonNull QrHistoryEntity newItem) {
                    return oldItem.isFavorite == newItem.isFavorite
                            && oldItem.timestampMs == newItem.timestampMs
                            && Objects.equals(oldItem.actionType, newItem.actionType)
                            && Objects.equals(oldItem.payloadType, newItem.payloadType)
                            && Objects.equals(oldItem.displayValue, newItem.displayValue);
                }
            };

    @NonNull
    @Override
    public HistoryViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemHistoryBinding binding = ItemHistoryBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false
        );
        return new HistoryViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull HistoryViewHolder holder, int position) {
        holder.bind(getItem(position), listener);
    }

    static class HistoryViewHolder extends RecyclerView.ViewHolder {

        private final ItemHistoryBinding binding;

        HistoryViewHolder(@NonNull ItemHistoryBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(@NonNull QrHistoryEntity item, @NonNull OnHistoryActionListener listener) {
            binding.ivTypeIcon.setImageResource(resolveIcon(item.payloadType));

            String actionLabel = QrHistoryEntity.ACTION_CREATED.equals(item.actionType)
                    ? itemView.getContext().getString(R.string.history_badge_created)
                    : itemView.getContext().getString(R.string.history_badge_scanned);
            String relativeTime = DateUtils.getRelativeTimeSpanString(
                    item.timestampMs,
                    System.currentTimeMillis(),
                    DateUtils.MINUTE_IN_MILLIS
            ).toString();

            binding.tvMeta.setText(itemView.getContext().getString(
                    R.string.history_meta_format, actionLabel, item.payloadType, relativeTime
            ));
            binding.tvContent.setText(item.displayValue);

            binding.btnFavorite.setImageResource(
                    item.isFavorite ? R.drawable.ic_star_filled : R.drawable.ic_star_outline
            );
            binding.btnFavorite.setContentDescription(itemView.getContext().getString(
                    item.isFavorite ? R.string.cd_remove_favorite : R.string.cd_add_favorite
            ));

            binding.getRoot().setOnClickListener(v -> listener.onItemClick(item));
            binding.btnFavorite.setOnClickListener(v -> listener.onFavoriteToggle(item));
            binding.btnDelete.setOnClickListener(v -> listener.onDeleteClick(item));
        }

        private int resolveIcon(@NonNull String payloadType) {
            switch (payloadType) {
                case "URL":
                case "UPI":
                    return R.drawable.ic_open_in_new;
                case "VCARD":
                    return R.drawable.ic_person;
                case "EMAIL":
                    return R.drawable.ic_email;
                case "PHONE":
                    return R.drawable.ic_phone;
                case "SMS":
                    return R.drawable.ic_sms;
                case "WIFI":
                    return R.drawable.ic_wifi;
                case "TEXT":
                default:
                    return R.drawable.ic_qr_code;
            }
        }
    }
}
