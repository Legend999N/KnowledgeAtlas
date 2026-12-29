package com.example.knowledgeatlas.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.knowledgeatlas.R;
import com.example.knowledgeatlas.models.Topic;
import com.example.knowledgeatlas.utils.MotionUtils;
import com.google.android.material.color.MaterialColors;

import java.util.List;

public class TopicAdapter extends RecyclerView.Adapter<TopicAdapter.TopicViewHolder> {

    private List<Topic> topics;
    private OnTopicClickListener listener;

    public interface OnTopicClickListener {
        void onTopicClick(Topic topic);
    }

    public TopicAdapter(List<Topic> topics, OnTopicClickListener listener) {
        this.topics = topics;
        this.listener = listener;
    }

    public void updateTopics(List<Topic> newTopics) {
        this.topics = newTopics;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public TopicViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_topic, parent, false);
        return new TopicViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull TopicViewHolder holder, int position) {
        Topic topic = topics.get(position);
        holder.textTitle.setText(topic.title);
        if (topic.description == null || topic.description.trim().isEmpty()) {
            holder.textDesc.setVisibility(View.GONE);
        } else {
            holder.textDesc.setVisibility(View.VISIBLE);
            holder.textDesc.setText(topic.description);
        }

        if (holder.textBadge != null) {
            boolean done = topic.isCompleted || topic.progress >= 100;
            String badge = "";
            if (done) {
                badge = topic.isFavorite ? "★ Done" : "✓ Done";
                holder.textBadge.setTextColor(MaterialColors.getColor(
                        holder.textBadge, com.google.android.material.R.attr.colorSecondary));
            } else if (topic.progress > 0) {
                badge = (topic.isFavorite ? "★ " : "") + topic.progress + "%";
                holder.textBadge.setTextColor(MaterialColors.getColor(
                        holder.textBadge, androidx.appcompat.R.attr.colorPrimary));
            } else if (topic.isFavorite) {
                badge = "★";
                holder.textBadge.setTextColor(MaterialColors.getColor(
                        holder.textBadge, androidx.appcompat.R.attr.colorPrimary));
            }
            if (badge.isEmpty()) {
                holder.textBadge.setVisibility(View.GONE);
            } else {
                holder.textBadge.setText(badge);
                holder.textBadge.setVisibility(View.VISIBLE);
            }
        }

        holder.itemView.setOnClickListener(v -> {
            if (listener != null) {
                listener.onTopicClick(topic);
            }
        });
        MotionUtils.attachPressFeedback(holder.itemView);
    }

    @Override
    public int getItemCount() {
        return topics.size();
    }

    static class TopicViewHolder extends RecyclerView.ViewHolder {
        TextView textTitle, textDesc, textBadge;

        public TopicViewHolder(@NonNull View itemView) {
            super(itemView);
            textTitle = itemView.findViewById(R.id.text_topic_title);
            textDesc = itemView.findViewById(R.id.text_topic_desc);
            textBadge = itemView.findViewById(R.id.text_topic_badge);
        }
    }
}