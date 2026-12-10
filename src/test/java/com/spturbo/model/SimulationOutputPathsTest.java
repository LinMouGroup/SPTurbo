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
    public void simulationFilesUseRunIdAndDownstreamUsesSourceBase() {
        String id = "20261203_142017";
        String base = "sim_20261203_142017_data";

        assertEquals("sim_20261203_142017_data.tif",
                SimulationOutputPaths.simulationTiffName(id));
        assertEquals("sim_20261203_142017_groundtruth.csv",
                SimulationOutputPaths.simulationCsvName(id));
        assertEquals("sim_20261203_142017_data-denoised.tif",
                SimulationOutputPaths.denoisedTiffName(base));
        assertEquals("sim_20261203_142017_data-detection.csv",
                SimulationOutputPaths.detectionCsvName(base));
        assertEquals("sim_20261203_142017_data-tracks.csv",
                SimulationOutputPaths.tracksCsvName(base));
        assertEquals("sim_20261203_142017_data-tracking-report.xlsx",
                SimulationOutputPaths.trackingReportXlsxName(base));
        assertEquals("sim_20261203_142017_data-detection-report.xlsx",
                SimulationOutputPaths.detectionReportXlsxName(base));
        assertEquals("sim_20261203_142017_data-denoise-report.xlsx",
                SimulationOutputPaths.denoiseReportXlsxName(base));
        assertEquals("sim_20261203_142017_data-metrics.csv",
                SimulationOutputPaths.metricsCsvName(base));
    }

    @Test
    public void sourceBaseStripsOnlyPreviousStepSuffix() {
        assertEquals("sim_20261203_142017_data",
                SimulationOutputPaths.sourceBaseForDenoise(
                        Paths.get("sim_20261203_142017_data.tif")));
        assertEquals("sim_20261203_142017_data-denoised",
                SimulationOutputPaths.sourceBaseForDenoise(
                        Paths.get("sim_20261203_142017_data-denoised.tif")));
        assertEquals("sim_20261203_142017_data",
                SimulationOutputPaths.sourceBaseForDetection(
                        Paths.get("sim_20261203_142017_data-denoised.tif")));
        assertEquals("sim_20261203_142017_data-detection",
                SimulationOutputPaths.sourceBaseForDetection(
                        Paths.get("sim_20261203_142017_data-detection.csv")));
        assertEquals("sim_20261203_142017_data",
                SimulationOutputPaths.sourceBaseForTracking(
                        Paths.get("sim_20261203_142017_data-detection.csv")));
        assertEquals("cell_stack",
                SimulationOutputPaths.sourceBaseForTracking(
                        Paths.get("cell_stack-detection.csv")));
        assertEquals("cell_stack-tracks",
                SimulationOutputPaths.sourceBaseForTracking(
                        Paths.get("cell_stack-tracks.csv")));
    }

    @Test
    public void sourceBaseForGroundTruthRecoversOriginalTiffBase() {
        assertEquals("L0_ideal",
                SimulationOutputPaths.sourceBaseForGroundTruth(
                        Paths.get("L0_ideal-groundtruth.csv")));
        assertEquals("cell_stack",
                SimulationOutputPaths.sourceBaseForGroundTruth(
                        Paths.get("cell_stack_groundtruth.csv")));
        assertEquals("sim_20261203_142017_data",
                SimulationOutputPaths.sourceBaseForGroundTruth(
                        Paths.get("sim_20261203_142017_groundtruth.csv")));
    }

    @Test
    public void sourceBaseForTrackingInputAlignsDetectionAndGroundTruth() {
        assertEquals("L1_moderate",
                SimulationOutputPaths.sourceBaseForTrackingInput(
                        Paths.get("L1_moderate-detection.csv")));
        assertEquals("L1_moderate",
                SimulationOutputPaths.sourceBaseForTrackingInput(
                        Paths.get("L1_moderate-groundtruth.csv")));
        assertEquals("sim_20261203_142017_data",
                SimulationOutputPaths.sourceBaseForTrackingInput(
                        Paths.get("sim_20261203_142017_groundtruth.csv")));
    }

    @Test
    public void simulationSourceBaseMatchesDownstreamBase() {
        assertEquals("sim_20261203_142017_data",
                SimulationOutputPaths.simulationSourceBase("20261203_142017"));
    }

    @Test
    public void sourceBaseForTracksStripsOnlyPreviousStepSuffix() {
        assertEquals("cell_stack",
                SimulationOutputPaths.sourceBaseForTracks(
                        Paths.get("cell_stack-tracks.csv")));
        assertEquals("sim_20261203_142017_data",
                SimulationOutputPaths.sourceBaseForTracks(
                        Paths.get("sim_20261203_142017_data-tracks.csv")));
    }

    @Test
    public void truthCsvNameUsesRunIdWhenAvailable() {
        assertEquals("sim_20261203_142017_groundtruth.csv",
                SimulationOutputPaths.truthCsvName(
                        "sim_20261203_142017_data"));
        assertEquals("cell_stack-groundtruth.csv",
                SimulationOutputPaths.truthCsvName("cell_stack"));
    }

    @Test
    public void runIdCanBeParsedFromFileName() {
        assertEquals("20261203_142017",
                SimulationOutputPaths.runIdFromFileName(
                        "sim_20261203_142017_data-detection.csv"));
        assertEquals("20261203_142017-2",
                SimulationOutputPaths.runIdFromFileName(
                        "sim_20261203_142017-2_data-tracks.csv"));
        assertNull(SimulationOutputPaths.runIdFromFileName("cell_stack.csv"));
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
