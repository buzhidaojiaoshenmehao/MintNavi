package com.usernav.amapdemo;

import android.graphics.Bitmap;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Optional provider data. Missing lane or junction data never creates an empty UI slot. */
final class GuidanceAssistance {
  enum Direction {
    STRAIGHT("\ue5d8", "直行"), LEFT("\ueba6", "左转"), RIGHT("\uebab", "右转"),
    SLIGHT_LEFT("\ueba4", "向左前方"), SLIGHT_RIGHT("\ueb9a", "向右前方"),
    UTURN("\ueba1", "掉头");
    final String glyph, description;
    Direction(String glyph, String description) { this.glyph = glyph; this.description = description; }
  }

  static final class Lane {
    final Direction direction;
    final boolean recommended;
    final int backgroundAction, frontAction;
    Lane(Direction direction, boolean recommended) {
      if (direction == null) throw new IllegalArgumentException("Lane direction is required");
      this.direction = direction;
      this.recommended = recommended;
      backgroundAction = direction == Direction.LEFT ? 1 : direction == Direction.RIGHT ? 3
          : direction == Direction.UTURN ? 5 : 0;
      frontAction = recommended ? backgroundAction : 255;
    }
    Lane(int backgroundAction, int frontAction) {
      this.direction = Direction.STRAIGHT;
      this.backgroundAction = backgroundAction;
      this.frontAction = frontAction;
      recommended = frontAction != 255;
    }
  }

  static GuidanceAssistance fromSdk(com.amap.api.navi.model.AMapLaneInfo info) {
    if (info == null || info.laneCount < 1 || info.laneCount > 8
        || info.backgroundLane == null || info.frontLane == null
        || info.backgroundLane.length < info.laneCount || info.frontLane.length < info.laneCount)
      return NONE;
    ArrayList<Lane> lanes = new ArrayList<>();
    for (int i = 0; i < info.laneCount; i++)
      lanes.add(new Lane(info.backgroundLane[i], info.frontLane[i]));
    return new GuidanceAssistance(lanes, null);
  }

  static final GuidanceAssistance NONE = new GuidanceAssistance(Collections.emptyList(), null);
  final List<Lane> lanes;
  final Bitmap junction;

  GuidanceAssistance(List<Lane> lanes, Bitmap junction) {
    if (lanes != null && lanes.size() > 8) throw new IllegalArgumentException("At most eight lanes");
    ArrayList<Lane> copy = new ArrayList<>();
    if (lanes != null) for (Lane lane : lanes) {
      if (lane == null) throw new IllegalArgumentException("Lane data must be complete");
      copy.add(lane);
    }
    this.lanes = Collections.unmodifiableList(copy);
    this.junction = junction;
  }

  static List<Lane> previewLanes(int count) {
    ArrayList<Lane> lanes = new ArrayList<>();
    for (int i = 0; i < count; i++) lanes.add(new Lane(
        i < Math.min(2, count) ? Direction.LEFT : i == count - 1 ? Direction.RIGHT : Direction.STRAIGHT,
        i < Math.min(2, count)));
    return lanes;
  }
}
