package com.example.knowledgeatlas;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.ImageView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowInsetsControllerCompat;

import com.example.knowledgeatlas.utils.ThemeUtils;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

public class SplashActivity extends AppCompatActivity {

    // Skips replaying the splash animation when the already-open app process is resumed
    private static boolean hasShownSplashInProcess = false;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable navigateRunnable = this::navigateNext;

    private void navigateNext() {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        hasShownSplashInProcess = true;
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        Intent next = user != null
                ? new Intent(SplashActivity.this, MainActivity.class)
                : new Intent(SplashActivity.this, LoginActivity.class);
        if (user != null) {
            next.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        }
        startActivity(next);
        overridePendingTransition(0, 0);
        finish();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        // Avoid showing splash over an existing task when reopened from Launcher or Recents
        if (!isTaskRoot()) {
            Intent intent = getIntent();
            if (intent != null
                    && intent.hasCategory(Intent.CATEGORY_LAUNCHER)
                    && Intent.ACTION_MAIN.equals(intent.getAction())) {
                finish();
                return;
            }
        }

        ThemeUtils.applyTheme(this);
        super.onCreate(savedInstanceState);

        if (hasShownSplashInProcess) {
            navigateNext();
            return;
        }

        setContentView(R.layout.activity_splash);
        ThemeUtils.applySystemBarInsets(this);
        WindowInsetsControllerCompat controller = new WindowInsetsControllerCompat(getWindow(), getWindow().getDecorView());
        controller.setAppearanceLightStatusBars(false);
        controller.setAppearanceLightNavigationBars(false);

        ImageView logo = findViewById(R.id.logo);

        if (android.animation.ValueAnimator.areAnimatorsEnabled()) {
            logo.setAlpha(0f);
            logo.setScaleX(0.90f);
            logo.setScaleY(0.90f);
            logo.animate()
                    .alpha(1f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(680L)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator())
                    .start();
            handler.postDelayed(navigateRunnable, 1300L);
        } else {
            handler.postDelayed(navigateRunnable, 400L);
        }
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(navigateRunnable);
        super.onDestroy();
    }
}
