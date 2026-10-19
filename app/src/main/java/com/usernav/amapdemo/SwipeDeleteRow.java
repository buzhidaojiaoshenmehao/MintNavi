package com.usernav.amapdemo;

import android.animation.Animator;
import android.content.Context;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.TextView;

/** Swiping only reveals an action; deletion always requires a separate button click. */
final class SwipeDeleteRow extends FrameLayout {
  static final class Group {
    private SwipeDeleteRow open;

    void opening(SwipeDeleteRow row) {
      if (open != null && open != row) open.reveal(false);
      open = row;
    }

    void closed(SwipeDeleteRow row) {
      if (open == row) open = null;
    }

    void close() {
      if (open != null) open.reveal(false);
    }
  }

  private final View content;
  private final TextView delete;
  private final Group group;
  private final int actionWidth, touchSlop;
  private float downX, downY, downOffset;
  private boolean dragging, vertical, revealed, removing;
  private Animator removal;

  SwipeDeleteRow(Context context, View content, String label, Group group,
      Runnable selected, Runnable deleted) {
    super(context);
    this.content = content;
    this.group = group;
    actionWidth = Ui.dp(context, 80);
    touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
    Ui.round(this, Ui.CARD, 14);
    setClipToOutline(true);

    delete = Ui.bold(context, "删除", 15, Color.WHITE);
    delete.setGravity(Gravity.CENTER);
    delete.setContentDescription("删除" + label);
    Ui.round(delete, 0xffcf4942, 14);
    Ui.click(delete, () -> { if (revealed && !removing) deleted.run(); });
    addView(delete, new FrameLayout.LayoutParams(actionWidth, -1, Gravity.RIGHT));
    delete.setVisibility(View.INVISIBLE);
    delete.setFocusable(false);
    delete.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);

    Ui.round(content, Ui.CARD, 14);
    Ui.click(content, () -> {
      if (removing) return;
      if (revealed || content.getTranslationX() < 0f) reveal(false);
      else selected.run();
    });
    content.setAccessibilityDelegate(new View.AccessibilityDelegate() {
      @Override public void onInitializeAccessibilityNodeInfo(
          View host, AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(host, info);
        info.setClassName("android.widget.Button");
        if (!removing) info.addAction(new AccessibilityNodeInfo.AccessibilityAction(
            revealed ? AccessibilityNodeInfo.ACTION_COLLAPSE : AccessibilityNodeInfo.ACTION_EXPAND,
            revealed ? "收起删除按钮" : "显示删除按钮"));
      }

      @Override public boolean performAccessibilityAction(View host, int action, Bundle args) {
        if (!removing && (action == AccessibilityNodeInfo.ACTION_EXPAND
            || action == AccessibilityNodeInfo.ACTION_COLLAPSE)) {
          reveal(action == AccessibilityNodeInfo.ACTION_EXPAND);
          return true;
        }
        return super.performAccessibilityAction(host, action, args);
      }
    });
    addView(content, new FrameLayout.LayoutParams(-1, -2));
  }

  @Override protected void onMeasure(int widthSpec, int heightSpec) {
    super.onMeasure(widthSpec, heightSpec);
    delete.measure(MeasureSpec.makeMeasureSpec(actionWidth, MeasureSpec.EXACTLY),
        MeasureSpec.makeMeasureSpec(getMeasuredHeight(), MeasureSpec.EXACTLY));
  }

  private void reveal(boolean show) {
    if (removing) return;
    content.animate().cancel();
    revealed = show;
    if (show) group.opening(this); else group.closed(this);
    boolean restoreFocus = !show && delete.hasFocus();
    delete.setVisibility(View.VISIBLE);
    delete.setFocusable(show);
    delete.setImportantForAccessibility(show ? View.IMPORTANT_FOR_ACCESSIBILITY_YES
        : View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
    if (restoreFocus) content.requestFocus();
    float target = show ? -actionWidth : 0f;
    long duration = PanelMotion.duration(this, 160);
    if (duration == 0) {
      content.setTranslationX(target);
      if (!show) delete.setVisibility(View.INVISIBLE);
    } else {
      content.animate().translationX(target).setDuration(duration)
          .setInterpolator(new PathInterpolator(.2f, 0f, 0f, 1f))
          .withEndAction(() -> { if (!revealed) delete.setVisibility(View.INVISIBLE); })
          .start();
    }
  }

  @Override public boolean onInterceptTouchEvent(MotionEvent event) {
    if (removing) return true;
    switch (event.getActionMasked()) {
      case MotionEvent.ACTION_DOWN:
        downX = event.getX();
        downY = event.getY();
        downOffset = content.getTranslationX();
        dragging = false;
        vertical = false;
        if (group.open != this) group.close();
        // Decide the gesture direction before the vertical ScrollView takes it over.
        getParent().requestDisallowInterceptTouchEvent(true);
        break;
      case MotionEvent.ACTION_MOVE:
        float dx = event.getX() - downX;
        float dy = event.getY() - downY;
        if (!vertical && Math.abs(dx) > touchSlop && Math.abs(dx) > Math.abs(dy)) {
          dragging = true;
          content.animate().cancel();
          group.opening(this);
          delete.setVisibility(View.VISIBLE);
          content.setTranslationX(Math.max(-actionWidth, Math.min(0f, downOffset + dx)));
          getParent().requestDisallowInterceptTouchEvent(true);
          return true;
        }
        if (Math.abs(dy) > touchSlop && Math.abs(dy) >= Math.abs(dx)) {
          vertical = true;
          getParent().requestDisallowInterceptTouchEvent(false);
          if (revealed) reveal(false);
        }
        break;
      case MotionEvent.ACTION_UP:
        getParent().requestDisallowInterceptTouchEvent(false);
        // A short vertical drag must not become a click if there was no second move event.
        return vertical;
      case MotionEvent.ACTION_CANCEL:
        getParent().requestDisallowInterceptTouchEvent(false);
        break;
    }
    return false;
  }

  @Override public boolean onTouchEvent(MotionEvent event) {
    if (removing) return true;
    if (!dragging) return super.onTouchEvent(event);
    switch (event.getActionMasked()) {
      case MotionEvent.ACTION_MOVE:
        content.setTranslationX(Math.max(-actionWidth,
            Math.min(0f, downOffset + event.getX() - downX)));
        break;
      case MotionEvent.ACTION_UP:
      case MotionEvent.ACTION_CANCEL:
      case MotionEvent.ACTION_POINTER_DOWN:
        boolean show = event.getActionMasked() == MotionEvent.ACTION_UP
            ? content.getTranslationX() < -actionWidth * .4f : revealed;
        dragging = false;
        getParent().requestDisallowInterceptTouchEvent(false);
        reveal(show);
        break;
    }
    return true;
  }

  @Override public boolean dispatchKeyEvent(KeyEvent event) {
    if (!removing && event.getAction() == KeyEvent.ACTION_DOWN && event.hasNoModifiers()) {
      if (event.getKeyCode() == KeyEvent.KEYCODE_DPAD_LEFT) {
        reveal(true);
        delete.requestFocus();
        return true;
      }
      if (event.getKeyCode() == KeyEvent.KEYCODE_DPAD_RIGHT && revealed) {
        reveal(false);
        return true;
      }
    }
    return super.dispatchKeyEvent(event);
  }

  void removeWithAnimation(Runnable removed) {
    if (removing) return;
    removing = true;
    group.closed(this);
    content.animate().cancel();
    content.setEnabled(false);
    delete.setEnabled(false);
    setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
    removal = ListMotion.remove(this, () -> {
      removal = null;
      removed.run();
    });
  }

  void cancelMotion() {
    group.closed(this);
    animate().cancel();
    content.animate().cancel();
    if (removal != null) {
      removal.cancel();
      removal = null;
    }
  }

  @Override protected void onDetachedFromWindow() {
    cancelMotion();
    super.onDetachedFromWindow();
  }
}
