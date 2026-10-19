package com.usernav.amapdemo;

import android.animation.ValueAnimator;
import android.os.Build;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AlphaAnimation;
import android.view.animation.Animation;
import android.view.animation.AnimationSet;
import android.view.animation.PathInterpolator;
import android.view.animation.TranslateAnimation;
import com.usernav.page.engine.IPageAnimationProvider;

/** Motion is restricted to a panel's bounds. The map and rail are never translated or faded. */
final class PanelMotion implements IPageAnimationProvider {
  static final PanelMotion DEPTH = new PanelMotion("depth", 180, 130, 16, 8);
  static final PanelMotion SECTION = new PanelMotion("section", 140, 110, 0, 0);
  static final PanelMotion MODE = new PanelMotion("mode", 180, 130, 0, 0);
  static final PanelMotion NONE = new PanelMotion("none", 0, 0, 0, 0);
  static final String PANEL_TAG = "navigation-panel";
  final String name;
  private final long enterMs, exitMs;
  private final int enterDp, exitDp;

  private PanelMotion(String name, long enterMs, long exitMs, int enterDp, int exitDp) {
    this.name = name;
    this.enterMs = enterMs;
    this.exitMs = exitMs;
    this.enterDp = enterDp;
    this.exitDp = exitDp;
  }

  static PanelMotion named(String name) {
    return "section".equals(name) ? SECTION : "mode".equals(name) ? MODE : DEPTH;
  }

  static long duration(View view, long ms) {
    // The animator cache can lag a just-changed accessibility setting until the next window update.
    if (Settings.Global.getFloat(view.getContext().getContentResolver(),
        Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f) return 0;
    boolean enabled =
        Build.VERSION.SDK_INT >= 26
            ? ValueAnimator.areAnimatorsEnabled()
            : Settings.Global.getFloat(
                    view.getContext().getContentResolver(),
                    Settings.Global.ANIMATOR_DURATION_SCALE,
                    1f)
                != 0f;
    return enabled ? ms : 0;
  }

  private Animation hold() {
    Animation a = new AlphaAnimation(1f, 1f);
    a.setDuration(0);
    return a;
  }

  private Animation change(View view, boolean entering) {
    if (!PANEL_TAG.equals(view.getTag()) || this == NONE) return hold();
    AnimationSet set = new AnimationSet(true);
    set.addAnimation(new AlphaAnimation(entering ? 0f : 1f, entering ? 1f : 0f));
    int distance = Ui.dp(view.getContext(), entering ? enterDp : exitDp);
    if (distance != 0) {
      set.addAnimation(
          new TranslateAnimation(entering ? distance : 0, entering ? 0 : distance, 0, 0));
    }
    set.setDuration(duration(view, entering ? enterMs : exitMs));
    set.setInterpolator(new PathInterpolator(.2f, 0f, 0f, 1f));
    return set;
  }

  @Override
  public Animation enterForAdd(ViewGroup container, View view) {
    return change(view, true);
  }

  @Override
  public Animation leaveForAdd(ViewGroup container, View view) {
    return hold();
  }

  @Override
  public Animation enterForRemove(ViewGroup container, View view) {
    return hold();
  }

  @Override
  public Animation leaveForRemove(ViewGroup container, View view) {
    return change(view, false);
  }
}
