package com.usernav.amapdemo;

import com.amap.api.maps.model.LatLng;
import java.util.List;

/** Samples distance on the polyline, rather than cutting across corners between two GPS points. */
final class RouteMotion {
  static final class Pose {
    final LatLng point;
    final float bearing;
    final int index;
    Pose(LatLng point, float bearing, int index) {
      this.point = point; this.bearing = bearing; this.index = index;
    }
  }
  final List<LatLng> points;
  final double[] cumulative, x, y;
  final double total;
  private final double longitudeScale;
  private double start, target;
  private long began, duration, lastSample;

  RouteMotion(List<LatLng> points) {
    if (points.size() < 2) throw new IllegalArgumentException("A route needs at least two points");
    this.points = points;
    cumulative = new double[points.size()]; x = new double[points.size()]; y = new double[points.size()];
    longitudeScale = 111320 * Math.cos(Math.toRadians(points.get(0).latitude));
    for (int i = 0; i < points.size(); i++) {
      x[i] = (points.get(i).longitude - points.get(0).longitude) * longitudeScale;
      y[i] = (points.get(i).latitude - points.get(0).latitude) * 111320;
      if (i > 0) cumulative[i] = cumulative[i - 1] + Math.hypot(x[i] - x[i - 1], y[i] - y[i - 1]);
    }
    total = cumulative[cumulative.length - 1];
  }

  double distance(long now) {
    if (duration <= 0) return target;
    double fraction = Math.max(0, Math.min(1, (now - began) / (double) duration));
    return start + (target - start) * fraction;
  }

  void update(double meters, long now) {
    start = distance(now);
    target = Math.max(start, Math.min(total, meters));
    duration = lastSample == 0 ? 1000 : Math.max(100, Math.min(1500, now - lastSample));
    began = lastSample = now;
  }

  void freeze(long now) { seek(distance(now)); }
  void seek(double meters) {
    start = target = Math.max(0, Math.min(total, meters));
    duration = lastSample = 0;
  }

  double project(LatLng point) {
    double px = (point.longitude - points.get(0).longitude) * longitudeScale;
    double py = (point.latitude - points.get(0).latitude) * 111320;
    double best = Double.MAX_VALUE, meters = target;
    for (int i = 0; i + 1 < points.size(); i++) {
      if (lastSample != 0 && (cumulative[i + 1] < target - 25 || cumulative[i] > target + 1000)) continue;
      double dx = x[i + 1] - x[i], dy = y[i + 1] - y[i];
      double length = dx * dx + dy * dy;
      double t = length == 0 ? 0 : Math.max(0, Math.min(1, ((px - x[i]) * dx + (py - y[i]) * dy) / length));
      double distance = Math.hypot(px - x[i] - t * dx, py - y[i] - t * dy);
      if (distance < best) { best = distance; meters = cumulative[i] + t * (cumulative[i + 1] - cumulative[i]); }
    }
    return meters;
  }

  private int segment(double meters) {
    int low = 0, high = points.size() - 1;
    while (low + 1 < high) {
      int mid = (low + high) / 2;
      if (cumulative[mid] <= meters) low = mid; else high = mid;
    }
    return low;
  }

  private LatLng point(double meters, int index) {
    double length = cumulative[index + 1] - cumulative[index];
    double t = length <= 0 ? 0 : Math.max(0, Math.min(1, (meters - cumulative[index]) / length));
    LatLng a = points.get(index), b = points.get(index + 1);
    return new LatLng(a.latitude + (b.latitude - a.latitude) * t, a.longitude + (b.longitude - a.longitude) * t);
  }

  Pose pose(double meters) {
    meters = Math.max(0, Math.min(total, meters));
    int index = segment(meters);
    LatLng current = point(meters, index);
    double lookDistance = Math.min(total, meters + 12);
    LatLng look = point(lookDistance, segment(lookDistance));
    double dx = (look.longitude - current.longitude) * longitudeScale;
    double dy = (look.latitude - current.latitude) * 111320;
    if (Math.abs(dx) + Math.abs(dy) < .001) {
      dx = x[index + 1] - x[index]; dy = y[index + 1] - y[index];
    }
    return new Pose(current, (float) ((Math.toDegrees(Math.atan2(dx, dy)) + 360) % 360), index);
  }

  static float angle(float from, float to, float fraction) {
    return (from + (((to - from + 540) % 360) - 180) * fraction + 360) % 360;
  }
}
