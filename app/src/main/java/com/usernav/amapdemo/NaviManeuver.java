package com.usernav.amapdemo;

import com.amap.api.navi.enums.IconType;

final class NaviManeuver {
  static String action(int icon) {
    switch (icon) {
      case IconType.LEFT: return "左转";
      case IconType.RIGHT: return "右转";
      case IconType.LEFT_FRONT: return "向左前方行驶";
      case IconType.RIGHT_FRONT: return "向右前方行驶";
      case IconType.LEFT_BACK: return "向左后方行驶";
      case IconType.RIGHT_BACK: return "向右后方行驶";
      case IconType.LEFT_TURN_AROUND: case IconType.U_TURN_RIGHT: return "掉头";
      case IconType.ENTER_ROUNDABOUT: case IconType.ENTRY_LEFT_RING: return "进入环岛";
      case IconType.OUT_ROUNDABOUT: case IconType.LEAVE_LEFT_RING: return "驶出环岛";
      case IconType.MERGE_LEFT: return "靠左行驶";
      case IconType.MERGE_RIGHT: return "靠右行驶";
      case IconType.ARRIVED_DESTINATION: return "到达目的地";
      case IconType.ARRIVED_WAYPOINT: return "到达途经点";
      default: return "直行";
    }
  }
}
