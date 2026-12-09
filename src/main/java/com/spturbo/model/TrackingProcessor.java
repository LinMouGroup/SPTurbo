package com.spturbo.model;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Tracking V1：帧间关联 + max displacement + gap closing。
 *
 * <p>支持两种 linker：
 * <ul>
 *   <li>Nearest Neighbor：贪心基线；</li>
 *   <li>Hungarian / LAP：全局一对一最优分配。</li>
 * </ul>
 * 不包含 Kalman 或 HMM，后续可作为增强层叠加。</p>
 *
 * @author SPTurbo 开发组
 * @since 1.5.0
 */
public final class TrackingProcessor {

    private static final double BIG = 1e9;

    private TrackingProcessor() {
    }

    /** 帧间关联方法。 */
    public enum LinkerMethod {
        NN,
        HUNGARIAN
    }

    /** Tracking 输出结果。 */
    public static final class Result {
        public final List<Track> tracks;
        public final int totalSpots;
        public final int filteredTracks;

        private Result(List<Track> tracks, int totalSpots, int filteredTracks) {
            this.tracks = tracks;
            this.totalSpots = totalSpots;
            this.filteredTracks = filteredTracks;
        }

        /** 由外部（如 ablation）构造一个结果，不改变 Track 内容。 */
        public static Result of(List<Track> tracks, int totalSpots) {
            return new Result(tracks, totalSpots, 0);
        }
    }

    /**
     * 将检测点连接成轨迹。
     *
     * @param spots           检测点列表
     * @param method          关联方法
     * @param maxDisplacement 相邻帧最大位移（像素），必须大于 0
     * @param maxGap          允许的最大断帧数，必须不小于 0
     * @param minTrackLength  保留轨迹的最少点数，必须不小于 1
     * @return Tracking 结果
     */
    public static Result track(List<TrackingSpot> spots,
                               LinkerMethod method,
                               double maxDisplacement,
                               int maxGap,
                               int minTrackLength) {
        if (spots == null) {
            throw new IllegalArgumentException("Spots are null.");
        }
        if (method == null) {
            throw new IllegalArgumentException("Linker method is null.");
        }
        if (!(maxDisplacement > 0.0)) {
            throw new IllegalArgumentException("Max displacement must be > 0.");
        }
        if (maxGap < 0) {
            throw new IllegalArgumentException("Max gap must be >= 0.");
        }
        if (minTrackLength < 1) {
            throw new IllegalArgumentException("Min track length must be >= 1.");
        }

        List<TrackingSpot> sorted = new ArrayList<>(spots);
        for (TrackingSpot spot : sorted) {
            if (spot.frame < 1 || !Double.isFinite(spot.x)
                    || !Double.isFinite(spot.y)) {
                throw new IllegalArgumentException("Invalid spot coordinates/frame.");
            }
        }
        sorted.sort(new Comparator<TrackingSpot>() {
            @Override
            public int compare(TrackingSpot a, TrackingSpot b) {
                int byFrame = Integer.compare(a.frame, b.frame);
                if (byFrame != 0) {
                    return byFrame;
                }
                int byX = Double.compare(a.x, b.x);
                if (byX != 0) {
                    return byX;
                }
                return Double.compare(a.y, b.y);
            }
        });

        if (sorted.isEmpty()) {
            return new Result(Collections.<Track>emptyList(), 0, 0);
        }

        Map<Integer, List<TrackingSpot>> byFrame =
                new TreeMap<Integer, List<TrackingSpot>>();
        for (TrackingSpot spot : sorted) {
            List<TrackingSpot> frameSpots = byFrame.get(spot.frame);
            if (frameSpots == null) {
                frameSpots = new ArrayList<>();
                byFrame.put(spot.frame, frameSpots);
            }
            frameSpots.add(spot);
        }

        List<Track> allTracks = new ArrayList<>();
        List<Track> active = new ArrayList<>();
        int nextId = 1;

        for (Map.Entry<Integer, List<TrackingSpot>> entry : byFrame.entrySet()) {
            int frame = entry.getKey();
            List<TrackingSpot> frameSpots = entry.getValue();

            // 断帧超限的轨迹移入已完成列表，不再参与关联。
            Iterator<Track> iterator = active.iterator();
            while (iterator.hasNext()) {
                Track track = iterator.next();
                if (frame - track.lastFrame() - 1 > maxGap) {
                    allTracks.add(track);
                    iterator.remove();
                }
            }
            if (active.isEmpty()) {
                for (TrackingSpot spot : frameSpots) {
                    Track track = new Track(nextId++);
                    track.add(spot, false);
                    active.add(track);
                }
                continue;
            }

            int trackCount = active.size();
            int spotCount = frameSpots.size();
            Pair[][] allowed = buildAllowed(active, frameSpots, frame, maxDisplacement);

            int[] matches = method == LinkerMethod.HUNGARIAN
                    ? hungarianMatch(active, frameSpots, allowed, maxDisplacement, frame)
                    : nearestNeighborMatch(allowed, trackCount, spotCount);

            boolean[] usedSpot = new boolean[spotCount];
            boolean[] usedTrack = new boolean[trackCount];
            for (int i = 0; i < trackCount; i++) {
                int j = matches[i];
                if (j < 0) {
                    continue;
                }
                int gap = frame - active.get(i).lastFrame();
                active.get(i).add(frameSpots.get(j), gap > 1);
                usedTrack[i] = true;
                usedSpot[j] = true;
            }

            for (int j = 0; j < spotCount; j++) {
                if (!usedSpot[j]) {
                    Track track = new Track(nextId++);
                    track.add(frameSpots.get(j), false);
                    active.add(track);
                }
            }
        }

        allTracks.addAll(active);

        List<Track> kept = new ArrayList<>();
        for (Track track : allTracks) {
            if (track.size() >= minTrackLength) {
                kept.add(track);
            }
        }
        for (int i = 0; i < kept.size(); i++) {
            kept.get(i).setId(i + 1);
        }

        return new Result(kept, sorted.size(), allTracks.size() - kept.size());
    }

    private static Pair[][] buildAllowed(List<Track> tracks,
                                         List<TrackingSpot> spots,
                                         int frame,
                                         double maxDisplacement) {
        int t = tracks.size();
        int s = spots.size();
        Pair[][] allowed = new Pair[t][s];
        for (int i = 0; i < t; i++) {
            TrackingSpot last = tracks.get(i).lastSpot();
            int gap = frame - tracks.get(i).lastFrame();
            double limit = maxDisplacement * gap;
            for (int j = 0; j < s; j++) {
                TrackingSpot spot = spots.get(j);
                double dx = spot.x - last.x;
                double dy = spot.y - last.y;
                double distance = Math.sqrt(dx * dx + dy * dy);
                if (distance <= limit) {
                    double gapCost = 2.0 * maxDisplacement * Math.max(0, gap - 1);
                    allowed[i][j] = new Pair(distance + gapCost);
                }
            }
        }
        return allowed;
    }

    private static int[] nearestNeighborMatch(Pair[][] allowed,
                                              int trackCount,
                                              int spotCount) {
        int[] matches = new int[trackCount];
        Arrays.fill(matches, -1);
        if (trackCount == 0 || spotCount == 0) {
            return matches;
        }

        List<PairRef> refs = new ArrayList<>();
        for (int i = 0; i < trackCount; i++) {
            for (int j = 0; j < spotCount; j++) {
                if (allowed[i][j] != null) {
                    refs.add(new PairRef(i, j, allowed[i][j].cost));
                }
            }
        }
        refs.sort(new Comparator<PairRef>() {
            @Override
            public int compare(PairRef a, PairRef b) {
                int byCost = Double.compare(a.cost, b.cost);
                if (byCost != 0) {
                    return byCost;
                }
                int byTrack = Integer.compare(a.track, b.track);
                if (byTrack != 0) {
                    return byTrack;
                }
                return Integer.compare(a.spot, b.spot);
            }
        });

        boolean[] usedTrack = new boolean[trackCount];
        boolean[] usedSpot = new boolean[spotCount];
        for (PairRef ref : refs) {
            if (!usedTrack[ref.track] && !usedSpot[ref.spot]) {
                matches[ref.track] = ref.spot;
                usedTrack[ref.track] = true;
                usedSpot[ref.spot] = true;
            }
        }
        return matches;
    }

    private static int[] hungarianMatch(List<Track> tracks,
                                        List<TrackingSpot> spots,
                                        Pair[][] allowed,
                                        double maxDisplacement,
                                        int frame) {
        int t = tracks.size();
        int s = spots.size();
        int[] matches = new int[t];
        Arrays.fill(matches, -1);
        if (t == 0 || s == 0) {
            return matches;
        }

        int n = t + s;
        double[][] cost = new double[n][n];
        for (int i = 0; i < t; i++) {
            Arrays.fill(cost[i], BIG);
            for (int j = 0; j < s; j++) {
                cost[i][j] = allowed[i][j] == null ? BIG : allowed[i][j].cost;
            }
        }
        for (int i = 0; i < t; i++) {
            int gap = Math.max(1, frame - tracks.get(i).lastFrame());
            cost[i][s + i] = 2.0 * maxDisplacement * gap;
        }
        for (int j = 0; j < s; j++) {
            cost[t + j][j] = 4.0 * maxDisplacement;
        }
        for (int j = 0; j < s; j++) {
            for (int i = 0; i < t; i++) {
                cost[t + j][s + i] = 0.0;
            }
        }

        int[] assignment = hungarian(cost);
        for (int i = 0; i < t; i++) {
            int col = assignment[i + 1];
            if (col >= 1 && col <= s) {
                matches[i] = col - 1;
            }
        }
        return matches;
    }

    private static int[] hungarian(double[][] cost) {
        int n = cost.length;
        double[] u = new double[n + 1];
        double[] v = new double[n + 1];
        int[] p = new int[n + 1];
        int[] way = new int[n + 1];

        for (int i = 1; i <= n; i++) {
            p[0] = i;
            int j0 = 0;
            double[] minv = new double[n + 1];
            Arrays.fill(minv, Double.POSITIVE_INFINITY);
            boolean[] used = new boolean[n + 1];

            do {
                used[j0] = true;
                int i0 = p[j0];
                int j1 = 0;
                double delta = Double.POSITIVE_INFINITY;

                for (int j = 1; j <= n; j++) {
                    if (used[j]) {
                        continue;
                    }
                    double cur = cost[i0 - 1][j - 1] - u[i0] - v[j];
                    if (cur < minv[j]) {
                        minv[j] = cur;
                        way[j] = j0;
                    }
                    if (minv[j] < delta) {
                        delta = minv[j];
                        j1 = j;
                    }
                }

                for (int j = 0; j <= n; j++) {
                    if (used[j]) {
                        u[p[j]] += delta;
                        v[j] -= delta;
                    } else {
                        minv[j] -= delta;
                    }
                }
                j0 = j1;
            } while (p[j0] != 0);

            do {
                int j1 = way[j0];
                p[j0] = p[j1];
                j0 = j1;
            } while (j0 != 0);
        }

        int[] assignment = new int[n + 1];
        for (int j = 1; j <= n; j++) {
            assignment[p[j]] = j;
        }
        return assignment;
    }

    private static final class Pair {
        final double cost;

        Pair(double cost) {
            this.cost = cost;
        }
    }

    private static final class PairRef {
        final int track;
        final int spot;
        final double cost;

        PairRef(int track, int spot, double cost) {
            this.track = track;
            this.spot = spot;
            this.cost = cost;
        }
    }
}
