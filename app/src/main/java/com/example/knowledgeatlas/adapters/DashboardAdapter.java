package com.example.knowledgeatlas.adapters;

import android.animation.ValueAnimator;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.knowledgeatlas.R;
import com.example.knowledgeatlas.models.Topic;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.progressindicator.CircularProgressIndicator;

import java.util.List;

public class DashboardAdapter extends RecyclerView.Adapter<DashboardAdapter.ViewHolder> {

    public interface OnTopicActionListener {
        void onTopicClick(Topic topic);
        void onProgressIncrement(Topic topic, int position);
        void onMarkComplete(Topic topic, int position);
    }

    private final List<Topic> topics;
    private final OnTopicActionListener listener;

    public DashboardAdapter(@NonNull List<Topic> topics, @NonNull OnTopicActionListener listener) {
        this.topics = topics;
        this.listener = listener;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_dashboard_card, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Topic topic = topics.get(position);
        int progress = topic.isCompleted ? 100 : Math.max(0, Math.min(100, topic.progress));
        boolean completed = topic.isCompleted || progress >= 100;

        holder.title.setText(topic.title);
        holder.desc.setText(topic.description != null && !topic.description.trim().isEmpty()
                ? topic.description
                : "Tap card to open details and notes.");
        holder.progress.setProgressCompat(progress, ValueAnimator.areAnimatorsEnabled());
        holder.percent.setText(completed ? "✓" : progress + "%");
        holder.statusChip.setText(completed ? "Completed" : (progress > 0 ? "In Progress" : "Not Started"));

        holder.incrementBtn.setEnabled(!completed);
        holder.completeBtn.setEnabled(!completed);
        holder.completeBtn.setText(completed ? "Done" : "Complete");

        holder.itemView.setOnClickListener(v -> listener.onTopicClick(topic));
        holder.incrementBtn.setOnClickListener(v -> {
            int pos = holder.getBindingAdapterPosition();
            if (pos != RecyclerView.NO_POSITION) {
                listener.onProgressIncrement(topic, pos);
            }
        });
        holder.completeBtn.setOnClickListener(v -> {
            int pos = holder.getBindingAdapterPosition();
            if (pos != RecyclerView.NO_POSITION) {
                listener.onMarkComplete(topic, pos);
            }
        });
    }

    @Override
    public int getItemCount() {
        return topics.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        TextView title, desc, percent;
        Chip statusChip;
        CircularProgressIndicator progress;
        MaterialButton incrementBtn, completeBtn;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            title = itemView.findViewById(R.id.text_card_title);
            desc = itemView.findViewById(R.id.text_card_desc);
            percent = itemView.findViewById(R.id.text_card_percent);
            statusChip = itemView.findViewById(R.id.chip_card_status);
            progress = itemView.findViewById(R.id.progress_card);
            incrementBtn = itemView.findViewById(R.id.button_card_increment);
            completeBtn = itemView.findViewById(R.id.button_card_complete);
        }
    }
}
