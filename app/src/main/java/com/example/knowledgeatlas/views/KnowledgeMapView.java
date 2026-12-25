package com.example.knowledgeatlas.views;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.Nullable;

import com.example.knowledgeatlas.models.Topic;

import android.view.ScaleGestureDetector;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class KnowledgeMapView extends View {

    private Paint nodePaint;
    private Paint linePaint;
    private Paint textPaint;
    private Paint glowPaint;

    private List<Node> nodes = new ArrayList<>();
    private Map<Integer, Node> nodeMap = new HashMap<>();
    
    private float offsetX = 0, offsetY = 0;
    private float scaleFactor = 1.0f;
    private ScaleGestureDetector scaleGestureDetector;
    private float lastTouchX, lastTouchY;
    private float startTouchX, startTouchY;
    private boolean isMapDragging = false;
    private boolean hasMovedSignificant = false;
    private Node draggedNode = null;
    private Node pressedNode = null;
    
    private long touchStartTime;
    private float touchSlop;
    private static final long LONG_PRESS_THRESHOLD = 500;

    private static final float NODE_RADIUS_ROOT = 130;
    private static final float NODE_RADIUS_CHILD = 70;
    private static final float NODE_RADIUS_GRANDCHILD = 50;
    
    private static final float SPRING_K = 0.03f; // Softer springs
    private static final float DAMPING = 0.6f; // More damping for stability
    private static final float TARGET_DIST = 450f; // More breathing room

    public KnowledgeMapView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        int accentColor = Color.parseColor("#9D50BB");
        int lineColor = Color.parseColor("#00F2FE");
        int textColor = Color.DKGRAY; // Safer default for light theme
        
        android.util.TypedValue typedValue = new android.util.TypedValue();
        try {
            if (getContext().getTheme().resolveAttribute(androidx.appcompat.R.attr.colorPrimary, typedValue, true)) {
                accentColor = typedValue.data;
            }
            if (getContext().getTheme().resolveAttribute(android.R.attr.textColorPrimary, typedValue, true)) {
                textColor = typedValue.data;
            } else {
                // Fallback for text color if attribute doesn't resolve
                textColor = (getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK) 
                        == android.content.res.Configuration.UI_MODE_NIGHT_YES ? Color.WHITE : Color.BLACK;
            }

            int secondaryAttr = getContext().getResources().getIdentifier("colorSecondary", "attr", getContext().getPackageName());
            if (secondaryAttr != 0 && getContext().getTheme().resolveAttribute(secondaryAttr, typedValue, true)) {
                lineColor = typedValue.data;
            }
        } catch (Exception ignored) {
        }

        touchSlop = android.view.ViewConfiguration.get(getContext()).getScaledTouchSlop();
        scaleGestureDetector = new ScaleGestureDetector(getContext(), new ScaleListener());

        nodePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        nodePaint.setColor(accentColor);
        nodePaint.setStyle(Paint.Style.FILL);

        glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        glowPaint.setColor(accentColor);
        glowPaint.setStyle(Paint.Style.STROKE);
        glowPaint.setStrokeWidth(6f);
        glowPaint.setShadowLayer(30f, 0, 0, accentColor);
        setLayerType(LAYER_TYPE_SOFTWARE, null);

        linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        linePaint.setColor(lineColor);
        linePaint.setStrokeWidth(4f);
        linePaint.setShadowLayer(15f, 0, 0, lineColor);

        textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        textPaint.setColor(textColor);
        textPaint.setTextSize(34f);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setFakeBoldText(true);
    }

    public void setTopics(List<Topic> topics) {
        nodes.clear();
        nodeMap.clear();
        
        // 1. Create all nodes
        for (Topic topic : topics) {
            Node node = new Node(topic);
            nodes.add(node);
            nodeMap.put(topic.id, node);
        }
        
        // 2. Build hierarchy
        for (Node node : nodes) {
            if (node.topic.parentTopicId != null) {
                Node parent = nodeMap.get(node.topic.parentTopicId);
                if (parent != null) {
                    node.parent = parent;
                    parent.children.add(node);
                }
            }
        }
        
        // 3. Initial layout
        layoutNodes();
        invalidate();
    }

    private void layoutNodes() {
        if (nodes.isEmpty() || getWidth() == 0) return;
        
        // Find roots
        List<Node> roots = new ArrayList<>();
        for (Node node : nodes) {
            if (node.parent == null) roots.add(node);
        }
        
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        
        if (roots.size() == 1) {
            roots.get(0).x = cx;
            roots.get(0).y = cy;
            layoutChildren(roots.get(0), cx, cy, TARGET_DIST);
        } else if (roots.size() > 1) {
            // Layout multiple roots in a circle
            float radius = Math.min(getWidth(), getHeight()) * 0.35f;
            for (int i = 0; i < roots.size(); i++) {
                double angle = 2 * Math.PI * i / roots.size();
                roots.get(i).x = cx + (float)Math.cos(angle) * radius;
                roots.get(i).y = cy + (float)Math.sin(angle) * radius;
                layoutChildren(roots.get(i), roots.get(i).x, roots.get(i).y, TARGET_DIST * 0.7f);
            }
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w > 0 && h > 0) {
            layoutNodes();
        }
    }

    private void layoutChildren(Node parent, float px, float py, float dist) {
        int count = parent.children.size();
        for (int i = 0; i < count; i++) {
            Node child = parent.children.get(i);
            double angle = 2 * Math.PI * i / count;
            child.x = px + (float)Math.cos(angle) * dist;
            child.y = py + (float)Math.sin(angle) * dist;
            layoutChildren(child, child.x, child.y, dist * 0.6f);
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        canvas.drawColor(Color.TRANSPARENT);

        canvas.save();
        canvas.translate(offsetX, offsetY);
        canvas.scale(scaleFactor, scaleFactor);

        updatePhysics();

        // Draw Lines first
        for (Node node : nodes) {
            if (node.parent != null) {
                canvas.drawLine(node.parent.x, node.parent.y, node.x, node.y, linePaint);
            }
        }

        // Draw Nodes
        float pulse = (float) (Math.sin(System.currentTimeMillis() / 600.0) * 8);
        for (Node node : nodes) {
            float radius = node.parent == null ? NODE_RADIUS_ROOT + pulse : 
                          (node.children.isEmpty() ? NODE_RADIUS_GRANDCHILD : NODE_RADIUS_CHILD);
            
            canvas.drawCircle(node.x, node.y, radius, glowPaint);
            canvas.drawCircle(node.x, node.y, radius, nodePaint);
            canvas.drawText(node.topic.title, node.x, node.y + radius + 45, textPaint);
        }

        canvas.restore();
        postInvalidateOnAnimation();
    }

    private void updatePhysics() {
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;

        for (Node nodeA : nodes) {
            // Center force - pull everything slightly to center to prevent drift
            float dcx = cx - nodeA.x;
            float dcy = cy - nodeA.y;
            nodeA.vx += dcx * 0.001f;
            nodeA.vy += dcy * 0.001f;

            // Repulsion
            for (Node nodeB : nodes) {
                if (nodeA == nodeB) continue;
                float dx = nodeA.x - nodeB.x;
                float dy = nodeA.y - nodeB.y;
                float dist = (float) Math.sqrt(dx * dx + dy * dy);
                float minDist = 300f; // Increased repulsion distance
                
                if (dist < minDist) {
                    float force = (minDist - dist) * 0.08f;
                    nodeA.vx += (dist == 0 ? (float)(Math.random() - 0.5) : dx / dist) * force;
                    nodeA.vy += (dist == 0 ? (float)(Math.random() - 0.5) : dy / dist) * force;
                }
            }

            // Spring to parent
            if (nodeA.parent != null) {
                float dx = nodeA.parent.x - nodeA.x;
                float dy = nodeA.parent.y - nodeA.y;
                float dist = (float) Math.sqrt(dx * dx + dy * dy);
                float target = TARGET_DIST;
                if (dist > 0) {
                    float force = (dist - target) * SPRING_K;
                    nodeA.vx += (dx / dist) * force;
                    nodeA.vy += (dy / dist) * force;
                }
            }
        }

        for (Node node : nodes) {
            if (node == draggedNode) continue;
            
            // Handle roots
            if (node.parent == null) {
                if (getWidth() == 0 || getHeight() == 0) continue;

                List<Node> roots = new ArrayList<>();
                for (Node n : nodes) if (n.parent == null) roots.add(n);
                
                int index = roots.indexOf(node);
                int count = roots.size();
                
                if (count > 1) {
                    float radius = Math.min(getWidth(), getHeight()) * 0.35f;
                    double angle = 2 * Math.PI * index / count;
                    node.x = cx + (float) Math.cos(angle) * radius;
                    node.y = cy + (float) Math.sin(angle) * radius;
                } else {
                    node.x = cx;
                    node.y = cy;
                }
                node.vx = 0;
                node.vy = 0;
                continue;
            }

            node.vx *= DAMPING;
            node.vy *= DAMPING;
            node.x += node.vx;
            node.y += node.vy;
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        scaleGestureDetector.onTouchEvent(event);
        
        float x = event.getX();
        float y = event.getY();

        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                touchStartTime = System.currentTimeMillis();
                startTouchX = x;
                startTouchY = y;
                lastTouchX = x;
                lastTouchY = y;
                hasMovedSignificant = false;

                // Adjust for scale and offset
                float transformedX = (x - offsetX) / scaleFactor;
                float transformedY = (y - offsetY) / scaleFactor;

                pressedNode = findNodeAt(transformedX, transformedY);
                // Prevent dragging root nodes, while still allowing taps to open them
                draggedNode = (pressedNode != null && pressedNode.parent != null) ? pressedNode : null;
                isMapDragging = (draggedNode == null);
                break;

            case MotionEvent.ACTION_POINTER_DOWN:
                hasMovedSignificant = true;
                pressedNode = null;
                draggedNode = null;
                isMapDragging = false;
                break;

            case MotionEvent.ACTION_MOVE:
                if (scaleGestureDetector.isInProgress() || event.getPointerCount() > 1) break;

                float dx = x - lastTouchX;
                float dy = y - lastTouchY;

                if (Math.abs(x - startTouchX) > touchSlop || Math.abs(y - startTouchY) > touchSlop) {
                    hasMovedSignificant = true;
                }

                if (draggedNode != null) {
                    draggedNode.x += dx / scaleFactor;
                    draggedNode.y += dy / scaleFactor;
                } else if (isMapDragging) {
                    offsetX += dx;
                    offsetY += dy;
                    clampOffsets();
                }
                lastTouchX = x;
                lastTouchY = y;
                break;

            case MotionEvent.ACTION_UP:
                long duration = System.currentTimeMillis() - touchStartTime;
                // Only open info if it was a quick tap and NOT a significant move
                if (duration < LONG_PRESS_THRESHOLD && !hasMovedSignificant && pressedNode != null) {
                    if (onNodeClickListener != null) {
                        onNodeClickListener.onNodeClick(pressedNode.topic);
                    }
                    performClick();
                }
                pressedNode = null;
                draggedNode = null;
                isMapDragging = false;
                hasMovedSignificant = false;
                break;

            case MotionEvent.ACTION_CANCEL:
                pressedNode = null;
                draggedNode = null;
                isMapDragging = false;
                hasMovedSignificant = false;
                break;
        }
        return true;
    }

    private class ScaleListener extends ScaleGestureDetector.SimpleOnScaleGestureListener {
        @Override
        public boolean onScale(ScaleGestureDetector detector) {
            scaleFactor *= detector.getScaleFactor();
            scaleFactor = Math.max(0.3f, Math.min(scaleFactor, 3.0f));
            invalidate();
            return true;
        }
    }

    private void clampOffsets() {
        // Limit how far the map can be panned
        float maxScrollX = getWidth() * 1.5f;
        float maxScrollY = getHeight() * 1.5f;
        
        if (offsetX > maxScrollX) offsetX = maxScrollX;
        if (offsetX < -maxScrollX) offsetX = -maxScrollX;
        if (offsetY > maxScrollY) offsetY = maxScrollY;
        if (offsetY < -maxScrollY) offsetY = -maxScrollY;
    }

    private Node findNodeAt(float x, float y) {
        for (int i = nodes.size() - 1; i >= 0; i--) {
            Node node = nodes.get(i);
            float dx = x - node.x;
            float dy = y - node.y;
            float dist = (float) Math.sqrt(dx * dx + dy * dy);
            float radius = node.parent == null ? NODE_RADIUS_ROOT
                    : (node.children.isEmpty() ? NODE_RADIUS_GRANDCHILD : NODE_RADIUS_CHILD);
            if (dist < radius * 1.5f) return node;
        }
        return null;
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    private OnNodeClickListener onNodeClickListener;
    public void setOnNodeClickListener(OnNodeClickListener listener) {
        this.onNodeClickListener = listener;
    }

    public interface OnNodeClickListener {
        void onNodeClick(Topic topic);
    }

    public static class Node {
        public Topic topic;
        public float x, y, vx, vy;
        public Node parent;
        public List<Node> children = new ArrayList<>();

        public Node(Topic topic) {
            this.topic = topic;
        }
    }
}