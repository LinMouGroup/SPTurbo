package com.spturbo.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 一条追踪轨迹。
 *
 * @author SPTurbo 开发组
 * @since 1.5.0
 */
public final class Track {

    private int id;
    private final List<Point> points = new ArrayList<>();

    public Track(int id) {
        this.id = id;
    }

    public int id() {
        return id;
    }

    void setId(int id) {
        this.id = id;
    }

    public void add(TrackingSpot spot, boolean gapLink) {
        points.add(new Point(spot, gapLink));
    }

    public List<Point> points() {
        return points;
    }

    public int size() {
        return points.size();
    }

    public int firstFrame() {
        return points.isEmpty() ? -1 : points.get(0).spot.frame;
    }

    public int lastFrame() {
        return points.isEmpty() ? -1 : points.get(points.size() - 1).spot.frame;
    }

    public TrackingSpot firstSpot() {
        return points.isEmpty() ? null : points.get(0).spot;
    }

    public TrackingSpot lastSpot() {
        return points.isEmpty() ? null : points.get(points.size() - 1).spot;
    }

    public int gapLinkCount() {
        int count = 0;
        for (Point point : points) {
            if (point.gapLink) {
                count++;
            }
        }
        return count;
    }

    public static String csvHeader() {
        return "track_id,frame,x_px,y_px,sigma_px,snr,gap_link,method";
    }

    public String toCsv() {
        StringBuilder sb = new StringBuilder();
        for (Point point : points) {
            TrackingSpot spot = point.spot;
            sb.append(String.format(Locale.US,
                    "%d,%d,%.3f,%.3f,%.3f,%.2f,%d,%s%n",
                    id, spot.frame, spot.x, spot.y, spot.sigma, spot.snr,
                    point.gapLink ? 1 : 0, spot.method));
        }
        return sb.toString();
    }

    /** 轨迹上的一个定位点。 */
    public static final class Point {
        public final TrackingSpot spot;
        public final boolean gapLink;

        Point(TrackingSpot spot, boolean gapLink) {
            this.spot = spot;
            this.gapLink = gapLink;
        }
    }
}
