package app.matrixrain;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Unit tests for RainPreferences conversion formulas, default values, and theme palettes.
 */
public class RainPreferencesTest {

    @Test
    public void testCalculateStepIntervalMsBoundsAndMilestones() {
        // Lower bounds and negative inputs clamped to 0 -> 180.0ms
        assertEquals("Step interval for -50% should be clamped to 180.0ms", 180.0, RainPreferences.calculateStepIntervalMs(-50), 1e-6);
        assertEquals("Step interval for -1% should be clamped to 180.0ms", 180.0, RainPreferences.calculateStepIntervalMs(-1), 1e-6);

        // Progress milestones: 0, 50, 70, 100
        assertEquals("Step interval at 0% should be 180.0ms (slow drift)", 180.0, RainPreferences.calculateStepIntervalMs(0), 1e-6);
        assertEquals("Step interval at 50% should match exponential midpoint (~52ms)",
                180.0 * Math.pow(15.0 / 180.0, 0.5), RainPreferences.calculateStepIntervalMs(50), 1e-6);
        assertEquals(52L, Math.round(RainPreferences.calculateStepIntervalMs(50)));
        assertEquals(32L, Math.round(RainPreferences.calculateStepIntervalMs(70)));
        assertEquals("Step interval at 100% should be 15.0ms (blazing fast cascade)", 15.0, RainPreferences.calculateStepIntervalMs(100), 1e-6);

        // Upper bounds > 100 clamped to 100 -> 15.0ms
        assertEquals("Step interval for 101% should be clamped to 15.0ms", 15.0, RainPreferences.calculateStepIntervalMs(101), 1e-6);
        assertEquals("Step interval for 200% should be clamped to 15.0ms", 15.0, RainPreferences.calculateStepIntervalMs(200), 1e-6);
    }

    @Test
    public void testExponentialSpeedCurveMonotonicity() {
        for (int p = 0; p < 100; p++) {
            double current = RainPreferences.calculateStepIntervalMs(p);
            double next = RainPreferences.calculateStepIntervalMs(p + 1);
            assertTrue("Step interval must strictly decrease from " + p + "% to " + (p + 1) + "%", current > next);
        }

        double expectedDecadeRatio = Math.pow(RainPreferences.MAX_STEP_INTERVAL_MS / RainPreferences.MIN_STEP_INTERVAL_MS, 0.1);
        for (int p = 0; p <= 90; p += 10) {
            double ratio = RainPreferences.calculateStepIntervalMs(p) / RainPreferences.calculateStepIntervalMs(p + 10);
            assertEquals("Perceptual 10% notch ratio must stay constant", expectedDecadeRatio, ratio, 1e-6);
        }
    }

    @Test
    public void testSpeedMultiplierAndPowerSaveScaling() {
        assertEquals("Default 70% must correspond to 1.0x multiplier", 1.0f, RainPreferences.calculateSpeedMultiplier(70), 1e-4f);
        assertTrue("0% multiplier should be < 0.25x", RainPreferences.calculateSpeedMultiplier(0) < 0.25f);
        assertTrue("100% multiplier should be > 2.0x", RainPreferences.calculateSpeedMultiplier(100) > 2.0f);

        for (int p = 0; p < 100; p++) {
            double baseCur = RainPreferences.calculateStepIntervalMs(p);
            double baseNext = RainPreferences.calculateStepIntervalMs(p + 1);
            double psCur = RainPreferences.calculateEffectiveStepIntervalMs(baseCur, true);
            double psNext = RainPreferences.calculateEffectiveStepIntervalMs(baseNext, true);
            assertEquals("Power save interval must be 2x base interval", baseCur * 2.0, psCur, 1e-6);
            assertTrue("Power save mode must remain strictly monotonic without a flat clamp", psCur > psNext);
        }
    }

    @Test
    public void testCalculateFontSize() {
        // Lower bounds and negative inputs clamped to 0 -> 28
        assertEquals("Font size for -50% should be clamped to 28", 28, RainPreferences.calculateFontSize(-50));
        assertEquals("Font size for -1% should be clamped to 28", 28, RainPreferences.calculateFontSize(-1));

        // Progress milestones: 0, 50, 70, 100
        assertEquals("Font size at 0% should be 28", 28, RainPreferences.calculateFontSize(0));
        assertEquals("Font size at 50% should be 42", 42, RainPreferences.calculateFontSize(50));
        assertEquals("Font size at 70% should be 47", 47, RainPreferences.calculateFontSize(70));
        assertEquals("Font size at 100% should be 56", 56, RainPreferences.calculateFontSize(100));

        // Upper bounds > 100 clamped to 100 -> 56
        assertEquals("Font size for 101% should be clamped to 56", 56, RainPreferences.calculateFontSize(101));
        assertEquals("Font size for 200% should be clamped to 56", 56, RainPreferences.calculateFontSize(200));
    }

    @Test
    public void testDefaultPreferencesInstance() {
        RainPreferences prefs = new RainPreferences();

        assertEquals(RainPreferences.DEFAULT_THEME, prefs.getCurrentTheme());
        assertEquals(RainPreferences.DEFAULT_SPEED_PROGRESS, prefs.getSpeedProgress());
        assertEquals(RainPreferences.calculateStepIntervalMs(RainPreferences.DEFAULT_SPEED_PROGRESS), prefs.getStepIntervalMs(), 1e-6);
        assertEquals(42, prefs.getFontSize());
        assertFalse(prefs.isThemeChanged());

        assertTrue(prefs.isVirusEnabled());
        assertTrue(prefs.isGoldEnabled());
        assertTrue(prefs.isMessagesEnabled());
        assertTrue(prefs.isDepthEnabled());
        assertTrue(prefs.isGlitchEnabled());
        assertTrue(prefs.isTouchEnabled());
    }

    @Test
    public void testSettersAndGetters() {
        RainPreferences prefs = new RainPreferences();

        prefs.setFontSize(30);
        assertEquals(30, prefs.getFontSize());

        prefs.setCurrentTheme(RainPreferences.THEME_CYAN);
        assertEquals(RainPreferences.THEME_CYAN, prefs.getCurrentTheme());
        assertTrue(prefs.isThemeChanged());

        prefs.setVirusEnabled(false);
        assertFalse(prefs.isVirusEnabled());

        prefs.setGoldEnabled(false);
        assertFalse(prefs.isGoldEnabled());

        prefs.setMessagesEnabled(false);
        assertFalse(prefs.isMessagesEnabled());

        prefs.setDepthEnabled(false);
        assertFalse(prefs.isDepthEnabled());

        prefs.setGlitchEnabled(false);
        assertFalse(prefs.isGlitchEnabled());

        prefs.setTouchEnabled(false);
        assertFalse(prefs.isTouchEnabled());
    }

    @Test
    public void testThemePalettes() {
        String[] themes = {
                RainPreferences.THEME_CLASSIC,
                RainPreferences.THEME_CYAN,
                RainPreferences.THEME_CRIMSON,
                RainPreferences.THEME_AMBER,
                RainPreferences.THEME_VIOLET,
                RainPreferences.THEME_MONOCHROME
        };

        for (String theme : themes) {
            RainPreferences.Palette palette = RainPreferences.getPalette(theme);
            assertNotNull("Palette for " + theme + " must not be null", palette);
            assertEquals(theme, palette.name);
        }

        // Null and unknown fall back to CLASSIC
        RainPreferences.Palette nullPalette = RainPreferences.getPalette(null);
        assertNotNull(nullPalette);
        assertEquals(RainPreferences.THEME_CLASSIC, nullPalette.name);

        RainPreferences.Palette unknownPalette = RainPreferences.getPalette("unknown_theme");
        assertNotNull(unknownPalette);
        assertEquals(RainPreferences.THEME_CLASSIC, unknownPalette.name);
    }

    @Test
    public void testSetSpeedProgressClampingAndSync() {
        RainPreferences prefs = new RainPreferences();

        int[] inputs = {-25, 0, 50, 100, 250};
        int[] expectedProgress = {0, 0, 50, 100, 100};
        for (int i = 0; i < inputs.length; i++) {
            prefs.setSpeedProgress(inputs[i]);
            assertEquals(expectedProgress[i], prefs.getSpeedProgress());
            assertEquals(RainPreferences.calculateStepIntervalMs(expectedProgress[i]), prefs.getStepIntervalMs(), 1e-6);
        }
    }

    @Test
    public void testCalculateEffectiveStepIntervalNormalAndClamping() {
        assertEquals(32.0, RainPreferences.calculateEffectiveStepIntervalMs(32.0, false), 1e-6);
        assertEquals(1.0, RainPreferences.calculateEffectiveStepIntervalMs(0.0, false), 1e-6);
        assertEquals(1.0, RainPreferences.calculateEffectiveStepIntervalMs(-15.0, false), 1e-6);
        assertEquals(2.0, RainPreferences.calculateEffectiveStepIntervalMs(0.0, true), 1e-6);
    }

    @Test
    public void testCalculateSpeedMultiplierClamping() {
        assertEquals(RainPreferences.calculateSpeedMultiplier(0), RainPreferences.calculateSpeedMultiplier(-50), 1e-6f);
        assertEquals(RainPreferences.calculateSpeedMultiplier(100), RainPreferences.calculateSpeedMultiplier(200), 1e-6f);
    }

    @Test
    public void testLoadNullSharedPreferencesIsNoOp() {
        RainPreferences prefs = new RainPreferences();
        prefs.setCurrentTheme(RainPreferences.THEME_CYAN);
        prefs.setSpeedProgress(90);
        prefs.setFontSize(36);

        assertFalse(prefs.load(null));
        assertEquals(RainPreferences.THEME_CYAN, prefs.getCurrentTheme());
        assertEquals(90, prefs.getSpeedProgress());
        assertEquals(36, prefs.getFontSize());
    }
}
