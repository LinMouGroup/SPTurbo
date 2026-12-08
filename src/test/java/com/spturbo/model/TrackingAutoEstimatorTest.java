package com.spturbo.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.Test;

/**
 * {@link TrackingAutoEstimator} 的合成数据自验证。
 */
public class TrackingAutoEstimatorTest {

    @Test
    public void estimatesConservativeDisplacementForDirectedMotion() {
        List<TrackingSpot> spots = movingGrid(20, 5, 2.0, 0);

        TrackingAutoEstimator.Result result =
                TrackingAutoEstimator.estimate(spots);

        assertNotNull(result);
        assertTrue(result.hasSuggestion());
        assertTrue(result.maxDisplacement >= 1.5);
        assertTrue(result.maxDisplacement <= 4.0);
        assertTrue(result.p50 >= 1.5 && result.p50 <= 3.0);
        assertEquals(20, result.frames);
        assertTrue(result.summary.contains("confirm against real motion speed"));
    }

    @Test
    public void estimatesRandomWalkWithFixedSeed() {
        List<TrackingSpot> spots = randomWalk(20, 5, 3.0, 42L);

        TrackingAutoEstimator.Result result =
                TrackingAutoEstimator.estimate(spots);

        assertNotNull(result);
        assertTrue(result.hasSuggestion());
        assertTrue(result.maxDisplacement >= 1.0);
        assertTrue(result.maxDisplacement <= 9.0);
    }

    @Test
    public void suggestsOneMissingFrameForBlinkingData() {
        List<TrackingSpot> spots = movingGrid(20, 5, 2.0, 1);

        TrackingAutoEstimator.Result result =
                TrackingAutoEstimator.estimate(spots);

        assertNotNull(result);
        assertTrue(result.hasSuggestion());
        assertEquals(Integer.valueOf(1), result.maxGap);
        assertTrue(result.gapCandidates >= 3);
    }

    @Test
    public void denseFieldReturnsDiagnosticsWithoutSuggestion() {
        List<TrackingSpot> spots = new ArrayList<TrackingSpot>();
        for (int frame = 1; frame <= 20; frame++) {
            for (int i = 0; i < 30; i++) {
                spots.add(spot(frame, 10.0 + i, 20.0));
            }
        }

        TrackingAutoEstimator.Result result =
                TrackingAutoEstimator.estimate(spots);

        assertNotNull(result);
        assertFalse(result.hasSuggestion());
        assertTrue(result.summary.contains("too dense"));
    }

    @Test
    public void uncorrelatedRandomSpotsReturnNoSuggestion() {
        List<TrackingSpot> spots = new ArrayList<TrackingSpot>();
        Random random = new Random(7L);
        for (int frame = 1; frame <= 20; frame++) {
            for (int i = 0; i < 20; i++) {
                spots.add(spot(frame, random.nextDouble() * 40.0,
                        random.nextDouble() * 40.0));
            }
        }

        TrackingAutoEstimator.Result result =
                TrackingAutoEstimator.estimate(spots);

        assertNotNull(result);
        assertFalse(result.hasSuggestion());
    }

    @Test
    public void insufficientSpotsReturnNoEstimate() {
        List<TrackingSpot> spots = new ArrayList<TrackingSpot>();
        spots.add(spot(1, 5.0, 5.0));
        spots.add(spot(1, 25.0, 5.0));
        spots.add(spot(2, 5.0, 15.0));

        assertNull(TrackingAutoEstimator.estimate(spots));
    }

    /** skipEveryOther=0 为逐帧，1 为隔帧出现（blinking）。 */
    private static List<TrackingSpot> movingGrid(int frames, int particles,
                                                 double step,
                                                 int skipEveryOther) {
        List<TrackingSpot> spots = new ArrayList<TrackingSpot>();
        for (int frame = 1; frame <= frames; frame++) {
            if (skipEveryOther == 1 && frame % 2 == 0) {
                continue;
            }
            for (int i = 0; i < particles; i++) {
                spots.add(spot(frame, 10.0 + i * 20.0 + step * (frame - 1),
                        20.0));
            }
        }
        return spots;
    }

    private static List<TrackingSpot> randomWalk(int frames, int particles,
                                                 double step, long seed) {
        List<TrackingSpot> spots = new ArrayList<TrackingSpot>();
        Random random = new Random(seed);
        double[] xs = new double[particles];
        double[] ys = new double[particles];
        for (int i = 0; i < particles; i++) {
            xs[i] = 10.0 + i * 20.0;
            ys[i] = 20.0;
        }
        for (int frame = 1; frame <= frames; frame++) {
            for (int i = 0; i < particles; i++) {
                if (frame > 1) {
                    xs[i] += step * (random.nextDouble() - 0.5) * 2.0;
                    ys[i] += step * (random.nextDouble() - 0.5) * 2.0;
                }
                spots.add(spot(frame, xs[i], ys[i]));
            }
        }
        return spots;
    }

    private static TrackingSpot spot(int frame, double x, double y) {
        return new TrackingSpot(frame, x, y, 1.5, 1000.0, 10.0,
                20.0, 0.0, 0.0, "LoG");
    }
}
