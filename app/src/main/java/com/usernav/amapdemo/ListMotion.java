package com.usernav.amapdemo;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;

/** Short, local list transitions that respect the system animation setting. */
final class ListMotion {
  private ListMotion() {}

  static void appear(View item, int position) {
    item.animate().cancel();
    long duration = PanelMotion.duration(item, 200);
    if (duration == 0) {
      item.setAlpha(1f);
      item.setTranslationY(0f);
      return;
    }
    item.setAlpha(0f);
    item.setTranslationY(Ui.dp(item.getContext(), 10));
    item.animate()
        .alpha(1f)
        .translationY(0f)
        .setStartDelay(Math.min(position, 5) * 30L)
        .setDuration(duration)
        .setInterpolator(new PathInterpolator(.2f, 0f, 0f, 1f))
        .start();
  }

  static void cancelAppear(ViewGroup list) {
    for (int i = 0; i < list.getChildCount(); i++) list.getChildAt(i).animate().cancel();
  }

  static Animator remove(View item, Runnable removed) {
    item.animate().cancel();
    if (PanelMotion.duration(item, 120) == 0 || item.getHeight() == 0) {
      removed.run();
      return null;
    }
    AnimatorSet fade = new AnimatorSet();
    fade.playTogether(
        ObjectAnimator.ofFloat(item, View.ALPHA, item.getAlpha(), 0f),
        ObjectAnimator.ofFloat(item, View.TRANSLATION_X, 0f, -Ui.dp(item.getContext(), 12)));
    fade.setDuration(120);

    int height = item.getHeight();
    ValueAnimator collapse = ValueAnimator.ofInt(height, 0);
    collapse.setDuration(180);
    collapse.addUpdateListener(animation -> {
      ViewGroup.LayoutParams params = item.getLayoutParams();
      params.height = (Integer) animation.getAnimatedValue();
      item.setLayoutParams(params);
    });
    AnimatorSet motion = new AnimatorSet();
    motion.playSequentially(fade, collapse);
    motion.setInterpolator(new PathInterpolator(.2f, 0f, 0f, 1f));
    motion.addListener(new AnimatorListenerAdapter() {
      boolean cancelled;
      @Override public void onAnimationCancel(Animator animation) { cancelled = true; }
      @Override public void onAnimationEnd(Animator animation) {
        if (!cancelled) removed.run();
      }
    });
    motion.start();
    return motion;
  }
}
