package com.usernav.amapdemo;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.ContextWrapper;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.lang.ref.WeakReference;

/** The app's modal surface: fixed heading/actions, scrollable body and native focus containment. */
final class AppDialog extends Dialog {
  interface Choice { void select(int index); }

  private final int SECONDARY = Ui.MUTED;
  private static WeakReference<AppDialog> visible = new WeakReference<>(null);
  private final Activity owner;
  private final LinearLayout card, body, actions;
  private final TextView close;
  private View initialFocus;
  private Runnable onClosed;

  AppDialog(Context context, String title, String glyph) {
    super(context);
    owner = activity(context);
    if (owner != null) setOwnerActivity(owner);
    requestWindowFeature(Window.FEATURE_NO_TITLE);
    setTitle(title);
    setCanceledOnTouchOutside(true);
    int maxHeight = context.getResources().getDisplayMetrics().heightPixels - Ui.dp(context, 48);
    card = new LinearLayout(context) {
      @Override protected void onMeasure(int width, int height) {
        super.onMeasure(width, MeasureSpec.makeMeasureSpec(maxHeight, MeasureSpec.AT_MOST));
      }
    };
    card.setOrientation(LinearLayout.VERTICAL);
    Ui.pad(card, 24, 20, 24, 20);
    Ui.round(card, Ui.CARD, 28);
    card.setClipToOutline(true);
    if (Build.VERSION.SDK_INT >= 28) card.setAccessibilityPaneTitle(title);

    LinearLayout heading = Ui.row(context);
    TextView badge = Ui.icon(context, glyph, 24, Ui.TEAL, null);
    Ui.round(badge, Ui.SOFT, 16);
    heading.addView(badge, Ui.lp(context, 44, 44));
    TextView name = Ui.bold(context, title, 21, Ui.TEAL);
    Ui.pad(name, 14, 0, 6, 0);
    if (Build.VERSION.SDK_INT >= 28) name.setAccessibilityHeading(true);
    heading.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
    close = Ui.icon(context, "\ue5cd", 23, SECONDARY, "关闭" + title);
    Ui.round(close, Ui.SURFACE, 24);
    Ui.click(close, this::dismiss);
    heading.addView(close, Ui.lp(context, 48, 48));
    card.addView(heading);

    ScrollView scroll = new ScrollView(context);
    scroll.setFillViewport(false);
    scroll.setClipToPadding(false);
    Ui.pad(scroll, 0, 16, 0, 4);
    body = Ui.column(context);
    scroll.addView(body);
    card.addView(scroll, new LinearLayout.LayoutParams(-1, -2, 1));
    actions = Ui.row(context);
    Ui.pad(actions, 0, 16, 0, 0);
    actions.setVisibility(View.GONE);
    card.addView(actions);
    setContentView(card);
    setOnKeyListener((dialog, key, event) -> {
      if (key != KeyEvent.KEYCODE_ESCAPE) return false;
      if (event.getAction() == KeyEvent.ACTION_UP) cancel();
      return true;
    });
    setOnDismissListener(dialog -> {
      if (visible.get() == this) visible.clear();
      if (onClosed != null) onClosed.run();
    });
  }

  AppDialog message(String text) {
    TextView message = Ui.text(getContext(), text, 15, SECONDARY);
    message.setLineSpacing(Ui.dp(getContext(), 5), 1f);
    Ui.pad(message, 0, 0, 0, 8);
    body.addView(message);
    return this;
  }

  AppDialog link(String text, Runnable action) {
    TextView link = Ui.bold(getContext(), text + "  ↗", 14, Ui.TEAL);
    Ui.click(link, () -> { dismiss(); action.run(); });
    body.addView(link, Ui.lp(getContext(), -1, 48));
    return this;
  }

  AppDialog choices(String[] labels, String[] descriptions, String[] glyphs,
      int selected, Choice choice) {
    Context c = getContext();
    for (int i = 0; i < labels.length; i++) {
      final int index = i;
      boolean checked = i == selected;
      LinearLayout row = Ui.row(c);
      Ui.pad(row, 14, 12, 12, 12);
      row.setMinimumHeight(Ui.dp(c, descriptions == null ? 58 : 72));
      Ui.outline(row, checked ? Ui.SOFT : Ui.SURFACE,
          checked ? Ui.GREEN : Ui.SURFACE, 18);
      if (glyphs != null) {
        TextView icon = Ui.icon(c, glyphs[i], 23, Ui.TEAL, null);
        LinearLayout.LayoutParams iconParams = Ui.lp(c, 30, 36);
        iconParams.setMargins(0, 0, Ui.dp(c, 10), 0);
        row.addView(icon, iconParams);
      }
      LinearLayout copy = Ui.column(c);
      copy.addView(Ui.bold(c, labels[i], 16, Ui.TEAL));
      if (descriptions != null && !descriptions[i].isEmpty()) {
        TextView detail = Ui.text(c, descriptions[i], 12, SECONDARY);
        Ui.pad(detail, 0, 5, 0, 0);
        copy.addView(detail);
      }
      row.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
      row.addView(Ui.icon(c, checked ? "\ue86c" : selected >= 0 ? "\ue836" : "\ue5cc",
          23, checked ? Ui.TEAL : SECONDARY, null), Ui.lp(c, 32, 36));
      row.setSelected(checked);
      row.setContentDescription(labels[i] + (descriptions == null ? "" : "，" + descriptions[i])
          + (checked ? "，已选择" : ""));
      Ui.click(row, () -> { dismiss(); choice.select(index); });
      if (selected >= 0) row.setAccessibilityDelegate(new View.AccessibilityDelegate() {
        @Override public void onInitializeAccessibilityNodeInfo(View host,
            android.view.accessibility.AccessibilityNodeInfo info) {
          super.onInitializeAccessibilityNodeInfo(host, info);
          info.setClassName("android.widget.RadioButton");
          info.setCheckable(true);
          info.setChecked(host.isSelected());
        }
      });
      body.addView(row, Ui.lp(c, -1, -2));
      if (i < labels.length - 1) {
        View gap = new View(c);
        body.addView(gap, Ui.lp(c, 1, 8));
      }
      if (checked) initialFocus = row;
    }
    return this;
  }

  AppDialog secondary(String label, Runnable action) {
    return action(label, action, false);
  }

  AppDialog onClosed(Runnable action) {
    onClosed = action;
    return this;
  }

  AppDialog primary(String label, Runnable action) {
    return action(label, action, true);
  }

  private AppDialog action(String label, Runnable action, boolean primary) {
    Context c = getContext();
    TextView button = Ui.bold(c, label, 16, primary ? Ui.ON_ACCENT : Ui.TEAL);
    button.setGravity(Gravity.CENTER);
    Ui.pad(button, 12, 8, 12, 8);
    Ui.round(button, primary ? Ui.GREEN : Ui.SURFACE, 26);
    Ui.click(button, () -> { dismiss(); if (action != null) action.run(); });
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Ui.dp(c, 52), 1);
    if (actions.getChildCount() > 0) lp.setMargins(Ui.dp(c, 12), 0, 0, 0);
    actions.addView(button, lp);
    actions.setVisibility(View.VISIBLE);
    return this;
  }

  @Override public void show() {
    if (owner != null && (owner.isFinishing() || owner.isDestroyed())) return;
    AppNotice.clear();
    AppDialog previous = visible.get();
    if (previous != null && previous != this) previous.dismiss();
    View priorFocus = owner == null ? null : owner.getCurrentFocus();
    if (priorFocus != null) ((android.view.inputmethod.InputMethodManager)
        getContext().getSystemService(Context.INPUT_METHOD_SERVICE))
        .hideSoftInputFromWindow(priorFocus.getWindowToken(), 0);
    Window window = getWindow();
    window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
    window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND
        | WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
    window.setDimAmount(.3f);
    window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
    window.setWindowAnimations(0);
    if (owner != null) window.getDecorView().setSystemUiVisibility(
        owner.getWindow().getDecorView().getSystemUiVisibility());
    super.show();
    window.clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
    window.setLayout(Math.min(Ui.dp(getContext(), 520),
        getContext().getResources().getDisplayMetrics().widthPixels - Ui.dp(getContext(), 48)),
        WindowManager.LayoutParams.WRAP_CONTENT);
    window.setGravity(Gravity.CENTER);
    visible = new WeakReference<>(this);
    View focus = initialFocus == null ? close : initialFocus;
    card.post(() -> { if (isShowing()) focus.requestFocus(); });
    long duration = PanelMotion.duration(card, 150);
    if (duration > 0) {
      card.setAlpha(0);
      card.setTranslationY(Ui.dp(getContext(), 8));
      card.animate().alpha(1).translationY(0).setDuration(duration).start();
    }
  }

  static void dismissAll(Activity activity) {
    AppDialog dialog = visible.get();
    if (dialog != null && dialog.owner == activity) dialog.dismiss();
  }

  static Activity activity(Context context) {
    while (context instanceof ContextWrapper) {
      if (context instanceof Activity) return (Activity) context;
      context = ((ContextWrapper) context).getBaseContext();
    }
    return null;
  }
}
