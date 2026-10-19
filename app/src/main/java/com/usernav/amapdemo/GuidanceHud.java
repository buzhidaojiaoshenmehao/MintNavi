package com.usernav.amapdemo;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** A transparent native overlay: only its floating surfaces consume map touches. */
@android.annotation.SuppressLint("ViewConstructor") // Constructed with navigation callbacks, never inflated from XML.
final class GuidanceHud extends FrameLayout {
  final TextView turn, instruction, road, remaining, eta, simulation, pause, follow;
  final LinearLayout guidance, lanes, junction, tray;
  final ImageView junctionImage;
  final LinearLayout overviewCard;
  final FrameLayout overviewContent;
  private final LinearLayout mapControls;
  Runnable onViewportChanged;
  private int widthDp;

  GuidanceHud(Context c, Runnable back, Runnable more, Runnable togglePause,
      Runnable toggleFollow, Runnable zoomIn, Runnable zoomOut, Runnable hideJunction) {
    super(c);
    setTag(PanelMotion.PANEL_TAG);
    setClipChildren(false);
    setClipToPadding(false);
    setLayoutParams(new FrameLayout.LayoutParams(-1, -1));
    if (android.os.Build.VERSION.SDK_INT >= 28) setAccessibilityPaneTitle("导航引导");

    LinearLayout rail = Ui.column(c);
    Ui.pad(rail, 4, 8, 4, 8);
    Ui.round(rail, Ui.CHROME, 28);
    rail.setElevation(Ui.dp(c, 4));
    rail.addView(railButton("\ue5c4", "返回路线规划", back), Ui.lp(c, 48, 48));
    TextView navigation = Ui.icon(c, "\ue55d", 25, Ui.ON_ACCENT, "正在模拟导航");
    Ui.round(navigation, Ui.GREEN, 24);
    navigation.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    rail.addView(navigation, Ui.lp(c, 48, 48));
    rail.addView(railButton("\ue5d4", "导航更多操作", more), Ui.lp(c, 48, 48));
    addView(rail, Ui.fp(c, 56, -2, Gravity.TOP | Gravity.START, 16, 24, 0, 0));

    guidance = Ui.column(c);
    LinearLayout maneuver = Ui.row(c);
    Ui.pad(maneuver, 18, 16, 20, 16);
    surface(maneuver, Ui.CHROME, 24);
    turn = Ui.icon(c, "\ue5d8", 96, Color.WHITE, null);
    turn.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    maneuver.addView(turn, Ui.lp(c, 88, 108));
    LinearLayout copy = Ui.column(c);
    Ui.pad(copy, 8, 0, 0, 0);
    instruction = Ui.bold(c, "准备出发", 30, Color.WHITE);
    instruction.setMaxLines(2);
    copy.addView(instruction);
    road = Ui.text(c, "", 16, Ui.ON_CHROME_MUTED);
    road.setMaxLines(2);
    Ui.pad(road, 0, 8, 0, 0);
    copy.addView(road);
    maneuver.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
    guidance.addView(maneuver, Ui.lp(c, -1,
        c.getResources().getConfiguration().fontScale > 1.2f ? 164 : 140));
    lanes = Ui.row(c);
    Ui.pad(lanes, 10, 10, 10, 10);
    surface(lanes, Ui.CARD, 20);
    LinearLayout.LayoutParams laneParams = Ui.lp(c, -1, 80);
    laneParams.topMargin = Ui.dp(c, 8);
    guidance.addView(lanes, laneParams);
    lanes.setVisibility(View.GONE);
    addView(guidance, Ui.fp(c, 416, -2, Gravity.TOP | Gravity.START, 88, 24, 0, 0));

    junction = Ui.column(c);
    Ui.pad(junction, 12, 4, 12, 12);
    surface(junction, Ui.CARD, 24);
    junction.setClipToOutline(true);
    LinearLayout heading = Ui.row(c);
    TextView title = Ui.bold(c, "路口放大图", 17, Ui.TEAL);
    heading.addView(title, new LinearLayout.LayoutParams(0, Ui.dp(c, 48), 1));
    TextView close = Ui.icon(c, "\ue5cd", 22, Ui.MUTED, "收起路口放大图");
    Ui.click(close, hideJunction);
    heading.addView(close, Ui.lp(c, 48, 48));
    junction.addView(heading);
    junctionImage = new ImageView(c);
    junctionImage.setScaleType(ImageView.ScaleType.CENTER_CROP);
    junctionImage.setContentDescription("路口放大图");
    Ui.round(junctionImage, Ui.SURFACE, 14);
    junctionImage.setClipToOutline(true);
    junction.addView(junctionImage, Ui.lp(c, -1, 195));
    junction.setVisibility(View.GONE);
    addView(junction, Ui.fp(c, 336, -2, Gravity.TOP | Gravity.END, 0, 24, 16, 0));

    tray = Ui.row(c);
    Ui.pad(tray, 18, 12, 10, 12);
    surface(tray, Ui.CARD, 24);
    LinearLayout summary = Ui.column(c);
    remaining = Ui.bold(c, "", 22, Ui.TEAL);
    summary.addView(remaining);
    LinearLayout detail = Ui.row(c);
    eta = Ui.text(c, "", 12, Ui.MUTED);
    detail.addView(eta);
    simulation = Ui.text(c, "模拟导航", 11, Ui.TEAL);
    Ui.pad(simulation, 12, 0, 0, 0);
    detail.addView(simulation);
    LinearLayout.LayoutParams detailParams = Ui.lp(c, -1, -2);
    detailParams.topMargin = Ui.dp(c, 7);
    summary.addView(detail, detailParams);
    tray.addView(summary, new LinearLayout.LayoutParams(0, -2, 1));
    pause = Ui.button(c, "暂停演示", togglePause);
    tray.addView(pause, Ui.lp(c, 136, 52));
    TextView menu = Ui.icon(c, "\ue5d4", 24, Ui.TEAL, "导航更多操作");
    Ui.click(menu, more);
    LinearLayout.LayoutParams menuParams = Ui.lp(c, 48, 52);
    menuParams.leftMargin = Ui.dp(c, 4);
    tray.addView(menu, menuParams);
    addView(tray, Ui.fp(c, 620, 84, Gravity.BOTTOM | Gravity.START, 16, 0, 0, 20));

    mapControls = Ui.column(c);
    follow = mapButton("\ue55c", "跟随车辆", toggleFollow);
    mapControls.addView(follow, Ui.lp(c, 52, 52));
    MainActivity.gap(mapControls, 8);
    mapControls.addView(mapButton("\ue145", "放大地图", zoomIn), Ui.lp(c, 52, 52));
    MainActivity.gap(mapControls, 8);
    mapControls.addView(mapButton("\ue15b", "缩小地图", zoomOut), Ui.lp(c, 52, 52));
    addView(mapControls, Ui.fp(c, 52, -2, Gravity.BOTTOM | Gravity.END, 0, 0, 16, 216));

    overviewCard = Ui.column(c);
    surface(overviewCard, Ui.CARD, 20);
    overviewCard.setClipToOutline(true);
    overviewCard.setContentDescription("全程鹰眼，北向朝上；点击切换全览与跟随");
    LinearLayout overviewHeading = Ui.row(c);
    Ui.pad(overviewHeading, 12, 0, 10, 0);
    overviewHeading.addView(Ui.bold(c, "全程鹰眼", 12, Ui.TEAL),
        new LinearLayout.LayoutParams(0, Ui.dp(c, 32), 1));
    overviewHeading.addView(Ui.bold(c, "N ↑", 11, Ui.MUTED));
    overviewCard.addView(overviewHeading);
    overviewContent = new FrameLayout(c);
    overviewCard.addView(overviewContent, new LinearLayout.LayoutParams(-1, 0, 1));
    addView(overviewCard, Ui.fp(c, 260, 176, Gravity.BOTTOM | Gravity.END, 0, 0, 16, 20));
  }

  private TextView railButton(String glyph, String label, Runnable action) {
    TextView button = Ui.icon(getContext(), glyph, 26, Color.WHITE, label);
    Ui.click(button, action);
    return button;
  }

  private TextView mapButton(String glyph, String label, Runnable action) {
    TextView button = Ui.icon(getContext(), glyph, 25, Ui.TEAL, label);
    surface(button, Ui.CARD, 26);
    Ui.click(button, action);
    return button;
  }

  private void surface(View view, int color, int radius) {
    Ui.round(view, color, radius);
    view.setElevation(Ui.dp(getContext(), 3));
    view.setClickable(true);
  }

  void assistance(GuidanceAssistance data) {
    if (data == null) data = GuidanceAssistance.NONE;
    lanes.removeAllViews();
    Context c = getContext();
    for (int i = 0; i < data.lanes.size(); i++) {
      GuidanceAssistance.Lane lane = data.lanes.get(i);
      LaneArrowView arrow = new LaneArrowView(c, lane, i + 1);
      LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1);
      if (i > 0) lp.leftMargin = Ui.dp(c, 2);
      lanes.addView(arrow, lp);
    }
    lanes.setVisibility(data.lanes.isEmpty() ? View.GONE : View.VISIBLE);
    Bitmap bitmap = data.junction;
    if (bitmap == null) junctionImage.setImageDrawable(null);
    else junctionImage.setImageBitmap(bitmap);
    junction.setVisibility(bitmap == null ? View.GONE : View.VISIBLE);
  }

  @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
    super.onSizeChanged(w, h, oldw, oldh);
    Context c = getContext();
    widthDp = Math.round(w / c.getResources().getDisplayMetrics().density);
    int guidanceWidth = Math.min(416, Math.round((widthDp - 140) * .55f));
    guidance.getLayoutParams().width = Ui.dp(c, guidanceWidth);
    int junctionWidth = Math.min(336, widthDp - guidanceWidth - 128);
    junction.getLayoutParams().width = Ui.dp(c, junctionWidth);
    junctionImage.getLayoutParams().height = Ui.dp(c, (junctionWidth - 24) * .625f);
    int eagleWidth = widthDp < 1100 ? 224 : 260;
    overviewCard.getLayoutParams().width = Ui.dp(c, eagleWidth);
    tray.getLayoutParams().width = Ui.dp(c, Math.min(620, widthDp - eagleWidth - 48));
    requestLayout();
    if (onViewportChanged != null) post(onViewportChanged);
  }

  int anchorX() { return Math.round(getWidth() * .58f); }
  int anchorY() { return Math.round(getHeight() * .73f); }
  int logoLeft() { return Ui.dp(getContext(), widthDp >= 900 ? 652 : 16); }
  int logoBottom() { return Ui.dp(getContext(), widthDp >= 900 ? 12 : 116); }

  void maneuver(String distance, String action, String nextRoad, String glyph) {
    String text = distance + "后" + action;
    instruction.setTextSize(text.length() > 10 ? 28 : 36);
    android.text.SpannableString label = new android.text.SpannableString(text);
    int digits = distance.indexOf(' ');
    if (digits > 0) label.setSpan(new android.text.style.RelativeSizeSpan(1.65f), 0, digits, 0);
    instruction.setText(label);
    road.setText(nextRoad);
    turn.setText(glyph);
  }
}
