package com.example.knowledgeatlas.utils;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.AnimationUtils;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LayoutAnimationController;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.knowledgeatlas.R;

/**
 * Shared GPU-only motion helpers with unified timing tokens and automatic
 * reduced-motion support via {@link ValueAnimator#areAnimatorsEnabled()}.
 */
public final class MotionUtils {

    public static final long DURATION_PRESS_MS = 90L;
    public static final long DURATION_RELEASE_MS = 160L;
    public static final long DURATION_FAST_MS = 140L;
    public static final long DURATION_MEDIUM_MS = 240L;
    public static final long DURATION_PROGRESS_MS = 420L;

    private static final DecelerateInterpolator EASE_OUT = new DecelerateInterpolator();

    private MotionUtils() {}

    /**
     * Subtle tactile press feedback (GPU scale only) without interfering with click/ripple handling.
     */
    @SuppressLint("ClickableViewAccessibility")
    public static void attachPressFeedback(@NonNull View... views) {
        for (View view : views) {
            if (view == null) continue;
            view.setOnTouchListener((v, event) -> {
                if (!ValueAnimator.areAnimatorsEnabled()) {
                    return false;
                }
                int action = event.getActionMasked();
                if (action == MotionEvent.ACTION_DOWN) {
                    v.animate()
                            .scaleX(0.97f)
                            .scaleY(0.97f)
                            .setDuration(DURATION_PRESS_MS)
                            .setInterpolator(EASE_OUT)
                            .start();
                } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                    v.animate()
                            .scaleX(1f)
                            .scaleY(1f)
                            .setDuration(DURATION_RELEASE_MS)
                            .setInterpolator(EASE_OUT)
                            .start();
                }
                return false;
            });
        }
    }

    /**
     * Smooth fade + short vertical lift entrance capped well below sluggish thresholds.
     */
    public static void animateFadeRiseIn(@NonNull View view, long startDelayMs) {
        if (!ValueAnimator.areAnimatorsEnabled()) {
            view.setAlpha(1f);
            view.setTranslationY(0f);
            return;
        }
        float offsetPx = 14f * view.getResources().getDisplayMetrics().density;
        view.setAlpha(0f);
        view.setTranslationY(offsetPx);
        view.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(Math.min(startDelayMs, 260L))
                .setDuration(DURATION_MEDIUM_MS)
                .setInterpolator(EASE_OUT)
                .start();
    }

    /**
     * Crossfades toolbar/header labels smoothly when navigating between destinations.
     */
    public static void animateTitleChange(@NonNull TextView view, @NonNull CharSequence nextText) {
        if (nextText.equals(view.getText())) {
            return;
        }
        if (!ValueAnimator.areAnimatorsEnabled()) {
            view.setText(nextText);
            return;
        }
        view.animate().cancel();
        view.animate()
                .alpha(0f)
                .setDuration(90L)
                .withEndAction(() -> {
                    view.setText(nextText);
                    view.animate()
                            .alpha(1f)
                            .setDuration(140L)
                            .setInterpolator(EASE_OUT)
                            .start();
                })
                .start();
    }

    public static void animateProgress(@NonNull ProgressBar bar, int target) {
        int clamped = Math.max(0, Math.min(bar.getMax(), target));
        if (!ValueAnimator.areAnimatorsEnabled()) {
            bar.setProgress(clamped);
            return;
        }
        ObjectAnimator animator = ObjectAnimator.ofInt(bar, "progress", bar.getProgress(), clamped);
        animator.setDuration(DURATION_PROGRESS_MS);
        animator.setInterpolator(EASE_OUT);
        animator.start();
    }

    public static void animateCountUp(@NonNull TextView view, int target, @NonNull String suffix) {
        if (!ValueAnimator.areAnimatorsEnabled() || target <= 0) {
            view.setText(target + suffix);
            return;
        }
        ValueAnimator animator = ValueAnimator.ofInt(0, target);
        animator.setDuration(DURATION_PROGRESS_MS);
        animator.setInterpolator(EASE_OUT);
        animator.addUpdateListener(anim -> view.setText(anim.getAnimatedValue() + suffix));
        animator.start();
    }

    /**
     * Applies a one-shot staggered rise/fade animation to a RecyclerView's initial layout pass.
     */
    public static void scheduleListStagger(@NonNull RecyclerView recyclerView) {
        if (!ValueAnimator.areAnimatorsEnabled()) {
            return;
        }
        LayoutAnimationController controller =
                AnimationUtils.loadLayoutAnimation(recyclerView.getContext(), R.anim.layout_anim_list_stagger);
        recyclerView.setLayoutAnimation(controller);
        recyclerView.scheduleLayoutAnimation();
    }
}
