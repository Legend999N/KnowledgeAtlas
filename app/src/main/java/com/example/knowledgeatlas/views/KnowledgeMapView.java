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
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class KnowledgeMapView extends View {

    private static final float NODE_RADIUS_ROOT = 112f;
    private static final float NODE_RADIUS_CHILD = 66f;
    private static final float NODE_RADIUS_GRANDCHILD = 48f;
    private static final float RING_OFFSET = 10f;
    private static final float RING_STROKE = 7f;

    private static final float SPRING_K = 0.032f;
    private static final float DAMPING = 0.72f;
    private static final float REPULSION_DIST = 310f;
    private static final float REPULSION_K = 0.085f;
    private static final float CENTER_PULL_K = 0.0012f;
    private static final float TARGET_DIST = 410f;
    private static final float SETTLE_EPSILON = 0.12f;

    private static final float MIN_SCALE = 0.35f;
    private static final float MAX_SCALE = 3.0f;
    private static final float FOCUS_NODE_SCALE = 1.35f;
    private static final long CAMERA_ANIM_MS = 260L;
    private static final long RIPPLE_ANIM_MS = 220L;

    private Paint nodePaint;
    private Paint haloPaint;
    private Paint ringTrackPaint;
    private Paint ringProgressPaint;
    private Paint checkPaint;
    private Paint innerPercentPaint;
    private Paint linePaint;
    private Paint labelBgPaint;
    private Paint labelBorderPaint;
    private TextPaint labelTextPaint;
    private Paint ripplePaint;
    private final Path checkPath = new Path();
    private final RectF arcBounds = new RectF();
    private final RectF labelBgBounds = new RectF();

    private int primaryColor;
    private int onPrimaryColor;
    private int secondaryColor;
    private int surfaceColor;
    private int outlineColor;

    private final List<Node> nodes = new ArrayList<>();
    private final List<Node> rootNodes = new ArrayList<>();
    private final Map<Integer, Node> nodeMap = new HashMap<>();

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

    public KnowledgeMapView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        primaryColor = MaterialColors.getColor(this, androidx.appcompat.R.attr.colorPrimary, Color.parseColor("#7C3AED"));
        onPrimaryColor = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnPrimary, Color.WHITE);
        secondaryColor = MaterialColors.getColor(this, com.google.android.material.R.attr.colorSecondary, Color.parseColor("#0E7490"));
        surfaceColor = MaterialColors.getColor(this, com.google.android.material.R.attr.colorSurface, Color.WHITE);
        outlineColor = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOutline, Color.GRAY);
        int textColor = MaterialColors.getColor(this, android.R.attr.textColorPrimary, Color.DKGRAY);

        nodePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        nodePaint.setColor(primaryColor);
        nodePaint.setStyle(Paint.Style.FILL);

        haloPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        haloPaint.setColor(ColorUtils.setAlphaComponent(primaryColor, 36));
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
        linePaint.setStrokeWidth(4.5f);
        linePaint.setStrokeCap(Paint.Cap.ROUND);

        labelBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        labelBgPaint.setColor(ColorUtils.setAlphaComponent(surfaceColor, 232));
        labelBgPaint.setStyle(Paint.Style.FILL);

        labelBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        labelBorderPaint.setColor(ColorUtils.setAlphaComponent(outlineColor, 120));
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

        scaleGestureDetector = new ScaleGestureDetector(getContext(), new ScaleListener());
        gestureDetector = new GestureDetector(getContext(), new MapGestureListener());
        gestureDetector.setIsLongpressEnabled(true);
    }

    public void setTopics(@NonNull List<Topic> topics) {
        Map<Integer, Node> previousPositions = new HashMap<>(nodeMap);

        nodes.clear();
        rootNodes.clear();
        nodeMap.clear();

        for (Topic topic : topics) {
            Node node = new Node(topic);
            Node prev = previousPositions.get(topic.id);
            if (prev != null) {
                node.x = prev.x;
                node.y = prev.y;
                node.hasPosition = prev.hasPosition;
            }
            nodes.add(node);
            nodeMap.put(topic.id, node);
        }

        for (Node node : nodes) {
            if (node.topic.parentTopicId != null) {
                Node parent = nodeMap.get(node.topic.parentTopicId);
                if (parent != null) {
                    node.parent = parent;
                    parent.children.add(node);
                }
            }
            if (node.parent == null) {
                rootNodes.add(node);
            }
        }

        for (Node node : nodes) {
            float maxLabelWidth = node.parent == null ? 300f : 220f;
            String title = node.topic.title != null ? node.topic.title : "";
            node.displayLabel = TextUtils.ellipsize(title, labelTextPaint, maxLabelWidth, TextUtils.TruncateAt.END).toString();
            node.labelHalfWidth = labelTextPaint.measureText(node.displayLabel) / 2f;
        }

        if (getWidth() > 0 && getHeight() > 0) {
            layoutMissingNodes();
        }
        wakeSimulation();
    }

    private void layoutMissingNodes() {
        if (nodes.isEmpty() || getWidth() == 0 || getHeight() == 0) {
            return;
        }

        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;

        if (!hasInitialLayout) {
            layoutAllNodes(cx, cy);
            fitToViewportImmediate();
            hasInitialLayout = true;
            return;
        }

        // Keep existing positions stable; only place newly added nodes near their parent
        positionRoots(cx, cy);
        for (Node node : nodes) {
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

    private void layoutAllNodes(float cx, float cy) {
        int rootCount = rootNodes.size();
        if (rootCount == 1) {
            Node root = rootNodes.get(0);
            root.x = cx;
            root.y = cy;
            root.hasPosition = true;
            layoutChildren(root, cx, cy, TARGET_DIST);
        } else if (rootCount > 1) {
            float radius = Math.min(getWidth(), getHeight()) * 0.34f;
            for (int i = 0; i < rootCount; i++) {
                Node root = rootNodes.get(i);
                double angle = 2 * Math.PI * i / rootCount;
                root.x = cx + (float) Math.cos(angle) * radius;
                root.y = cy + (float) Math.sin(angle) * radius;
                root.hasPosition = true;
                layoutChildren(root, root.x, root.y, TARGET_DIST * 0.7f);
            }
        }
    }

    private void positionRoots(float cx, float cy) {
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

    private void layoutChildren(Node parent, float px, float py, float dist) {
        int count = parent.children.size();
        for (int i = 0; i < count; i++) {
            Node child = parent.children.get(i);
            double angle = 2 * Math.PI * i / count;
            child.x = px + (float) Math.cos(angle) * dist;
            child.y = py + (float) Math.sin(angle) * dist;
            child.hasPosition = true;
            layoutChildren(child, child.x, child.y, dist * 0.62f);
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w > 0 && h > 0) {
            layoutMissingNodes();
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
        if (nodes.isEmpty() || getWidth() == 0 || getHeight() == 0) {
            return new CameraTarget(0f, 0f, 1.0f);
        }
        float minX = Float.MAX_VALUE, maxX = -Float.MAX_VALUE;
        float minY = Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        for (Node node : nodes) {
            float halfW = Math.max(getBaseRadius(node) + RING_OFFSET + 20f, node.labelHalfWidth + 24f);
            float padTop = getBaseRadius(node) + RING_OFFSET + 24f;
            float padBottom = getBaseRadius(node) + RING_OFFSET + 78f;
            minX = Math.min(minX, node.x - halfW);
            maxX = Math.max(maxX, node.x + halfW);
            minY = Math.min(minY, node.y - padTop);
            maxY = Math.max(maxY, node.y + padBottom);
        }

        float contentW = Math.max(1f, maxX - minX);
        float contentH = Math.max(1f, maxY - minY);
        float viewW = getWidth() * 0.9f;
        float viewH = getHeight() * 0.85f;
        float targetScale = Math.max(MIN_SCALE, Math.min(1.05f, Math.min(viewW / contentW, viewH / contentH)));
        float contentCenterX = (minX + maxX) / 2f;
        float contentCenterY = (minY + maxY) / 2f;
        float targetOffsetX = getWidth() / 2f - contentCenterX * targetScale;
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
        needsSettling = true;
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

        if (needsSettling || draggedNode != null) {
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
        for (int i = 0; i < nodes.size(); i++) {
            Node node = nodes.get(i);
            if (node.parent != null) {
                canvas.drawLine(node.parent.x, node.parent.y, node.x, node.y, linePaint);
            }
        }

        // Nodes
        for (int i = 0; i < nodes.size(); i++) {
            Node node = nodes.get(i);
            drawNode(canvas, node, rippleT);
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

        // Soft halo (GPU-accelerated, zero software shadow blur)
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

        // Crisp label pill below node
        if (!node.displayLabel.isEmpty()) {
            float labelY = node.y + ringRadius + 40f;
            float padH = 14f;
            float top = labelY + labelTextPaint.ascent() - 6f;
            float bottom = labelY + labelTextPaint.descent() + 6f;
            labelBgBounds.set(
                    node.x - node.labelHalfWidth - padH,
                    top,
                    node.x + node.labelHalfWidth + padH,
                    bottom
            );
            canvas.drawRoundRect(labelBgBounds, 14f, 14f, labelBgPaint);
            canvas.drawRoundRect(labelBgBounds, 14f, 14f, labelBorderPaint);
            canvas.drawText(node.displayLabel, node.x, labelY, labelTextPaint);
        }
    }

    private boolean updatePhysics(float step) {
        if (nodes.isEmpty() || getWidth() == 0 || getHeight() == 0) {
            return false;
        }
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        int n = nodes.size();

        for (int i = 0; i < n; i++) {
            Node nodeA = nodes.get(i);
            if (nodeA.parent == null) {
                continue;
            }

            // Gentle pull toward canvas center
            nodeA.vx += (cx - nodeA.x) * CENTER_PULL_K * step;
            nodeA.vy += (cy - nodeA.y) * CENTER_PULL_K * step;

            // Node repulsion
            for (int j = 0; j < n; j++) {
                if (i == j) continue;
                Node nodeB = nodes.get(j);
                float dx = nodeA.x - nodeB.x;
                float dy = nodeA.y - nodeB.y;
                float distSq = dx * dx + dy * dy;
                if (distSq < REPULSION_DIST * REPULSION_DIST) {
                    float dist = (float) Math.sqrt(distSq);
                    float force = (REPULSION_DIST - dist) * REPULSION_K * step;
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

            // Spring to parent
            float dx = nodeA.parent.x - nodeA.x;
            float dy = nodeA.parent.y - nodeA.y;
            float dist = (float) Math.sqrt(dx * dx + dy * dy);
            if (dist > 0.001f) {
                float target = nodeA.parent.parent == null ? TARGET_DIST : TARGET_DIST * 0.68f;
                float force = (dist - target) * SPRING_K * step;
                nodeA.vx += (dx / dist) * force;
                nodeA.vy += (dy / dist) * force;
            }
        }

        positionRoots(cx, cy);

        float damp = (float) Math.pow(DAMPING, step);
        float maxSpeed = 0f;
        for (int i = 0; i < n; i++) {
            Node node = nodes.get(i);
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
                pressedNode = findNodeAtScreen(x, y);
                // Prevent dragging root nodes while allowing taps, double-taps, and long-press
                draggedNode = (pressedNode != null && pressedNode.parent != null) ? pressedNode : null;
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
        if (nodes.isEmpty()) {
            offsetX = 0f;
            offsetY = 0f;
            return;
        }
        float minX = Float.MAX_VALUE, maxX = -Float.MAX_VALUE;
        float minY = Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        for (Node node : nodes) {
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
    private Node findNodeAtScreen(float screenX, float screenY) {
        float worldX = (screenX - offsetX) / scaleFactor;
        float worldY = (screenY - offsetY) / scaleFactor;
        for (int i = nodes.size() - 1; i >= 0; i--) {
            Node node = nodes.get(i);
            float dx = worldX - node.x;
            float dy = worldY - node.y;
            float hitRadius = (getBaseRadius(node) + RING_OFFSET) * 1.35f;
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

    public interface OnNodeClickListener {
        void onNodeClick(Topic topic);
    }

    public interface OnNodeLongClickListener {
        void onNodeLongClick(Topic topic);
    }

    public static class Node {
        public Topic topic;
        public float x, y, vx, vy;
        public boolean hasPosition = false;
        public String displayLabel = "";
        public float labelHalfWidth = 0f;
        public Node parent;
        public List<Node> children = new ArrayList<>();

        public Node(Topic topic) {
            this.topic = topic;
        }
    }
}
