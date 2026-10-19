package com.usernav.amapdemo;

import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.provider.Settings;
import android.test.InstrumentationTestCase;
import android.view.KeyEvent;
import android.view.View;
import java.io.File;
import java.io.FileOutputStream;
import java.util.concurrent.atomic.AtomicInteger;

/** Run on the isolated startup emulator; no installation cleanup or app-data clearing. */
public final class StartupScreenTest extends InstrumentationTestCase {
  private StartupScreen screen;
  private final AtomicInteger completions = new AtomicInteger();
  private final java.util.concurrent.atomic.AtomicLong finishedAt = new java.util.concurrent.atomic.AtomicLong();

  private void create(float fontScale, int widthDp) throws Throwable {
    runTestOnUiThread(() -> {
      Context context = getInstrumentation().getTargetContext();
      Configuration config = new Configuration(context.getResources().getConfiguration());
      config.fontScale = fontScale;
      screen = new StartupScreen(context.createConfigurationContext(config), () -> {
        finishedAt.set(android.os.SystemClock.uptimeMillis());
        completions.incrementAndGet();
      });
      int width = Ui.dp(context, widthDp), height = Ui.dp(context, 720);
      screen.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
          View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY));
      screen.layout(0, 0, width, height);
    });
  }

  public void testColdStartKeyboardSkipDoesNotActivateFollowingConsent() throws Throwable {
    Context context = getInstrumentation().getTargetContext();
    android.content.SharedPreferences prefs = context.getSharedPreferences("MainActivity", Context.MODE_PRIVATE);
    boolean existed = prefs.contains("map_privacy"), old = prefs.getBoolean("map_privacy", false);
    try {
      prefs.edit().putBoolean("map_privacy", false).commit();
      for (int key : new int[] {KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_ESCAPE}) {
        java.util.concurrent.atomic.AtomicBoolean handled = new java.util.concurrent.atomic.AtomicBoolean();
        java.util.concurrent.atomic.AtomicReference<Throwable> failure = new java.util.concurrent.atomic.AtomicReference<>();
        androidx.test.runner.lifecycle.ActivityLifecycleCallback callback = (current, stage) -> {
          if (!(current instanceof MainActivity)
              || stage != androidx.test.runner.lifecycle.Stage.RESUMED || !handled.compareAndSet(false, true)) return;
          MainActivity activity = (MainActivity) current;
          try {
            StartupScreen intro = activity.getWindow().getDecorView().findViewWithTag("startup-screen");
            assertNotNull("Cold start must expose its skippable introduction", intro);
            activity.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, key));
            assertFalse("Consume the full key cycle before changing windows", intro.isFinished());
            activity.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, key));
            assertTrue(intro.isFinished());
            assertNull(activity.getWindow().getDecorView().findViewWithTag("startup-screen"));
            assertFalse(prefs.getBoolean("map_privacy", false));
            assertNull("The map SDK must wait for consent", activity.home);
          } catch (Throwable error) { failure.set(error); }
        };
        runTestOnUiThread(() -> androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
            .getInstance().addLifecycleCallback(callback));
        Intent intent = new Intent(context, MainActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        MainActivity activity = (MainActivity) getInstrumentation().startActivitySync(intent);
        try {
          assertTrue(handled.get());
          if (failure.get() != null) throw failure.get();
        } finally {
          runTestOnUiThread(() -> {
            androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance().removeLifecycleCallback(callback);
            activity.finish();
          });
        }
        getInstrumentation().waitForIdleSync();
      }
    } finally {
      if (existed) prefs.edit().putBoolean("map_privacy", old).commit();
      else prefs.edit().remove("map_privacy").commit();
    }
  }

  public void testSkipAndLateMapReadyCompleteOnlyOnce() throws Throwable {
    create(1, 1280);
    runTestOnUiThread(() -> {
      assertTrue(screen.skip.isFocusable());
      assertTrue(screen.skip.getHeight() >= Ui.dp(screen.getContext(), 48));
      screen.skip.performClick();
      screen.mapReady();
      screen.start();
      screen.skip();
      assertEquals(1, completions.get());
    });
  }

  public void testReadyMapDoesNotShortenTwoSecondsOfVisibleBranding() throws Throwable {
    create(1, 1280);
    java.util.concurrent.atomic.AtomicLong startedAt = new java.util.concurrent.atomic.AtomicLong();
    runTestOnUiThread(() -> {
      screen.mapReady();
      assertEquals(0, completions.get());
      assertFalse(screen.isFinished());
      startedAt.set(android.os.SystemClock.uptimeMillis());
      screen.start();
    });
    Thread.sleep(1700);
    runTestOnUiThread(() -> { screen.mapReady(); assertEquals(0, completions.get()); });
    Thread.sleep(550);
    runTestOnUiThread(() -> assertEquals(1, completions.get()));
    assertTrue("The visible intro must get two seconds even on a cached map",
        finishedAt.get() - startedAt.get() >= 2000);
  }

  public void testHiddenIntroDoesNotSpendItsVisibleDisplayTime() throws Throwable {
    create(1, 1280);
    runTestOnUiThread(screen::mapReady);
    Thread.sleep(2200);
    runTestOnUiThread(() -> {
      assertEquals(0, completions.get());
      assertFalse(screen.isFinished());
      screen.skip();
      assertEquals(1, completions.get());
    });
  }

  public void testNoMapCallbackStillLeavesWithinBound() throws Throwable {
    create(1, 1280);
    runTestOnUiThread(screen::start);
    Thread.sleep(2250);
    runTestOnUiThread(() -> assertEquals(1, completions.get()));
  }

  public void testPauseAndResumeDoNotReplayAndDisposeDoesNotNavigate() throws Throwable {
    create(1, 1280);
    runTestOnUiThread(() -> {
      screen.start();
      screen.pause();
      assertEquals(0, completions.get());
      screen.resume();
      assertEquals(1, completions.get());
      screen.dispose();
    });
    create(1, 1280);
    runTestOnUiThread(() -> { screen.start(); screen.dispose(); screen.mapReady(); });
    assertEquals(1, completions.get());
    create(1, 1280);
    runTestOnUiThread(() -> { screen.pause(); screen.resume(); screen.start(); });
    assertEquals(2, completions.get());
  }

  public void testLargeTextAndNarrowLandscapeKeepBrandAndSkipVisible() throws Throwable {
    create(1.3f, 960);
    runTestOnUiThread(() -> {
      screen.render(1);
      assertTrue(screen.brand.getLeft() >= Ui.dp(screen.getContext(), 32));
      assertTrue(screen.brand.getBottom() < screen.skip.getTop());
      assertTrue(screen.title.getLayout().getLineWidth(0) <= screen.title.getWidth());
      assertTrue(screen.status.getLayout().getLineWidth(0) <= screen.status.getWidth());
      assertTrue(screen.skip.getRight() < screen.getWidth());
      assertEquals("薄荷导航", screen.title.getText().toString());
    });
  }

  public void testSpaceActivatesTheSkipControl() throws Throwable {
    create(1, 1280);
    runTestOnUiThread(() -> {
      screen.skip.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_SPACE));
      screen.skip.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_SPACE));
      assertEquals(1, completions.get());
    });
  }

  public void testReducedMotionCompletesImmediately() throws Throwable {
    Context context = getInstrumentation().getTargetContext();
    String old = Settings.Global.getString(context.getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE);
    try {
      shell("settings put global animator_duration_scale 0");
      create(1, 1280);
      runTestOnUiThread(() -> { screen.start(); assertEquals(1, completions.get()); });
    } finally {
      shell(old == null ? "settings put global animator_duration_scale 1"
          : "settings put global animator_duration_scale " + old);
    }
  }

  public void testLauncherUsesAdaptiveIconAndLoadsWithoutClippingTheCenter() throws Exception {
    Context context = getInstrumentation().getTargetContext();
    android.graphics.drawable.Drawable icon = context.getPackageManager().getApplicationIcon(context.getPackageName());
    if (android.os.Build.VERSION.SDK_INT >= 26)
      assertTrue(icon instanceof android.graphics.drawable.AdaptiveIconDrawable);
    Bitmap bitmap = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888);
    icon.setBounds(0, 0, 256, 256);
    icon.draw(new android.graphics.Canvas(bitmap));
    assertTrue(android.graphics.Color.alpha(bitmap.getPixel(128, 128)) > 0);
    int minWhite = 256, maxWhite = 0;
    for (int y = 0; y < 256; y++) for (int x = 0; x < 256; x++) {
      int color = bitmap.getPixel(x, y);
      if (android.graphics.Color.alpha(color) > 200 && android.graphics.Color.red(color) > 230
          && android.graphics.Color.green(color) > 230 && android.graphics.Color.blue(color) > 230) {
        minWhite = Math.min(minWhite, x);
        maxWhite = Math.max(maxWhite, x);
      }
    }
    assertTrue("The map mark needs a launcher-mask safe zone", minWhite >= 32 && maxWhite <= 224);
    try (FileOutputStream out = new FileOutputStream(new File(context.getFilesDir(), "launcher-icon.png"))) {
      bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
    }
    bitmap.recycle();
  }

  private void shell(String command) throws Exception {
    try (android.os.ParcelFileDescriptor pipe = getInstrumentation().getUiAutomation().executeShellCommand(command);
        java.io.InputStream input = new android.os.ParcelFileDescriptor.AutoCloseInputStream(pipe)) {
      while (input.read() != -1) { }
    }
  }

  public void testVisualEvidenceAndAnimation() throws Throwable {
    Context context = getInstrumentation().getTargetContext();
    Intent intent = new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    MainActivity activity = (MainActivity) getInstrumentation().startActivitySync(intent);
    try {
      Thread.sleep(2600);
      runTestOnUiThread(() -> {
        AppDialog.dismissAll(activity);
        screen = new StartupScreen(activity, completions::incrementAndGet);
        activity.setContentView(screen);
        screen.render(1f);
      });
      getInstrumentation().waitForIdleSync();
      Thread.sleep(150);
      capture("startup-final.png");
      runTestOnUiThread(() -> { screen.render(0f); screen.start(); });
      for (int i = 0; i < 10; i++) {
        capture(String.format(java.util.Locale.ROOT, "startup-frame-%02d.png", i));
        Thread.sleep(90);
      }
      Thread.sleep(2250);
      assertEquals(1, completions.get());
    } finally {
      runTestOnUiThread(activity::finish);
    }
  }

  private void capture(String name) throws Exception {
    Bitmap bitmap = getInstrumentation().getUiAutomation().takeScreenshot();
    assertNotNull(bitmap);
    File file = new File(getInstrumentation().getTargetContext().getFilesDir(), name);
    try (FileOutputStream out = new FileOutputStream(file)) {
      assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out));
    }
    bitmap.recycle();
  }
}
