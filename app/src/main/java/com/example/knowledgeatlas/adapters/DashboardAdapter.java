package com.example.knowledgeatlas.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.knowledgeatlas.R;
import com.example.knowledgeatlas.models.Topic;
import com.google.android.material.progressindicator.CircularProgressIndicator;

import java.util.List;

public class DashboardAdapter extends RecyclerView.Adapter<DashboardAdapter.ViewHolder> {

    private List<Topic> topics;

    public interface OnTopicClickListener {
        void onTopicClick(Topic topic);
    }

    private OnTopicClickListener listener;

    public DashboardAdapter(List<Topic> topics, OnTopicClickListener listener) {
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
        holder.title.setText(topic.title);
        holder.desc.setText(topic.description);
        holder.progress.setProgress(topic.progress);
        holder.percent.setText(topic.progress + "%");

        holder.itemView.setOnClickListener(v -> {
            if (listener != null) listener.onTopicClick(topic);
        });
    }

    @Override
    public int getItemCount() {
        return topics.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        TextView title, desc, percent;
        CircularProgressIndicator progress;

        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            title = itemView.findViewById(R.id.text_card_title);
            desc = itemView.findViewById(R.id.text_card_desc);
            percent = itemView.findViewById(R.id.text_card_percent);
            progress = itemView.findViewById(R.id.progress_card);
        }
    }
}