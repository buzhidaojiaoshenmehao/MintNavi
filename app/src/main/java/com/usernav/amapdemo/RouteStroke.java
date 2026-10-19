package com.usernav.amapdemo;

import android.content.Context;
import com.amap.api.maps.AMap;
import com.amap.api.maps.model.Polyline;
import com.amap.api.maps.model.PolylineOptions;
import com.amap.api.maps.model.LatLng;
import java.util.List;

/** Two explicit pixel widths keep the route legible in a tilted 3D scene. */
final class RouteStroke {
  private final Polyline outline, color;
  RouteStroke(Context context, AMap map, List<LatLng> points, boolean miniature) {
    outline = map.addPolyline(new PolylineOptions().addAll(points)
        .width(Ui.dp(context, miniature ? 8 : 17)).color(Ui.ROUTE_CASING).zIndex(9));
    color = map.addPolyline(new PolylineOptions().addAll(points)
        .width(Ui.dp(context, miniature ? 5 : 12)).color(Ui.GREEN).zIndex(10));
  }
  void setVisible(boolean visible) { outline.setVisible(visible); color.setVisible(visible); }
  void remove() { outline.remove(); color.remove(); }
}
