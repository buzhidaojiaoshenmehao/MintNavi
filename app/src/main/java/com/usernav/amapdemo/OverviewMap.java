package com.usernav.amapdemo;

import android.content.Context;
import android.view.View;
import android.widget.FrameLayout;
import com.amap.api.maps.AMap;
import com.amap.api.maps.CameraUpdateFactory;
import com.amap.api.maps.TextureMapView;
import com.amap.api.maps.model.LatLng;
import com.amap.api.maps.model.LatLngBounds;
import com.amap.api.maps.model.Marker;
import com.amap.api.maps.model.MarkerOptions;
import com.amap.api.maps.model.PolylineOptions;

/** Independent, north-up map: the route stays fitted while the vehicle moves on it. */
@android.annotation.SuppressLint("ViewConstructor")
final class OverviewMap extends FrameLayout {
  private final TextureMapView view;
  private final AMap map;
  private final Marker vehicle;
  private final Trip trip;
  private boolean loaded, destroyed;

  OverviewMap(Context context, Trip trip) {
    super(context);
    this.trip = trip;
    setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
    view = new TextureMapView(context);
    view.onCreate(null);
    addView(view, new FrameLayout.LayoutParams(-1, -1));
    map = view.getMap();
    map.getUiSettings().setAllGesturesEnabled(false);
    map.getUiSettings().setZoomControlsEnabled(false);
    map.getUiSettings().setCompassEnabled(false);
    map.getUiSettings().setScaleControlsEnabled(false);
    map.getUiSettings().setLogoLeftMargin(Ui.dp(context, 6));
    map.getUiSettings().setLogoBottomMargin(Ui.dp(context, 2));
    MapTheme.load(context).apply(map, context);
    map.showBuildings(false);
    map.setRenderFps(10);
    map.showMapText(false);
    if (!trip.points.isEmpty()) {
      new RouteStroke(context, map, trip.points, true);
      map.addMarker(new MarkerOptions().position(trip.points.get(trip.points.size() - 1))
          .icon(com.amap.api.maps.model.BitmapDescriptorFactory.defaultMarker(
              com.amap.api.maps.model.BitmapDescriptorFactory.HUE_ORANGE)).zIndex(20));
    }
    vehicle = map.addMarker(new MarkerOptions()
        .position(trip.points.isEmpty() ? MainActivity.CENTER : trip.points.get(0))
        .icon(Ui.overviewVehicle(context)).anchor(.5f, .5f).zIndex(100));
    map.setOnMapLoadedListener(() -> {
      if (destroyed) return;
      loaded = true;
      MapTheme.load(context).apply(map, context);
      map.showBuildings(false);
      fit();
    });
  }

  private void fit() {
    if (!loaded || destroyed || getWidth() <= 0 || getHeight() <= 0 || trip.points.size() < 2) return;
    LatLngBounds.Builder bounds = new LatLngBounds.Builder();
    for (LatLng point : trip.points) bounds.include(point);
    map.moveCamera(CameraUpdateFactory.newLatLngBounds(bounds.build(),
        getWidth(), getHeight(), Ui.dp(getContext(), 24)));
  }

  @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
    super.onSizeChanged(w, h, oldw, oldh);
    post(this::fit);
  }

  @Override public boolean onInterceptTouchEvent(android.view.MotionEvent event) {
    // This map is an overview button; never let the SDK consume its tap as a map gesture.
    return true;
  }

  void position(LatLng point, float bearing) {
    if (destroyed) return;
    vehicle.setPosition(point);
    vehicle.setRotateAngle(-bearing);
  }

  void resume() { if (!destroyed) view.onResume(); }
  void pause() { if (!destroyed) view.onPause(); }
  void destroy() {
    if (destroyed) return;
    destroyed = true;
    view.onDestroy();
    removeAllViews();
  }
}
