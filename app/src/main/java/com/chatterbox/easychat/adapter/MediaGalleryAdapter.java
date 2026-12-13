package com.chatterbox.easychat.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.bumptech.glide.request.RequestOptions;
import com.chatterbox.easychat.R;
import com.chatterbox.easychat.model.ChatMessageModel;
import com.chatterbox.easychat.utils.LinkPreviewFetcher;
import com.chatterbox.easychat.utils.ChatImageUrlResolver;
import com.chatterbox.easychat.utils.TimeFormatUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Adapter for media gallery items (Photos, Voice, Links). */
public class MediaGalleryAdapter extends RecyclerView.Adapter<MediaGalleryAdapter.ViewHolder> {

    public static final int MEDIA_TYPE_PHOTO = 1;
    public static final int MEDIA_TYPE_VOICE = 2;
    public static final int MEDIA_TYPE_LINK = 3;

    private List<ChatMessageModel> items = new ArrayList<>();
    private int mediaType;
    private Consumer<ChatMessageModel> onItemClick;

    public MediaGalleryAdapter(List<ChatMessageModel> items, int mediaType,
                               Consumer<ChatMessageModel> onItemClick) {
        this.items = new ArrayList<>(items);
        this.mediaType = mediaType;
        this.onItemClick = onItemClick;
    }

    public void submit(List<ChatMessageModel> newItems) {
        this.items = new ArrayList<>(newItems);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        if (mediaType == MEDIA_TYPE_PHOTO) {
            View view = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_media_photo, parent, false);
            return new PhotoViewHolder(view);
        } else if (mediaType == MEDIA_TYPE_VOICE) {
            View view = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_media_voice, parent, false);
            return new VoiceViewHolder(view);
        } else {
            View view = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_media_link, parent, false);
            return new LinkViewHolder(view);
        }
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        ChatMessageModel message = items.get(position);
        holder.bind(message);
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    public abstract static class ViewHolder extends RecyclerView.ViewHolder {
        public ViewHolder(@NonNull View itemView) {
            super(itemView);
        }
        public abstract void bind(ChatMessageModel message);
    }

    class PhotoViewHolder extends ViewHolder {
        final ImageView imageView;

        PhotoViewHolder(@NonNull View itemView) {
            super(itemView);
            imageView = itemView.findViewById(R.id.media_photo_image);
        }

        @Override
        public void bind(ChatMessageModel message) {
            if (message.getThumbPath() != null) {
                ChatImageUrlResolver.resolve(message.getThumbPath(), new ChatImageUrlResolver.Callback() {
                    @Override
                    public void onUrl(String url) {
                        Glide.with(itemView.getContext())
                                .load(url)
                                .apply(new RequestOptions()
                                        .override(200, 200)
                                        .centerCrop()
                                        .diskCacheStrategy(DiskCacheStrategy.AUTOMATIC))
                                .into(imageView);
                    }

                    @Override
                    public void onError(Exception error) {
                        // Handle error
                    }
                });
            }
            itemView.setOnClickListener(v -> {
                if (onItemClick != null) {
                    onItemClick.accept(getMessage());
                }
            });
        }

        private ChatMessageModel getMessage() {
            return items.get(getAdapterPosition());
        }
    }

    class VoiceViewHolder extends ViewHolder {
        final TextView senderText;
        final TextView durationText;
        final TextView timeText;

        VoiceViewHolder(@NonNull View itemView) {
            super(itemView);
            senderText = itemView.findViewById(R.id.media_voice_sender);
            durationText = itemView.findViewById(R.id.media_voice_duration);
            timeText = itemView.findViewById(R.id.media_voice_time);
        }

        @Override
        public void bind(ChatMessageModel message) {
            senderText.setText(message.getSenderId() != null ? message.getSenderId() : "Unknown");
            long duration = message.getDurationMs();
            if (duration > 0) {
                int minutes = (int) (duration / 60000);
                int seconds = (int) ((duration % 60000) / 1000);
                durationText.setText(String.format("%d:%02d", minutes, seconds));
            } else {
                durationText.setText("--:--");
            }
            timeText.setText(message.getTimestamp() != null
                    ? TimeFormatUtils.formatTime(message.getTimestamp()) : "");
            itemView.setOnClickListener(v -> {
                if (onItemClick != null) {
                    onItemClick.accept(getMessage());
                }
            });
        }

        private ChatMessageModel getMessage() {
            return items.get(getAdapterPosition());
        }
    }

    class LinkViewHolder extends ViewHolder {
        final TextView titleText;
        final TextView descriptionText;
        final ImageView thumbnailImage;
        final TextView urlText;
        final TextView timeText;

        LinkViewHolder(@NonNull View itemView) {
            super(itemView);
            titleText = itemView.findViewById(R.id.media_link_title);
            descriptionText = itemView.findViewById(R.id.media_link_description);
            thumbnailImage = itemView.findViewById(R.id.media_link_thumbnail);
            urlText = itemView.findViewById(R.id.media_link_url);
            timeText = itemView.findViewById(R.id.media_link_time);
        }

        @Override
        public void bind(ChatMessageModel message) {
            if (message.getLinkPreview() != null) {
                LinkPreviewFetcher.LinkPreview preview = message.getLinkPreview();
                titleText.setText(preview.getTitle() != null ? preview.getTitle() : "");
                descriptionText.setText(preview.getSiteName() != null ? preview.getSiteName() : "");
                urlText.setText(preview.getUrl() != null ? preview.getUrl() : "");
                
                if (preview.getImageUrl() != null) {
                    Glide.with(itemView.getContext())
                            .load(preview.getImageUrl())
                            .apply(new com.bumptech.glide.request.RequestOptions()
                                    .override(120, 120)
                                    .centerCrop()
                                    .diskCacheStrategy(DiskCacheStrategy.AUTOMATIC))
                            .into(thumbnailImage);
                    thumbnailImage.setVisibility(View.VISIBLE);
                } else {
                    thumbnailImage.setVisibility(View.GONE);
                }
            } else {
                titleText.setText("");
                descriptionText.setText("");
                urlText.setText("");
                thumbnailImage.setVisibility(View.GONE);
            }
            timeText.setText(message.getTimestamp() != null
                    ? TimeFormatUtils.formatTime(message.getTimestamp()) : "");
            itemView.setOnClickListener(v -> {
                if (onItemClick != null) {
                    onItemClick.accept(getMessage());
                }
            });
        }

        private ChatMessageModel getMessage() {
            return items.get(getAdapterPosition());
        }
    }
}