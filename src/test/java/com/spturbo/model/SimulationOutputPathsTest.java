package com.spturbo.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import org.junit.Test;

/**
 * 扁平 run 文件命名与输出路径规则自验证。
 */
public class SimulationOutputPathsTest {

    @Test
    public void defaultDirectoryUsesDatedResultsFolder() {
        Path desktop = Paths.get("home", "user", "Desktop");
        LocalDate date = LocalDate.of(2026, 12, 3);

        assertEquals(desktop.resolve("SPTurbo_results_20261203"),
                SimulationOutputPaths.defaultDirectory(desktop, date));
    }

    @Test
    public void windowsRegistryUsesStandardDesktopFromUserProfile() {
        String output = "HKEY_CURRENT_USER\\...\\User Shell Folders\n"
                + "    Desktop    REG_EXPAND_SZ    %USERPROFILE%/Desktop\n";
        Map<String, String> env = new HashMap<>();
        env.put("USERPROFILE", "home/user");

        assertEquals(Paths.get("home", "user", "Desktop"),
                SimulationOutputPaths.parseWindowsDesktopRegistry(output, env));
    }

    @Test
    public void xdgDesktopUsesLocalizedFolder() {
        String content = "XDG_DESKTOP_DIR=\"$HOME/桌面\"\n";
        Map<String, String> env = Collections.singletonMap("HOME", "home/user");

        assertEquals(Paths.get("home", "user", "桌面"),
                SimulationOutputPaths.parseXdgDesktopDir(content, env));
    }

    @Test
    public void expandEnvironmentVariablesSupportsAllForms() {
        Map<String, String> env = new HashMap<>();
        env.put("HOME", "home/user");
        env.put("OneDrive", "one/drive");

        assertEquals("home/user/a/one/drive/b/$UNSET",
                SimulationOutputPaths.expandEnvironmentVariables(
                        "${HOME}/a/%OneDrive%/b/$UNSET", env));
    }

    @Test
    public void preferenceValueIsDesktopRelativeWhenPossible() {
        Path desktop = Paths.get("home", "user", "Desktop");
        Path directory = desktop.resolve("SPTurbo_results_20261203");

        assertEquals("SPTurbo_results_20261203",
                SimulationOutputPaths.toPreferenceValue(desktop, directory));
    }

    @Test
    public void preferenceValueStaysAbsoluteOutsideDesktop() {
        Path desktop = Paths.get("home", "user", "Desktop");
        Path directory = Paths.get("data", "simulations");

        assertEquals(directory.toString(),
                SimulationOutputPaths.toPreferenceValue(desktop, directory));
    }

    @Test
    public void fromPreferenceResolvesRelativePathUnderDesktop() {
        Path desktop = Paths.get("home", "user", "Desktop");

        assertEquals(desktop.resolve("SPTurbo_results_20261203"),
                SimulationOutputPaths.fromPreferenceValue(
                        desktop, "SPTurbo_results_20261203"));
    }

    @Test
    public void normalizePreferencePathMigratesLegacyLayout() {
        Path desktop = Paths.get("home", "user", "Desktop").toAbsolutePath();
        LocalDate date = LocalDate.of(2026, 12, 3);
        Path legacy = desktop.resolve("SPTurbo").resolve("simulations");

        assertEquals(desktop.resolve("SPTurbo_results_20261203"),
                SimulationOutputPaths.normalizePreferencePath(
                        desktop, legacy, date));
    }

    @Test
    public void normalizePreferencePathUpdatesPreviousDatedFolder() {
        Path desktop = Paths.get("home", "user", "Desktop").toAbsolutePath();
        LocalDate date = LocalDate.of(2026, 12, 3);
        Path previous = desktop.resolve("SPTurbo_results_20261202");

        assertEquals(desktop.resolve("SPTurbo_results_20261203"),
                SimulationOutputPaths.normalizePreferencePath(
                        desktop, previous, date));
    }

    @Test
    public void runIdUsesFixedTimestamp() {
        LocalDateTime stamp = LocalDateTime.of(2026, 12, 3, 14, 20, 17);

        assertEquals("20261203_142017",
                SimulationOutputPaths.runId(stamp));
    }

    @Test
    public void uniqueRunIdAvoidsExistingFiles() throws Exception {
        Path base = Files.createTempDirectory("spt-flat");
        String id = "20261203_142017";
        try {
            Files.createFile(base.resolve(
                    SimulationOutputPaths.simulationTiffName(id)));
            assertEquals(id + "-2", SimulationOutputPaths.uniqueRunId(
                    base, LocalDateTime.of(2026, 12, 3, 14, 20, 17)));

            Files.createFile(base.resolve(
                    SimulationOutputPaths.simulationCsvName(id + "-2")));
            assertEquals(id + "-3", SimulationOutputPaths.uniqueRunId(
                    base, LocalDateTime.of(2026, 12, 3, 14, 20, 17)));
        } finally {
            for (String name : new String[] {
                    SimulationOutputPaths.simulationTiffName(id),
                    SimulationOutputPaths.simulationTiffName(id + "-2"),
                    SimulationOutputPaths.simulationCsvName(id + "-2"),
                    SimulationOutputPaths.simulationTiffName(id + "-3")
            }) {
                Files.deleteIfExists(base.resolve(name));
            }
            Files.deleteIfExists(base);
        }
    }

    @Test
    public void allRunFilesShareOneRunId() {
        String id = "20261203_142017";

        assertEquals("sim_20261203_142017_data.tif",
                SimulationOutputPaths.simulationTiffName(id));
        assertEquals("sim_20261203_142017_trajectory.csv",
                SimulationOutputPaths.simulationCsvName(id));
        assertEquals("sim_20261203_142017_denoised.tif",
                SimulationOutputPaths.denoisedTiffName(id));
        assertEquals("sim_20261203_142017_spots.csv",
                SimulationOutputPaths.spotsCsvName(id));
        assertEquals("sim_20261203_142017_tracks.csv",
                SimulationOutputPaths.tracksCsvName(id));
        assertEquals("sim_20261203_142017_metrics.csv",
                SimulationOutputPaths.metricsCsvName(id));
    }

    @Test
    public void runIdCanBeParsedFromFileName() {
        assertEquals("20261203_142017",
                SimulationOutputPaths.runIdFromFileName(
                        "sim_20261203_142017_spots.csv"));
        assertEquals("20261203_142017-2",
                SimulationOutputPaths.runIdFromFileName(
                        "sim_20261203_142017-2_tracks.csv"));
        assertNull(SimulationOutputPaths.runIdFromFileName("detected_spots.csv"));
    }

    @Test(expected = IllegalArgumentException.class)
    public void defaultDirectoryRejectsNullDesktop() {
        SimulationOutputPaths.defaultDirectory(null);
    }

    @Test(expected = IllegalArgumentException.class)
    public void runIdRejectsNullTimestamp() {
        SimulationOutputPaths.runId(null);
    }

    @Test(expected = IllegalArgumentException.class)
    public void fileNameRejectsBlankRunId() {
        SimulationOutputPaths.simulationTiffName(" ");
    }
}
