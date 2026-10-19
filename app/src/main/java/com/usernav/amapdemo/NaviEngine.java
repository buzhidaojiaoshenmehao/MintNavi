package com.usernav.amapdemo;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import com.amap.api.navi.AMapNavi;
import com.amap.api.navi.NaviSetting;
import com.amap.api.navi.SimpleNaviListener;
import com.amap.api.navi.model.AMapCalcRouteResult;
import com.amap.api.navi.model.AMapNaviPath;
import com.amap.api.navi.model.NaviLatLng;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Serializes SDK requests: a newer preference never receives an older calculation's callback. */
final class NaviEngine extends SimpleNaviListener {
  interface Result { void complete(List<Trip> trips, int error); }
  final AMapNavi core;
  private final Handler handler = new Handler(Looper.getMainLooper());
  private boolean ready, closed;
  private Request active, pending;

  private static final class Request {
    final Place destination;
    final ArrayList<Place> vias;
    final int preference;
    final Result result;
    Request(Place destination, List<Place> vias, int preference, Result result) {
      this.destination = destination; this.vias = new ArrayList<>(vias);
      this.preference = preference; this.result = result;
    }
  }

  NaviEngine(Context context) throws com.amap.api.maps.AMapException {
    Context app = context.getApplicationContext();
    NaviSetting.updatePrivacyShow(app, true, true);
    NaviSetting.updatePrivacyAgree(app, true);
    AMapNavi.setApiKey(app, BuildConfig.AMAP_KEY);
    AMapNavi.setNetWorkingProtocol(com.amap.api.navi.enums.NetWorkingProtocol.HTTPS);
    core = AMapNavi.getInstance(app);
    core.setUseInnerVoice(false, true);
    core.setConnectionTimeout(10000);
    core.setSoTimeout(12000);
    core.addAMapNaviListener(this);
  }

  void calculate(Place destination, List<Place> vias, int preference, Result result) {
    pending = new Request(destination, vias, preference, result);
    dispatch();
  }

  private void dispatch() {
    if (!ready || closed || active != null || pending == null) return;
    active = pending; pending = null;
    ArrayList<NaviLatLng> viaPoints = new ArrayList<>();
    for (Place place : active.vias) viaPoints.add(new NaviLatLng(place.point.latitude, place.point.longitude));
    int strategy = core.strategyConvert(active.preference == 1, active.preference == 3,
        active.preference == 2, false, true);
    boolean accepted = core.calculateDriveRoute(
        Collections.singletonList(new NaviLatLng(MainActivity.CENTER.latitude, MainActivity.CENTER.longitude)),
        Collections.singletonList(new NaviLatLng(active.destination.point.latitude, active.destination.point.longitude)),
        viaPoints, strategy);
    if (!accepted) handler.post(() -> finish(null, -3));
  }

  @Override public void onInitNaviSuccess() { handler.post(() -> { ready = true; dispatch(); }); }
  @Override public void onInitNaviFailure() {
    handler.post(() -> {
      if (pending != null) { pending.result.complete(Collections.emptyList(), -3); pending = null; }
    });
  }
  @Override public void onCalculateRouteSuccess(AMapCalcRouteResult result) {
    handler.post(() -> finish(result.getRouteid(), 0));
  }
  @Override public void onCalculateRouteFailure(AMapCalcRouteResult result) {
    handler.post(() -> finish(null, result.getErrorCode()));
  }

  private void finish(int[] ids, int error) {
    if (closed || active == null) return;
    Request completed = active; active = null;
    if (pending != null) { dispatch(); return; }
    ArrayList<Trip> trips = new ArrayList<>();
    if (ids != null && core.getNaviPaths() != null) for (int id : ids) {
      AMapNaviPath path = core.getNaviPaths().get(id);
      if (path != null) trips.add(Trip.navi(path, id, trips.size()));
    }
    completed.result.complete(trips, error);
  }

  void close() {
    closed = true; active = pending = null;
    handler.removeCallbacksAndMessages(null);
    core.removeAMapNaviListener(this);
    core.stopNavi();
    AMapNavi.destroy();
  }
}
