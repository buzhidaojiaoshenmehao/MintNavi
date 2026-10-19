package com.usernav.amapdemo;

import android.app.Activity;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.lang.ref.WeakReference;

/** Non-modal feedback shares the dialog palette without taking keyboard focus. */
final class AppNotice {
  private static final Handler handler = new Handler(Looper.getMainLooper());
  private static WeakReference<View> current = new WeakReference<>(null);
  private static final Runnable hide = AppNotice::clear;

  static void show(Context context, String text) {
    Activity activity = AppDialog.activity(context);
    if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
    clear();
    FrameLayout host = activity.findViewById(android.R.id.content);
    LinearLayout notice = Ui.row(context);
    Ui.pad(notice, 16, 8, 6, 8);
    Ui.round(notice, Ui.CHROME, 24);
    notice.setElevation(Ui.dp(context, 10));
    notice.addView(Ui.icon(context, "\ue88e", 22, Ui.GREEN, null), Ui.lp(context, 32, 40));
    TextView copy = Ui.text(context, text, 14, android.graphics.Color.WHITE);
    Ui.pad(copy, 8, 4, 12, 4);
    copy.setMaxWidth(Ui.dp(context, 470));
    notice.addView(copy, new LinearLayout.LayoutParams(-2, -2));
    TextView close = Ui.icon(context, "\ue5cd", 20, android.graphics.Color.WHITE, "关闭提示");
    Ui.click(close, AppNotice::clear);
    notice.addView(close, Ui.lp(context, 48, 48));
    host.addView(notice, Ui.fp(context, -2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL,
        24, 0, 24, 24));
    current = new WeakReference<>(notice);
    notice.announceForAccessibility(text);
    int duration = 4000;
    if (android.os.Build.VERSION.SDK_INT >= 29) {
      AccessibilityManager manager = (AccessibilityManager)
          context.getSystemService(Context.ACCESSIBILITY_SERVICE);
      duration = manager.getRecommendedTimeoutMillis(duration,
          AccessibilityManager.FLAG_CONTENT_TEXT | AccessibilityManager.FLAG_CONTENT_CONTROLS);
    }
    handler.postDelayed(hide, duration);
  }

  static void clear() {
    handler.removeCallbacks(hide);
    View notice = current.get();
    if (notice != null && notice.getParent() instanceof ViewGroup)
      ((ViewGroup) notice.getParent()).removeView(notice);
    current.clear();
  }
}
