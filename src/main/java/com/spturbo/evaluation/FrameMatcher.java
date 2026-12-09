package com.spturbo.evaluation;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import com.spturbo.model.GroundTruth;
import com.spturbo.model.Track;
import com.spturbo.model.TrackingSpot;

/**
 * 逐帧一对一匹配工具：把同一帧内的 GT 可见点与 tracks 做距离最优分配。
 *
 * <p>匹配是评估 identity switch / fragmentation 与 ablation 的基础。
 * 采用匈牙利算法保证同一帧内一个真值点只对应一条 track，反之亦然。</p>
 *
 * @author SPTurbo 开发组
 * @since 1.7.0
 */
public final class FrameMatcher {

    private static final double BIG = 1e9;

    private FrameMatcher() {
    }

    /** 单帧 GT 观测点。 */
    public static final class GtPoint {
        public final int particleId;
        public final int frame;
        public final double xPx;
        public final double yPx;

        public GtPoint(int particleId, int frame, double xPx, double yPx) {
            this.particleId = particleId;
            this.frame = frame;
            this.xPx = xPx;
            this.yPx = yPx;
        }
    }

    /** 单帧匹配结果。 */
    public static final class Match {
        public final int particleId;
        public final int trackId;
        public final double distancePx;

        Match(int particleId, int trackId, double distancePx) {
            this.particleId = particleId;
            this.trackId = trackId;
            this.distancePx = distancePx;
        }
    }

    /**
     * 对指定帧做一对一匹配。
     *
     * @param points   该帧全部 GT 观测点
     * @param tracks   候选 tracks
     * @param frame    帧号
     * @param radiusPx 最大匹配距离
     * @return 该帧的匹配列表
     */
    public static List<Match> matchFrame(List<GtPoint> points,
            List<Track> tracks, int frame, double radiusPx) {
        if (points == null || tracks == null) {
            throw new IllegalArgumentException("Points and tracks are required.");
        }
        if (!(radiusPx > 0.0)) {
            throw new IllegalArgumentException("Match radius must be > 0.");
        }
        if (points.isEmpty()) {
            return new ArrayList<Match>();
        }

        List<Track> candidates = new ArrayList<>();
        List<TrackingSpot> spots = new ArrayList<>();
        for (Track track : tracks) {
            TrackingSpot spot = spotAt(track, frame);
            if (spot != null) {
                candidates.add(track);
                spots.add(spot);
            }
        }
        if (candidates.isEmpty()) {
            return new ArrayList<Match>();
        }

        int rows = points.size();
        int cols = candidates.size();
        int size = Math.max(rows, cols);
        double[][] cost = new double[size][size];
        for (int i = 0; i < size; i++) {
            Arrays.fill(cost[i], BIG);
        }
        for (int i = 0; i < rows; i++) {
            GtPoint point = points.get(i);
            for (int j = 0; j < cols; j++) {
                double dx = spots.get(j).x - point.xPx;
                double dy = spots.get(j).y - point.yPx;
                double distance = Math.sqrt(dx * dx + dy * dy);
                if (distance <= radiusPx) {
                    cost[i][j] = distance;
                }
            }
        }

        int[] assignment = hungarian(cost);
        List<Match> matches = new ArrayList<>();
        for (int i = 0; i < rows; i++) {
            int j = i < assignment.length ? assignment[i] : -1;
            if (j >= 0 && j < cols && cost[i][j] < BIG) {
                matches.add(new Match(points.get(i).particleId,
                        candidates.get(j).id(), cost[i][j]));
            }
        }
        return matches;
    }

    /**
     * 跨所有帧建立映射：particle → frame → trackId。
     *
     * @param truth     Ground Truth
     * @param tracks    tracks
     * @param radiusPx  匹配半径
     * @return 粒子到帧到 trackId 的映射
     */
    public static Map<Integer, Map<Integer, Integer>> particleTrackMap(
            GroundTruth truth, List<Track> tracks, double radiusPx) {
        if (truth == null || tracks == null) {
            throw new IllegalArgumentException("Truth and tracks are required.");
        }
        Map<Integer, Map<Integer, List<GtPoint>>> byFrame =
                new TreeMap<Integer, Map<Integer, List<GtPoint>>>();
        for (GroundTruth.Observation o : truth.observations) {
            if (!o.visible) {
                continue;
            }
            Map<Integer, List<GtPoint>> frames = byFrame.get(o.frame);
            if (frames == null) {
                frames = new TreeMap<Integer, List<GtPoint>>();
                byFrame.put(o.frame, frames);
            }
            List<GtPoint> points = frames.get(o.particleIndex);
            if (points == null) {
                points = new ArrayList<GtPoint>();
                frames.put(o.particleIndex, points);
            }
            points.add(new GtPoint(o.particleIndex, o.frame,
                    o.obsXpx, o.obsYpx));
        }

        Map<Integer, Map<Integer, Integer>> result =
                new TreeMap<Integer, Map<Integer, Integer>>();
        for (Map.Entry<Integer, Map<Integer, List<GtPoint>>> frame
                : byFrame.entrySet()) {
            List<GtPoint> points = new ArrayList<GtPoint>();
            for (List<GtPoint> particlePoints : frame.getValue().values()) {
                points.addAll(particlePoints);
            }
            for (Match match : matchFrame(
                    points, tracks, frame.getKey(), radiusPx)) {
                Map<Integer, Integer> frames = result.get(match.particleId);
                if (frames == null) {
                    frames = new TreeMap<Integer, Integer>();
                    result.put(match.particleId, frames);
                }
                frames.put(frame.getKey(), match.trackId);
            }
        }
        for (Map.Entry<Integer, Map<Integer, List<GtPoint>>> frame
                : byFrame.entrySet()) {
            for (Integer particleId : frame.getValue().keySet()) {
                if (!result.containsKey(particleId)) {
                    result.put(particleId,
                            new TreeMap<Integer, Integer>());
                }
            }
        }
        return result;
    }

    private static TrackingSpot spotAt(Track track, int frame) {
        for (Track.Point point : track.points()) {
            if (point.spot.frame == frame) {
                return point.spot;
            }
        }
        return null;
    }

    /** 匈牙利算法（行必配列），返回 assignment[row] = col。 */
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

        int[] assignment = new int[n];
        Arrays.fill(assignment, -1);
        for (int j = 1; j <= n; j++) {
            if (p[j] >= 1 && p[j] <= n) {
                assignment[p[j] - 1] = j - 1;
            }
        }
        return assignment;
    }
}
