package com.example.knowledgeatlas;

import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.ActionBarDrawerToggle;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.appcompat.widget.Toolbar;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.fragment.app.Fragment;

import com.example.knowledgeatlas.fragments.AtlasFragment;
import com.example.knowledgeatlas.fragments.FavoritesFragment;
import com.example.knowledgeatlas.fragments.HomeFragment;
import com.example.knowledgeatlas.fragments.ProfileFragment;
import com.example.knowledgeatlas.fragments.ProgressFragment;
import com.example.knowledgeatlas.fragments.SearchFragment;
import com.example.knowledgeatlas.utils.AttachmentUtils;
import com.example.knowledgeatlas.utils.AuthHelper;
import com.example.knowledgeatlas.utils.MotionUtils;
import com.example.knowledgeatlas.utils.ThemeUtils;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.navigation.NavigationView;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

public class MainActivity extends AppCompatActivity implements NavigationView.OnNavigationItemSelectedListener {

    private DrawerLayout drawerLayout;
    private NavigationView navigationView;
    private BottomNavigationView bottomNavigationView;
    private TextView toolbarTitle;
    private int appliedTheme;
    private int currentTabIndex = -1;
    private boolean showingFavorites = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        appliedTheme = ThemeUtils.getTheme(this);
        ThemeUtils.applyTheme(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayShowTitleEnabled(false);
        }

        drawerLayout = findViewById(R.id.drawer_layout);
        toolbarTitle = findViewById(R.id.toolbar_title_main);
        navigationView = findViewById(R.id.navigation_view);
        navigationView.setNavigationItemSelectedListener(this);
        refreshDrawerHeader();

        ActionBarDrawerToggle toggle = new ActionBarDrawerToggle(this, drawerLayout, toolbar,
                R.string.navigation_drawer_open, R.string.navigation_drawer_close);
        int onPrimaryColor = MaterialColors.getColor(toolbar, com.google.android.material.R.attr.colorOnPrimary);
        toggle.getDrawerArrowDrawable().setColor(onPrimaryColor);
        if (toolbar.getOverflowIcon() != null) {
            android.graphics.drawable.Drawable overflow = DrawableCompat.wrap(toolbar.getOverflowIcon().mutate());
            DrawableCompat.setTint(overflow, onPrimaryColor);
            toolbar.setOverflowIcon(overflow);
        }
        drawerLayout.addDrawerListener(toggle);
        toggle.syncState();

        bottomNavigationView = findViewById(R.id.bottom_navigation);
        bottomNavigationView.setOnItemSelectedListener(item -> selectBottomNavItem(item.getItemId()));
        bottomNavigationView.setOnItemReselectedListener(item -> {
            if (showingFavorites) {
                selectBottomNavItem(item.getItemId());
            }
        });

        getOnBackPressedDispatcher().addCallback(this, new androidx.activity.OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (drawerLayout.isDrawerOpen(GravityCompat.START)) {
                    drawerLayout.closeDrawer(GravityCompat.START);
                } else {
                    setEnabled(false);
                    getOnBackPressedDispatcher().onBackPressed();
                    setEnabled(true);
                }
            }
        });

        // Open straight to the interactive knowledge map after Splash
        if (savedInstanceState == null) {
            bottomNavigationView.setSelectedItemId(R.id.nav_atlas);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (ThemeUtils.getTheme(this) != appliedTheme) {
            recreate();
            return;
        }
        refreshDrawerHeader();
    }

    private void refreshDrawerHeader() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null || navigationView == null || navigationView.getHeaderCount() == 0) {
            return;
        }
        View headerView = navigationView.getHeaderView(0);
        TextView emailText = headerView.findViewById(R.id.text_header_email);
        ImageView profileImage = headerView.findViewById(R.id.image_header_profile);

        if (emailText != null) {
            emailText.setText(user.getEmail());
        }
        if (profileImage != null) {
            AttachmentUtils.bindProfilePhoto(
                    this,
                    profileImage,
                    user.getUid(),
                    user.getPhotoUrl(),
                    R.drawable.logo
            );
        }
    }

    private boolean selectBottomNavItem(int itemId) {
        Fragment selectedFragment = null;
        String title = getString(R.string.app_name);
        int nextTabIndex = currentTabIndex;
        if (itemId == R.id.nav_home) {
            selectedFragment = new HomeFragment();
            title = "Home";
            nextTabIndex = 0;
        } else if (itemId == R.id.nav_atlas) {
            selectedFragment = new AtlasFragment();
            title = getString(R.string.app_name);
            nextTabIndex = 1;
        } else if (itemId == R.id.nav_search) {
            selectedFragment = new SearchFragment();
            title = "Search";
            nextTabIndex = 2;
        } else if (itemId == R.id.nav_progress) {
            selectedFragment = new ProgressFragment();
            title = "Progress";
            nextTabIndex = 3;
        } else if (itemId == R.id.nav_profile) {
            selectedFragment = new ProfileFragment();
            title = "Profile";
            nextTabIndex = 4;
        }

        if (selectedFragment != null) {
            boolean wasDifferentTab = (nextTabIndex != currentTabIndex) || showingFavorites;
            int prevTabIndex = currentTabIndex;
            showingFavorites = false;
            currentTabIndex = nextTabIndex;
            if (toolbarTitle != null) {
                MotionUtils.animateTitleChange(toolbarTitle, title);
            }
            Menu menu = bottomNavigationView.getMenu();
            menu.setGroupCheckable(0, true, true);
            MenuItem selectedItem = menu.findItem(itemId);
            if (selectedItem != null) {
                selectedItem.setChecked(true);
            }
            if (wasDifferentTab) {
                replaceFragment(selectedFragment, prevTabIndex, nextTabIndex);
            }
        }
        return true;
    }

    private void clearBottomNavSelection() {
        Menu menu = bottomNavigationView.getMenu();
        menu.setGroupCheckable(0, true, false);
        for (int i = 0; i < menu.size(); i++) {
            menu.getItem(i).setChecked(false);
        }
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.main_menu, menu);
        return true;
    }

    @Override
    public boolean onPrepareOptionsMenu(Menu menu) {
        MenuItem themeItem = menu.findItem(R.id.action_theme);
        if (themeItem != null) {
            boolean isDark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                    == Configuration.UI_MODE_NIGHT_YES;
            themeItem.setIcon(isDark ? R.drawable.ic_light_mode : R.drawable.ic_theme_mode);
            themeItem.setTitle(isDark ? R.string.menu_switch_light : R.string.menu_switch_dark);
        }
        return super.onPrepareOptionsMenu(menu);
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == R.id.action_theme) {
            int nightMask = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
            int nextMode = (nightMask == Configuration.UI_MODE_NIGHT_YES)
                    ? AppCompatDelegate.MODE_NIGHT_NO
                    : AppCompatDelegate.MODE_NIGHT_YES;
            ThemeUtils.setNightMode(this, nextMode);
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    @Override
    public boolean onNavigationItemSelected(@NonNull MenuItem item) {
        int id = item.getItemId();

        if (id == R.id.nav_dashboard) {
            startActivity(new Intent(this, DashboardActivity.class));
        } else if (id == R.id.nav_flashcards) {
            startActivity(new Intent(this, FlashcardsActivity.class));
        } else if (id == R.id.nav_home_drawer) {
            bottomNavigationView.setSelectedItemId(R.id.nav_atlas);
        } else if (id == R.id.nav_favorites) {
            showingFavorites = true;
            clearBottomNavSelection();
            if (toolbarTitle != null) {
                MotionUtils.animateTitleChange(toolbarTitle, "Favorites");
            }
            replaceFragment(new FavoritesFragment(), -1, -1);
        } else if (id == R.id.nav_statistics) {
            bottomNavigationView.setSelectedItemId(R.id.nav_progress);
        } else if (id == R.id.nav_settings) {
            startActivity(new Intent(this, SettingsActivity.class));
        } else if (id == R.id.nav_about) {
            showAboutDialog();
        } else if (id == R.id.nav_logout) {
            AuthHelper.signOut(this);
        } else if (id == R.id.nav_exit) {
            showExitConfirmation();
        }

        drawerLayout.closeDrawer(GravityCompat.START);
        return true;
    }

    private void replaceFragment(Fragment fragment, int fromIndex, int toIndex) {
        if (fragment != null) {
            androidx.fragment.app.FragmentTransaction tx = getSupportFragmentManager().beginTransaction();
            if (android.animation.ValueAnimator.areAnimatorsEnabled()) {
                if (fromIndex >= 0 && toIndex >= 0 && fromIndex != toIndex) {
                    if (toIndex > fromIndex) {
                        tx.setCustomAnimations(R.anim.anim_nav_enter_right, R.anim.anim_nav_exit_left);
                    } else {
                        tx.setCustomAnimations(R.anim.anim_nav_enter_left, R.anim.anim_nav_exit_right);
                    }
                } else {
                    tx.setCustomAnimations(android.R.anim.fade_in, android.R.anim.fade_out);
                }
            }
            tx.replace(R.id.nav_host_fragment, fragment).commit();
        }
    }

    private void showAboutDialog() {
        String version = "1.0";
        try {
            PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
            if (info.versionName != null) {
                version = info.versionName;
            }
        } catch (PackageManager.NameNotFoundException ignored) {
            // Use fallback version string
        }
        new AlertDialog.Builder(this)
                .setTitle("About " + getString(R.string.app_name))
                .setMessage("Version " + version + "\n\nOrganize topics, notes, attachments, and learning progress in an interactive knowledge map.")
                .setPositiveButton("OK", null)
                .show();
    }

    private void showExitConfirmation() {
        new AlertDialog.Builder(this)
                .setTitle("Exit App")
                .setMessage("Are you sure you want to exit?")
                .setPositiveButton("Yes", (dialog, which) -> finish())
                .setNegativeButton("No", null)
                .show();
    }
}