package com.usernav.amapdemo;

import com.amap.api.maps.model.LatLng;
import java.util.ArrayList;

/** Display model shared by real route planning and the explicitly labeled simulator. */
final class Trip {
  String label, mode;
  long seconds;
  float meters, tolls;
  int lights;
  int naviRouteId = -1;
  final ArrayList<LatLng> points = new ArrayList<>();
  final ArrayList<Leg> legs = new ArrayList<>();

  static final class Leg {
    String instruction, road, action;
    float meters;
    int pointIndex;
    GuidanceAssistance assistance = GuidanceAssistance.NONE;

    Leg(String i, String r, String a, float m, int p) {
      instruction = i;
      road = r;
      action = a;
      meters = m;
      pointIndex = p;
    }
  }

  static Trip navi(com.amap.api.navi.model.AMapNaviPath path, int routeId, int index) {
    Trip trip = new Trip();
    trip.naviRouteId = routeId;
    trip.mode = "驾车";
    trip.label = path.getLabels() == null || path.getLabels().isEmpty()
        ? "方案 " + (index + 1) : path.getLabels();
    trip.seconds = path.getAllTime();
    trip.meters = path.getAllLength();
    trip.tolls = path.getTollCost();
    trip.lights = path.getTrafficLightCount();
    if (path.getCoordList() != null) for (com.amap.api.navi.model.NaviLatLng p : path.getCoordList())
      trip.points.add(new LatLng(p.getLatitude(), p.getLongitude()));
    if (path.getSteps() != null) for (com.amap.api.navi.model.AMapNaviStep step : path.getSteps()) {
      String road = "";
      if (step.getLinks() != null && !step.getLinks().isEmpty()) road = step.getLinks().get(0).getRoadName();
      String action = NaviManeuver.action(step.getIconType());
      trip.legs.add(new Leg((road == null || road.isEmpty() ? "沿道路" : "沿" + road)
          + "行驶" + step.getLength() + "米，" + action, road, action,
          step.getLength(), Math.max(0, Math.min(trip.points.size() - 1, step.getStartIndex()))));
    }
    return trip;
  }

  String time() {
    long min = Math.max(1, Math.round(seconds / 60f));
    return min < 60 ? min + "分钟" : (min / 60) + "小时" + (min % 60) + "分";
  }

  String distance() {
    return String.format(java.util.Locale.CHINA, "%.1f公里", meters / 1000f);
  }

  static String arrow(String action) {
    if (action != null) {
      if (action.contains("掉头") || action.contains("调头")) return "\ueba1";
      if (action.contains("靠左") || action.contains("左前")) return "\ueba4";
      if (action.contains("靠右") || action.contains("右前")) return "\ueb9a";
      if (action.contains("左")) return "\ueba6";
      if (action.contains("右")) return "\uebab";
    }
    return "\ue5d8";
  }

  static String maneuver(String action) {
    if (action == null || action.isEmpty()) return "直行";
    if (action.contains("掉头") || action.contains("调头")) return "掉头";
    if (action.contains("靠左")) return "靠左行驶";
    if (action.contains("靠右")) return "靠右行驶";
    if (action.contains("左前")) return "向左前方行驶";
    if (action.contains("右前")) return "向右前方行驶";
    if (action.contains("左")) return "左转";
    if (action.contains("右")) return "右转";
    if (action.contains("环岛")) return action;
    return action;
  }
}
