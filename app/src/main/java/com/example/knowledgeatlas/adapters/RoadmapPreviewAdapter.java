package com.example.knowledgeatlas.adapters;

import android.graphics.Typeface;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.knowledgeatlas.R;
import com.example.knowledgeatlas.models.RoadmapNode;
import com.example.knowledgeatlas.models.Topic;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;

import java.util.ArrayList;
import java.util.List;

public class RoadmapPreviewAdapter extends RecyclerView.Adapter<RoadmapPreviewAdapter.NodeViewHolder> {

    public interface OnNodeInteractionListener {
        void onToggleExpand(@NonNull RoadmapNode node);
        void onToggleSelect(@NonNull RoadmapNode node, boolean selected);
        void onEditNode(@NonNull RoadmapNode node);
    }

    private static final int MAX_INDENT_DEPTH = 5;

    private final List<RoadmapNode> visibleNodes = new ArrayList<>();
    private final OnNodeInteractionListener listener;

    public RoadmapPreviewAdapter(@NonNull OnNodeInteractionListener listener) {
        this.listener = listener;
    }

    public void submitVisibleNodes(@NonNull List<RoadmapNode> nodes) {
        visibleNodes.clear();
        visibleNodes.addAll(nodes);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public NodeViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_roadmap_preview_node, parent, false);
        return new NodeViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull NodeViewHolder holder, int position) {
        RoadmapNode node = visibleNodes.get(position);
        float density = holder.itemView.getResources().getDisplayMetrics().density;
        int indentPx = Math.round(Math.min(node.depth, MAX_INDENT_DEPTH) * 18f * density);
        holder.itemView.setPadding(
                indentPx,
                holder.itemView.getPaddingTop(),
                holder.itemView.getPaddingRight(),
                holder.itemView.getPaddingBottom()
        );

        boolean hasChildren = !node.children.isEmpty();
        holder.expandBtn.setVisibility(hasChildren ? View.VISIBLE : View.INVISIBLE);
        holder.expandBtn.setText(node.expanded ? "▼" : "▶");
        holder.expandBtn.setContentDescription(node.expanded ? "Collapse branch" : "Expand branch");
        holder.expandBtn.setOnClickListener(hasChildren ? v -> listener.onToggleExpand(node) : null);

        holder.checkBox.setOnCheckedChangeListener(null);
        holder.checkBox.setChecked(node.selected);
        holder.checkBox.setOnCheckedChangeListener((buttonView, isChecked) ->
                listener.onToggleSelect(node, isChecked));

        holder.title.setText(node.title);
        holder.title.setTypeface(null, node.depth == 0 ? Typeface.BOLD : Typeface.NORMAL);
        holder.title.setAlpha(node.selected ? 1f : 0.55f);

        String priorityLabel = formatPriority(node.priority);
        if (priorityLabel != null) {
            holder.priority.setText(priorityLabel);
            holder.priority.setVisibility(View.VISIBLE);
        } else {
            holder.priority.setVisibility(View.GONE);
        }

        holder.duplicate.setVisibility(node.isDuplicate ? View.VISIBLE : View.GONE);
        holder.editBtn.setOnClickListener(v -> listener.onEditNode(node));
    }

    @Override
    public int getItemCount() {
        return visibleNodes.size();
    }

    private static String formatPriority(String priority) {
        if (Topic.PRIORITY_RECOMMENDED.equals(priority)) return "★ Recommended";
        if (Topic.PRIORITY_ALTERNATIVE.equals(priority)) return "◆ Alternative";
        if (Topic.PRIORITY_OPTIONAL.equals(priority)) return "○ Optional";
        return null;
    }

    static final class NodeViewHolder extends RecyclerView.ViewHolder {
        final TextView expandBtn;
        final MaterialCheckBox checkBox;
        final TextView title;
        final TextView priority;
        final TextView duplicate;
        final MaterialButton editBtn;

        NodeViewHolder(@NonNull View itemView) {
            super(itemView);
            expandBtn = itemView.findViewById(R.id.button_node_expand);
            checkBox = itemView.findViewById(R.id.checkbox_node_select);
            title = itemView.findViewById(R.id.text_node_title);
            priority = itemView.findViewById(R.id.text_node_priority);
            duplicate = itemView.findViewById(R.id.text_node_duplicate);
            editBtn = itemView.findViewById(R.id.button_node_edit);
        }
    }
}
