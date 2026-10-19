package com.usernav.amapdemo;

import android.content.Context;
import android.content.Intent;
import android.test.InstrumentationTestCase;
import android.view.View;
import com.amap.api.maps.model.LatLng;
import com.usernav.page.PageBundle;
import java.util.concurrent.atomic.AtomicReference;

/** Native SDK scene checks use an explicit fixture route, without making route-service calls. */
public final class NavigationSceneTest extends InstrumentationTestCase {
  private MainActivity activity;

  private void launch() throws Throwable {
    Context c = getInstrumentation().getTargetContext();
    assertTrue("Use the consented demo device", c.getSharedPreferences("MainActivity", 0)
        .getBoolean("map_privacy", false));
    activity = (MainActivity) getInstrumentation().startActivitySync(new Intent(c, MainActivity.class)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
    runTestOnUiThread(() -> {
      StartupScreen startup = activity.getWindow().getDecorView().findViewWithTag("startup-screen");
      if (startup != null) startup.skip();
      assertNotNull(activity.home);
    });
  }

  private void settle() throws InterruptedException { Thread.sleep(700); }

  private void awaitFollowCamera() throws Throwable {
    java.util.concurrent.atomic.AtomicBoolean ready = new java.util.concurrent.atomic.AtomicBoolean();
    for (int attempt = 0; attempt < 100; attempt++) {
      runTestOnUiThread(() -> ready.set(activity.home.map.getCameraPosition().tilt >= 45f));
      if (ready.get()) return;
      Thread.sleep(100);
    }
    AtomicReference<String> state = new AtomicReference<>();
    runTestOnUiThread(() -> state.set(activity.home.map.getCameraPosition().toString()));
    fail("The SDK must finish applying the 3D follow camera: " + state.get());
  }

  public void testNavigationPerspectiveOverviewAndRepeatedEntry() throws Throwable {
    launch();
    for (int pass = 0; pass < 2; pass++) {
      runTestOnUiThread(() -> {
        Trip trip = new Trip();
        trip.mode = "驾车";
        trip.meters = 900;
        trip.seconds = 180;
        trip.points.add(new LatLng(31.2304, 121.4737));
        trip.points.add(new LatLng(31.2304, 121.4777));
        trip.points.add(new LatLng(31.2324, 121.4777));
        trip.legs.add(new Trip.Leg("沿测试路线直行", "测试道路", "直行", 900, 0));
        activity.activeTrip = trip;
        PageBundle b = MainActivity.overlay(activity.home, PanelMotion.NONE);
        activity.home.startPage(MainActivity.NavigationPage.class, b);
      });
      settle();
      awaitFollowCamera();
      AtomicReference<MainActivity.NavigationPage> current = new AtomicReference<>();
      runTestOnUiThread(() -> {
        MainActivity.NavigationPage nav = (MainActivity.NavigationPage) activity.home.navigator().getTopPage();
        current.set(nav);
        if (nav.running) nav.togglePause();
        assertNotNull("Eagle-eye must be a real map, not an image", nav.miniMap);
        assertEquals(View.VISIBLE, nav.hud.overviewCard.getVisibility());
        assertEquals("No lane data should never fabricate lane arrows", View.GONE, nav.hud.lanes.getVisibility());
        assertTrue("Paused follow camera must remain 3D: " + activity.home.map.getCameraPosition()
                + ", overview=" + current.get().overview,
            activity.home.map.getCameraPosition().tilt >= 45f);
        assertTrue(activity.home.map.getCameraPosition().zoom >= 17);
        long time = android.os.SystemClock.uptimeMillis();
        for (int action : new int[] {android.view.MotionEvent.ACTION_DOWN, android.view.MotionEvent.ACTION_UP}) {
          android.view.MotionEvent touch = android.view.MotionEvent.obtain(time, time + 30,
              action, nav.miniMap.getWidth() / 2f, nav.miniMap.getHeight() / 2f, 0);
          nav.miniMap.dispatchTouchEvent(touch);
          touch.recycle();
        }
      });
      settle();
      runTestOnUiThread(() -> {
        MainActivity.NavigationPage nav = current.get();
        assertTrue("A tap on the map surface must switch the main camera to overview", nav.overview);
        nav.followVehicle();
        assertFalse(nav.overview);
      });
      awaitFollowCamera();
      if (pass == 0) {
        runTestOnUiThread(() -> {
          com.amap.api.navi.model.AMapLaneInfo lanes = new com.amap.api.navi.model.AMapLaneInfo();
          lanes.laneCount = 2; lanes.backgroundLane = new int[] {2, 4}; lanes.frontLane = new int[] {1, 255};
          current.get().sdkListener.showLaneInfo(lanes);
        });
        settle();
        runTestOnUiThread(() -> {
          assertEquals(2, current.get().hud.lanes.getChildCount());
          assertEquals(View.VISIBLE, current.get().hud.lanes.getVisibility());
          current.get().sdkListener.hideLaneInfo();
        });
        settle();
        runTestOnUiThread(() -> assertEquals(View.GONE, current.get().hud.lanes.getVisibility()));
      }
      runTestOnUiThread(() -> {
        assertTrue("SDK may clamp pitch by zoom, but must preserve a 3D perspective",
            activity.home.map.getCameraPosition().tilt >= 45f);
        current.get().closePanel();
      });
      settle();
      runTestOnUiThread(() -> {
        assertFalse(current.get().alive);
        assertNull("Closing the page must release the independent map", current.get().miniMap);
        assertSame(activity.home, activity.home.navigator().getTopPage());
      });
    }
  }

  @Override protected void tearDown() throws Exception {
    if (activity != null) getInstrumentation().runOnMainSync(() -> activity.finish());
    super.tearDown();
  }
}
