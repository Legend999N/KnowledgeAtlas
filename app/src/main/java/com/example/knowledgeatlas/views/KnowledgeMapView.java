package com.example.knowledgeatlas.views;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.SystemClock;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.view.GestureDetector;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;

import com.example.knowledgeatlas.models.Topic;
import com.google.android.material.color.MaterialColors;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class KnowledgeMapView extends View {

    public static final int LAYOUT_RADIAL = 0;
    public static final int LAYOUT_VERTICAL_SPINE = 1;

    private static final float NODE_RADIUS_ROOT = 112f;
    private static final float NODE_RADIUS_CHILD = 66f;
    private static final float NODE_RADIUS_GRANDCHILD = 48f;
    private static final float RING_OFFSET = 10f;
    private static final float RING_STROKE = 7f;
    private static final float BADGE_RADIUS = 22f;

    private static final float SPRING_K = 0.032f;
    private static final float DAMPING = 0.72f;
    private static final float REPULSION_DIST = 360f;
    private static final float REPULSION_K = 0.095f;
    private static final float CENTER_PULL_K = 0.0009f;
    private static final float TARGET_DIST = 440f;
    private static final float SETTLE_EPSILON = 0.12f;

    private static final float SPINE_GAP_X = 330f;
    private static final float SPINE_SUB_STEP_Y = 210f;
    private static final float SPINE_GROUP_GAP_Y = 140f;
    private static final float SPINE_GRANDCHILD_GAP_X = 270f;
    private static final float SPINE_MIN_FIT_SCALE = 0.52f;

    private static final float MIN_SCALE = 0.25f;
    private static final float MAX_SCALE = 3.0f;
    private static final float FOCUS_NODE_SCALE = 1.35f;
    private static final long CAMERA_ANIM_MS = 260L;
    private static final long RIPPLE_ANIM_MS = 220L;

    private static final Comparator<Node> NODE_ORDER = (a, b) -> {
        int cmp = Integer.compare(a.topic.orderIndex, b.topic.orderIndex);
        return cmp != 0 ? cmp : Integer.compare(a.topic.id, b.topic.id);
    };

    private Paint nodePaint;
    private Paint haloPaint;
    private Paint ringTrackPaint;
    private Paint ringProgressPaint;
    private Paint checkPaint;
    private Paint innerPercentPaint;
    private Paint linePaint;
    private Paint spineLinePaint;
    private Paint labelBgPaint;
    private Paint labelBorderPaint;
    private TextPaint labelTextPaint;
    private Paint ripplePaint;
    private Paint badgeBgPaint;
    private Paint badgeBorderPaint;
    private Paint badgeTextPaint;
    private Paint priorityFillPaint;
    private Paint priorityGlyphPaint;
    private final Path checkPath = new Path();
    private final Path elbowPath = new Path();
    private final Path starPath = new Path();
    private final RectF arcBounds = new RectF();
    private final RectF labelBgBounds = new RectF();

    private int primaryColor;
    private int onPrimaryColor;
    private int secondaryColor;
    private int onSecondaryColor;
    private int surfaceColor;
    private int outlineColor;

    private final List<Node> allNodes = new ArrayList<>();
    private final List<Node> visibleNodes = new ArrayList<>();
    private final List<Node> rootNodes = new ArrayList<>();
    private final Map<Integer, Node> nodeMap = new HashMap<>();
    private final Set<Integer> collapsedIds = new HashSet<>();

    private int layoutMode = LAYOUT_RADIAL;
    private boolean showPriorityBadges = true;
    private boolean wrapLabelsEnabled = true;
    private float offsetX = 0f;
    private float offsetY = 0f;
    private float scaleFactor = 1.0f;

    private ScaleGestureDetector scaleGestureDetector;
    private GestureDetector gestureDetector;
    private final DecelerateInterpolator easeOut = new DecelerateInterpolator();

    private float lastTouchX;
    private float lastTouchY;
    private boolean isMapDragging = false;
    private Node draggedNode = null;
    private Node pressedNode = null;
    private Node rippleNode = null;
    private long rippleStartMs = 0L;

    private boolean cameraAnimating = false;
    private long cameraAnimStartMs = 0L;
    private float camStartOffsetX, camStartOffsetY, camStartScale;
    private float camTargetOffsetX, camTargetOffsetY, camTargetScale;

    private boolean hasInitialLayout = false;
    private boolean needsSettling = false;
    private long lastFrameMs = 0L;

    private OnNodeClickListener onNodeClickListener;
    private OnNodeLongClickListener onNodeLongClickListener;
    private OnCollapseChangeListener onCollapseChangeListener;

    public KnowledgeMapView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        primaryColor = MaterialColors.getColor(this, androidx.appcompat.R.attr.colorPrimary, Color.parseColor("#7C3AED"));
        onPrimaryColor = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnPrimary, Color.WHITE);
        secondaryColor = MaterialColors.getColor(this, com.google.android.material.R.attr.colorSecondary, Color.parseColor("#0E7490"));
        onSecondaryColor = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSecondary, Color.WHITE);
        surfaceColor = MaterialColors.getColor(this, com.google.android.material.R.attr.colorSurface, Color.WHITE);
        outlineColor = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOutline, Color.GRAY);
        int textColor = MaterialColors.getColor(this, android.R.attr.textColorPrimary, Color.DKGRAY);

        nodePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        nodePaint.setColor(primaryColor);
        nodePaint.setStyle(Paint.Style.FILL);

        haloPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        haloPaint.setColor(ColorUtils.setAlphaComponent(primaryColor, 34));
        haloPaint.setStyle(Paint.Style.FILL);

        ringTrackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        ringTrackPaint.setColor(ColorUtils.setAlphaComponent(outlineColor, 110));
        ringTrackPaint.setStyle(Paint.Style.STROKE);
        ringTrackPaint.setStrokeWidth(RING_STROKE);

        ringProgressPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        ringProgressPaint.setColor(secondaryColor);
        ringProgressPaint.setStyle(Paint.Style.STROKE);
        ringProgressPaint.setStrokeWidth(RING_STROKE);
        ringProgressPaint.setStrokeCap(Paint.Cap.ROUND);

        checkPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        checkPaint.setColor(onPrimaryColor);
        checkPaint.setStyle(Paint.Style.STROKE);
        checkPaint.setStrokeWidth(8f);
        checkPaint.setStrokeCap(Paint.Cap.ROUND);
        checkPaint.setStrokeJoin(Paint.Join.ROUND);

        innerPercentPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        innerPercentPaint.setColor(onPrimaryColor);
        innerPercentPaint.setTextAlign(Paint.Align.CENTER);
        innerPercentPaint.setFakeBoldText(true);

        linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        linePaint.setColor(ColorUtils.setAlphaComponent(secondaryColor, 155));
        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeWidth(4.5f);
        linePaint.setStrokeCap(Paint.Cap.ROUND);
        linePaint.setStrokeJoin(Paint.Join.ROUND);

        spineLinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        spineLinePaint.setColor(ColorUtils.setAlphaComponent(primaryColor, 190));
        spineLinePaint.setStyle(Paint.Style.STROKE);
        spineLinePaint.setStrokeWidth(9f);
        spineLinePaint.setStrokeCap(Paint.Cap.ROUND);

        labelBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        labelBgPaint.setColor(ColorUtils.setAlphaComponent(surfaceColor, 236));
        labelBgPaint.setStyle(Paint.Style.FILL);

        labelBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        labelBorderPaint.setColor(ColorUtils.setAlphaComponent(outlineColor, 125));
        labelBorderPaint.setStyle(Paint.Style.STROKE);
        labelBorderPaint.setStrokeWidth(2f);

        labelTextPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        labelTextPaint.setColor(textColor);
        labelTextPaint.setTextSize(32f);
        labelTextPaint.setTextAlign(Paint.Align.CENTER);
        labelTextPaint.setFakeBoldText(true);

        ripplePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        ripplePaint.setColor(secondaryColor);
        ripplePaint.setStyle(Paint.Style.STROKE);
        ripplePaint.setStrokeWidth(5f);

        badgeBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        badgeBgPaint.setColor(surfaceColor);
        badgeBgPaint.setStyle(Paint.Style.FILL);

        badgeBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        badgeBorderPaint.setColor(primaryColor);
        badgeBorderPaint.setStyle(Paint.Style.STROKE);
        badgeBorderPaint.setStrokeWidth(3f);

        badgeTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        badgeTextPaint.setColor(primaryColor);
        badgeTextPaint.setTextSize(22f);
        badgeTextPaint.setTextAlign(Paint.Align.CENTER);
        badgeTextPaint.setFakeBoldText(true);

        priorityFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        priorityFillPaint.setStyle(Paint.Style.FILL);

        priorityGlyphPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        priorityGlyphPaint.setStyle(Paint.Style.FILL);

        scaleGestureDetector = new ScaleGestureDetector(getContext(), new ScaleListener());
        gestureDetector = new GestureDetector(getContext(), new MapGestureListener());
        gestureDetector.setIsLongpressEnabled(true);
    }

    public void setTopics(@NonNull List<Topic> topics) {
        setTopics(topics, null);
    }

    public void setTopics(@NonNull List<Topic> topics, @Nullable Set<Integer> restoredCollapsedIds) {
        Map<Integer, Node> previousPositions = new HashMap<>(nodeMap);

        allNodes.clear();
        rootNodes.clear();
        nodeMap.clear();

        if (restoredCollapsedIds != null) {
            collapsedIds.clear();
            collapsedIds.addAll(restoredCollapsedIds);
        }

        for (Topic topic : topics) {
            Node node = new Node(topic);
            Node prev = previousPositions.get(topic.id);
            if (prev != null) {
                node.x = prev.x;
                node.y = prev.y;
                node.hasPosition = prev.hasPosition;
            }
            allNodes.add(node);
            nodeMap.put(topic.id, node);
        }

        for (Node node : allNodes) {
            if (node.topic.parentTopicId != null) {
                Node parent = nodeMap.get(node.topic.parentTopicId);
                if (parent != null && parent != node) {
                    node.parent = parent;
                    parent.children.add(node);
                }
            }
            if (node.parent == null) {
                rootNodes.add(node);
            }
        }

        Collections.sort(rootNodes, NODE_ORDER);
        for (Node node : allNodes) {
            Collections.sort(node.children, NODE_ORDER);
            float maxLabelWidth = node.parent == null ? 320f : 260f;
            String title = node.topic.title != null ? node.topic.title : "";
            applyWrappedLabel(node, title, maxLabelWidth);
        }

        // Remove stale collapsed IDs that no longer exist
        collapsedIds.retainAll(nodeMap.keySet());
        computeSubtreeCounts();
        rebuildVisibleNodes();

        if (getWidth() > 0 && getHeight() > 0) {
            applyLayout(false);
        }
        wakeSimulation();
    }

    private void computeSubtreeCounts() {
        Set<Integer> active = new HashSet<>();
        for (Node root : rootNodes) {
            computeCountRecursive(root, active, 0);
        }
    }

    private int computeCountRecursive(@NonNull Node node, @NonNull Set<Integer> active, int depth) {
        if (!active.add(node.topic.id)) {
            return 0;
        }
        node.depth = depth;
        int total = 0;
        for (Node child : node.children) {
            total += 1 + computeCountRecursive(child, active, depth + 1);
        }
        node.totalDescendants = total;
        active.remove(node.topic.id);
        return total;
    }

    private void rebuildVisibleNodes() {
        visibleNodes.clear();
        Set<Integer> visited = new HashSet<>();
        for (Node root : rootNodes) {
            collectVisible(root, visited);
        }
    }

    private void collectVisible(@NonNull Node node, @NonNull Set<Integer> visited) {
        if (!visited.add(node.topic.id)) {
            return;
        }
        visibleNodes.add(node);
        if (!collapsedIds.contains(node.topic.id)) {
            for (Node child : node.children) {
                collectVisible(child, visited);
            }
        }
    }

    public void setLayoutMode(int mode) {
        if (this.layoutMode == mode) {
            return;
        }
        this.layoutMode = mode;
        hasInitialLayout = false;
        if (getWidth() > 0 && getHeight() > 0) {
            applyLayout(true);
        }
        wakeSimulation();
    }

    public void setShowPriorityBadges(boolean show) {
        if (this.showPriorityBadges != show) {
            this.showPriorityBadges = show;
            invalidate();
        }
    }

    public void setWrapLabelsEnabled(boolean wrap) {
        if (this.wrapLabelsEnabled != wrap) {
            this.wrapLabelsEnabled = wrap;
            for (Node node : allNodes) {
                float maxLabelWidth = node.parent == null ? 320f : 260f;
                applyWrappedLabel(node, node.topic.title != null ? node.topic.title : "", maxLabelWidth);
            }
            invalidate();
        }
    }

    private void applyWrappedLabel(@NonNull Node node, @NonNull String rawTitle, float maxWidth) {
        String clean = rawTitle.trim();
        if (clean.isEmpty()) {
            node.labelLine1 = "";
            node.labelLine2 = "";
            node.labelHalfWidth = 0f;
            return;
        }
        if (!wrapLabelsEnabled || labelTextPaint.measureText(clean) <= maxWidth) {
            node.labelLine1 = TextUtils.ellipsize(clean, labelTextPaint, maxWidth, TextUtils.TruncateAt.END).toString();
            node.labelLine2 = "";
            node.labelHalfWidth = labelTextPaint.measureText(node.labelLine1) / 2f;
            return;
        }
        String[] words = clean.split("\\s+");
        StringBuilder line1 = new StringBuilder();
        int idx = 0;
        while (idx < words.length) {
            String candidate = line1.length() == 0 ? words[idx] : line1 + " " + words[idx];
            if (line1.length() == 0 || labelTextPaint.measureText(candidate) <= maxWidth) {
                line1.setLength(0);
                line1.append(candidate);
                idx++;
            } else {
                break;
            }
        }
        if (idx >= words.length) {
            node.labelLine1 = TextUtils.ellipsize(line1.toString(), labelTextPaint, maxWidth, TextUtils.TruncateAt.END).toString();
            node.labelLine2 = "";
        } else {
            StringBuilder line2 = new StringBuilder();
            for (int i = idx; i < words.length; i++) {
                if (line2.length() > 0) line2.append(' ');
                line2.append(words[i]);
            }
            node.labelLine1 = TextUtils.ellipsize(line1.toString(), labelTextPaint, maxWidth, TextUtils.TruncateAt.END).toString();
            node.labelLine2 = TextUtils.ellipsize(line2.toString(), labelTextPaint, maxWidth, TextUtils.TruncateAt.END).toString();
        }
        float w1 = labelTextPaint.measureText(node.labelLine1);
        float w2 = node.labelLine2.isEmpty() ? 0f : labelTextPaint.measureText(node.labelLine2);
        node.labelHalfWidth = Math.max(w1, w2) / 2f;
    }

    public void resetSessionLayout() {
        hasInitialLayout = false;
        nodeMap.clear();
        allNodes.clear();
        visibleNodes.clear();
        rootNodes.clear();
        offsetX = 0f;
        offsetY = 0f;
        scaleFactor = 1.0f;
        pendingCamera = null;
        invalidate();
    }

    @Nullable
    private CameraTarget pendingCamera = null;

    public void setPendingCamera(float offsetX, float offsetY, float scale) {
        this.pendingCamera = new CameraTarget(offsetX, offsetY, Math.max(MIN_SCALE, Math.min(MAX_SCALE, scale)));
    }

    public float getCameraOffsetX() {
        return offsetX;
    }

    public float getCameraOffsetY() {
        return offsetY;
    }

    public float getCameraScale() {
        return scaleFactor;
    }

    public int getLayoutMode() {
        return layoutMode;
    }

    public Set<Integer> getCollapsedTopicIds() {
        return new HashSet<>(collapsedIds);
    }

    public boolean hasCollapsibleBranches() {
        for (Node node : allNodes) {
            if (!node.children.isEmpty()) {
                return true;
            }
        }
        return false;
    }

    public boolean hasCollapsedBranches() {
        for (Node node : allNodes) {
            if (!node.children.isEmpty() && collapsedIds.contains(node.topic.id)) {
                return true;
            }
        }
        return false;
    }

    public void expandAll() {
        collapsedIds.clear();
        rebuildVisibleNodes();
        if (onCollapseChangeListener != null) {
            onCollapseChangeListener.onCollapseChanged(getCollapsedTopicIds());
        }
        applyLayout(true);
        wakeSimulation();
    }

    public void collapseSubBranches() {
        collapsedIds.clear();
        for (Node node : allNodes) {
            if (node.depth >= 1 && !node.children.isEmpty()) {
                collapsedIds.add(node.topic.id);
            }
        }
        // If no depth>=1 branch had children, collapse roots instead
        if (collapsedIds.isEmpty()) {
            for (Node root : rootNodes) {
                if (!root.children.isEmpty()) {
                    collapsedIds.add(root.topic.id);
                }
            }
        }
        rebuildVisibleNodes();
        if (onCollapseChangeListener != null) {
            onCollapseChangeListener.onCollapseChanged(getCollapsedTopicIds());
        }
        applyLayout(true);
        wakeSimulation();
    }

    private void toggleBranch(@NonNull Node node) {
        if (node.children.isEmpty()) {
            return;
        }
        if (!collapsedIds.remove(node.topic.id)) {
            collapsedIds.add(node.topic.id);
        }
        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        rebuildVisibleNodes();
        if (onCollapseChangeListener != null) {
            onCollapseChangeListener.onCollapseChanged(getCollapsedTopicIds());
        }
        if (layoutMode == LAYOUT_VERTICAL_SPINE) {
            layoutVerticalSpine();
            needsSettling = false;
            invalidate();
        } else {
            layoutMissingRadialNodes();
            wakeSimulation();
        }
    }

    private void applyLayout(boolean animateFit) {
        if (visibleNodes.isEmpty() || getWidth() == 0 || getHeight() == 0) {
            return;
        }
        if (layoutMode == LAYOUT_VERTICAL_SPINE) {
            layoutVerticalSpine();
            needsSettling = false;
            if (!hasInitialLayout) {
                applyPendingOrFit();
                hasInitialLayout = true;
            } else if (animateFit) {
                recenterView();
            }
        } else {
            if (!hasInitialLayout) {
                layoutAllRadial(getWidth() / 2f, getHeight() / 2f);
                applyPendingOrFit();
                hasInitialLayout = true;
            } else {
                layoutMissingRadialNodes();
                if (animateFit) {
                    recenterView();
                }
            }
        }
        invalidate();
    }

    private void applyPendingOrFit() {
        if (pendingCamera != null) {
            offsetX = pendingCamera.offsetX;
            offsetY = pendingCamera.offsetY;
            scaleFactor = pendingCamera.scale;
            pendingCamera = null;
            clampOffsets();
        } else {
            fitToViewportImmediate();
        }
    }

    private void layoutMissingRadialNodes() {
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        positionRootsRadial(cx, cy);
        for (Node node : visibleNodes) {
            if (node.parent != null && !node.hasPosition) {
                int idx = node.parent.children.indexOf(node);
                int count = Math.max(1, node.parent.children.size());
                double angle = 2 * Math.PI * idx / count;
                float dist = node.parent.parent == null ? TARGET_DIST * 0.85f : TARGET_DIST * 0.55f;
                node.x = node.parent.x + (float) Math.cos(angle) * dist;
                node.y = node.parent.y + (float) Math.sin(angle) * dist;
                node.hasPosition = true;
            }
        }
    }

    private void layoutAllRadial(float cx, float cy) {
        int rootCount = rootNodes.size();
        float scale = radialDensityScale();
        float baseDist = TARGET_DIST * scale;
        if (rootCount == 1) {
            Node root = rootNodes.get(0);
            root.x = cx;
            root.y = cy;
            root.hasPosition = true;
            layoutChildrenRadial(root, cx, cy, baseDist);
        } else if (rootCount > 1) {
            float radius = Math.max(480f, Math.min(getWidth(), getHeight()) * 0.42f) * Math.max(1f, scale * 0.85f);
            for (int i = 0; i < rootCount; i++) {
                Node root = rootNodes.get(i);
                double angle = 2 * Math.PI * i / rootCount;
                root.x = cx + (float) Math.cos(angle) * radius;
                root.y = cy + (float) Math.sin(angle) * radius;
                root.hasPosition = true;
                layoutChildrenRadial(root, root.x, root.y, baseDist * 0.72f);
            }
        }
    }

    private float radialDensityScale() {
        int n = Math.max(1, visibleNodes.size());
        return Math.max(1f, Math.min(2.3f, (float) Math.sqrt(n / 8.0)));
    }

    private void positionRootsRadial(float cx, float cy) {
        int count = rootNodes.size();
        if (count == 1) {
            Node root = rootNodes.get(0);
            root.x = cx;
            root.y = cy;
            root.vx = 0f;
            root.vy = 0f;
            root.hasPosition = true;
        } else if (count > 1) {
            float radius = Math.min(getWidth(), getHeight()) * 0.34f;
            for (int i = 0; i < count; i++) {
                Node root = rootNodes.get(i);
                double angle = 2 * Math.PI * i / count;
                root.x = cx + (float) Math.cos(angle) * radius;
                root.y = cy + (float) Math.sin(angle) * radius;
                root.vx = 0f;
                root.vy = 0f;
                root.hasPosition = true;
            }
        }
    }

    private void layoutChildrenRadial(Node parent, float px, float py, float dist) {
        if (collapsedIds.contains(parent.topic.id)) {
            return;
        }
        int count = parent.children.size();
        for (int i = 0; i < count; i++) {
            Node child = parent.children.get(i);
            double angle = 2 * Math.PI * i / count;
            child.x = px + (float) Math.cos(angle) * dist;
            child.y = py + (float) Math.sin(angle) * dist;
            child.hasPosition = true;
            layoutChildrenRadial(child, child.x, child.y, dist * 0.62f);
        }
    }

    private void layoutVerticalSpine() {
        float cx = getWidth() / 2f;
        float cursorY = 170f;

        for (Node root : rootNodes) {
            root.x = cx;
            root.y = cursorY; // Root stays anchored at the TOP like roadmap.sh
            root.vx = 0f;
            root.vy = 0f;
            root.hasPosition = true;

            cursorY += NODE_RADIUS_ROOT * 2f + 90f;
            if (collapsedIds.contains(root.topic.id) || root.children.isEmpty()) {
                cursorY += SPINE_GROUP_GAP_Y * 0.6f;
                continue;
            }

            // Place top-level sections cleanly down alternating sides along the central spine
            float leftY = cursorY;
            float rightY = cursorY;
            for (int i = 0; i < root.children.size(); i++) {
                Node child = root.children.get(i);
                int side = (i % 2 == 0) ? -1 : 1;
                float startY = Math.max(side == -1 ? leftY : rightY, cursorY);
                float endY = layoutSpineBranch(child, cx + side * SPINE_GAP_X, startY, side);
                if (side == -1) {
                    leftY = endY + 42f;
                } else {
                    rightY = endY + 42f;
                }
            }
            cursorY = Math.max(leftY, rightY) + SPINE_GROUP_GAP_Y;
        }
    }

    private float layoutSpineBranch(@NonNull Node node, float x, float startY, int side) {
        node.x = x;
        node.vx = 0f;
        node.vy = 0f;
        node.hasPosition = true;

        if (collapsedIds.contains(node.topic.id) || node.children.isEmpty()) {
            node.y = startY;
            return startY + SPINE_SUB_STEP_Y;
        }

        float childY = startY;
        for (Node child : node.children) {
            childY = layoutSpineBranch(child, x + side * SPINE_GRANDCHILD_GAP_X, childY, side);
        }
        float center = (startY + (childY - SPINE_SUB_STEP_Y)) / 2f;
        node.y = center;
        return childY;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w > 0 && h > 0) {
            applyLayout(false);
            wakeSimulation();
        }
    }

    public void recenterView() {
        CameraTarget target = computeFitCamera();
        animateCamera(target.offsetX, target.offsetY, target.scale);
    }

    private void fitToViewportImmediate() {
        CameraTarget target = computeFitCamera();
        offsetX = target.offsetX;
        offsetY = target.offsetY;
        scaleFactor = target.scale;
        clampOffsets();
    }

    private CameraTarget computeFitCamera() {
        if (visibleNodes.isEmpty() || getWidth() == 0 || getHeight() == 0) {
            return new CameraTarget(0f, 0f, 1.0f);
        }
        float minX = Float.MAX_VALUE, maxX = -Float.MAX_VALUE;
        float minY = Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        for (Node node : visibleNodes) {
            float halfW = Math.max(getBaseRadius(node) + RING_OFFSET + 28f, node.labelHalfWidth + 24f);
            float padTop = getBaseRadius(node) + RING_OFFSET + 32f;
            float padBottom = getBaseRadius(node) + RING_OFFSET + 78f;
            minX = Math.min(minX, node.x - halfW);
            maxX = Math.max(maxX, node.x + halfW);
            minY = Math.min(minY, node.y - padTop);
            maxY = Math.max(maxY, node.y + padBottom);
        }

        float contentW = Math.max(1f, maxX - minX);
        float contentH = Math.max(1f, maxY - minY);
        float viewW = getWidth() * 0.88f;
        float viewH = getHeight() * 0.82f;
        if (layoutMode == LAYOUT_VERTICAL_SPINE) {
            // Keep roadmap layout readable horizontally and anchored at the top for natural scrolling
            float widthScale = viewW / contentW;
            float heightScale = viewH / contentH;
            float targetScale = Math.max(SPINE_MIN_FIT_SCALE, Math.min(1.02f, Math.max(widthScale * 0.96f, heightScale)));
            if (contentH * targetScale <= viewH) {
                targetScale = Math.max(SPINE_MIN_FIT_SCALE, Math.min(1.02f, Math.min(widthScale, heightScale)));
                float contentCenterX = (minX + maxX) / 2f;
                float contentCenterY = (minY + maxY) / 2f;
                return new CameraTarget(
                        getWidth() / 2f - contentCenterX * targetScale,
                        getHeight() / 2f - contentCenterY * targetScale,
                        targetScale
                );
            }
            float contentCenterX = (minX + maxX) / 2f;
            return new CameraTarget(
                    getWidth() / 2f - contentCenterX * targetScale,
                    56f - minY * targetScale,
                    targetScale
            );
        }
        float targetScale = Math.max(MIN_SCALE, Math.min(1.05f, Math.min(viewW / contentW, viewH / contentH)));
        float contentCenterX = (minX + maxX) / 2f;
        float contentCenterY = (minY + maxY) / 2f;
        float targetOffsetX = (getWidth() * 0.48f) - contentCenterX * targetScale;
        float targetOffsetY = getHeight() / 2f - contentCenterY * targetScale;
        return new CameraTarget(targetOffsetX, targetOffsetY, targetScale);
    }

    private static final class CameraTarget {
        final float offsetX;
        final float offsetY;
        final float scale;

        CameraTarget(float offsetX, float offsetY, float scale) {
            this.offsetX = offsetX;
            this.offsetY = offsetY;
            this.scale = scale;
        }
    }

    private void focusOnNode(@NonNull Node node) {
        float targetScale = FOCUS_NODE_SCALE;
        float targetOffsetX = getWidth() / 2f - node.x * targetScale;
        float targetOffsetY = getHeight() / 2f - node.y * targetScale;
        animateCamera(targetOffsetX, targetOffsetY, targetScale);
    }

    private void animateCamera(float targetX, float targetY, float targetScale) {
        if (!ValueAnimator.areAnimatorsEnabled()) {
            offsetX = targetX;
            offsetY = targetY;
            scaleFactor = targetScale;
            clampOffsets();
            cameraAnimating = false;
            invalidate();
            return;
        }
        camStartOffsetX = offsetX;
        camStartOffsetY = offsetY;
        camStartScale = scaleFactor;
        camTargetOffsetX = targetX;
        camTargetOffsetY = targetY;
        camTargetScale = targetScale;
        cameraAnimStartMs = SystemClock.uptimeMillis();
        cameraAnimating = true;
        postInvalidateOnAnimation();
    }

    private void triggerRipple(@NonNull Node node) {
        if (!ValueAnimator.areAnimatorsEnabled()) {
            return;
        }
        rippleNode = node;
        rippleStartMs = SystemClock.uptimeMillis();
        postInvalidateOnAnimation();
    }

    private void wakeSimulation() {
        if (layoutMode == LAYOUT_RADIAL) {
            needsSettling = true;
        }
        lastFrameMs = SystemClock.uptimeMillis();
        postInvalidateOnAnimation();
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);

        long now = SystemClock.uptimeMillis();
        float dt = lastFrameMs == 0L ? (1f / 60f) : (now - lastFrameMs) / 1000f;
        lastFrameMs = now;
        dt = Math.max(0.001f, Math.min(dt, 0.05f));

        boolean keepAnimating = false;

        if (cameraAnimating) {
            float rawT = (now - cameraAnimStartMs) / (float) CAMERA_ANIM_MS;
            if (rawT >= 1f) {
                offsetX = camTargetOffsetX;
                offsetY = camTargetOffsetY;
                scaleFactor = camTargetScale;
                cameraAnimating = false;
            } else {
                float eased = easeOut.getInterpolation(Math.max(0f, rawT));
                offsetX = camStartOffsetX + (camTargetOffsetX - camStartOffsetX) * eased;
                offsetY = camStartOffsetY + (camTargetOffsetY - camStartOffsetY) * eased;
                scaleFactor = camStartScale + (camTargetScale - camStartScale) * eased;
                keepAnimating = true;
            }
        }

        if (layoutMode == LAYOUT_RADIAL && (needsSettling || draggedNode != null)) {
            boolean moving = updatePhysics(dt * 60f);
            needsSettling = moving;
            if (moving || draggedNode != null) {
                keepAnimating = true;
            }
        }

        float rippleT = -1f;
        if (rippleNode != null) {
            rippleT = (now - rippleStartMs) / (float) RIPPLE_ANIM_MS;
            if (rippleT >= 1f) {
                rippleNode = null;
                rippleT = -1f;
            } else {
                keepAnimating = true;
            }
        }

        canvas.save();
        canvas.translate(offsetX, offsetY);
        canvas.scale(scaleFactor, scaleFactor);

        // Edges
        if (layoutMode == LAYOUT_VERTICAL_SPINE) {
            // Draw crisp central vertical spine down each root's section list with horizontal elbows
            for (Node root : rootNodes) {
                if (collapsedIds.contains(root.topic.id) || root.children.isEmpty()) {
                    continue;
                }
                float maxSectionY = root.y;
                for (Node sec : root.children) {
                    maxSectionY = Math.max(maxSectionY, sec.y);
                }
                canvas.drawLine(root.x, root.y, root.x, maxSectionY, spineLinePaint);
                for (Node sec : root.children) {
                    canvas.drawLine(root.x, sec.y, sec.x, sec.y, linePaint);
                }
            }
            for (int i = 0; i < visibleNodes.size(); i++) {
                Node node = visibleNodes.get(i);
                if (node.parent != null && node.parent.parent != null) {
                    elbowPath.reset();
                    elbowPath.moveTo(node.parent.x, node.parent.y);
                    float midX = (node.parent.x + node.x) / 2f;
                    elbowPath.cubicTo(midX, node.parent.y, midX, node.y, node.x, node.y);
                    canvas.drawPath(elbowPath, linePaint);
                }
            }
        } else {
            for (int i = 0; i < visibleNodes.size(); i++) {
                Node node = visibleNodes.get(i);
                if (node.parent != null) {
                    canvas.drawLine(node.parent.x, node.parent.y, node.x, node.y, linePaint);
                }
            }
        }

        // Nodes
        for (int i = 0; i < visibleNodes.size(); i++) {
            drawNode(canvas, visibleNodes.get(i), rippleT);
        }

        canvas.restore();

        if (keepAnimating) {
            postInvalidateOnAnimation();
        }
    }

    private void drawNode(@NonNull Canvas canvas, @NonNull Node node, float rippleT) {
        float baseRadius = getBaseRadius(node);
        float radius = (node == pressedNode) ? baseRadius * 0.94f : baseRadius;
        float ringRadius = radius + RING_OFFSET;
        int progress = Math.max(0, Math.min(100, node.topic.progress));
        boolean completed = node.topic.isCompleted || progress >= 100;

        // Soft GPU halo
        canvas.drawCircle(node.x, node.y, ringRadius + 8f, haloPaint);

        // Selection ripple
        if (node == rippleNode && rippleT >= 0f) {
            float eased = easeOut.getInterpolation(rippleT);
            ripplePaint.setAlpha((int) ((1f - eased) * 200));
            canvas.drawCircle(node.x, node.y, ringRadius + 6f + eased * 38f, ripplePaint);
        }

        // Progress track & arc
        arcBounds.set(node.x - ringRadius, node.y - ringRadius, node.x + ringRadius, node.y + ringRadius);
        canvas.drawOval(arcBounds, ringTrackPaint);
        if (progress > 0 || completed) {
            float sweep = completed ? 360f : (progress * 3.6f);
            canvas.drawArc(arcBounds, -90f, sweep, false, ringProgressPaint);
        }

        // Node fill
        canvas.drawCircle(node.x, node.y, radius, nodePaint);

        // Inside cue (shape + text so completion never relies on color alone)
        if (completed) {
            float s = radius * 0.34f;
            checkPath.reset();
            checkPath.moveTo(node.x - s, node.y + s * 0.05f);
            checkPath.lineTo(node.x - s * 0.25f, node.y + s * 0.78f);
            checkPath.lineTo(node.x + s * 1.05f, node.y - s * 0.65f);
            checkPaint.setStrokeWidth(node.parent == null ? 9f : 6.5f);
            canvas.drawPath(checkPath, checkPaint);
        } else if (progress > 0 && baseRadius >= NODE_RADIUS_CHILD) {
            innerPercentPaint.setTextSize(node.parent == null ? 36f : 26f);
            float baselineOffset = (innerPercentPaint.descent() + innerPercentPaint.ascent()) / 2f;
            canvas.drawText(progress + "%", node.x, node.y - baselineOffset, innerPercentPaint);
        } else if (progress > 0) {
            canvas.drawCircle(node.x, node.y, 10f, checkPaint);
        }

        // Top-left priority badge (shape + color, color-blind safe)
        if (showPriorityBadges) {
            drawPriorityBadge(canvas, node, ringRadius);
        }

        // Top-right collapse/expand badge for branches
        if (!node.children.isEmpty()) {
            boolean isCollapsed = collapsedIds.contains(node.topic.id);
            float bx = node.x + ringRadius * 0.72f;
            float by = node.y - ringRadius * 0.72f;
            float badgeR = isCollapsed ? BADGE_RADIUS + 4f : BADGE_RADIUS;
            canvas.drawCircle(bx, by, badgeR, badgeBgPaint);
            badgeBorderPaint.setColor(isCollapsed ? secondaryColor : primaryColor);
            canvas.drawCircle(bx, by, badgeR, badgeBorderPaint);
            badgeTextPaint.setColor(isCollapsed ? secondaryColor : primaryColor);
            String badgeLabel = isCollapsed ? "+" + node.totalDescendants : "−";
            badgeTextPaint.setTextSize(badgeLabel.length() >= 3 ? 17f : 22f);
            float offset = (badgeTextPaint.descent() + badgeTextPaint.ascent()) / 2f;
            canvas.drawText(badgeLabel, bx, by - offset, badgeTextPaint);
        }

        // Crisp 1- or 2-line wrapped label pill below node
        if (!node.labelLine1.isEmpty()) {
            float lineStep = labelTextPaint.descent() - labelTextPaint.ascent() + 3f;
            float labelY1 = node.y + ringRadius + 38f;
            float padH = 14f;
            float top = labelY1 + labelTextPaint.ascent() - 6f;
            float bottom = node.labelLine2.isEmpty()
                    ? labelY1 + labelTextPaint.descent() + 6f
                    : labelY1 + lineStep + labelTextPaint.descent() + 6f;
            labelBgBounds.set(
                    node.x - node.labelHalfWidth - padH,
                    top,
                    node.x + node.labelHalfWidth + padH,
                    bottom
            );
            canvas.drawRoundRect(labelBgBounds, 14f, 14f, labelBgPaint);
            canvas.drawRoundRect(labelBgBounds, 14f, 14f, labelBorderPaint);
            canvas.drawText(node.labelLine1, node.x, labelY1, labelTextPaint);
            if (!node.labelLine2.isEmpty()) {
                canvas.drawText(node.labelLine2, node.x, labelY1 + lineStep, labelTextPaint);
            }
        }
    }

    private void drawPriorityBadge(@NonNull Canvas canvas, @NonNull Node node, float ringRadius) {
        String p = node.topic.priority;
        if (p == null || p.isEmpty() || Topic.PRIORITY_NONE.equals(p)) {
            return;
        }
        float px = node.x - ringRadius * 0.72f;
        float py = node.y - ringRadius * 0.72f;
        float r = 18f;

        if (Topic.PRIORITY_RECOMMENDED.equals(p)) {
            canvas.drawCircle(px, py, r + 3.5f, badgeBgPaint); // Surface ring separates badge from primary node
            priorityFillPaint.setColor(primaryColor);
            canvas.drawCircle(px, py, r, priorityFillPaint);
            // Tiny 4-point star glyph
            starPath.reset();
            float s = 9.5f;
            float w = 3.2f;
            starPath.moveTo(px, py - s);
            starPath.lineTo(px + w, py - w);
            starPath.lineTo(px + s, py);
            starPath.lineTo(px + w, py + w);
            starPath.lineTo(px, py + s);
            starPath.lineTo(px - w, py + w);
            starPath.lineTo(px - s, py);
            starPath.lineTo(px - w, py - w);
            starPath.close();
            priorityGlyphPaint.setColor(onPrimaryColor);
            canvas.drawPath(starPath, priorityGlyphPaint);
        } else if (Topic.PRIORITY_ALTERNATIVE.equals(p)) {
            priorityFillPaint.setColor(secondaryColor);
            canvas.drawCircle(px, py, r, priorityFillPaint);
            // Tiny diamond glyph
            starPath.reset();
            float d = 8.5f;
            starPath.moveTo(px, py - d);
            starPath.lineTo(px + d, py);
            starPath.lineTo(px, py + d);
            starPath.lineTo(px - d, py);
            starPath.close();
            priorityGlyphPaint.setColor(onSecondaryColor);
            canvas.drawPath(starPath, priorityGlyphPaint);
        } else if (Topic.PRIORITY_OPTIONAL.equals(p)) {
            canvas.drawCircle(px, py, r, badgeBgPaint);
            badgeBorderPaint.setColor(outlineColor);
            canvas.drawCircle(px, py, r, badgeBorderPaint);
        }
    }

    private boolean updatePhysics(float step) {
        if (visibleNodes.isEmpty() || getWidth() == 0 || getHeight() == 0) {
            return false;
        }
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        int n = visibleNodes.size();

        float densityScale = radialDensityScale();
        float repulseDist = REPULSION_DIST * Math.max(1f, densityScale * 0.9f);
        float targetBase = TARGET_DIST * densityScale;
        float centerPull = CENTER_PULL_K / Math.max(1f, densityScale);

        for (int i = 0; i < n; i++) {
            Node nodeA = visibleNodes.get(i);
            if (nodeA.parent == null) {
                continue;
            }

            nodeA.vx += (cx - nodeA.x) * centerPull * step;
            nodeA.vy += (cy - nodeA.y) * centerPull * step;

            for (int j = 0; j < n; j++) {
                if (i == j) continue;
                Node nodeB = visibleNodes.get(j);
                float dx = nodeA.x - nodeB.x;
                float dy = nodeA.y - nodeB.y;
                float distSq = dx * dx + dy * dy;
                if (distSq < repulseDist * repulseDist) {
                    float dist = (float) Math.sqrt(distSq);
                    float force = (repulseDist - dist) * REPULSION_K * step;
                    if (dist < 0.001f) {
                        float angle = (float) ((i + j + 1) * 1.6180339);
                        nodeA.vx += (float) Math.cos(angle) * force;
                        nodeA.vy += (float) Math.sin(angle) * force;
                    } else {
                        nodeA.vx += (dx / dist) * force;
                        nodeA.vy += (dy / dist) * force;
                    }
                }
            }

            float dx = nodeA.parent.x - nodeA.x;
            float dy = nodeA.parent.y - nodeA.y;
            float dist = (float) Math.sqrt(dx * dx + dy * dy);
            if (dist > 0.001f) {
                float target = nodeA.parent.parent == null ? targetBase : targetBase * 0.68f;
                float force = (dist - target) * SPRING_K * step;
                nodeA.vx += (dx / dist) * force;
                nodeA.vy += (dy / dist) * force;
            }
        }

        positionRootsRadial(cx, cy);

        float damp = (float) Math.pow(DAMPING, step);
        float maxSpeed = 0f;
        for (int i = 0; i < n; i++) {
            Node node = visibleNodes.get(i);
            if (node.parent == null || node == draggedNode) {
                continue;
            }
            node.vx *= damp;
            node.vy *= damp;
            node.x += node.vx * step;
            node.y += node.vy * step;
            float speed = Math.abs(node.vx) + Math.abs(node.vy);
            if (speed > maxSpeed) {
                maxSpeed = speed;
            }
        }

        return maxSpeed > SETTLE_EPSILON;
    }

    @Override
    public boolean onTouchEvent(@NonNull MotionEvent event) {
        gestureDetector.onTouchEvent(event);
        scaleGestureDetector.onTouchEvent(event);

        float x = event.getX();
        float y = event.getY();

        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                cameraAnimating = false;
                lastTouchX = x;
                lastTouchY = y;
                Node badgeHit = findCollapseBadgeAtScreen(x, y);
                if (badgeHit != null) {
                    pressedNode = null;
                    draggedNode = null;
                    isMapDragging = false;
                    break;
                }
                pressedNode = findNodeAtScreen(x, y);
                draggedNode = (layoutMode == LAYOUT_RADIAL && pressedNode != null && pressedNode.parent != null)
                        ? pressedNode
                        : null;
                isMapDragging = (draggedNode == null);
                invalidate();
                break;

            case MotionEvent.ACTION_POINTER_DOWN:
                pressedNode = null;
                draggedNode = null;
                isMapDragging = false;
                break;

            case MotionEvent.ACTION_MOVE:
                if (scaleGestureDetector.isInProgress() || event.getPointerCount() > 1) {
                    lastTouchX = x;
                    lastTouchY = y;
                    break;
                }
                float dx = x - lastTouchX;
                float dy = y - lastTouchY;
                if (draggedNode != null) {
                    draggedNode.x += dx / scaleFactor;
                    draggedNode.y += dy / scaleFactor;
                    draggedNode.vx = 0f;
                    draggedNode.vy = 0f;
                    wakeSimulation();
                } else if (isMapDragging) {
                    offsetX += dx;
                    offsetY += dy;
                    clampOffsets();
                    invalidate();
                }
                lastTouchX = x;
                lastTouchY = y;
                break;

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (draggedNode != null) {
                    wakeSimulation();
                }
                pressedNode = null;
                draggedNode = null;
                isMapDragging = false;
                invalidate();
                break;
        }
        return true;
    }

    private class MapGestureListener extends GestureDetector.SimpleOnGestureListener {
        @Override
        public boolean onDown(@NonNull MotionEvent e) {
            return true;
        }

        @Override
        public boolean onSingleTapConfirmed(@NonNull MotionEvent e) {
            Node badgeTarget = findCollapseBadgeAtScreen(e.getX(), e.getY());
            if (badgeTarget != null) {
                toggleBranch(badgeTarget);
                performClick();
                return true;
            }
            Node target = findNodeAtScreen(e.getX(), e.getY());
            if (target != null) {
                triggerRipple(target);
                performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                performClick();
                if (onNodeClickListener != null) {
                    onNodeClickListener.onNodeClick(target.topic);
                }
                return true;
            }
            return false;
        }

        @Override
        public boolean onDoubleTap(@NonNull MotionEvent e) {
            if (findCollapseBadgeAtScreen(e.getX(), e.getY()) != null) {
                return true;
            }
            Node target = findNodeAtScreen(e.getX(), e.getY());
            if (target != null) {
                triggerRipple(target);
                focusOnNode(target);
            } else {
                recenterView();
            }
            return true;
        }

        @Override
        public void onLongPress(@NonNull MotionEvent e) {
            if (scaleGestureDetector.isInProgress()) {
                return;
            }
            Node target = findNodeAtScreen(e.getX(), e.getY());
            if (target != null) {
                draggedNode = null;
                pressedNode = null;
                isMapDragging = false;
                triggerRipple(target);
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                if (onNodeLongClickListener != null) {
                    onNodeLongClickListener.onNodeLongClick(target.topic);
                }
            }
        }
    }

    private class ScaleListener extends ScaleGestureDetector.SimpleOnScaleGestureListener {
        @Override
        public boolean onScale(@NonNull ScaleGestureDetector detector) {
            float prevScale = scaleFactor;
            float newScale = Math.max(MIN_SCALE, Math.min(scaleFactor * detector.getScaleFactor(), MAX_SCALE));
            float ratio = newScale / prevScale;
            float focusX = detector.getFocusX();
            float focusY = detector.getFocusY();
            offsetX = focusX - (focusX - offsetX) * ratio;
            offsetY = focusY - (focusY - offsetY) * ratio;
            scaleFactor = newScale;
            clampOffsets();
            invalidate();
            return true;
        }
    }

    private void clampOffsets() {
        if (getWidth() == 0 || getHeight() == 0) {
            return;
        }
        if (visibleNodes.isEmpty()) {
            offsetX = 0f;
            offsetY = 0f;
            return;
        }
        float minX = Float.MAX_VALUE, maxX = -Float.MAX_VALUE;
        float minY = Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        for (Node node : visibleNodes) {
            float pad = getBaseRadius(node);
            minX = Math.min(minX, node.x - pad);
            maxX = Math.max(maxX, node.x + pad);
            minY = Math.min(minY, node.y - pad);
            maxY = Math.max(maxY, node.y + pad);
        }
        float marginX = getWidth() * 0.45f;
        float marginY = getHeight() * 0.45f;
        float minOffsetX = marginX - maxX * scaleFactor;
        float maxOffsetX = getWidth() - marginX - minX * scaleFactor;
        float minOffsetY = marginY - maxY * scaleFactor;
        float maxOffsetY = getHeight() - marginY - minY * scaleFactor;

        if (minOffsetX > maxOffsetX) {
            offsetX = (minOffsetX + maxOffsetX) / 2f;
        } else {
            offsetX = Math.max(minOffsetX, Math.min(offsetX, maxOffsetX));
        }
        if (minOffsetY > maxOffsetY) {
            offsetY = (minOffsetY + maxOffsetY) / 2f;
        } else {
            offsetY = Math.max(minOffsetY, Math.min(offsetY, maxOffsetY));
        }
    }

    private float getBaseRadius(@NonNull Node node) {
        return node.parent == null
                ? NODE_RADIUS_ROOT
                : (node.children.isEmpty() ? NODE_RADIUS_GRANDCHILD : NODE_RADIUS_CHILD);
    }

    @Nullable
    private Node findCollapseBadgeAtScreen(float screenX, float screenY) {
        float worldX = (screenX - offsetX) / scaleFactor;
        float worldY = (screenY - offsetY) / scaleFactor;
        for (int i = visibleNodes.size() - 1; i >= 0; i--) {
            Node node = visibleNodes.get(i);
            if (node.children.isEmpty()) {
                continue;
            }
            float ringRadius = getBaseRadius(node) + RING_OFFSET;
            float bx = node.x + ringRadius * 0.72f;
            float by = node.y - ringRadius * 0.72f;
            float hitR = BADGE_RADIUS + 20f;
            float dx = worldX - bx;
            float dy = worldY - by;
            if (dx * dx + dy * dy <= hitR * hitR) {
                return node;
            }
        }
        return null;
    }

    @Nullable
    private Node findNodeAtScreen(float screenX, float screenY) {
        float worldX = (screenX - offsetX) / scaleFactor;
        float worldY = (screenY - offsetY) / scaleFactor;
        for (int i = visibleNodes.size() - 1; i >= 0; i--) {
            Node node = visibleNodes.get(i);
            float dx = worldX - node.x;
            float dy = worldY - node.y;
            float hitRadius = (getBaseRadius(node) + RING_OFFSET) * 1.3f;
            if (dx * dx + dy * dy <= hitRadius * hitRadius) {
                return node;
            }
        }
        return null;
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    public void setOnNodeClickListener(@Nullable OnNodeClickListener listener) {
        this.onNodeClickListener = listener;
    }

    public void setOnNodeLongClickListener(@Nullable OnNodeLongClickListener listener) {
        this.onNodeLongClickListener = listener;
    }

    public void setOnCollapseChangeListener(@Nullable OnCollapseChangeListener listener) {
        this.onCollapseChangeListener = listener;
    }

    public interface OnNodeClickListener {
        void onNodeClick(Topic topic);
    }

    public interface OnNodeLongClickListener {
        void onNodeLongClick(Topic topic);
    }

    public interface OnCollapseChangeListener {
        void onCollapseChanged(Set<Integer> collapsedIds);
    }

    public static class Node {
        public Topic topic;
        public float x, y, vx, vy;
        public int depth = 0;
        public int totalDescendants = 0;
        public boolean hasPosition = false;
        public String labelLine1 = "";
        public String labelLine2 = "";
        public float labelHalfWidth = 0f;
        public Node parent;
        public List<Node> children = new ArrayList<>();

        public Node(Topic topic) {
            this.topic = topic;
        }
    }
}
