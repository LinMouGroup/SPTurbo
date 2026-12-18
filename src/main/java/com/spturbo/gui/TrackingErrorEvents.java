package com.spturbo.gui;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import com.spturbo.evaluation.FrameMatcher;
import com.spturbo.model.GroundTruth;
import com.spturbo.model.Track;

/**
 * 从 GT 与 tracks 的逐帧匹配推导人工查验用的误差事件。
 *
 * <p>不修改评估层：复用 {@link FrameMatcher#particleTrackMap} 的粒子→帧→trackId
 * 映射，反推出 identity switch（同一 track 换了粒子）、fragmentation（同一粒子
 * 换了 track）与 unmatched（可见 GT 点未被匹配）三类事件及其像素坐标。</p>
 *
 * @author SPTurbo 开发组
 * @since 1.8.0
 */
public final class TrackingErrorEvents {

    public enum Type {
        SWITCH, FRAGMENTATION, UNMATCHED
    }

    /** 单个误差事件。 */
    public static final class Event {
        public final Type type;
        public final int particleId;
        public final int trackId;
        public final int frame;
        public final double x;
        public final double y;
        /** GT-to-track distance, or distance to the nearest track for UNMATCHED. */
        public final double distancePx;

        Event(Type type, int particleId, int trackId, int frame,
              double x, double y, double distancePx) {
            this.type = type;
            this.particleId = particleId;
            this.trackId = trackId;
            this.frame = frame;
            this.x = x;
            this.y = y;
            this.distancePx = distancePx;
        }
    }

    private TrackingErrorEvents() {
    }

    /**
     * 推导误差事件；GT 为空或半径非正时返回空列表。
     */
    public static List<Event> compute(GroundTruth truth, List<Track> tracks,
                                      double matchRadiusPx) {
        List<Event> events = new ArrayList<Event>();
        if (truth == null || tracks == null || !(matchRadiusPx > 0.0)) {
            return events;
        }
        Map<Integer, Map<Integer, Integer>> mapping =
                FrameMatcher.particleTrackMap(truth, tracks, matchRadiusPx);

        Map<Long, double[]> gtPositions = new HashMap<Long, double[]>();
        for (GroundTruth.Observation observation : truth.observations) {
            if (!observation.visible) {
                continue;
            }
            gtPositions.put(key(observation.particleIndex, observation.frame),
                    new double[]{observation.obsXpx, observation.obsYpx});
        }

        Map<Integer, TreeMap<Integer, Integer>> trackByParticle =
                new HashMap<Integer, TreeMap<Integer, Integer>>();
        Map<Integer, TreeMap<Integer, Integer>> particleByTrack =
                new HashMap<Integer, TreeMap<Integer, Integer>>();
        for (Map.Entry<Integer, Map<Integer, Integer>> entry
                : mapping.entrySet()) {
            int particleId = entry.getKey().intValue();
            for (Map.Entry<Integer, Integer> frameEntry
                    : entry.getValue().entrySet()) {
                int frame = frameEntry.getKey().intValue();
                int trackId = frameEntry.getValue().intValue();
                put(trackByParticle, particleId, frame, trackId);
                put(particleByTrack, trackId, frame, particleId);
            }
        }

        for (Map.Entry<Integer, TreeMap<Integer, Integer>> entry
                : trackByParticle.entrySet()) {
            int particleId = entry.getKey().intValue();
            Integer previousTrack = null;
            for (Map.Entry<Integer, Integer> step
                    : entry.getValue().entrySet()) {
                int frame = step.getKey().intValue();
                int trackId = step.getValue().intValue();
                if (previousTrack != null && previousTrack.intValue() != trackId) {
                    double[] pos = gtPositions.get(key(particleId, frame));
                    if (pos != null) {
                        double[] track = trackPoint(trackId, frame, tracks);
                        double distance = track == null ? Double.NaN
                                : Math.hypot(pos[0] - track[0],
                                        pos[1] - track[1]);
                        events.add(new Event(Type.FRAGMENTATION, particleId,
                                trackId, frame, pos[0], pos[1], distance));
                    }
                }
                previousTrack = Integer.valueOf(trackId);
            }
        }

        for (GroundTruth.Observation observation : truth.observations) {
            if (!observation.visible) {
                continue;
            }
            Map<Integer, Integer> frames =
                    mapping.get(Integer.valueOf(observation.particleIndex));
            if (frames == null
                    || !frames.containsKey(Integer.valueOf(observation.frame))) {
                events.add(new Event(Type.UNMATCHED,
                        observation.particleIndex, -1, observation.frame,
                        observation.obsXpx, observation.obsYpx,
                        nearestTrackPointDistance(observation.frame,
                                observation.obsXpx, observation.obsYpx,
                                tracks)));
            }
        }

        for (Map.Entry<Integer, TreeMap<Integer, Integer>> entry
                : particleByTrack.entrySet()) {
            int trackId = entry.getKey().intValue();
            Integer previousParticle = null;
            for (Map.Entry<Integer, Integer> step
                    : entry.getValue().entrySet()) {
                int frame = step.getKey().intValue();
                int particleId = step.getValue().intValue();
                if (previousParticle != null
                        && previousParticle.intValue() != particleId) {
                    double[] pos = trackPoint(trackId, frame, tracks);
                    if (pos == null) {
                        pos = gtPositions.get(key(particleId, frame));
                    }
                    if (pos != null) {
                        double[] gt = gtPositions.get(key(particleId, frame));
                        double[] track = trackPoint(trackId, frame, tracks);
                        double distance = gt != null && track != null
                                ? Math.hypot(gt[0] - track[0],
                                        gt[1] - track[1]) : Double.NaN;
                        events.add(new Event(Type.SWITCH, particleId,
                                trackId, frame, pos[0], pos[1], distance));
                    }
                }
                previousParticle = Integer.valueOf(particleId);
            }
        }
        return events;
    }

    /** Distance from an unmatched GT observation to the nearest track point in its frame. */
    private static double nearestTrackPointDistance(int frame, double x,
                                                    double y, List<Track> tracks) {
        double best = Double.POSITIVE_INFINITY;
        if (tracks == null) {
            return Double.NaN;
        }
        for (Track track : tracks) {
            if (track == null) {
                continue;
            }
            for (Track.Point point : track.points()) {
                if (point.spot.frame != frame) {
                    continue;
                }
                best = Math.min(best,
                        Math.hypot(point.spot.x - x, point.spot.y - y));
            }
        }
        return Double.isFinite(best) ? best : Double.NaN;
    }

    private static double[] trackPoint(int trackId, int frame,
                                       List<Track> tracks) {
        for (Track track : tracks) {
            if (track == null || track.id() != trackId) {
                continue;
            }
            for (Track.Point point : track.points()) {
                if (point.spot.frame == frame) {
                    return new double[]{point.spot.x, point.spot.y};
                }
            }
        }
        return null;
    }

    private static void put(Map<Integer, TreeMap<Integer, Integer>> map,
                            int id, int frame, int value) {
        TreeMap<Integer, Integer> frames = map.get(Integer.valueOf(id));
        if (frames == null) {
            frames = new TreeMap<Integer, Integer>();
            map.put(Integer.valueOf(id), frames);
        }
        frames.put(Integer.valueOf(frame), Integer.valueOf(value));
    }

    private static long key(int particleId, int frame) {
        return ((long) particleId << 32) | (frame & 0xffffffffL);
    }
}
