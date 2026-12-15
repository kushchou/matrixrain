package app.matrixrain;

import org.junit.Before;
import org.junit.Test;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Unit tests for RainSimulation running on pure JVM.
 */
public class RainSimulationTest {

    private RainSimulation simulation;
    private RainPreferences preferences;

    @Before
    public void setUp() {
        simulation = new RainSimulation();
        preferences = new RainPreferences();
    }

    @Test
    public void testInitialization() {
        int columns = 10;
        int rows = 20;
        simulation.resize(columns, rows, preferences);

        assertEquals("Column count must match requested size", columns, simulation.getColumnSize());
        assertEquals("Height rows must match requested size", rows, simulation.getHeightRows());

        for (int i = 0; i < columns; i++) {
            int dropY = simulation.getDropY(i);
            assertTrue("Drop Y must be within [0, rows): got " + dropY, dropY >= 0 && dropY < rows);

            int speed = simulation.getSpeed(i);
            assertTrue("Speed must be positive: got " + speed, speed >= 1);

            int frameCount = simulation.getFrameCount(i);
            assertTrue("Initial frameCount must equal speed: got " + frameCount, frameCount == speed);

            int type = simulation.getColumnType(i);
            assertTrue("Column type must be between 0 and 3: got " + type, type >= 0 && type <= 3);

            char c = simulation.getPreviousChar(i);
            assertFalse("Initial character should not be null char", c == '\0');
        }
    }

    @Test
    public void testStepAdvances() {
        int columns = 15;
        int rows = 25;
        simulation.resize(columns, rows, preferences);

        // Run multiple simulation steps and verify array bounds and continuous progression
        boolean anyColumnStepped = false;
        int steps = 100;

        for (int step = 0; step < steps; step++) {
            simulation.step(preferences);

            for (int i = 0; i < columns; i++) {
                int dropY = simulation.getDropY(i);
                assertTrue("Drop Y must be non-negative: got " + dropY, dropY >= 0);

                int type = simulation.getColumnType(i);
                assertTrue("Column type must be valid: got " + type, type >= 0 && type <= 3);

                char c = simulation.getPreviousChar(i);
                assertFalse("Previous char must not be null char", c == '\0');

                if (simulation.hasStepped(i)) {
                    anyColumnStepped = true;
                    char trail = simulation.getTrailChar(i);
                    assertFalse("Trail char must not be null char", trail == '\0');
                }
            }
        }

        assertTrue("Over " + steps + " steps, columns should have stepped and advanced", anyColumnStepped);
    }

    @Test
    public void testTouchDeflection() {
        int columns = 10;
        int rows = 20;
        simulation.resize(columns, rows, preferences);

        // Let simulation advance first so dropY > 0
        for (int i = 0; i < 20; i++) {
            simulation.step(preferences);
        }

        int targetCol = 3;
        simulation.deflect(targetCol, false);

        assertEquals("Deflected column dropY must reset to top (0)", 0, simulation.getDropY(targetCol));
        assertEquals("Deflected column speed must be 1", 1, simulation.getSpeed(targetCol));
        assertEquals("Deflected column frameCount must be 0", 0, simulation.getFrameCount(targetCol));
        assertEquals("Deflected column with enableGold=false must be normal type (0)", 0, simulation.getColumnType(targetCol));

        // Test boundary conditions: negative index or out of bounds index should not throw
        simulation.deflect(-1, false);
        simulation.deflect(100, false);
    }

    @Test
    public void testKatakanaCharGeneration() {
        int katakanaCount = 0;
        int digitCount = 0;
        int asciiCount = 0;
        int totalIterations = 10000;

        for (int i = 0; i < totalIterations; i++) {
            char c = simulation.getRandomMatrixChar();

            boolean isKatakana = (c >= 0xFF66 && c <= 0xFF9D);
            boolean isDigit = (c >= '0' && c <= '9');
            boolean isAscii = (c >= 0x21 && c <= 0x7A);

            assertTrue("Character must fall in Katakana, Digits, or ASCII range: code " + (int) c,
                    isKatakana || isDigit || isAscii);

            if (isKatakana) katakanaCount++;
            else if (isDigit) digitCount++;
            else if (isAscii) asciiCount++;
        }

        assertTrue("Should generate Katakana characters (expected ~60%): got " + katakanaCount, katakanaCount > 4000);
        assertTrue("Should generate digits (expected ~25%): got " + digitCount, digitCount > 1000);
        assertTrue("Should generate ASCII symbols (expected ~15%): got " + asciiCount, asciiCount > 500);
    }

    @Test
    public void testPreferencesDefaults() {
        RainPreferences prefs = new RainPreferences();
        assertEquals("Default speedProgress should be 70", RainPreferences.DEFAULT_SPEED_PROGRESS, prefs.getSpeedProgress());
        assertEquals("Default stepIntervalMs should match calculateStepIntervalMs(70)",
                RainPreferences.calculateStepIntervalMs(RainPreferences.DEFAULT_SPEED_PROGRESS), prefs.getStepIntervalMs(), 1e-6);
        assertEquals("Step interval at 0% should be 180.0ms", 180.0, RainPreferences.calculateStepIntervalMs(0), 1e-6);
        assertEquals("Step interval at 100% should be 15.0ms", 15.0, RainPreferences.calculateStepIntervalMs(100), 1e-6);
        assertTrue("Step interval should never exceed 180.0ms", RainPreferences.calculateStepIntervalMs(-10) <= 180.0);
        assertEquals("Default fontSize should be 42", 42, prefs.getFontSize());
        assertEquals("Font size at 0% should be 28", 28, RainPreferences.calculateFontSize(0));
        assertEquals("Font size at 100% should be 56", 56, RainPreferences.calculateFontSize(100));
        assertTrue("Virus should be enabled by default", prefs.isVirusEnabled());
        assertTrue("Gold should be enabled by default", prefs.isGoldEnabled());
        assertTrue("Messages should be enabled by default", prefs.isMessagesEnabled());
        assertTrue("Depth should be enabled by default", prefs.isDepthEnabled());
        assertTrue("Glitch should be enabled by default", prefs.isGlitchEnabled());
        assertTrue("Touch should be enabled by default", prefs.isTouchEnabled());
    }

    @Test
    public void testHiddenWordsConstants() {
        assertNotNull(RainSimulation.HIDDEN_WORDS);
        assertTrue(RainSimulation.HIDDEN_WORDS.length >= 5);
        Set<String> words = new HashSet<>();
        for (String w : RainSimulation.HIDDEN_WORDS) {
            words.add(w);
        }
        assertTrue(words.contains("MATRIX"));
        assertTrue(words.contains("NEO"));
    }

    @Test
    public void testResizeZeroOrNegativeDimensions() {
        simulation.resize(0, 0, preferences);
        assertEquals(0, simulation.getColumnSize());
        assertEquals(0, simulation.getHeightRows());

        simulation.resize(-5, -10, preferences);
        assertEquals(0, simulation.getColumnSize());
        assertEquals(0, simulation.getHeightRows());

        // Stepping empty simulation should not throw
        simulation.step(preferences);
    }

    @Test
    public void testFeatureTogglesDisableSpecialDropsAndGlitches() {
        RainSimulation seeded = new RainSimulation(new Random(42L));
        RainPreferences prefs = new RainPreferences();
        prefs.setVirusEnabled(false);
        prefs.setGoldEnabled(false);
        prefs.setDepthEnabled(false);
        prefs.setMessagesEnabled(false);
        prefs.setGlitchEnabled(false);

        int cols = 40;
        int rows = 30;
        seeded.resize(cols, rows, prefs);

        for (int step = 0; step < 200; step++) {
            seeded.step(prefs);
            assertFalse("Glitching must never occur when disabled", seeded.isGlitching());
            for (int i = 0; i < cols; i++) {
                assertEquals("All columns must be TYPE_NORMAL when special drops & depth are disabled",
                        RainSimulation.TYPE_NORMAL, seeded.getColumnType(i));
                assertFalse("Per-column glitch must be false when disabled", seeded.isGlitching(i));
                assertEquals("Hidden word index must stay -1 when messages are disabled",
                        -1, seeded.getWordActiveIndex(i));
            }
        }
    }

    @Test
    public void testDeflectWithGoldEnabled() {
        RainSimulation seeded = new RainSimulation(new Random(42L));
        seeded.resize(10, 20, preferences);

        boolean sawGold = false;
        for (int i = 0; i < 100; i++) {
            seeded.deflect(2, true);
            assertEquals(0, seeded.getDropY(2));
            assertEquals(-1, seeded.getLastDropY(2));
            assertEquals(1, seeded.getSpeed(2));
            assertEquals(0, seeded.getFrameCount(2));
            if (seeded.getColumnType(2) == RainSimulation.TYPE_GOLD) {
                sawGold = true;
            }
        }
        assertTrue("Deflect with enableGold=true should occasionally produce TYPE_GOLD", sawGold);

        for (int i = 0; i < 100; i++) {
            seeded.deflect(2, false);
            assertEquals(RainSimulation.TYPE_NORMAL, seeded.getColumnType(2));
        }
    }
}
