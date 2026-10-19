package com.usernav.amapdemo;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.graphics.drawable.LayerDrawable;
import android.view.KeyEvent;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

final class Ui {
  static int GREEN = 0xff00c985,
      TEAL = 0xff064c55,
      INK = TEAL,
      MUTED = 0xff617f84,
      SURFACE = 0xfff4f6f6, CARD = 0xffffffff, SOFT = 0xffe7faf1,
      LINE = 0xffdcebe7, CHROME = 0xff064c55, ON_CHROME_MUTED = 0xffb7e4de,
      ROUTE_CASING = 0xffffffff;
  static int ON_ACCENT = 0xff043e45;

  static void install(MapTheme theme) {
    GREEN = theme.accent;
    ON_ACCENT = theme == MapTheme.SAND ? 0xff4b341a : theme == MapTheme.SKY ? 0xff143451
        : theme == MapTheme.NIGHT ? 0xff102c38 : 0xff043e45;
    TEAL = INK = theme.ink;
    MUTED = theme.muted;
    SURFACE = theme.surface;
    CARD = theme.card;
    SOFT = theme.soft;
    LINE = theme.line;
    CHROME = theme.chrome;
    ON_CHROME_MUTED = theme == MapTheme.SAND ? 0xffead9ba
        : theme == MapTheme.SKY ? 0xffcadef5 : theme == MapTheme.NIGHT ? 0xffb5cbd4 : 0xffb7e4de;
    ROUTE_CASING = theme == MapTheme.NIGHT ? 0xff0b1823 : 0xffffffff;
  }
  private static Typeface icons;

  static int dp(Context c, float n) {
    return Math.round(n * c.getResources().getDisplayMetrics().density);
  }

  static GradientDrawable bg(int color, float radius, Context c) {
    GradientDrawable bg = new GradientDrawable();
    bg.setColor(color);
    bg.setCornerRadius(dp(c, radius));
    return bg;
  }

  static void round(View v, int color, float radius) {
    v.setBackground(bg(color, radius, v.getContext()));
  }

  static void click(View view, Runnable action) {
    view.setClickable(true);
    view.setFocusable(true);
    if (view instanceof android.view.ViewGroup && android.os.Build.VERSION.SDK_INT >= 28)
      view.setScreenReaderFocusable(true);
    feedback(view);
    view.setOnKeyListener((v, key, event) -> {
      if (key != KeyEvent.KEYCODE_SPACE) return false;
      if (event.getAction() == KeyEvent.ACTION_UP && v.isEnabled()) v.performClick();
      return true;
    });
    view.setAccessibilityDelegate(new View.AccessibilityDelegate() {
      @Override public void onInitializeAccessibilityNodeInfo(
          View host, android.view.accessibility.AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(host, info);
        info.setClassName("android.widget.Button");
      }
    });
    view.setOnClickListener(v -> action.run());
  }

  static void feedback(View view) {
    Context c = view.getContext();
    StateListDrawable focus = new StateListDrawable();
    GradientDrawable ring = bg((GREEN & 0x00ffffff) | 0x14000000, 16, c);
    ring.setStroke(dp(c, 2), GREEN);
    focus.addState(new int[] {android.R.attr.state_focused}, ring);
    focus.addState(new int[] {}, bg(Color.TRANSPARENT, 16, c));
    view.setForeground(new LayerDrawable(new android.graphics.drawable.Drawable[] {
        focus, new RippleDrawable(ColorStateList.valueOf((GREEN & 0x00ffffff) | 0x33000000), null, bg(Color.WHITE, 16, c))
    }));
  }

  static void enabled(View view, boolean enabled) {
    view.setEnabled(enabled);
    view.setAlpha(enabled ? 1f : .45f);
  }

  static TextView text(Context c, String value, float size, int color) {
    TextView t = new TextView(c);
    t.setText(value);
    t.setTextSize(size);
    t.setTextColor(color);
    t.setGravity(Gravity.CENTER_VERTICAL);
    t.setIncludeFontPadding(false);
    return t;
  }

  static TextView bold(Context c, String value, float size, int color) {
    TextView t = text(c, value, size, color);
    t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    return t;
  }

  static TextView icon(Context c, String code, float size, int color, String description) {
    if (icons == null) icons = Typeface.createFromAsset(c.getAssets(), "MaterialIcons-Regular.ttf");
    TextView t = text(c, code, size, color);
    t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, size);
    t.setTypeface(icons);
    t.setGravity(Gravity.CENTER);
    t.setContentDescription(description);
    return t;
  }

  static LinearLayout row(Context c) {
    LinearLayout l = new LinearLayout(c);
    l.setOrientation(LinearLayout.HORIZONTAL);
    l.setGravity(Gravity.CENTER_VERTICAL);
    return l;
  }

  static LinearLayout column(Context c) {
    LinearLayout l = new LinearLayout(c);
    l.setOrientation(LinearLayout.VERTICAL);
    return l;
  }

  static void pad(View v, int l, int t, int r, int b) {
    Context c = v.getContext();
    v.setPadding(dp(c, l), dp(c, t), dp(c, r), dp(c, b));
  }

  static LinearLayout.LayoutParams lp(Context c, int w, int h) {
    return new LinearLayout.LayoutParams(w < 0 ? w : dp(c, w), h < 0 ? h : dp(c, h));
  }

  static FrameLayout.LayoutParams fp(
      Context c, int w, int h, int gravity, int l, int t, int r, int b) {
    FrameLayout.LayoutParams p =
        new FrameLayout.LayoutParams(w < 0 ? w : dp(c, w), h < 0 ? h : dp(c, h), gravity);
    p.setMargins(dp(c, l), dp(c, t), dp(c, r), dp(c, b));
    return p;
  }

  static View line(Context c) {
    View v = new View(c);
    v.setBackgroundColor(LINE);
    v.setLayoutParams(lp(c, -1, 1));
    return v;
  }

  static TextView pill(Context c, String label, int color, int background) {
    TextView t = bold(c, label, 13, color);
    t.setGravity(Gravity.CENTER);
    pad(t, 12, 8, 12, 8);
    round(t, background, 20);
    return t;
  }

  static FrameLayout action(Context c, String code, String label, int color, Runnable callback) {
    FrameLayout box = new FrameLayout(c);
    round(box, CARD, 28);
    box.setElevation(dp(c, 3));
    box.addView(icon(c, code, 24, color, label), new FrameLayout.LayoutParams(-1, -1));
    click(box, callback);
    return box;
  }

  static TextView button(Context c, String label, Runnable callback) {
    TextView b = bold(c, label, 16, ON_ACCENT);
    b.setGravity(Gravity.CENTER);
    round(b, GREEN, 28);
    click(b, callback);
    b.setLayoutParams(lp(c, -1, 48));
    return b;
  }

  static void outline(View view, int color, int stroke, float radius) {
    GradientDrawable shape = bg(color, radius, view.getContext());
    shape.setStroke(dp(view.getContext(), 1), stroke);
    view.setBackground(shape);
  }

  static FrameLayout circle(
      Context c, String code, String label, int background, int foreground, Runnable callback) {
    FrameLayout box = new FrameLayout(c);
    round(box, background, 40);
    box.setElevation(dp(c, 4));
    box.setContentDescription(label);
    box.addView(icon(c, code, 24, foreground, null), new FrameLayout.LayoutParams(-1, -1));
    click(box, callback);
    return box;
  }

  static com.amap.api.maps.model.BitmapDescriptor marker(
      Context c, String code, boolean destination) {
    int size = dp(c, 66);
    FrameLayout halo = new FrameLayout(c);
    round(halo, (GREEN & 0x00ffffff) | 0x33000000, 40);
    FrameLayout core = new FrameLayout(c);
    outline(core, CARD, destination ? TEAL : GREEN, 24);
    core.addView(
        icon(c, code, 26, destination ? TEAL : GREEN, null), new FrameLayout.LayoutParams(-1, -1));
    halo.addView(core, fp(c, 46, 46, Gravity.CENTER, 0, 0, 0, 0));
    halo.measure(
        View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY),
        View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY));
    halo.layout(0, 0, size, size);
    return com.amap.api.maps.model.BitmapDescriptorFactory.fromView(halo);
  }

  static com.amap.api.maps.model.BitmapDescriptor vehicle(Context c) {
    int size = dp(c, 64);
    android.graphics.Bitmap image = android.graphics.Bitmap.createBitmap(size, size,
        android.graphics.Bitmap.Config.ARGB_8888);
    android.graphics.Canvas canvas = new android.graphics.Canvas(image);
    canvas.scale(size / 64f, size / 64f);
    android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
    paint.setColor(0x33000000);
    canvas.drawOval(11, 6, 53, 62, paint);
    paint.setColor(0xffffffff);
    canvas.drawRoundRect(16, 3, 48, 59, 11, 11, paint);
    paint.setColor(GREEN);
    canvas.drawRoundRect(19, 6, 45, 56, 9, 9, paint);
    paint.setColor(ON_ACCENT);
    canvas.drawRoundRect(22, 17, 42, 29, 5, 5, paint);
    canvas.drawRoundRect(22, 41, 42, 49, 3, 3, paint);
    paint.setColor(0xffffffff);
    canvas.drawRoundRect(21, 8, 27, 12, 2, 2, paint);
    canvas.drawRoundRect(37, 8, 43, 12, 2, 2, paint);
    paint.setColor(0xffff8179);
    canvas.drawRect(21, 52, 26, 55, paint);
    canvas.drawRect(38, 52, 43, 55, paint);
    return com.amap.api.maps.model.BitmapDescriptorFactory.fromBitmap(image);
  }

  static com.amap.api.maps.model.BitmapDescriptor overviewVehicle(Context c) {
    TextView icon = icon(c, "\ue55d", 24, ON_ACCENT, null);
    round(icon, GREEN, 18);
    int size = dp(c, 30);
    icon.measure(View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY),
        View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY));
    icon.layout(0, 0, size, size);
    return com.amap.api.maps.model.BitmapDescriptorFactory.fromView(icon);
  }

  static int statusBar(Context c) {
    int id = c.getResources().getIdentifier("status_bar_height", "dimen", "android");
    return id == 0 ? dp(c, 24) : c.getResources().getDimensionPixelSize(id);
  }
}
