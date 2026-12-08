package com.spturbo.model;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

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

    private TrackingMetrics(boolean groundTruthAvailable,
                            int totalSpots, int acceptedTracks,
                            int filteredTracks, double meanTrackLength,
                            int gtParticles, int matchedTracks,
                            int unmatchedTracks, double meanRmsePx,
                            double completeness, double purity) {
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
    }

    public static TrackingMetrics basic(TrackingProcessor.Result result) {
        double meanLength = result.tracks.isEmpty()
                ? 0.0
                : result.tracks.stream().mapToInt(Track::size).average().orElse(0.0);
        return new TrackingMetrics(false, result.totalSpots,
                result.tracks.size(), result.filteredTracks,
                meanLength, 0, 0, 0, 0.0, 0.0, 0.0);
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

        Map<Integer, Map<Integer, double[]>> truth = readGroundTruth(groundTruthCsv);
        if (truth.isEmpty()) {
            return basic;
        }

        int totalGtFrames = 0;
        for (Map<Integer, double[]> frames : truth.values()) {
            totalGtFrames += frames.size();
        }

        List<Candidate> candidates = new ArrayList<>();
        for (Track track : result.tracks) {
            Map<Integer, TrackingSpot> byFrame = new HashMap<>();
            for (Track.Point point : track.points()) {
                byFrame.put(point.spot.frame, point.spot);
            }
            for (Map.Entry<Integer, Map<Integer, double[]>> particle : truth.entrySet()) {
                int overlap = 0;
                double squaredError = 0.0;
                for (Map.Entry<Integer, double[]> gtFrame : particle.getValue().entrySet()) {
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
        boolean[] usedParticle = new boolean[truth.size()];
        Map<Track, Integer> trackIndex = new HashMap<>();
        for (int i = 0; i < result.tracks.size(); i++) {
            trackIndex.put(result.tracks.get(i), i);
        }
        List<Integer> particleIds = new ArrayList<>(truth.keySet());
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
                basic.filteredTracks, basic.meanTrackLength, truth.size(),
                matched, result.tracks.size() - matched, meanRmse,
                completeness, purity);
    }

    private static Map<Integer, Map<Integer, double[]>> readGroundTruth(Path path)
            throws IOException {
        Map<Integer, Map<Integer, double[]>> truth =
                new TreeMap<Integer, Map<Integer, double[]>>();
        try (BufferedReader reader = Files.newBufferedReader(
                path, StandardCharsets.UTF_8)) {
            String line;
            do {
                line = reader.readLine();
            } while (line != null
                    && (line.trim().isEmpty() || line.startsWith("#")));
            if (line == null) {
                return truth;
            }
            Map<String, Integer> columns = indexColumns(line);
            int particleCol = require(columns, "particle_index");
            int frameCol = require(columns, "frame");
            int xCol = require(columns, "obs_x_px");
            int yCol = require(columns, "obs_y_px");

            while ((line = reader.readLine()) != null) {
                if (line.trim().isEmpty() || line.startsWith("#")) {
                    continue;
                }
                String[] parts = line.split(",", -1);
                if (parts.length <= Math.max(Math.max(particleCol, frameCol),
                        Math.max(xCol, yCol))) {
                    continue;
                }
                int particle = Integer.parseInt(parts[particleCol].trim());
                int frame = Integer.parseInt(parts[frameCol].trim());
                double x = Double.parseDouble(parts[xCol].trim());
                double y = Double.parseDouble(parts[yCol].trim());
                Map<Integer, double[]> frames = truth.get(particle);
                if (frames == null) {
                    frames = new TreeMap<>();
                    truth.put(particle, frames);
                }
                frames.put(frame, new double[]{x, y});
            }
        }
        return truth;
    }

    private static Map<String, Integer> indexColumns(String header) {
        Map<String, Integer> columns = new HashMap<>();
        String[] parts = header.split(",", -1);
        for (int i = 0; i < parts.length; i++) {
            columns.put(parts[i].trim().toLowerCase(), i);
        }
        return columns;
    }

    private static int require(Map<String, Integer> columns, String name) {
        Integer index = columns.get(name);
        if (index == null) {
            throw new IllegalArgumentException("Missing ground truth column: " + name);
        }
        return index;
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
