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
import com.example.knowledgeatlas.utils.MapLayoutMath;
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
    public static final int LAYOUT_GLOBE_3D = 2;

    private static final float NODE_RADIUS_ROOT = 112f;
    private static final float NODE_RADIUS_CHILD = 66f;
    private static final float NODE_RADIUS_GRANDCHILD = 48f;
    private static final float RING_OFFSET = 10f;
    private static final float RING_STROKE = 7f;
    private static final float BADGE_RADIUS = 22f;

    private static final float SPRING_K = 0.048f;
    private static final float PARENT_TUG_FACTOR = 0.32f;
    private static final float HOME_SPRING_K = 0.018f;
    private static final float DAMPING = 0.78f;
    private static final float REPULSION_DIST = 250f;
    private static final float REPULSION_K = 0.06f;
    private static final float TARGET_DIST = 440f;
    private static final float SETTLE_EPSILON = 0.14f;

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
    private Paint minimapBgPaint;
    private Paint minimapViewportPaint;
    private Paint globeRingPaint;
    private final Path checkPath = new Path();
    private final Path elbowPath = new Path();
    private final Path starPath = new Path();
    private final RectF arcBounds = new RectF();
    private final RectF labelBgBounds = new RectF();
    private final RectF minimapBounds = new RectF();
    private final RectF minimapVpBounds = new RectF();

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

    // 3D Globe Explore mode state
    private float globeYaw = 0f;
    private float globePitch = 0.22f;
    private float globeVelYaw = 0f;
    private float globeVelPitch = 0f;
    private boolean globeAnimating = false;
    private long globeAnimStartMs = 0L;
    private float globeStartYaw, globeStartPitch, globeStartScale;
    private float globeTargetYaw, globeTargetPitch, globeTargetScale;
    private final List<Node> sortedDrawNodes = new ArrayList<>();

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

        minimapBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        minimapBgPaint.setColor(ColorUtils.setAlphaComponent(surfaceColor, 224));
        minimapBgPaint.setStyle(Paint.Style.FILL);

        minimapViewportPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        minimapViewportPaint.setColor(secondaryColor);
        minimapViewportPaint.setStyle(Paint.Style.STROKE);
        minimapViewportPaint.setStrokeWidth(3f);

        globeRingPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        globeRingPaint.setColor(ColorUtils.setAlphaComponent(outlineColor, 72));
        globeRingPaint.setStyle(Paint.Style.STROKE);
        globeRingPaint.setStrokeWidth(2f);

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
                node.homeX = prev.homeX;
                node.homeY = prev.homeY;
                node.restLinkLen = prev.restLinkLen;
                node.hasPosition = prev.hasPosition;
                node.hasHome = prev.hasHome;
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
        int leaves = 0;
        for (Node child : node.children) {
            total += 1 + computeCountRecursive(child, active, depth + 1);
            if (!collapsedIds.contains(node.topic.id)) {
                leaves += Math.max(1, child.subtreeWeight);
            }
        }
        node.totalDescendants = total;
        node.subtreeWeight = (collapsedIds.contains(node.topic.id) || leaves == 0) ? 1 : leaves;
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
        globeYaw = 0f;
        globePitch = 0.22f;
        globeVelYaw = 0f;
        globeVelPitch = 0f;
        globeAnimating = false;
        sortedDrawNodes.clear();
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
        computeSubtreeCounts();
        rebuildVisibleNodes();
        if (onCollapseChangeListener != null) {
            onCollapseChangeListener.onCollapseChanged(getCollapsedTopicIds());
        }
        hasInitialLayout = false;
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
        computeSubtreeCounts();
        rebuildVisibleNodes();
        if (onCollapseChangeListener != null) {
            onCollapseChangeListener.onCollapseChanged(getCollapsedTopicIds());
        }
        hasInitialLayout = false;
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
        computeSubtreeCounts();
        rebuildVisibleNodes();
        if (onCollapseChangeListener != null) {
            onCollapseChangeListener.onCollapseChanged(getCollapsedTopicIds());
        }
        if (layoutMode == LAYOUT_VERTICAL_SPINE) {
            layoutVerticalSpine();
            invalidate();
        } else if (layoutMode == LAYOUT_GLOBE_3D) {
            layoutGlobe3D();
            invalidate();
        } else {
            hasInitialLayout = false;
            layoutAllRadial(getWidth() / 2f, getHeight() / 2f);
            fitToViewportImmediate();
            hasInitialLayout = true;
            wakeSimulation();
        }
    }

    private void applyLayout(boolean animateFit) {
        if (visibleNodes.isEmpty() || getWidth() == 0 || getHeight() == 0) {
            return;
        }
        if (layoutMode == LAYOUT_GLOBE_3D) {
            needsSettling = false;
            layoutGlobe3D();
            if (!hasInitialLayout) {
                scaleFactor = 1.0f;
                globeYaw = 0f;
                globePitch = 0.22f;
                globeVelYaw = 0f;
                globeVelPitch = 0f;
                hasInitialLayout = true;
            } else if (animateFit) {
                recenterView();
            }
        } else if (layoutMode == LAYOUT_VERTICAL_SPINE) {
            needsSettling = false;
            layoutVerticalSpine();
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
                wakeSimulation();
            } else {
                layoutMissingRadialNodes();
                if (animateFit) {
                    recenterView();
                }
                wakeSimulation();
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
                float hx = node.parent.x + (float) Math.cos(angle) * dist;
                float hy = node.parent.y + (float) Math.sin(angle) * dist;
                node.homeX = hx;
                node.homeY = hy;
                node.hasHome = true;
                node.restLinkLen = dist;
                node.x = node.parent.x + (hx - node.parent.x) * 0.7f;
                node.y = node.parent.y + (hy - node.parent.y) * 0.7f;
                node.vx = 0f;
                node.vy = 0f;
                node.hasPosition = true;
            }
        }
    }

    private void layoutAllRadial(float cx, float cy) {
        int rootCount = rootNodes.size();
        if (rootCount == 0) {
            return;
        }
        // Count visible nodes per depth level so each concentric ring expands cleanly for zero overlap
        Map<Integer, Integer> depthCounts = new HashMap<>();
        for (Node n : visibleNodes) {
            depthCounts.put(n.depth, depthCounts.getOrDefault(n.depth, 0) + 1);
        }
        float[] ringRadii = new float[12];
        float prevRadius = 0f;
        for (int d = 1; d < ringRadii.length; d++) {
            int countAtDepth = depthCounts.getOrDefault(d, 0);
            float baseGap = (d == 1) ? 430f : 310f;
            float arcStep = (d == 1) ? 310f : 235f;
            float r = MapLayoutMath.computeRingRadius(countAtDepth, prevRadius + baseGap, arcStep);
            ringRadii[d] = r;
            prevRadius = r;
        }

        if (rootCount == 1) {
            Node root = rootNodes.get(0);
            root.x = cx;
            root.y = cy;
            root.homeX = cx;
            root.homeY = cy;
            root.hasHome = true;
            root.vx = 0f;
            root.vy = 0f;
            root.hasPosition = true;
            layoutRadialSector(root, cx, cy, 0.0, Math.PI * 2.0, ringRadii);
        } else {
            float rootRing = MapLayoutMath.computeRingRadius(rootCount, 600f, 900f);
            for (int i = 0; i < rootCount; i++) {
                Node root = rootNodes.get(i);
                double angle = 2.0 * Math.PI * i / rootCount;
                float rx = cx + (float) Math.cos(angle) * rootRing;
                float ry = cy + (float) Math.sin(angle) * rootRing;
                root.x = rx;
                root.y = ry;
                root.homeX = rx;
                root.homeY = ry;
                root.hasHome = true;
                root.vx = 0f;
                root.vy = 0f;
                root.hasPosition = true;
                layoutRadialSector(root, rx, ry, angle - Math.PI / rootCount, angle + Math.PI / rootCount, ringRadii);
            }
        }
    }

    private void layoutRadialSector(
            @NonNull Node parent,
            float cx,
            float cy,
            double startAngle,
            double endAngle,
            @NonNull float[] ringRadii
    ) {
        if (collapsedIds.contains(parent.topic.id) || parent.children.isEmpty()) {
            return;
        }
        int totalWeight = 0;
        for (Node child : parent.children) {
            totalWeight += Math.max(1, child.subtreeWeight);
        }
        int depth = Math.min(parent.depth + 1, ringRadii.length - 1);
        float radius = ringRadii[depth];
        double span = endAngle - startAngle;
        double cursor = startAngle;

        for (Node child : parent.children) {
            double weightShare = (Math.max(1, child.subtreeWeight) / (double) Math.max(1, totalWeight)) * span;
            double midAngle = cursor + weightShare * 0.5;
            float hx = cx + (float) Math.cos(midAngle) * radius;
            float hy = cy + (float) Math.sin(midAngle) * radius;
            child.homeX = hx;
            child.homeY = hy;
            child.hasHome = true;
            child.restLinkLen = (float) Math.hypot(hx - parent.homeX, hy - parent.homeY);
            if (!child.hasPosition) {
                // Bloom outward elastically from parent on first layout or expand
                child.x = parent.x + (hx - parent.x) * 0.66f;
                child.y = parent.y + (hy - parent.y) * 0.66f;
                child.vx = 0f;
                child.vy = 0f;
                child.hasPosition = true;
            }
            layoutRadialSector(child, cx, cy, cursor, cursor + weightShare, ringRadii);
            cursor += weightShare;
        }
    }

    private void layoutGlobe3D() {
        for (Node root : rootNodes) {
            root.gx = 0f;
            root.gy = 0f;
            root.gz = (rootNodes.size() == 1) ? 0f : 0.3f;
            root.globeShell = (rootNodes.size() == 1) ? 0f : 0.35f;
            root.hasPosition = true;

            if (collapsedIds.contains(root.topic.id) || root.children.isEmpty()) {
                continue;
            }
            int branchCount = root.children.size();
            for (int i = 0; i < branchCount; i++) {
                Node branch = root.children.get(i);
                float[] dir = MapLayoutMath.fibonacciSpherePoint(i, branchCount);
                branch.gx = dir[0];
                branch.gy = dir[1];
                branch.gz = dir[2];
                branch.globeShell = 1.0f;
                branch.hasPosition = true;
                layoutGlobeChildren(branch, dir, 1);
            }
        }
    }

    private void layoutGlobeChildren(@NonNull Node parent, @NonNull float[] parentDir, int depth) {
        if (collapsedIds.contains(parent.topic.id) || parent.children.isEmpty()) {
            return;
        }
        int count = parent.children.size();
        float angularSpread = Math.min(0.55f, 0.24f + count * 0.032f);
        float shell = 1.0f + depth * 0.22f;
        for (int i = 0; i < count; i++) {
            Node child = parent.children.get(i);
            float[] dir = MapLayoutMath.sphericalChildPoint(parentDir, i, count, angularSpread);
            child.gx = dir[0];
            child.gy = dir[1];
            child.gz = dir[2];
            child.globeShell = shell;
            child.hasPosition = true;
            layoutGlobeChildren(child, dir, depth + 1);
        }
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
        if (layoutMode == LAYOUT_GLOBE_3D) {
            animateGlobeTo(0f, 0.22f, 1.0f);
            return;
        }
        CameraTarget target = computeFitCamera();
        animateCamera(target.offsetX, target.offsetY, target.scale);
    }

    private void animateGlobeTo(float targetYaw, float targetPitch, float targetScale) {
        globeVelYaw = 0f;
        globeVelPitch = 0f;
        if (!ValueAnimator.areAnimatorsEnabled()) {
            globeYaw = targetYaw;
            globePitch = targetPitch;
            scaleFactor = targetScale;
            globeAnimating = false;
            invalidate();
            return;
        }
        globeStartYaw = globeYaw;
        globeStartPitch = globePitch;
        globeStartScale = scaleFactor;
        float deltaYaw = targetYaw - globeYaw;
        while (deltaYaw > Math.PI) deltaYaw -= (float) (2.0 * Math.PI);
        while (deltaYaw < -Math.PI) deltaYaw += (float) (2.0 * Math.PI);
        globeTargetYaw = globeYaw + deltaYaw;
        globeTargetPitch = targetPitch;
        globeTargetScale = targetScale;
        globeAnimStartMs = SystemClock.uptimeMillis();
        globeAnimating = true;
        postInvalidateOnAnimation();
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
            float fitX = (layoutMode == LAYOUT_RADIAL && node.hasHome) ? node.homeX : node.x;
            float fitY = (layoutMode == LAYOUT_RADIAL && node.hasHome) ? node.homeY : node.y;
            minX = Math.min(minX, fitX - halfW);
            maxX = Math.max(maxX, fitX + halfW);
            minY = Math.min(minY, fitY - padTop);
            maxY = Math.max(maxY, fitY + padBottom);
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

        if (layoutMode == LAYOUT_GLOBE_3D) {
            if (globeAnimating) {
                float rawT = (now - globeAnimStartMs) / (float) CAMERA_ANIM_MS;
                if (rawT >= 1f) {
                    globeYaw = globeTargetYaw;
                    globePitch = globeTargetPitch;
                    scaleFactor = globeTargetScale;
                    globeAnimating = false;
                } else {
                    float eased = easeOut.getInterpolation(Math.max(0f, rawT));
                    globeYaw = globeStartYaw + (globeTargetYaw - globeStartYaw) * eased;
                    globePitch = globeStartPitch + (globeTargetPitch - globeStartPitch) * eased;
                    scaleFactor = globeStartScale + (globeTargetScale - globeStartScale) * eased;
                    keepAnimating = true;
                }
            } else if (!isMapDragging && (Math.abs(globeVelYaw) > 0.0004f || Math.abs(globeVelPitch) > 0.0004f)) {
                globeYaw += globeVelYaw * (dt * 60f);
                globePitch = Math.max(-1.25f, Math.min(1.25f, globePitch + globeVelPitch * (dt * 60f)));
                float damp = (float) Math.pow(0.88, dt * 60f);
                globeVelYaw *= damp;
                globeVelPitch *= damp;
                keepAnimating = true;
            }
            drawGlobe3D(canvas, rippleT);
            if (keepAnimating) {
                postInvalidateOnAnimation();
            }
            return;
        }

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
            boolean moving = updateRadialPhysics(Math.min(2.0f, dt * 60f));
            needsSettling = moving;
            if (moving || draggedNode != null) {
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

        drawMinimap(canvas);

        if (keepAnimating) {
            postInvalidateOnAnimation();
        }
    }

    private void drawGlobe3D(@NonNull Canvas canvas, float rippleT) {
        if (visibleNodes.isEmpty() || getWidth() == 0 || getHeight() == 0) {
            return;
        }
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        float baseSphereR = Math.min(getWidth(), getHeight()) * 0.36f * Math.max(0.45f, Math.min(2.4f, scaleFactor));
        float cameraDist = baseSphereR * 3.1f;

        // Subtle wireframe rings so the sphere reads clearly as a 3D construct
        canvas.drawCircle(cx, cy, baseSphereR, globeRingPaint);
        canvas.drawOval(cx - baseSphereR, cy - baseSphereR * 0.34f, cx + baseSphereR, cy + baseSphereR * 0.34f, globeRingPaint);
        canvas.drawOval(cx - baseSphereR * 0.38f, cy - baseSphereR, cx + baseSphereR * 0.38f, cy + baseSphereR, globeRingPaint);

        // Project all visible nodes
        for (int i = 0; i < visibleNodes.size(); i++) {
            Node node = visibleNodes.get(i);
            float shellR = baseSphereR * node.globeShell;
            if (shellR <= 0.1f) {
                node.screenX = cx;
                node.screenY = cy;
                node.screenZ = 0f;
                node.screenScale = 1.0f;
            } else {
                float[] p = MapLayoutMath.projectGlobePoint(
                        node.gx, node.gy, node.gz,
                        globeYaw, globePitch, shellR, cameraDist
                );
                node.screenX = cx + p[0];
                node.screenY = cy + p[1];
                node.screenZ = p[2];
                node.screenScale = p[3];
            }
        }

        // Depth-faded edges behind nodes
        for (int i = 0; i < visibleNodes.size(); i++) {
            Node node = visibleNodes.get(i);
            if (node.parent != null) {
                float avgZ = (node.screenZ + node.parent.screenZ) * 0.5f;
                int edgeAlpha = Math.max(22, Math.min(180, Math.round(90 + avgZ * 85)));
                linePaint.setAlpha(edgeAlpha);
                canvas.drawLine(node.parent.screenX, node.parent.screenY, node.screenX, node.screenY, linePaint);
            }
        }
        linePaint.setAlpha(155);

        // Back-to-front Z-sorted rendering
        sortedDrawNodes.clear();
        sortedDrawNodes.addAll(visibleNodes);
        sortedDrawNodes.sort((a, b) -> Float.compare(a.screenZ, b.screenZ));

        for (int i = 0; i < sortedDrawNodes.size(); i++) {
            Node node = sortedDrawNodes.get(i);
            float depthNorm = (node.screenZ + 1f) * 0.5f; // 0 = far back, 1 = front
            float drawScale = Math.max(0.42f, Math.min(1.15f, (0.50f + depthNorm * 0.55f) * node.screenScale));
            int alpha = Math.max(58, Math.min(255, Math.round(68 + depthNorm * 187)));
            boolean showLabel = node.screenZ >= -0.08f || node.parent == null;

            canvas.save();
            canvas.translate(node.screenX, node.screenY);
            canvas.scale(drawScale, drawScale);
            canvas.translate(-node.x, -node.y);
            drawNodeWithStyle(canvas, node, rippleT, alpha, showLabel);
            canvas.restore();
        }
    }

    private void drawMinimap(@NonNull Canvas canvas) {
        if (visibleNodes.size() <= 4 || getWidth() < 300 || getHeight() < 300) {
            return;
        }
        float minX = Float.MAX_VALUE, maxX = -Float.MAX_VALUE;
        float minY = Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        for (Node n : visibleNodes) {
            float pad = getBaseRadius(n) + 40f;
            minX = Math.min(minX, n.x - pad);
            maxX = Math.max(maxX, n.x + pad);
            minY = Math.min(minY, n.y - pad);
            maxY = Math.max(maxY, n.y + pad);
        }
        float contentW = Math.max(1f, maxX - minX);
        float contentH = Math.max(1f, maxY - minY);
        // Only display minimap when the user has zoomed/panned beyond the viewport
        float visibleWorldW = getWidth() / scaleFactor;
        float visibleWorldH = getHeight() / scaleFactor;
        if (visibleWorldW >= contentW * 0.96f && visibleWorldH >= contentH * 0.96f) {
            return;
        }

        float density = getResources().getDisplayMetrics().density;
        float mapW = 104f * density;
        float mapH = 74f * density;
        float margin = 16f * density;
        float left = margin;
        float bottom = getHeight() - margin;
        float top = bottom - mapH;
        minimapBounds.set(left, top, left + mapW, bottom);

        canvas.drawRoundRect(minimapBounds, 12f * density, 12f * density, minimapBgPaint);
        canvas.drawRoundRect(minimapBounds, 12f * density, 12f * density, labelBorderPaint);

        float padIn = 6f * density;
        float innerW = mapW - padIn * 2f;
        float innerH = mapH - padIn * 2f;
        float s = Math.min(innerW / contentW, innerH / contentH);
        float originX = left + padIn + (innerW - contentW * s) * 0.5f;
        float originY = top + padIn + (innerH - contentH * s) * 0.5f;

        for (Node n : visibleNodes) {
            float mx = originX + (n.x - minX) * s;
            float my = originY + (n.y - minY) * s;
            float r = (n.parent == null ? 3.5f : 2f) * density;
            nodePaint.setColor(n.parent == null ? secondaryColor : primaryColor);
            canvas.drawCircle(mx, my, r, nodePaint);
        }
        nodePaint.setColor(primaryColor);

        float vpLeftWorld = (-offsetX) / scaleFactor;
        float vpTopWorld = (-offsetY) / scaleFactor;
        float vpRightWorld = (getWidth() - offsetX) / scaleFactor;
        float vpBottomWorld = (getHeight() - offsetY) / scaleFactor;
        minimapVpBounds.set(
                Math.max(left + 2f, originX + (vpLeftWorld - minX) * s),
                Math.max(top + 2f, originY + (vpTopWorld - minY) * s),
                Math.min(left + mapW - 2f, originX + (vpRightWorld - minX) * s),
                Math.min(bottom - 2f, originY + (vpBottomWorld - minY) * s)
        );
        canvas.drawRoundRect(minimapVpBounds, 4f, 4f, minimapViewportPaint);
    }

    private void drawNode(@NonNull Canvas canvas, @NonNull Node node, float rippleT) {
        drawNodeWithStyle(canvas, node, rippleT, 255, true);
    }

    private void drawNodeWithStyle(@NonNull Canvas canvas, @NonNull Node node, float rippleT, int alpha, boolean showLabel) {
        float baseRadius = getBaseRadius(node);
        float radius = (node == pressedNode) ? baseRadius * 0.94f : baseRadius;
        float ringRadius = radius + RING_OFFSET;
        int progress = Math.max(0, Math.min(100, node.topic.progress));
        boolean completed = node.topic.isCompleted || progress >= 100;

        nodePaint.setAlpha(alpha);
        haloPaint.setAlpha(Math.round(alpha * (34f / 255f)));
        ringTrackPaint.setAlpha(Math.round(alpha * (110f / 255f)));
        ringProgressPaint.setAlpha(alpha);
        checkPaint.setAlpha(alpha);
        innerPercentPaint.setAlpha(alpha);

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
        if (showPriorityBadges && alpha >= 140) {
            drawPriorityBadge(canvas, node, ringRadius);
        }

        // Top-right collapse/expand badge for branches
        if (!node.children.isEmpty() && alpha >= 130) {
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

        // Crisp 1- or 2-line wrapped label pill below node (hidden on far back hemisphere in 3D Globe)
        if (showLabel && !node.labelLine1.isEmpty()) {
            labelBgPaint.setAlpha(Math.round(alpha * (236f / 255f)));
            labelBorderPaint.setAlpha(Math.round(alpha * (125f / 255f)));
            labelTextPaint.setAlpha(alpha);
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
        nodePaint.setAlpha(255);
        haloPaint.setAlpha(34);
        ringTrackPaint.setAlpha(110);
        ringProgressPaint.setAlpha(255);
        checkPaint.setAlpha(255);
        innerPercentPaint.setAlpha(255);
        labelBgPaint.setAlpha(236);
        labelBorderPaint.setAlpha(125);
        labelTextPaint.setAlpha(255);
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

    /**
     * Elastic spring physics anchored softly to each node's clean concentric ring slot:
     * dragging a branch stretches children, flexes its parent, nudges nearby nodes aside,
     * and bounces smoothly back into a zero-overlap layout on release.
     */
    private boolean updateRadialPhysics(float step) {
        if (visibleNodes.isEmpty() || getWidth() == 0 || getHeight() == 0) {
            return false;
        }
        int n = visibleNodes.size();
        float repulseDistSq = REPULSION_DIST * REPULSION_DIST;

        for (int i = 0; i < n; i++) {
            Node a = visibleNodes.get(i);
            if (a.parent == null) {
                continue;
            }

            // Soft rubber-band pull back to clean concentric ring slot
            if (a.hasHome && a != draggedNode) {
                a.vx += (a.homeX - a.x) * HOME_SPRING_K * step;
                a.vy += (a.homeY - a.y) * HOME_SPRING_K * step;
            }

            // Elastic spring along parent-child link (tugs both ends so dragging feels connected)
            Node p = a.parent;
            float ldx = p.x - a.x;
            float ldy = p.y - a.y;
            float dist = (float) Math.sqrt(ldx * ldx + ldy * ldy);
            if (dist > 0.001f) {
                float target = a.restLinkLen > 1f ? a.restLinkLen : TARGET_DIST * 0.7f;
                float force = (dist - target) * SPRING_K * step;
                float fx = (ldx / dist) * force;
                float fy = (ldy / dist) * force;
                if (a != draggedNode) {
                    a.vx += fx;
                    a.vy += fy;
                }
                if (p.parent != null && p != draggedNode) {
                    p.vx -= fx * PARENT_TUG_FACTOR;
                    p.vy -= fy * PARENT_TUG_FACTOR;
                }
            }
        }

        // Local pairwise repulsion with fast bounding-box reject for smooth 150-node framerate
        for (int i = 0; i < n; i++) {
            Node a = visibleNodes.get(i);
            for (int j = i + 1; j < n; j++) {
                Node b = visibleNodes.get(j);
                float dx = a.x - b.x;
                if (dx > REPULSION_DIST || dx < -REPULSION_DIST) continue;
                float dy = a.y - b.y;
                if (dy > REPULSION_DIST || dy < -REPULSION_DIST) continue;
                float dSq = dx * dx + dy * dy;
                if (dSq >= repulseDistSq) continue;
                float d = (float) Math.sqrt(dSq);
                float force = (REPULSION_DIST - d) * REPULSION_K * step;
                float ux, uy;
                if (d < 0.001f) {
                    double angle = (i + j + 1) * 1.6180339;
                    ux = (float) Math.cos(angle);
                    uy = (float) Math.sin(angle);
                } else {
                    ux = dx / d;
                    uy = dy / d;
                }
                if (a.parent != null && a != draggedNode) {
                    a.vx += ux * force;
                    a.vy += uy * force;
                }
                if (b.parent != null && b != draggedNode) {
                    b.vx -= ux * force;
                    b.vy -= uy * force;
                }
            }
        }

        float damp = (float) Math.pow(DAMPING, step);
        float maxSpeed = 0f;
        for (int i = 0; i < n; i++) {
            Node node = visibleNodes.get(i);
            if (node.parent == null || node == draggedNode) {
                node.vx = 0f;
                node.vy = 0f;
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
                globeAnimating = false;
                globeVelYaw = 0f;
                globeVelPitch = 0f;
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
                if (layoutMode == LAYOUT_GLOBE_3D && isMapDragging) {
                    float dYaw = dx * 0.0055f;
                    float dPitch = -dy * 0.0055f;
                    globeYaw += dYaw;
                    globePitch = Math.max(-1.25f, Math.min(1.25f, globePitch + dPitch));
                    globeVelYaw = dYaw;
                    globeVelPitch = dPitch;
                    invalidate();
                } else if (draggedNode != null) {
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
                if (layoutMode == LAYOUT_GLOBE_3D) {
                    postInvalidateOnAnimation(); // Let inertia glide smoothly and sleep
                } else if (draggedNode != null) {
                    draggedNode = null;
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
                if (layoutMode == LAYOUT_GLOBE_3D && target.parent != null && target.screenZ < 0.62f) {
                    float[] angles = MapLayoutMath.anglesToFaceFront(target.gx, target.gy, target.gz);
                    animateGlobeTo(angles[0], angles[1], scaleFactor);
                    return true;
                }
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
                if (layoutMode == LAYOUT_GLOBE_3D) {
                    if (onNodeClickListener != null) {
                        onNodeClickListener.onNodeClick(target.topic);
                    }
                } else {
                    focusOnNode(target);
                }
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
            if (layoutMode == LAYOUT_GLOBE_3D) {
                scaleFactor = Math.max(0.45f, Math.min(2.4f, scaleFactor * detector.getScaleFactor()));
                invalidate();
                return true;
            }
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
        if (layoutMode == LAYOUT_GLOBE_3D) {
            for (int i = sortedDrawNodes.size() - 1; i >= 0; i--) {
                Node node = sortedDrawNodes.get(i);
                if (node.children.isEmpty() || node.screenZ < -0.15f) continue;
                float depthNorm = (node.screenZ + 1f) * 0.5f;
                float drawScale = Math.max(0.42f, Math.min(1.15f, (0.50f + depthNorm * 0.55f) * node.screenScale));
                float ringRadius = getBaseRadius(node) + RING_OFFSET;
                float bx = node.screenX + (ringRadius * 0.72f) * drawScale;
                float by = node.screenY - (ringRadius * 0.72f) * drawScale;
                float hitR = (BADGE_RADIUS + 20f) * drawScale;
                float dx = screenX - bx;
                float dy = screenY - by;
                if (dx * dx + dy * dy <= hitR * hitR) return node;
            }
            return null;
        }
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
        if (layoutMode == LAYOUT_GLOBE_3D) {
            for (int i = sortedDrawNodes.size() - 1; i >= 0; i--) {
                Node node = sortedDrawNodes.get(i);
                float depthNorm = (node.screenZ + 1f) * 0.5f;
                float drawScale = Math.max(0.42f, Math.min(1.15f, (0.50f + depthNorm * 0.55f) * node.screenScale));
                float hitRadius = (getBaseRadius(node) + RING_OFFSET) * 1.25f * drawScale;
                float dx = screenX - node.screenX;
                float dy = screenY - node.screenY;
                if (dx * dx + dy * dy <= hitRadius * hitRadius) return node;
            }
            return null;
        }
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
        public float homeX, homeY, restLinkLen;
        public boolean hasHome = false;
        public float gx, gy, gz, globeShell = 1f;
        public float screenX, screenY, screenZ, screenScale = 1f;
        public int depth = 0;
        public int totalDescendants = 0;
        public int subtreeWeight = 1;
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
