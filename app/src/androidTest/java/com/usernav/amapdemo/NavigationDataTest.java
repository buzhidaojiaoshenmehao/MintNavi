package com.usernav.amapdemo;

import android.test.InstrumentationTestCase;
import com.amap.api.maps.model.LatLng;
import com.amap.api.navi.model.AMapLaneInfo;
import java.util.Arrays;
import java.util.HashSet;

public final class NavigationDataTest extends InstrumentationTestCase {
  public void testInterpolationIsMonotonicAndFollowsTheRoadAroundCorners() {
    RouteMotion motion = new RouteMotion(Arrays.asList(new LatLng(31, 121),
        new LatLng(31, 121.001), new LatLng(31.001, 121.001)));
    motion.update(motion.total, 1000);
    double previous = -1;
    for (long time = 1000; time <= 2000; time += 16) {
      double distance = motion.distance(time);
      assertTrue(distance >= previous);
      RouteMotion.Pose pose = motion.pose(distance);
      if (distance < motion.cumulative[1]) assertEquals(31d, pose.point.latitude, .0000001);
      else assertEquals(121.001d, pose.point.longitude, .0000001);
      previous = distance;
    }
    assertEquals(motion.total, motion.distance(2500), .001);
  }

  public void testPauseFreezesMovementAndHeadingTakesShortestPath() {
    RouteMotion motion = new RouteMotion(Arrays.asList(new LatLng(31, 121), new LatLng(31.01, 121)));
    motion.update(100, 1000);
    assertEquals(50d, motion.distance(1500), .001);
    motion.freeze(1500);
    assertEquals(50d, motion.distance(100000), .001);
    assertEquals(0f, RouteMotion.angle(359, 1, .5f), .001f);
    assertEquals(0f, RouteMotion.angle(1, 359, .5f), .001f);
  }

  public void testSdkLaneDataPreservesCompoundDirectionsAndRejectsPartialPackets() {
    AMapLaneInfo info = new AMapLaneInfo();
    info.laneCount = 2; info.backgroundLane = new int[] {2, 4}; info.frontLane = new int[] {1, 255};
    GuidanceAssistance value = GuidanceAssistance.fromSdk(info);
    info.backgroundLane[0] = 3; info.frontLane[0] = 3;
    assertEquals(2, value.lanes.get(0).backgroundAction);
    assertEquals(1, value.lanes.get(0).frontAction);
    assertTrue(value.lanes.get(0).recommended);
    assertFalse(value.lanes.get(1).recommended);
    assertTrue(LaneArrowView.description(value.lanes.get(0).backgroundAction).contains("直行"));
    assertTrue(LaneArrowView.description(value.lanes.get(0).backgroundAction).contains("左转"));
    info.frontLane = new int[] {255};
    assertSame(GuidanceAssistance.NONE, GuidanceAssistance.fromSdk(info));
    assertSame(GuidanceAssistance.NONE, GuidanceAssistance.fromSdk(null));
  }

  public void testEveryThemeShipsDistinctOfflineMapColors() throws Exception {
    HashSet<String> digests = new HashSet<>();
    for (MapTheme theme : MapTheme.values()) {
      java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-256");
      try (java.io.InputStream in = getInstrumentation().getTargetContext().getAssets()
          .open("map-style/" + theme.id + "/style.data")) {
        byte[] buffer = new byte[4096]; int count;
        while ((count = in.read(buffer)) != -1) digest.update(buffer, 0, count);
      }
      assertTrue("Themes must not silently reuse one basemap", digests.add(Arrays.toString(digest.digest())));
      try (java.io.InputStream extra = getInstrumentation().getTargetContext().getAssets()
          .open("map-style/" + theme.id + "/style_extra.data")) { assertTrue(extra.read() >= 0); }
    }
  }
}
