package com.usernav.amapdemo;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

/** Background arrows show all legal directions; the foreground shows only the SDK recommendation. */
@android.annotation.SuppressLint("ViewConstructor")
final class LaneArrowView extends View {
  final GuidanceAssistance.Lane lane;
  private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Path path = new Path();
  private static final int AHEAD = 1, LEFT = 2, RIGHT = 4, LEFT_U = 8, RIGHT_U = 16;

  LaneArrowView(Context context, GuidanceAssistance.Lane lane, int number) {
    super(context);
    this.lane = lane;
    Ui.round(this, lane.recommended ? Ui.SOFT : Ui.SURFACE, 12);
    setContentDescription("第" + number + "车道，" + description(lane.backgroundAction)
        + (lane.recommended ? "，推荐" + description(lane.frontAction) : "，非推荐"));
    setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
  }

  static int directions(int action) {
    switch (action) {
      case 0: return AHEAD;
      case 1: return LEFT;
      case 2: return AHEAD | LEFT;
      case 3: return RIGHT;
      case 4: return AHEAD | RIGHT;
      case 5: return LEFT_U;
      case 6: return LEFT | RIGHT;
      case 7: return AHEAD | LEFT | RIGHT;
      case 8: return RIGHT_U;
      case 9: return AHEAD | LEFT_U;
      case 10: return AHEAD | RIGHT_U;
      case 11: case 14: case 20: return LEFT | LEFT_U;
      case 12: case 17: return RIGHT | RIGHT_U;
      case 13: return AHEAD;
      case 16: return AHEAD | LEFT | LEFT_U;
      case 18: return LEFT | RIGHT_U;
      case 19: return AHEAD | RIGHT | RIGHT_U;
      default: return 0;
    }
  }

  static String description(int action) {
    if (action == 255) return "无推荐方向";
    if (action == 21) return "公交车道";
    if (action == 22) return "空车道";
    if (action == 23) return "可变车道";
    if (action == 24) return "专用车道";
    if (action == 25) return "潮汐车道";
    int mask = directions(action);
    String value = (mask & AHEAD) != 0 ? "直行" : "";
    if ((mask & LEFT) != 0) value += (value.isEmpty() ? "" : "或") + "左转";
    if ((mask & RIGHT) != 0) value += (value.isEmpty() ? "" : "或") + "右转";
    if ((mask & (LEFT_U | RIGHT_U)) != 0) value += (value.isEmpty() ? "" : "或") + "掉头";
    return value.isEmpty() ? "其他车道" : value;
  }

  @Override protected void onDraw(Canvas canvas) {
    super.onDraw(canvas);
    canvas.save();
    float scale = Math.min(getWidth() / 48f, getHeight() / 60f);
    canvas.translate((getWidth() - 48 * scale) / 2f, (getHeight() - 60 * scale) / 2f);
    canvas.scale(scale, scale);
    arrows(canvas, lane.backgroundAction, Ui.MUTED);
    if (lane.recommended) arrows(canvas, lane.frontAction, Ui.TEAL);
    canvas.restore();
  }

  private void arrows(Canvas canvas, int action, int color) {
    int mask = directions(action);
    paint.setColor(color); paint.setStyle(Paint.Style.STROKE);
    paint.setStrokeWidth(3.6f); paint.setStrokeCap(Paint.Cap.ROUND); paint.setStrokeJoin(Paint.Join.ROUND);
    if (mask == 0) {
      if (action == 255) return;
      paint.setStyle(Paint.Style.FILL); paint.setTextSize(15); paint.setTextAlign(Paint.Align.CENTER);
      String symbol = action == 21 ? "BUS" : action == 23 ? "⇅" : action == 25 ? "↕" : "◇";
      canvas.drawText(symbol, 24, 36, paint);
      return;
    }
    canvas.drawLine(24, 51, 24, 27, paint);
    if ((mask & AHEAD) != 0) {
      canvas.drawLine(24, 30, 24, 9, paint);
      line(canvas, 17, 17, 24, 9, 31, 17);
    }
    if ((mask & LEFT) != 0) {
      path.reset(); path.moveTo(24, 33); path.quadTo(24, 22, 13, 22); path.lineTo(7, 22); canvas.drawPath(path, paint);
      line(canvas, 14, 15, 7, 22, 14, 29);
    }
    if ((mask & RIGHT) != 0) {
      path.reset(); path.moveTo(24, 33); path.quadTo(24, 22, 35, 22); path.lineTo(41, 22); canvas.drawPath(path, paint);
      line(canvas, 34, 15, 41, 22, 34, 29);
    }
    if ((mask & LEFT_U) != 0) uTurn(canvas, false);
    if ((mask & RIGHT_U) != 0) uTurn(canvas, true);
  }
  private void uTurn(Canvas canvas, boolean right) {
    canvas.save();
    if (right) { canvas.translate(48, 0); canvas.scale(-1, 1); }
    path.reset(); path.moveTo(24, 40); path.lineTo(24, 22);
    path.cubicTo(24, 8, 6, 8, 6, 22); path.lineTo(6, 35); canvas.drawPath(path, paint);
    line(canvas, 1, 29, 6, 35, 12, 29); canvas.restore();
  }
  private void line(Canvas c, float x1, float y1, float x2, float y2, float x3, float y3) {
    path.reset(); path.moveTo(x1,y1); path.lineTo(x2,y2); path.lineTo(x3,y3); c.drawPath(path,paint);
  }
}
