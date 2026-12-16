package com.spturbo.model;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Tracking V1 评估指标。
 *
 * <p>基础指标不需要真值；若提供 Simulated Data 生成的
 * {@code sim_RUNID_groundtruth.csv}，或 source-centric 真值文件
 * {@code base-groundtruth.csv}，则额外计算 matched tracks、RMSE、
 * completeness 和 purity。</p>
 *
 * @author SPTurbo 开发组
 * @since 1.5.0
 */
public final class TrackingMetrics {

    public final boolean groundTruthAvailable;
    public final int totalSpots;
    public final int acceptedTracks;
    public final int filteredTracks;
    public final double meanTrackLength;

    public final int gtParticles;
    public final int matchedTracks;
    public final int unmatchedTracks;
    public final double meanRmsePx;
    public final double completeness;
    public final double purity;
    public final int coveredFrames;
    public final int totalGtFrames;
    public final int matchedTrackPoints;

    private TrackingMetrics(boolean groundTruthAvailable,
                            int totalSpots, int acceptedTracks,
                            int filteredTracks, double meanTrackLength,
                            int gtParticles, int matchedTracks,
                            int unmatchedTracks, double meanRmsePx,
                            double completeness, double purity,
                            int coveredFrames, int totalGtFrames,
                            int matchedTrackPoints) {
        this.groundTruthAvailable = groundTruthAvailable;
        this.totalSpots = totalSpots;
        this.acceptedTracks = acceptedTracks;
        this.filteredTracks = filteredTracks;
        this.meanTrackLength = meanTrackLength;
        this.gtParticles = gtParticles;
        this.matchedTracks = matchedTracks;
        this.unmatchedTracks = unmatchedTracks;
        this.meanRmsePx = meanRmsePx;
        this.completeness = completeness;
        this.purity = purity;
        this.coveredFrames = coveredFrames;
        this.totalGtFrames = totalGtFrames;
        this.matchedTrackPoints = matchedTrackPoints;
    }

    public static TrackingMetrics basic(TrackingProcessor.Result result) {
        double meanLength = result.tracks.isEmpty()
                ? 0.0
                : result.tracks.stream().mapToInt(Track::size).average().orElse(0.0);
        return new TrackingMetrics(false, result.totalSpots,
                result.tracks.size(), result.filteredTracks,
                meanLength, 0, 0, 0, 0.0, 0.0, 0.0, 0, 0, 0);
    }

    /**
     * 若真值文件存在，则计算基于真值的额外指标；否则返回基础指标。
     */
    public static TrackingMetrics evaluate(TrackingProcessor.Result result,
                                           Path groundTruthCsv) throws IOException {
        TrackingMetrics basic = basic(result);
        if (groundTruthCsv == null || !Files.isRegularFile(groundTruthCsv)) {
            return basic;
        }

        GroundTruth truth = GroundTruthCsv.read(groundTruthCsv);
        if (truth.observations.isEmpty()) {
            return basic;
        }

        Map<Integer, Map<Integer, double[]>> visibleTruth =
                new HashMap<Integer, Map<Integer, double[]>>();
        for (GroundTruth.Observation o : truth.observations) {
            if (!o.visible) {
                continue;
            }
            Map<Integer, double[]> frames = visibleTruth.get(
                    Integer.valueOf(o.particleIndex));
            if (frames == null) {
                frames = new HashMap<Integer, double[]>();
                visibleTruth.put(Integer.valueOf(o.particleIndex), frames);
            }
            frames.put(Integer.valueOf(o.frame),
                    new double[]{o.obsXpx, o.obsYpx});
        }
        if (visibleTruth.isEmpty()) {
            return basic;
        }

        int totalGtFrames = 0;
        for (Map<Integer, double[]> frames : visibleTruth.values()) {
            totalGtFrames += frames.size();
        }

        List<Candidate> candidates = new ArrayList<>();
        for (Track track : result.tracks) {
            Map<Integer, TrackingSpot> byFrame = new HashMap<>();
            for (Track.Point point : track.points()) {
                byFrame.put(point.spot.frame, point.spot);
            }
            for (Map.Entry<Integer, Map<Integer, double[]>> particle
                    : visibleTruth.entrySet()) {
                int overlap = 0;
                double squaredError = 0.0;
                for (Map.Entry<Integer, double[]> gtFrame
                        : particle.getValue().entrySet()) {
                    TrackingSpot spot = byFrame.get(gtFrame.getKey());
                    if (spot == null) {
                        continue;
                    }
                    double dx = spot.x - gtFrame.getValue()[0];
                    double dy = spot.y - gtFrame.getValue()[1];
                    squaredError += dx * dx + dy * dy;
                    overlap++;
                }
                if (overlap >= 2) {
                    double rmse = Math.sqrt(squaredError / overlap);
                    candidates.add(new Candidate(track, particle.getKey(), overlap, rmse));
                }
            }
        }

        candidates.sort(new Comparator<Candidate>() {
            @Override
            public int compare(Candidate a, Candidate b) {
                int byOverlap = Integer.compare(b.overlap, a.overlap);
                if (byOverlap != 0) {
                    return byOverlap;
                }
                return Double.compare(a.rmse, b.rmse);
            }
        });

        boolean[] usedTrack = new boolean[result.tracks.size()];
        boolean[] usedParticle = new boolean[visibleTruth.size()];
        Map<Track, Integer> trackIndex = new HashMap<>();
        for (int i = 0; i < result.tracks.size(); i++) {
            trackIndex.put(result.tracks.get(i), i);
        }
        List<Integer> particleIds = new ArrayList<>(visibleTruth.keySet());
        Map<Integer, Integer> particleIndex = new HashMap<>();
        for (int i = 0; i < particleIds.size(); i++) {
            particleIndex.put(particleIds.get(i), i);
        }

        int matched = 0;
        int coveredFrames = 0;
        int pointsInMatchedTracks = 0;
        double rmseSum = 0.0;

        for (Candidate candidate : candidates) {
            int ti = trackIndex.get(candidate.track);
            int pi = particleIndex.get(candidate.particle);
            if (usedTrack[ti] || usedParticle[pi]) {
                continue;
            }
            usedTrack[ti] = true;
            usedParticle[pi] = true;
            matched++;
            coveredFrames += candidate.overlap;
            pointsInMatchedTracks += candidate.track.size();
            rmseSum += candidate.rmse;
        }

        double meanRmse = matched == 0 ? 0.0 : rmseSum / matched;
        double completeness = totalGtFrames == 0
                ? 0.0 : (double) coveredFrames / totalGtFrames;
        double purity = pointsInMatchedTracks == 0
                ? 0.0 : (double) coveredFrames / pointsInMatchedTracks;

        return new TrackingMetrics(true, basic.totalSpots, basic.acceptedTracks,
                basic.filteredTracks, basic.meanTrackLength,
                visibleTruth.size(),
                matched, result.tracks.size() - matched, meanRmse,
                completeness, purity, coveredFrames, totalGtFrames,
                pointsInMatchedTracks);
    }

    private static final class Candidate {
        final Track track;
        final int particle;
        final int overlap;
        final double rmse;

        Candidate(Track track, int particle, int overlap, double rmse) {
            this.track = track;
            this.particle = particle;
            this.overlap = overlap;
            this.rmse = rmse;
        }
    }
}
