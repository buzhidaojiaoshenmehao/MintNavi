package com.usernav.amapdemo;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.test.InstrumentationTestCase;
import android.view.View;
import android.widget.TextView;
import java.util.ArrayList;

/** Exercises layout contracts that cannot be verified by a successful Java build. */
public final class GuidanceHudTest extends InstrumentationTestCase {
  private GuidanceHud hud;

  private void create(float fontScale, int widthDp) throws Throwable {
    runTestOnUiThread(() -> {
      Context context = getInstrumentation().getTargetContext();
      Configuration config = new Configuration(context.getResources().getConfiguration());
      config.fontScale = fontScale;
      context = context.createConfigurationContext(config);
      hud = new GuidanceHud(context, () -> {}, () -> {}, () -> {}, () -> {}, () -> {}, () -> {}, () -> {});
      layout(widthDp);
    });
  }

  private void layout(int widthDp) {
    for (int i = 0; i < 2; i++) {
      int width = Ui.dp(hud.getContext(), widthDp), height = Ui.dp(hud.getContext(), 720);
      hud.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
          View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY));
      hud.layout(0, 0, width, height);
    }
  }

  public void testDefaultHasNoEmptyAssistanceSlots() throws Throwable {
    create(1, 1280);
    runTestOnUiThread(() -> {
      assertEquals(View.GONE, hud.lanes.getVisibility());
      assertEquals(View.GONE, hud.junction.getVisibility());
      assertEquals(Ui.dp(hud.getContext(), 140), hud.guidance.getHeight());
      assertTrue(hud.pause.isFocusable());
    });
  }

  public void testEveryLaneCountFitsAndHasNoVisibleRemarks() throws Throwable {
    create(1, 1280);
    runTestOnUiThread(() -> {
      for (int count = 1; count <= 8; count++) {
        hud.assistance(new GuidanceAssistance(GuidanceAssistance.previewLanes(count), null));
        layout(1280);
        assertEquals(count, hud.lanes.getChildCount());
        int previousRight = hud.lanes.getPaddingLeft();
        for (int i = 0; i < count; i++) {
          View arrow = hud.lanes.getChildAt(i);
          assertTrue("Lane diagrams must render real direction combinations", arrow instanceof LaneArrowView);
          assertTrue(arrow.getContentDescription().toString().contains("第" + (i + 1) + "车道"));
          assertTrue("A lane must remain readable", arrow.getWidth() >= Ui.dp(hud.getContext(), 40));
          assertTrue(arrow.getLeft() >= previousRight);
          previousRight = arrow.getRight();
        }
        assertTrue(previousRight <= hud.lanes.getWidth() - hud.lanes.getPaddingRight());
      }
    });
  }

  public void testAllFourAvailabilityStatesKeepCoreAnchorsStable() throws Throwable {
    create(1, 1280);
    runTestOnUiThread(() -> {
      int instructionTop = hud.guidance.getTop(), instructionLeft = hud.guidance.getLeft();
      int trayTop = hud.tray.getTop(), anchorX = hud.anchorX(), anchorY = hud.anchorY();
      Bitmap bitmap = Bitmap.createBitmap(8, 6, Bitmap.Config.ARGB_8888);
      for (int bits = 0; bits < 4; bits++) {
        hud.assistance(new GuidanceAssistance((bits & 1) == 0 ? null : GuidanceAssistance.previewLanes(8),
            (bits & 2) == 0 ? null : bitmap));
        layout(1280);
        assertEquals((bits & 1) == 0 ? View.GONE : View.VISIBLE, hud.lanes.getVisibility());
        assertEquals((bits & 2) == 0 ? View.GONE : View.VISIBLE, hud.junction.getVisibility());
        assertEquals(instructionTop, hud.guidance.getTop());
        assertEquals(instructionLeft, hud.guidance.getLeft());
        assertEquals(trayTop, hud.tray.getTop());
        assertEquals(anchorX, hud.anchorX());
        assertEquals(anchorY, hud.anchorY());
        if ((bits & 2) != 0) assertTrue("Floating guidance groups must not overlap",
            hud.guidance.getRight() + Ui.dp(hud.getContext(), 20) <= hud.junction.getLeft());
      }
      hud.assistance(null);
      assertNull(hud.junctionImage.getDrawable());
    });
  }

  public void testLargeTextAndNarrowerLandscapePreserveEightLanes() throws Throwable {
    create(1.3f, 960);
    runTestOnUiThread(() -> {
      hud.maneuver("300 米", "左转", "进入人民大道", "\ueba6");
      hud.assistance(new GuidanceAssistance(GuidanceAssistance.previewLanes(8), null));
      layout(960);
      float iconSize = Ui.dp(hud.getContext(), 28);
      for (int i = 0; i < 8; i++) assertTrue(hud.lanes.getChildAt(i).getWidth() > iconSize);
      assertTrue(hud.tray.getRight() < hud.getWidth() - Ui.dp(hud.getContext(), 80));
      View copy = (View) hud.instruction.getParent(), maneuver = (View) copy.getParent();
      assertTrue("Large text must fit in the maneuver surface",
          copy.getBottom() <= maneuver.getHeight() - maneuver.getPaddingBottom());
    });
  }

  public void testOverviewNeverOverlapsJourneyControlsOrVehicle() throws Throwable {
    create(1.3f, 960);
    runTestOnUiThread(() -> {
      for (int width : new int[] {960, 1280, 1707}) {
        layout(width);
        assertTrue("The entire journey bar must remain outside the eagle-eye map",
            hud.tray.getRight() + Ui.dp(hud.getContext(), 16) <= hud.overviewCard.getLeft());
        View controls = (View) hud.follow.getParent();
        assertTrue("Zoom and follow controls must stay above the eagle-eye map",
            controls.getBottom() + Ui.dp(hud.getContext(), 12) <= hud.overviewCard.getTop());
        assertTrue("The followed car must stay outside the eagle-eye map",
            hud.anchorX() + Ui.dp(hud.getContext(), 40) < hud.overviewCard.getLeft());
        assertTrue("Both the car and its road need clearance below the turn card",
            hud.anchorY() > hud.guidance.getBottom() + Ui.dp(hud.getContext(), 100));
        assertTrue(hud.overviewContent.getHeight() >= Ui.dp(hud.getContext(), 128));
        assertTrue(hud.overviewCard.getBottom() < hud.getHeight());
      }
    });
  }

  public void testProviderDataIsCopiedAndOversizedLanesAreRejected() throws Throwable {
    ArrayList<GuidanceAssistance.Lane> lanes = new ArrayList<>(GuidanceAssistance.previewLanes(8));
    GuidanceAssistance data = new GuidanceAssistance(lanes, null);
    lanes.clear();
    assertEquals(8, data.lanes.size());
    try {
      new GuidanceAssistance(GuidanceAssistance.previewLanes(9), null);
      fail("Nine lanes must not be silently truncated");
    } catch (IllegalArgumentException expected) { }
  }

  public void testKeepLaneAndUTurnRemainDistinctFromTurning() {
    assertEquals("靠左行驶", Trip.maneuver("靠左"));
    assertEquals("靠右行驶", Trip.maneuver("靠右"));
    assertEquals("左转", Trip.maneuver("左转"));
    assertEquals("掉头", Trip.maneuver("左转调头"));
    assertEquals("掉头", Trip.maneuver("左转掉头"));
    assertEquals("进入辅路", Trip.maneuver("进入辅路"));
    assertFalse(Trip.arrow("靠左").equals(Trip.arrow("左转")));
    assertFalse(Trip.arrow("靠右").equals(Trip.arrow("右转")));
  }
}
