package app.matrixrain;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.preference.PreferenceManager;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SwitchCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import java.util.Locale;

public class SettingsActivity extends AppCompatActivity {

    private SeekBar seekDensity, seekSpeed;
    private SwitchCompat switchVirus, switchGold, switchMessages, switchDepth, switchGlitch, switchTouch;
    private MatrixRainView previewRain;
    private FrameLayout previewFrame;
    private TextView previewSpeedBadge, valueDensity, valueSpeed, powerSaveHint;
    private String selectedTheme = RainPreferences.DEFAULT_THEME;

    private static class ThemeDotView {
        final String themeKey;
        final FrameLayout btn;
        final View ring;
        final View dot;

        ThemeDotView(String themeKey, FrameLayout btn, View ring, View dot) {
            this.themeKey = themeKey;
            this.btn = btn;
            this.ring = ring;
            this.dot = dot;
        }
    }

    private ThemeDotView[] themeViews;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Edge-to-edge pitch-black window
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);

        WindowInsetsControllerCompat insetsController = WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        if (insetsController != null) {
            insetsController.setAppearanceLightStatusBars(false);
            insetsController.setAppearanceLightNavigationBars(false);
        }

        setContentView(R.layout.activity_settings);

        // Apply safe status bar and navigation bar insets across pinned header and scrollable content
        View headerContainer = findViewById(R.id.settings_header_container);
        View contentContainer = findViewById(R.id.settings_content_container);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.root_settings), (view, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            float density = getResources().getDisplayMetrics().density;
            int horizontalPadding = (int) (24 * density);
            if (headerContainer != null) {
                headerContainer.setPadding(
                        systemBars.left + horizontalPadding,
                        systemBars.top + (int) (16 * density),
                        systemBars.right + horizontalPadding,
                        (int) (12 * density));
            }
            if (contentContainer != null) {
                contentContainer.setPadding(
                        systemBars.left + horizontalPadding,
                        (int) (12 * density),
                        systemBars.right + horizontalPadding,
                        systemBars.bottom + (int) (24 * density));
            }
            return insets;
        });

        previewFrame = findViewById(R.id.settings_preview_frame);
        previewRain = findViewById(R.id.settings_preview_rain);
        previewSpeedBadge = findViewById(R.id.preview_speed_badge);
        valueDensity = findViewById(R.id.value_density);
        valueSpeed = findViewById(R.id.value_speed);
        powerSaveHint = findViewById(R.id.text_power_save_hint);

        if (previewRain != null) {
            previewRain.setPreviewScale(0.7f);
        }

        seekDensity = findViewById(R.id.seekbar_density);
        seekSpeed = findViewById(R.id.seekbar_speed);
        switchVirus = findViewById(R.id.switch_virus);
        switchGold = findViewById(R.id.switch_gold);
        switchMessages = findViewById(R.id.switch_messages);
        switchDepth = findViewById(R.id.switch_depth);
        switchGlitch = findViewById(R.id.switch_glitch);
        switchTouch = findViewById(R.id.switch_touch);
        Button btnApply = findViewById(R.id.btn_apply);

        // Load current settings
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(this);
        int savedDensityProgress = prefs.getInt(RainPreferences.KEY_DENSITY, RainPreferences.DEFAULT_DENSITY_PROGRESS);
        seekDensity.setProgress(savedDensityProgress);
        updateDensityLabel(savedDensityProgress);

        int savedSpeedProgress = prefs.getInt(RainPreferences.KEY_SPEED, RainPreferences.DEFAULT_SPEED_PROGRESS);
        seekSpeed.setProgress(savedSpeedProgress);
        updateSpeedLabel(savedSpeedProgress);

        attachScrollSafeSliderTouch(seekDensity);
        attachScrollSafeSliderTouch(seekSpeed);

        // Live change listeners for SeekBars to persist and update preview while dragging
        seekDensity.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) {
                    updateDensityLabel(progress);
                    if (previewRain != null) {
                        previewRain.setDensityProgress(progress);
                    }
                    prefs.edit().putInt(RainPreferences.KEY_DENSITY, progress).apply();
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                int progress = seekBar.getProgress();
                updateDensityLabel(progress);
                if (previewRain != null) {
                    previewRain.setDensityProgress(progress);
                }
                prefs.edit().putInt(RainPreferences.KEY_DENSITY, progress).apply();
            }
        });

        seekSpeed.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) {
                    updateSpeedLabel(progress);
                    if (previewRain != null) {
                        previewRain.setSpeedProgress(progress);
                    }
                    prefs.edit().putInt(RainPreferences.KEY_SPEED, progress).apply();
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                int progress = seekBar.getProgress();
                updateSpeedLabel(progress);
                if (previewRain != null) {
                    previewRain.setSpeedProgress(progress);
                }
                prefs.edit().putInt(RainPreferences.KEY_SPEED, progress).apply();
            }
        });

        // Live change listeners for switches to persist immediately and update preview
        bindSwitch(switchVirus, prefs, RainPreferences.KEY_VIRUS);
        bindSwitch(switchGold, prefs, RainPreferences.KEY_GOLD);
        bindSwitch(switchMessages, prefs, RainPreferences.KEY_MESSAGES);
        bindSwitch(switchDepth, prefs, RainPreferences.KEY_DEPTH);
        bindSwitch(switchGlitch, prefs, RainPreferences.KEY_GLITCH);
        bindSwitch(switchTouch, prefs, RainPreferences.KEY_TOUCH);

        // Setup 6-color theme dots selector
        setupThemeSelector(prefs);

        btnApply.setOnClickListener(v -> {
            saveSettings();
            Toast.makeText(this, "Settings Saved", Toast.LENGTH_SHORT).show();
            finish();
        });

        TextView footerText = findViewById(R.id.text_footer_credits);
        if (footerText != null) {
            try {
                PackageInfo pkgInfo = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
                        ? getPackageManager().getPackageInfo(getPackageName(), PackageManager.PackageInfoFlags.of(0))
                        : getPackageManager().getPackageInfo(getPackageName(), 0);
                if (pkgInfo != null && pkgInfo.versionName != null && !pkgInfo.versionName.isEmpty()) {
                    footerText.setText("// SUBSTRATA LABS • v" + pkgInfo.versionName);
                }
            } catch (Exception ignored) {
            }
        }

        View footerCredits = findViewById(R.id.footer_credits);
        if (footerCredits != null) {
            footerCredits.setOnClickListener(v -> {
                try {
                    Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/kush-chou/matrixrain"));
                    startActivity(intent);
                } catch (Exception ignored) {
                }
            });
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private void attachScrollSafeSliderTouch(SeekBar seekBar) {
        seekBar.setOnTouchListener((v, event) -> {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                v.getParent().requestDisallowInterceptTouchEvent(true);
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                v.getParent().requestDisallowInterceptTouchEvent(false);
            }
            return false;
        });
    }

    private void bindSwitch(SwitchCompat sw, SharedPreferences prefs, String key) {
        sw.setChecked(prefs.getBoolean(key, true));
        sw.setOnCheckedChangeListener((buttonView, isChecked) -> {
            prefs.edit().putBoolean(key, isChecked).apply();
            if (previewRain != null) {
                previewRain.reloadPreferences();
            }
        });
    }

    private void updateDensityLabel(int progress) {
        if (valueDensity != null) {
            valueDensity.setText(progress + "%");
        }
    }

    private void updateSpeedLabel(int progress) {
        float mult = RainPreferences.calculateSpeedMultiplier(progress);
        if (valueSpeed != null) {
            valueSpeed.setText(String.format(Locale.US, "%d%% • %.1fx", progress, mult));
        }
        if (previewSpeedBadge != null) {
            previewSpeedBadge.setText(String.format(Locale.US, "LIVE • %.1fx", mult));
        }
    }

    private void updatePowerSaveHint() {
        if (powerSaveHint == null) return;
        PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
        boolean powerSave = pm != null && pm.isPowerSaveMode();
        powerSaveHint.setVisibility(powerSave ? View.VISIBLE : View.GONE);
    }

    private void setupThemeSelector(SharedPreferences prefs) {
        selectedTheme = prefs.getString(RainPreferences.KEY_THEME, RainPreferences.DEFAULT_THEME);

        themeViews = new ThemeDotView[] {
            new ThemeDotView(RainPreferences.THEME_CLASSIC, findViewById(R.id.btn_theme_classic), findViewById(R.id.ring_theme_classic), findViewById(R.id.dot_theme_classic)),
            new ThemeDotView(RainPreferences.THEME_CYAN, findViewById(R.id.btn_theme_cyan), findViewById(R.id.ring_theme_cyan), findViewById(R.id.dot_theme_cyan)),
            new ThemeDotView(RainPreferences.THEME_CRIMSON, findViewById(R.id.btn_theme_crimson), findViewById(R.id.ring_theme_crimson), findViewById(R.id.dot_theme_crimson)),
            new ThemeDotView(RainPreferences.THEME_AMBER, findViewById(R.id.btn_theme_amber), findViewById(R.id.ring_theme_amber), findViewById(R.id.dot_theme_amber)),
            new ThemeDotView(RainPreferences.THEME_VIOLET, findViewById(R.id.btn_theme_violet), findViewById(R.id.ring_theme_violet), findViewById(R.id.dot_theme_violet)),
            new ThemeDotView(RainPreferences.THEME_MONOCHROME, findViewById(R.id.btn_theme_monochrome), findViewById(R.id.ring_theme_monochrome), findViewById(R.id.dot_theme_monochrome))
        };

        float density = getResources().getDisplayMetrics().density;
        int strokeWidth = Math.max(2, Math.round(2.5f * density));

        for (ThemeDotView item : themeViews) {
            RainPreferences.Palette palette = RainPreferences.getPalette(item.themeKey);

            // Circular inner color dot
            GradientDrawable dotDrawable = new GradientDrawable();
            dotDrawable.setShape(GradientDrawable.OVAL);
            dotDrawable.setColor(palette.textColor);
            item.dot.setBackground(dotDrawable);

            // Outer radiant glow/stroke ring
            GradientDrawable ringDrawable = new GradientDrawable();
            ringDrawable.setShape(GradientDrawable.OVAL);
            ringDrawable.setColor(Color.TRANSPARENT);
            ringDrawable.setStroke(strokeWidth, palette.glowColor);
            item.ring.setBackground(ringDrawable);

            item.btn.setOnClickListener(v -> selectTheme(item.themeKey));
        }

        updateThemeSelectionUI();
    }

    private void selectTheme(String themeKey) {
        this.selectedTheme = themeKey;
        updateThemeSelectionUI();
        if (previewRain != null) {
            previewRain.setThemeKey(themeKey);
        }

        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(this);
        prefs.edit().putString(RainPreferences.KEY_THEME, themeKey).apply();
    }

    private void updateThemeSelectionUI() {
        if (themeViews == null) return;

        for (ThemeDotView item : themeViews) {
            boolean isSelected = item.themeKey.equals(selectedTheme);
            item.ring.setVisibility(isSelected ? View.VISIBLE : View.INVISIBLE);
            item.btn.setScaleX(isSelected ? 1.08f : 1.0f);
            item.btn.setScaleY(isSelected ? 1.08f : 1.0f);
        }

        RainPreferences.Palette palette = RainPreferences.getPalette(selectedTheme);
        TextView prompt = findViewById(R.id.settings_prompt);
        TextView title = findViewById(R.id.settings_title);
        if (prompt != null) {
            prompt.setTextColor(palette.textColor);
        }
        if (title != null) {
            title.setTextColor(palette.textColor);
            title.setShadowLayer(12, 0, 0, palette.glowColor);
        }
        if (valueDensity != null) {
            valueDensity.setTextColor(palette.textColor);
        }
        if (valueSpeed != null) {
            valueSpeed.setTextColor(palette.textColor);
        }
        if (previewSpeedBadge != null) {
            previewSpeedBadge.setTextColor(palette.textColor);
        }
        if (previewFrame != null) {
            float density = getResources().getDisplayMetrics().density;
            int borderStroke = Math.max(1, Math.round(density));
            int borderColor = Color.argb(
                    115,
                    Color.red(palette.glowColor),
                    Color.green(palette.glowColor),
                    Color.blue(palette.glowColor));
            GradientDrawable frameBg = new GradientDrawable();
            frameBg.setColor(Color.BLACK);
            frameBg.setStroke(borderStroke, borderColor);
            previewFrame.setBackground(frameBg);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        updatePowerSaveHint();
        if (previewRain != null) {
            previewRain.reloadPreferences();
            previewRain.startAnimation();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (previewRain != null) {
            previewRain.stopAnimation();
        }
        saveSettings();
    }

    private void saveSettings() {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(this);
        SharedPreferences.Editor editor = prefs.edit();

        editor.putString(RainPreferences.KEY_THEME, selectedTheme);
        editor.putInt(RainPreferences.KEY_DENSITY, seekDensity.getProgress());
        editor.putInt(RainPreferences.KEY_SPEED, seekSpeed.getProgress());

        editor.putBoolean(RainPreferences.KEY_VIRUS, switchVirus.isChecked());
        editor.putBoolean(RainPreferences.KEY_GOLD, switchGold.isChecked());
        editor.putBoolean(RainPreferences.KEY_MESSAGES, switchMessages.isChecked());
        editor.putBoolean(RainPreferences.KEY_DEPTH, switchDepth.isChecked());
        editor.putBoolean(RainPreferences.KEY_GLITCH, switchGlitch.isChecked());
        editor.putBoolean(RainPreferences.KEY_TOUCH, switchTouch.isChecked());

        editor.apply();
    }
}
