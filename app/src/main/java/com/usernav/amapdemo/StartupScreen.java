package com.usernav.amapdemo;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** A bounded, skippable cold-start introduction. It never owns or delays map initialization. */
@android.annotation.SuppressLint("ViewConstructor") // Constructed with a required completion callback.
final class StartupScreen extends FrameLayout {
  static final long DURATION_MS = 2000;
  private static final long MOTION_MS = 1400;
  final LinearLayout brand;
  final ImageView logo;
  final TextView title, status, skip;
  final CityArtwork artwork;
  private final Runnable onFinished;
  private final Handler timer = new Handler(Looper.getMainLooper());
  private final Runnable deadline = () -> finish(true);
  private ValueAnimator animator;
  private boolean started, suspended, finished, delivered;

  StartupScreen(Context context, Runnable onFinished) {
    super(context);
    this.onFinished = onFinished;
    setBackgroundColor(Color.WHITE);
    setClickable(true);
    setTag("startup-screen");
    artwork = new CityArtwork(context);
    artwork.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    artwork.setScaleType(ImageView.ScaleType.CENTER_CROP);
    artwork.setImageResource(R.drawable.startup_city);
    addView(artwork);

    brand = Ui.column(context);
    logo = new ImageView(context);
    logo.setImageResource(R.drawable.brand_mark);
    logo.setScaleType(ImageView.ScaleType.FIT_XY);
    logo.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    Ui.round(logo, Ui.GREEN, 44);
    logo.setClipToOutline(true);
    brand.addView(logo, Ui.lp(context, 218, 218));
    title = Ui.bold(context, "薄荷导航", 72, 0xff064c55);
    title.setTypeface(android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD));
    if (android.os.Build.VERSION.SDK_INT >= 28) title.setAccessibilityHeading(true);
    title.setSingleLine(true);
    LinearLayout.LayoutParams titleParams = Ui.lp(context, -1, -2);
    titleParams.topMargin = Ui.dp(context, 32);
    brand.addView(title, titleParams);
    status = Ui.bold(context, "正在准备地图", 23, 0xff617f84);
    status.setSingleLine(true);
    LinearLayout.LayoutParams statusParams = Ui.lp(context, -1, -2);
    statusParams.topMargin = Ui.dp(context, 20);
    brand.addView(status, statusParams);
    addView(brand);

    skip = Ui.bold(context, "跳过", 18, 0xff064c55);
    skip.setGravity(Gravity.CENTER);
    skip.setContentDescription("跳过启动动画，进入地图");
    Ui.round(skip, 0xffd8faee, 28);
    Ui.click(skip, this::skip);
    addView(skip);
    render(0f);
  }

  @Override protected void onMeasure(int widthSpec, int heightSpec) {
    int width = MeasureSpec.getSize(widthSpec), height = MeasureSpec.getSize(heightSpec);
    setMeasuredDimension(width, height);
    int iconSize = Math.min(Ui.dp(getContext(), 218), Math.round(width * .17f));
    if (logo.getLayoutParams().width != iconSize) {
      logo.getLayoutParams().width = iconSize;
      logo.getLayoutParams().height = iconSize;
    }
    title.setTextSize(width < Ui.dp(getContext(), 1050) ? 60 : 72);
    artwork.measure(exact(Math.round(width * .71f)), exact(height));
    brand.measure(MeasureSpec.makeMeasureSpec(Math.round(width * .39f), MeasureSpec.EXACTLY),
        MeasureSpec.makeMeasureSpec(height - Ui.dp(getContext(), 100), MeasureSpec.AT_MOST));
    skip.measure(exact(Ui.dp(getContext(), 138)), exact(Ui.dp(getContext(), 52)));
  }

  private static int exact(int value) {
    return MeasureSpec.makeMeasureSpec(value, MeasureSpec.EXACTLY);
  }

  @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
    int width = right - left, height = bottom - top;
    artwork.layout(width - artwork.getMeasuredWidth(), 0, width, height);
    int x = Math.round(width * .08f), y = (height - brand.getMeasuredHeight()) / 2;
    brand.layout(x, y, x + brand.getMeasuredWidth(), y + brand.getMeasuredHeight());
    int edge = Ui.dp(getContext(), 38), skipBottom = height - Ui.dp(getContext(), 40);
    skip.layout(width - edge - skip.getMeasuredWidth(), skipBottom - skip.getMeasuredHeight(),
        width - edge, skipBottom);
  }

  void start() {
    if (started || finished) return;
    started = true;
    if (PanelMotion.duration(this, DURATION_MS) == 0) {
      render(1f);
      finish(false);
      return;
    }
    animator = ValueAnimator.ofFloat(0f, 1f);
    animator.setDuration(MOTION_MS);
    animator.setInterpolator(new PathInterpolator(.2f, 0f, .2f, 1f));
    animator.addUpdateListener(value -> render((Float) value.getAnimatedValue()));
    animator.addListener(new AnimatorListenerAdapter() {
      @Override public void onAnimationEnd(Animator animation) {
        if (!suspended && !finished) render(1f);
      }
    });
    animator.start();
    // The clock starts after the activity's starting window is gone. Map readiness cannot shorten it.
    timer.postDelayed(deadline, DURATION_MS);
  }

  void render(float fraction) {
    float progress = Math.max(0f, Math.min(1f, fraction));
    brand.setAlpha(Math.min(1f, .65f + progress * 2f));
    brand.setTranslationY(Ui.dp(getContext(), 10) * (1f - Math.min(1f, progress * 3f)));
    artwork.reveal = progress;
    artwork.setTranslationX(Ui.dp(getContext(), 8) * (1f - progress));
    artwork.invalidate();
  }

  void mapReady() {
    if (!finished) status.setText("地图已就绪");
  }
  void skip() { finish(false); }
  boolean isFinished() { return finished; }

  private void finish(boolean fade) {
    if (finished) return;
    finished = true;
    timer.removeCallbacks(deadline);
    if (animator != null) animator.cancel();
    if (fade && isAttachedToWindow() && PanelMotion.duration(this, 140) > 0) {
      animate().alpha(0f).setDuration(140).withEndAction(this::deliver).start();
    } else deliver();
  }

  private void deliver() {
    if (delivered) return;
    delivered = true;
    onFinished.run();
  }

  void pause() {
    if (finished) return;
    suspended = true;
    timer.removeCallbacks(deadline);
    if (animator != null) animator.cancel();
  }

  void resume() {
    if (suspended && !finished) finish(false);
  }

  void dispose() {
    finished = true;
    timer.removeCallbacks(deadline);
    animate().cancel();
    if (animator != null) animator.cancel();
  }

  @Override protected void onDetachedFromWindow() {
    dispose();
    super.onDetachedFromWindow();
  }

  /** Reveals the supplied artwork from bottom to top along its monotonic route. */
  static final class CityArtwork extends ImageView {
    float reveal;
    CityArtwork(Context context) { super(context); }

    @Override protected void onDraw(Canvas canvas) {
      int base = canvas.saveLayerAlpha(0, 0, getWidth(), getHeight(), 32);
      super.onDraw(canvas);
      canvas.restoreToCount(base);
      int route = canvas.save();
      canvas.clipRect(0, getHeight() * (1f - reveal), getWidth(), getHeight());
      super.onDraw(canvas);
      canvas.restoreToCount(route);
    }
  }
}
