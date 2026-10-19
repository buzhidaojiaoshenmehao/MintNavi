package com.usernav.amapdemo;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.amap.api.maps.AMap;
import com.amap.api.maps.CameraUpdateFactory;
import com.amap.api.maps.MapView;
import com.amap.api.maps.MapsInitializer;
import com.amap.api.maps.model.LatLng;
import com.amap.api.maps.model.LatLngBounds;
import com.amap.api.maps.model.Marker;
import com.amap.api.maps.model.MarkerOptions;
import com.amap.api.maps.model.Polyline;
import com.amap.api.maps.model.PolylineOptions;
import com.amap.api.services.core.AMapException;
import com.amap.api.services.core.LatLonPoint;
import com.amap.api.services.core.PoiItemV2;
import com.amap.api.services.core.ServiceSettings;
import com.amap.api.services.poisearch.PoiResultV2;
import com.amap.api.services.poisearch.PoiSearchV2;
import com.amap.api.services.poisearch.VisualSearchResult;
import com.usernav.page.PageBundle;
import com.usernav.page.PageNavigator;
import com.usernav.page.ViewPage;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Native landscape map and navigation application. */
public final class MainActivity extends Activity {
  static final LatLng CENTER = new LatLng(31.2304, 121.4737);
  private PageNavigator navigator;
  private FrameLayout host;
  private StartupScreen startup;
  private boolean startupVisible;
  private boolean started, resumed, destroying;
  private Bundle mapState;
  MapTheme theme;
  private NaviEngine naviEngine;

  NaviEngine navi() throws com.amap.api.maps.AMapException {
    if (naviEngine == null) naviEngine = new NaviEngine(this);
    return naviEngine;
  }
  private boolean reopenSettings, changingTheme;
  private com.amap.api.maps.model.CameraPosition appearanceCamera;
  private boolean appearanceTraffic;
  HomePage home;
  final Handler navigationHandler = new Handler(Looper.getMainLooper());
  boolean changingSection;

  private android.widget.ImageView sectionCover;
  private boolean sectionPageScheduled;
  private int requestedRailIndex = -1;
  private long requestedRailDeadline;
  private final Runnable syncPanels = this::syncPanelAccessibility;

  private void schedulePanelSync() {
    navigationHandler.removeCallbacks(syncPanels);
    navigationHandler.postDelayed(syncPanels, 32);
  }

  // A local panel snapshot hides intermediate stack pops during a top-level section switch.
  void fromRail(int railIndex, Runnable action) {
    if (changingSection) return;
    ViewPage top = navigator.getTopPage();
    if ((top instanceof SavedPage && railIndex == HomePage.railIndex(top))
        || (top instanceof SettingsPage && railIndex == 4)
        || (top instanceof SearchPage && railIndex == 1
            && ((SearchPage) top).purpose.isEmpty())) return;
    changingSection = true;
    requestRailSelection(railIndex);
    home.updateJourney(top);
    View source =
        top == home ? (home.selected == null ? home.homeCard : home.placeCard) : top.view();
    if (source != null && source.getVisibility() == View.VISIBLE
        && source.getWidth() > 0 && source.getHeight() > 0) {
      android.graphics.Bitmap bitmap =
          android.graphics.Bitmap.createBitmap(
              source.getWidth(), source.getHeight(), android.graphics.Bitmap.Config.ARGB_8888);
      source.draw(new android.graphics.Canvas(bitmap));
      sectionCover = new android.widget.ImageView(this);
      sectionCover.setImageBitmap(bitmap);
      sectionCover.setClickable(true);
      sectionCover.setImportantForAccessibility(
          View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
      host.addView(
          sectionCover, Ui.fp(this, panelWidth(), -2, Gravity.TOP | Gravity.LEFT, 92, 16, 0, 0));
      sectionCover.getLayoutParams().height = source.getHeight();
    }
    navigationHandler.post(
        new Runnable() {
          ViewPage closing;
          int attempts;

          public void run() {
            if (destroying || isFinishing()) {
              completeSectionChange();
              return;
            }
            ViewPage top = navigator.getTopPage();
            if (top == home) {
              sectionPageScheduled = false;
              navigationHandler.postDelayed(sectionTimeout, 1000);
              action.run();
              if (!sectionPageScheduled) {
                if (sectionCover == null) completeSectionChange();
                else
                  sectionCover
                      .animate()
                      .alpha(0f)
                      .setDuration(PanelMotion.duration(sectionCover, 140))
                      .withEndAction(MainActivity.this::completeSectionChange)
                      .start();
              }
              return;
            }
            if (++attempts > 80) {
              completeSectionChange();
              return;
            }
            if (top != closing) {
              closing = top;
              navigator.finishPage(top, PanelMotion.NONE, null);
            }
            navigationHandler.postDelayed(this, 16);
          }
        });
  }

  private void requestRailSelection(int index) {
    requestedRailIndex = index;
    requestedRailDeadline = android.os.SystemClock.elapsedRealtime() + 2500;
    if (home != null) home.showRailSelection(index);
    schedulePanelSync();
  }

  private void completeSectionChange() {
    navigationHandler.removeCallbacks(sectionTimeout);
    if (sectionCover != null) {
      sectionCover.animate().cancel();
      host.removeView(sectionCover);
      sectionCover.setImageDrawable(null);
      sectionCover = null;
    }
    changingSection = false;
    syncPanelAccessibility();
  }

  private final Runnable sectionTimeout = this::completeSectionChange;

  private void syncPanelAccessibility() {
    if (destroying || home == null || navigator == null) return;
    ViewPage top = navigator.getTopPage();
    int homeImportance =
        top == home
            ? View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
            : View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS;
    home.homeCard.setImportantForAccessibility(homeImportance);
    home.placeCard.setImportantForAccessibility(homeImportance);
    home.homeCard.setDescendantFocusability(top == home
        ? ViewGroup.FOCUS_AFTER_DESCENDANTS : ViewGroup.FOCUS_BLOCK_DESCENDANTS);
    home.placeCard.setDescendantFocusability(top == home
        ? ViewGroup.FOCUS_AFTER_DESCENDANTS : ViewGroup.FOCUS_BLOCK_DESCENDANTS);
    for (com.usernav.page.engine.IPageController item : navigator.getPageStack()) {
      if (item instanceof PanelPage) {
        ViewPage page = (ViewPage) item;
        if (page.view() != null)
        {
          page.view()
              .setImportantForAccessibility(
                  page == top
                      ? View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
                      : View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
          ((ViewGroup) page.view()).setDescendantFocusability(page == top
              ? ViewGroup.FOCUS_AFTER_DESCENDANTS : ViewGroup.FOCUS_BLOCK_DESCENDANTS);
          page.view().setVisibility(top instanceof NavigationPage && page != top
              ? View.INVISIBLE : View.VISIBLE);
        }
      }
    }
    home.updateRail(top);
    home.updateJourney(top);
    home.navigationChrome(top instanceof NavigationPage);
  }

  final ArrayList<Trip> routes = new ArrayList<>();
  Trip activeTrip;

  int panelWidth() {
    return Math.max(
        292, Math.min(356, Math.round(getResources().getConfiguration().screenWidthDp * .28f)));
  }

  static PageBundle overlay(ViewPage page) {
    return overlay(page, PanelMotion.DEPTH);
  }

  static PageBundle overlay(ViewPage page, PanelMotion preferred) {
    MainActivity a = activity(page);
    PanelMotion motion = a.changingSection ? PanelMotion.SECTION : preferred;
    PageBundle b = new PageBundle();
    b.setFlags(PageBundle.FLAG_LAUNCH_MODE_TRANSPARENT);
    b.putString("panelMotion", motion.name);
    boolean sectionChange = a.changingSection;
    if (sectionChange) a.sectionPageScheduled = true;
    com.usernav.page.engine.IPageAnimationListener listener =
        new com.usernav.page.engine.IPageAnimationListener() {
          public void onStarted() {
            a.host.post(a::syncPanelAccessibility);
          }

          public void onFinished() {
            if (sectionChange) a.completeSectionChange();
            a.host.post(a::syncPanelAccessibility);
          }
        };
    PageNavigator.setAnimation(b, motion, listener);
    return b;
  }

  @Override
  public void onCreate(Bundle state) {
    setTheme(R.style.AppTheme);
    super.onCreate(state);
    theme = MapTheme.load(this);
    Ui.install(theme);
    reopenSettings = state != null && state.getBoolean("theme_settings", false);
    appearanceCamera = state == null ? null : state.getParcelable("appearance_camera");
    appearanceTraffic = state != null && state.getBoolean("appearance_traffic", false);
    if (android.os.Build.VERSION.SDK_INT >= 31)
      getSplashScreen().setOnExitAnimationListener(provider -> {
        provider.remove();
        allowStartupAnimation();
      });
    mapState = state;
    getWindow().addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
    getWindow().setStatusBarColor(Ui.SURFACE);
    getWindow()
        .getDecorView()
        .setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    host = new FrameLayout(this);
    host.setOnHierarchyChangeListener(new ViewGroup.OnHierarchyChangeListener() {
      public void onChildViewAdded(View parent, View child) { schedulePanelSync(); }
      public void onChildViewRemoved(View parent, View child) { schedulePanelSync(); }
    });
    host.setBackgroundColor(Ui.SURFACE);
    FrameLayout root = new FrameLayout(this);
    root.setBackgroundColor(Ui.CARD);
    root.addView(host, new FrameLayout.LayoutParams(-1, -1));
    setContentView(root);
    boolean consent = getPreferences(MODE_PRIVATE).getBoolean("map_privacy", false);
    if (state == null) {
      host.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
      host.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
      startup = new StartupScreen(this, () -> {
        StartupScreen closing = startup;
        startup = null;
        if (closing != null) root.removeView(closing);
        if (destroying || isFinishing()) return;
        host.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        host.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        if (navigator == null) {
          if (getPreferences(MODE_PRIVATE).getBoolean("map_privacy", false)) enableMaps();
          else privacyNotice();
        }
      });
      root.addView(startup, new FrameLayout.LayoutParams(-1, -1));
      // Initialize beneath the intro only after existing consent; first launch asks after branding.
      if (consent && !BuildConfig.AMAP_KEY.isEmpty()) enableMaps();
    } else if (consent) enableMaps();
    else privacyNotice();
  }

  private void allowStartupAnimation() {
    startupVisible = true;
    startVisibleStartup();
  }

  private void startVisibleStartup() {
    if (!startupVisible || startup == null || !resumed
        || !getWindow().getDecorView().hasWindowFocus()) return;
    StartupScreen visible = startup;
    visible.postOnAnimation(() -> {
      if (startup == visible && resumed && getWindow().getDecorView().hasWindowFocus()) visible.start();
    });
  }

  @Override public void onEnterAnimationComplete() {
    super.onEnterAnimationComplete();
    // Also covers warm starts without an Android 12 starting-window callback and older systems.
    if (android.os.Build.VERSION.SDK_INT < 31) allowStartupAnimation();
    else navigationHandler.postDelayed(this::allowStartupAnimation, 250);
  }

  private void privacyNotice() {
    LinearLayout intro = Ui.column(this);
    Ui.pad(intro, 28, 70, 28, 32);
    intro.addView(Ui.bold(this, "薄荷导航", 28, Ui.INK));
    TextView body = Ui.text(this, "发现身边好去处，让每次出发更简单。", 16, Ui.MUTED);
    Ui.pad(body, 0, 18, 0, 36);
    intro.addView(body);
    intro.addView(Ui.button(this, "启用地图服务", this::privacyNoticeDialog));
    host.removeAllViews();
    host.addView(intro);
    privacyNoticeDialog();
  }

  private void privacyNoticeDialog() {
    new AppDialog(this, "启用高德地图服务", "\ue897")
        .message(
            "本演示接入高德软件有限公司的地图与搜索 SDK，以及北京高德图强科技有限公司的导航 SDK，用于显示地图、查询地点、规划驾车路线和模拟导航。SDK 会处理设备信息（如系统版本、设备型号、网络信息、应用信息及 SDK"
                + " 标识）和你输入的地点关键词。\n\n"
                + "演示起点固定为上海市中心，不申请设备定位权限。详情可查看高德隐私政策。")
        .link(
            "查看高德隐私政策",
            () ->
                startActivity(
                    new Intent(
                        Intent.ACTION_VIEW, Uri.parse("https://lbs.amap.com/pages/privacy/"))))
        .secondary("暂不启用", null)
        .primary(
            "启用地图服务",
            () -> {
              getPreferences(MODE_PRIVATE).edit().putBoolean("map_privacy", true).apply();
              enableMaps();
            })
        .show();
  }

  private void enableMaps() {
    if (navigator != null) return;
    if (BuildConfig.AMAP_KEY.isEmpty()) {
      new AppDialog(this, "尚未配置地图 Key", "\ue002")
          .message("请在 amap.local.properties 中设置 AMAP_ANDROID_KEY，重新编译后启动。")
          .primary("知道了", null)
          .show();
      return;
    }
    MapsInitializer.updatePrivacyShow(this, true, true);
    MapsInitializer.updatePrivacyAgree(this, true);
    ServiceSettings.updatePrivacyShow(this, true, true);
    ServiceSettings.updatePrivacyAgree(this, true);
    MapsInitializer.setApiKey(BuildConfig.AMAP_KEY);
    MapsInitializer.setProtocol(MapsInitializer.HTTPS);
    ServiceSettings.getInstance().setApiKey(BuildConfig.AMAP_KEY);
    ServiceSettings.getInstance().setProtocol(ServiceSettings.HTTPS);
    host.removeAllViews();
    navigator = new PageNavigator(this, host);
    PageBundle first = new PageBundle();
    first.putBoolean(PageBundle.KEY_EXECUTE_IMMEDIATELY, true);
    navigator.startPage(HomePage.class, first);
    if (started) navigator.onStart();
    if (resumed) navigator.onResume();
    if (reopenSettings) {
      reopenSettings = false;
      navigator.startPage(SettingsPage.class, overlay(home, PanelMotion.NONE));
    }
  }

  void changeTheme(MapTheme selected) {
    if (selected == theme || changingTheme) return;
    selected.save(this);
    changingTheme = true;
    recreate();
  }

  @Override
  public void onWindowFocusChanged(boolean focused) {
    super.onWindowFocusChanged(focused);
    if (focused) {
      startVisibleStartup();
      getWindow().setStatusBarColor(Ui.SURFACE);
      getWindow()
          .getDecorView()
          .setSystemUiVisibility(
              View.SYSTEM_UI_FLAG_FULLSCREEN
                  | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                  | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }
  }

  @Override
  protected void onStart() {
    super.onStart();
    started = true;
    if (navigator != null) navigator.onStart();
  }

  @Override
  protected void onResume() {
    super.onResume();
    resumed = true;
    if (startup != null) startup.resume();
    startVisibleStartup();
    if (navigator != null) navigator.onResume();
  }

  @Override
  protected void onPause() {
    if (startup != null) startup.pause();
    if (navigator != null) navigator.onPause();
    resumed = false;
    super.onPause();
  }

  @Override
  protected void onStop() {
    if (navigator != null) navigator.onStop();
    started = false;
    super.onStop();
  }

  @Override
  protected void onDestroy() {
    destroying = true;
    if (startup != null) startup.dispose();
    AppDialog.dismissAll(this);
    AppNotice.clear();
    navigationHandler.removeCallbacksAndMessages(null);
    completeSectionChange();
    if (navigator != null) navigator.onDestroy();
    if (naviEngine != null) naviEngine.close();
    super.onDestroy();
  }

  @Override
  protected void onSaveInstanceState(Bundle out) {
    super.onSaveInstanceState(out);
    out.putBoolean("theme_settings", changingTheme
        || (navigator != null && navigator.getTopPage() instanceof SettingsPage));
    if (changingTheme && home != null && home.map != null) {
      out.putParcelable("appearance_camera", home.map.getCameraPosition());
      out.putBoolean("appearance_traffic", home.traffic);
    }
    if (home != null && home.mapView != null) home.mapView.onSaveInstanceState(out);
  }

  @Override
  public void onBackPressed() {
    if (startup != null) {
      startup.skip();
      return;
    }
    if (navigator == null || !navigator.onBackPressed()) super.onBackPressed();
  }

  @Override public boolean dispatchKeyEvent(KeyEvent event) {
    if (startup != null) {
      int key = event.getKeyCode();
      if (key == KeyEvent.KEYCODE_ENTER || key == KeyEvent.KEYCODE_NUMPAD_ENTER
          || key == KeyEvent.KEYCODE_SPACE || key == KeyEvent.KEYCODE_ESCAPE) {
        // Finish on release so the matching key-up cannot activate the following privacy dialog.
        if (event.getAction() == KeyEvent.ACTION_UP) startup.skip();
        return true;
      }
      // Keep shortcuts from navigating the obscured map while the intro is present.
      if (event.isCtrlPressed() || key == KeyEvent.KEYCODE_SLASH) return true;
    }
    if (navigator != null && home != null && event.getAction() == KeyEvent.ACTION_DOWN
        && event.getRepeatCount() == 0) {
      int key = event.getKeyCode();
      if ((event.isCtrlPressed() && key == KeyEvent.KEYCODE_K)
          || (key == KeyEvent.KEYCODE_SLASH && !(getCurrentFocus() instanceof EditText))) {
        ViewPage top = navigator.getTopPage();
        if (top instanceof SearchPage) ((SearchPage) top).focusInput();
        else fromRail(1, () -> home.search("", true));
        return true;
      }
      if (key == KeyEvent.KEYCODE_ESCAPE && navigator.getTopPage() instanceof PanelPage) {
        ViewPage top = navigator.getTopPage();
        if (top instanceof NavigationPage && ((NavigationPage) top).previewing)
          ((NavigationPage) top).exitPreview();
        else ((PanelPage) top).closePanel();
        return true;
      }
    }
    return super.dispatchKeyEvent(event);
  }

  static MainActivity activity(ViewPage page) {
    return (MainActivity) page.context();
  }

  static TextView spaced(Context c, String text, float size, int color, int top, int bottom) {
    TextView v = Ui.text(c, text, size, color);
    Ui.pad(v, 0, top, 0, bottom);
    return v;
  }

  static void gap(LinearLayout p, int h) {
    p.addView(new View(p.getContext()), Ui.lp(p.getContext(), 1, h));
  }

  static LinearLayout header(ViewPage page, String title) {
    Context c = page.context();
    LinearLayout row = Ui.row(c);
    Ui.pad(row, 16, 0, 16, 0);
    TextView back = Ui.icon(c, "\ue5c4", 25, Ui.INK, "返回");
    Ui.click(
        back,
        () -> {
          if (page instanceof PanelPage) ((PanelPage) page).closePanel();
          else page.finish();
        });
    row.addView(back, Ui.lp(c, 40, 56));
    row.addView(Ui.bold(c, title, 20, Ui.INK), new LinearLayout.LayoutParams(-1, Ui.dp(c, 56)));
    return row;
  }

  static String sdkError(int code) {
    if (code == 1001 || code == 1002 || code == 1003 || code == 1005 || code == 1008)
      return "地图服务暂时无法验证，请稍后重试";
    if (code == 1004 || code == 1806) return "查询较繁忙，请稍后重试";
    if (code == 1802 || code == 1804 || code == 1806 || code == 1902)
      return "连接未成功，请检查网络后重试";
    return "地图服务暂不可用，请稍后重试";
  }

  static boolean online(Context context) {
    android.net.ConnectivityManager manager = (android.net.ConnectivityManager)
        context.getSystemService(Context.CONNECTIVITY_SERVICE);
    android.net.Network network = manager.getActiveNetwork();
    android.net.NetworkCapabilities caps = network == null ? null : manager.getNetworkCapabilities(network);
    return caps != null && caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET);
  }

  static LinearLayout panel(ViewPage page, String title) {
    Context c = page.context();
    activity(page).requestRailSelection(HomePage.railIndex(page));
    LinearLayout card = Ui.column(c);
    Ui.round(card, Ui.CARD, 26);
    card.setClickable(true);
    card.setElevation(Ui.dp(c, 5));
    Ui.pad(card, 18, 14, 18, 16);
    LinearLayout heading = Ui.row(c);
    TextView back = Ui.icon(c, "\ue5c4", 23, Ui.TEAL, "返回地图");
    Ui.click(
        back,
        () -> {
          if (page instanceof PanelPage) ((PanelPage) page).closePanel();
          else page.finish();
        });
    heading.addView(back, Ui.lp(c, 44, 48));
    heading.addView(Ui.bold(c, title, 20, Ui.TEAL), new LinearLayout.LayoutParams(0, -1, 1));
    card.addView(heading);
    if (android.os.Build.VERSION.SDK_INT >= 28) card.setAccessibilityPaneTitle(title);
    return card;
  }

  static FrameLayout panelRoot(ViewPage page, LinearLayout card) {
    Context c = page.context();
    FrameLayout root = new FrameLayout(c);
    root.setTag(PanelMotion.PANEL_TAG);
    root.setClipChildren(false);
    root.setClipToPadding(false);
    root.setLayoutParams(
        Ui.fp(c, activity(page).panelWidth(), -1, Gravity.LEFT | Gravity.TOP, 92, 16, 0, 16));
    root.addView(card, new FrameLayout.LayoutParams(-1, -1));
    return root;
  }

  static TextView actionRow(
      Context c, LinearLayout parent, String glyph, String label, Runnable action) {
    LinearLayout row = Ui.row(c);
    row.addView(Ui.icon(c, glyph, 22, Ui.GREEN, null), Ui.lp(c, 34, 46));
    TextView t = Ui.bold(c, label, 14, Ui.TEAL);
    row.addView(t, new LinearLayout.LayoutParams(0, -1, 1));
    row.addView(Ui.icon(c, "\ue5cc", 20, Ui.MUTED, null), Ui.lp(c, 20, 40));
    Ui.click(row, action);
    parent.addView(row);
    return t;
  }

  static void message(Context c, String text) {
    AppNotice.show(c, text);
  }

  public static class HomePage extends ViewPage {
    MapView mapView;
    AMap map;
    FrameLayout root;
    LinearLayout homeCard, placeCard, controls, rail, tools;
    TextView badge;
    LinearLayout journey;
    TextView journeyTitle, journeyDetail;
    final ArrayList<LinearLayout> railItems = new ArrayList<>();
    final ArrayList<TextView> railIcons = new ArrayList<>(), railLabels = new ArrayList<>();
    boolean mapOnly, restoredDraft;
    TextView title, subtitle, favorite, viewMode, trafficButton;
    Place selected;
    Marker destinationMarker, vehicle;
    RouteStroke routeLine;
    boolean traffic, tilted;
    MapTheme mapTheme;

    @Override
    protected View createView(LayoutInflater inflater, ViewGroup container) {
      MainActivity a = activity(this);
      a.home = this;
      Context c = context();
      root = new FrameLayout(c);
      root.setBackgroundColor(Ui.SURFACE);
      mapView = new MapView(c);
      mapView.onCreate(a.mapState);
      map = mapView.getMap();
      traffic = a.appearanceTraffic;
      tilted = a.appearanceCamera != null && a.appearanceCamera.tilt > 0;
      map.setTrafficEnabled(traffic);
      root.addView(mapView, new FrameLayout.LayoutParams(-1, -1));
      map.getUiSettings().setZoomControlsEnabled(false);
      map.getUiSettings().setCompassEnabled(false);
      map.getUiSettings().setScaleControlsEnabled(false);
      map.getUiSettings().setLogoLeftMargin(Ui.dp(c, 92 + a.panelWidth() + 22));
      map.getUiSettings().setLogoBottomMargin(Ui.dp(c, 12));
      map.showBuildings(true);
      map.setRenderFps(30);
      map.setInfoWindowAdapter(new AMap.InfoWindowAdapter() {
        public View getInfoWindow(Marker marker) {
          LinearLayout bubble = Ui.column(c);
          Ui.pad(bubble, 16, 14, 16, 12);
          Ui.outline(bubble, Ui.CARD, Ui.LINE, 18);
          TextView name = Ui.bold(c, marker.getTitle() == null ? "地图地点" : marker.getTitle(), 15, Ui.TEAL);
          name.setMaxWidth(Ui.dp(c, 260));
          bubble.addView(name);
          bubble.addView(spaced(c, "点按气泡收起", 11, Ui.MUTED, 6, 0));
          return bubble;
        }
        public View getInfoContents(Marker marker) { return null; }
      });
      map.setOnInfoWindowClickListener(Marker::hideInfoWindow);
      mapTheme = a.theme;
      applyMapTheme();
      map.setOnMapLoadedListener(
          () -> {
            applyMapTheme();
            if (!restoredDraft) {
              restoredDraft = true;
              Place draft = Place.shortcut(c, "draft_destination");
              if (draft != null && selected == null) {
                select(draft, false);
                mapOnly = true;
                updateChrome();
              }
            }
            if (a.appearanceCamera != null) {
              map.stopAnimation();
              map.moveCamera(CameraUpdateFactory.newCameraPosition(a.appearanceCamera));
              a.appearanceCamera = null;
            }
            if (navigator().getTopPage() instanceof NavigationPage)
              ((NavigationPage) navigator().getTopPage()).render();
            if (a.startup != null) a.startup.mapReady();
          });
      map.moveCamera(a.appearanceCamera == null ? CameraUpdateFactory.newLatLngZoom(CENTER, 15.2f)
          : CameraUpdateFactory.newCameraPosition(a.appearanceCamera));
      vehicle =
          map.addMarker(
              new MarkerOptions()
                  .position(CENTER)
                  .title("上海市中心 · 演示起点").zIndex(100)
                  .anchor(.5f, .5f)
                  .icon(Ui.marker(c, "\ue569", false)));
      map.setOnPOIClickListener(poi -> {
        if (navigator().getTopPage() == this)
          select(new Place(poi.getName(), "上海市", poi.getCoordinate()));
      });
      rail = Ui.column(c);
      rail.setGravity(Gravity.CENTER_HORIZONTAL);
      Ui.pad(rail, 6, 12, 6, 12);
      Ui.round(rail, Ui.CHROME, 32);
      rail.setElevation(Ui.dp(c, 5));
      railItem(
          "\ue569",
          "地图",
          true,
          () -> {
            mapOnly = true;
            updateChrome();
            if (activity(this).activeTrip != null) fit(activity(this).activeTrip);
            else recenter();
          });
      railItem("\ue8b6", "搜索", false, () -> search(""));
      railItem("\ue838", "收藏", false, () -> saved("favorites"));
      railItem("\ue889", "历史", false, () -> saved("history"));
      rail.addView(new View(c), new LinearLayout.LayoutParams(1, 0, 1));
      railItem("\ue8b8", "设置", false, () -> startPage(SettingsPage.class, overlay(this)));
      root.addView(rail, Ui.fp(c, 60, -1, Gravity.LEFT, 16, 16, 0, 16));
      homeCard = Ui.column(c);
      Ui.pad(homeCard, 18, 18, 18, 18);
      Ui.round(homeCard, Ui.CARD, 26);
      homeCard.setElevation(Ui.dp(c, 5));
      LinearLayout heading = Ui.row(c);
      heading.addView(
          Ui.bold(c, "城市探索", 23, Ui.TEAL), new LinearLayout.LayoutParams(0, Ui.dp(c, 36), 1));
      heading.addView(Ui.pill(c, "上海", Ui.GREEN, Ui.SOFT));
      homeCard.addView(heading);
      gap(homeCard, 14);
      LinearLayout search = Ui.row(c);
      Ui.round(search, Ui.SURFACE, 28);
      search.addView(Ui.icon(c, "\ue8b6", 24, Ui.GREEN, "搜索目的地"), Ui.lp(c, 46, 52));
      search.addView(Ui.text(c, "今天想去哪里？", 16, Ui.MUTED));
      Ui.click(search, () -> search(""));
      homeCard.addView(search);
      gap(homeCard, 10);
      LinearLayout quick = Ui.row(c);
      quickAction(quick, "\ue88a", "回家", () -> shortcut("home"));
      quickAction(quick, "\ue0af", "公司", () -> shortcut("work"));
      quickAction(quick, "\ue838", "收藏", () -> saved("favorites"));
      homeCard.addView(quick);
      gap(homeCard, 10);
      homeCard.addView(Ui.line(c));
      gap(homeCard, 10);
      TextView nearby = Ui.bold(c, "附近服务", 14, Ui.TEAL);
      homeCard.addView(nearby);
      gap(homeCard, 6);
      LinearLayout cats = Ui.row(c);
      quickAction(cats, "\ue56c", "美食", () -> search("美食"));
      quickAction(cats, "\ue546", "加油", () -> search("加油站"));
      quickAction(cats, "\ue54f", "停车场", () -> search("停车场"));
      homeCard.addView(cats);
      TextView note = Ui.text(c, "固定演示起点 · 上海市中心", 11, Ui.MUTED);
      Ui.pad(note, 0, 12, 0, 0);
      homeCard.addView(note);
      root.addView(
          homeCard, Ui.fp(c, a.panelWidth(), -2, Gravity.TOP | Gravity.LEFT, 92, 16, 0, 0));
      placeCard = Ui.column(c);
      Ui.pad(placeCard, 20, 18, 20, 18);
      Ui.round(placeCard, Ui.CARD, 26);
      placeCard.setElevation(Ui.dp(c, 6));
      LinearLayout ph = Ui.row(c);
      ph.addView(Ui.pill(c, "目的地", Ui.GREEN, Ui.SOFT), new LinearLayout.LayoutParams(0, -2, 1));
      TextView close = Ui.icon(c, "\ue5cd", 23, Ui.MUTED, "取消目的地");
      Ui.click(close, this::clear);
      ph.addView(close, Ui.lp(c, 36, 36));
      placeCard.addView(ph);
      gap(placeCard, 14);
      title = Ui.bold(c, "", 24, Ui.TEAL);
      title.setMaxLines(2);
      placeCard.addView(title);
      subtitle = spaced(c, "", 13, Ui.MUTED, 12, 20);
      subtitle.setMaxLines(3);
      placeCard.addView(subtitle);
      favorite =
          actionRow(
              c,
              placeCard,
              "\ue838",
              "收藏地点",
              () -> {
                Place.toggle(c, selected);
                updateFavorite();
              });
      actionRow(c, placeCard, "\ue88a", "设为家 / 公司", this::assignShortcut);
      actionRow(c, placeCard, "\ue55f", "在附近搜索", () -> search("停车场"));
      gap(placeCard, 14);
      placeCard.addView(Ui.button(c, "路线规划  →", this::showRoute));
      root.addView(
          placeCard, Ui.fp(c, a.panelWidth(), -2, Gravity.LEFT | Gravity.TOP, 92, 16, 0, 16));
      controls = Ui.column(c);
      controls.setClipChildren(false);
      controls.setClipToPadding(false);
      // Keep elevation shadows inside the outer bounds without moving the buttons.
      int controlsShadowInset = 12;
      Ui.pad(controls, controlsShadowInset, controlsShadowInset,
          controlsShadowInset, controlsShadowInset);
      controls.addView(
          Ui.circle(c, "\ue55c", "回到演示起点", Ui.CARD, Ui.TEAL, this::recenter), Ui.lp(c, 46, 46));
      gap(controls, 10);
      controls.addView(
          Ui.circle(
              c,
              "\ue145",
              "放大地图",
              Ui.CARD,
              Ui.TEAL,
              () -> map.animateCamera(CameraUpdateFactory.zoomIn())),
          Ui.lp(c, 46, 46));
      gap(controls, 10);
      controls.addView(
          Ui.circle(
              c,
              "\ue15b",
              "缩小地图",
              Ui.CARD,
              Ui.TEAL,
              () -> map.animateCamera(CameraUpdateFactory.zoomOut())),
          Ui.lp(c, 46, 46));
      root.addView(controls, Ui.fp(c, 46 + 2 * controlsShadowInset, -2,
          Gravity.RIGHT | Gravity.BOTTOM, 0, 0, 20 - controlsShadowInset, 40 - controlsShadowInset));
      tools = Ui.row(c);
      Ui.round(tools, Ui.CARD, 28);
      Ui.pad(tools, 6, 4, 6, 4);
      tools.setElevation(Ui.dp(c, 4));
      viewMode = tool(tools, tilted ? "3D" : "2D", this::toggleView);
      trafficButton =
          tool(
              tools,
              traffic ? "路况 开" : "路况",
              () -> {
                traffic = !traffic;
                map.setTrafficEnabled(traffic);
                trafficButton.setText(traffic ? "路况 开" : "路况");
              });
      tool(tools, "更多", () -> startPage(SettingsPage.class, overlay(this)));
      root.addView(tools, Ui.fp(c, 186, 48, Gravity.LEFT | Gravity.BOTTOM, 92, 0, 0, 18));
      badge = Ui.pill(c, "SHANGHAI  /  城市漫游", Ui.TEAL, Ui.CARD);
      root.addView(badge, Ui.fp(c, -2, 32, Gravity.TOP | Gravity.RIGHT, 0, 20, 20, 0));
      journey = Ui.row(c);
      Ui.pad(journey, 16, 10, 10, 10);
      Ui.round(journey, Ui.CARD, 24);
      journey.setElevation(Ui.dp(c, 6));
      journey.addView(Ui.icon(c, "\ue52e", 26, Ui.GREEN, null), Ui.lp(c, 38, 48));
      LinearLayout summary = Ui.column(c);
      journeyTitle = Ui.bold(c, "", 16, Ui.TEAL);
      journeyTitle.setSingleLine(true);
      journeyTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
      journeyDetail = Ui.text(c, "", 11, Ui.MUTED);
      summary.addView(journeyTitle);
      summary.addView(journeyDetail);
      journey.addView(summary, new LinearLayout.LayoutParams(0, -2, 1));
      TextView resume = Ui.pill(c, "继续路线", Ui.TEAL, Ui.SOFT);
      Ui.click(resume, this::showRoute);
      journey.addView(resume, Ui.lp(c, 88, 48));
      TextView closeJourney = Ui.icon(c, "\ue5cd", 20, Ui.MUTED, "关闭暂存路线");
      Ui.click(closeJourney, this::clear);
      journey.addView(closeJourney, Ui.lp(c, 48, 48));
      root.addView(journey, Ui.fp(c, 380, 72, Gravity.LEFT | Gravity.BOTTOM,
          92 + a.panelWidth() + 24, 0, 100, 84));
      updateChrome();
      return root;
    }

    void railItem(String glyph, String label, boolean active, Runnable r) {
      Context c = context();
      LinearLayout item = Ui.column(c);
      item.setContentDescription(label);
      item.setSelected(active);
      item.setGravity(Gravity.CENTER);
      TextView icon = Ui.icon(c, glyph, 25, active ? Ui.ON_ACCENT : 0xffb5cbd5, label);
      if (active) Ui.round(icon, Ui.GREEN, 24);
      item.addView(icon, Ui.lp(c, 42, 42));
      TextView t = Ui.text(c, label, 10, active ? Color.WHITE : 0xffb5cbd5);
      t.setGravity(Gravity.CENTER);
      item.addView(t, Ui.lp(c, -1, 19));
      rail.addView(item, Ui.lp(c, -1, 70));
      railItems.add(item);
      railIcons.add(icon);
      railLabels.add(t);
      int index = railItems.size() - 1;
      Ui.click(item, () -> activity(this).fromRail(index, r));
    }

    static int railIndex(ViewPage page) {
      return page instanceof SearchPage ? 1 : page instanceof SavedPage
          ? ("favorites".equals(((SavedPage) page).key) ? 2 : 3)
          : page instanceof SettingsPage ? 4 : 0;
    }

    void updateRail(ViewPage top) {
      MainActivity a = activity(this);
      int selected = railIndex(top);
      if (a.requestedRailIndex >= 0) {
        if (selected == a.requestedRailIndex) a.requestedRailIndex = -1;
        else if (android.os.SystemClock.elapsedRealtime() < a.requestedRailDeadline) {
          selected = a.requestedRailIndex;
          a.schedulePanelSync();
        } else a.requestedRailIndex = -1;
      }
      showRailSelection(selected);
    }

    void showRailSelection(int selected) {
      for (int i = 0; i < railItems.size(); i++) {
        boolean active = i == selected;
        if (railItems.get(i).isSelected() == active) continue;
        railItems.get(i).setSelected(active);
        railIcons.get(i).setTextColor(active ? Ui.ON_ACCENT : 0xffb5cbd5);
        Ui.round(railIcons.get(i), active ? Ui.GREEN : Color.TRANSPARENT, 24);
        railLabels.get(i).setTextColor(active ? Color.WHITE : 0xffb5cbd5);
      }
    }

    void updateJourney(ViewPage top) {
      if (journey == null) return;
      MainActivity a = activity(this);
      journey.setVisibility(selected != null && mapOnly && top == this
          && !a.changingSection && a.requestedRailIndex <= 0 ? View.VISIBLE : View.GONE);
      if (selected != null) {
        journeyTitle.setText(selected.name);
        Trip trip = activity(this).activeTrip;
        journeyDetail.setText(trip == null ? "目的地已暂存 · 随时接着规划" : trip.time() + " · " + trip.distance() + " · 路线已暂存");
      }
    }

    TextView tool(LinearLayout row, String label, Runnable r) {
      TextView t = Ui.bold(context(), label, 13, Ui.TEAL);
      t.setGravity(Gravity.CENTER);
      row.addView(t, new LinearLayout.LayoutParams(0, -1, 1));
      Ui.click(t, r);
      return t;
    }

    void quickAction(LinearLayout row, String glyph, String label, Runnable r) {
      Context c = context();
      LinearLayout item = Ui.column(c);
      item.setGravity(Gravity.CENTER);
      item.addView(Ui.icon(c, glyph, 24, Ui.TEAL, label), Ui.lp(c, 44, 34));
      TextView t = Ui.text(c, label, 12, Ui.MUTED);
      t.setGravity(Gravity.CENTER);
      item.addView(t, Ui.lp(c, -1, 23));
      row.addView(item, new LinearLayout.LayoutParams(0, Ui.dp(c, 66), 1));
      Ui.click(item, r);
    }

    void applyMapTheme() {
      if (!mapTheme.apply(map, context()))
        message(context(), "主题地图样式加载失败，已使用标准地图");
    }

    void toggleView() {
      tilted = !tilted;
      map.animateCamera(
          CameraUpdateFactory.newCameraPosition(
              new com.amap.api.maps.model.CameraPosition(
                  map.getCameraPosition().target,
                  tilted ? Math.max(17.8f, map.getCameraPosition().zoom) : map.getCameraPosition().zoom,
                  tilted ? 58 : 0,
                  0)));
      viewMode.setText(tilted ? "3D" : "2D");
    }

    void recenter() {
      map.animateCamera(CameraUpdateFactory.newLatLngZoom(CENTER, 15.2f));
    }

    void updateChrome() {
      homeCard.setVisibility(selected == null ? View.VISIBLE : View.GONE);
      placeCard.setVisibility(selected != null && !mapOnly ? View.VISIBLE : View.GONE);
      activity(this).schedulePanelSync();
    }

    void navigationChrome(boolean navigating) {
      int visibility = navigating ? View.GONE : View.VISIBLE;
      rail.setVisibility(visibility);
      controls.setVisibility(visibility);
      tools.setVisibility(visibility);
      badge.setVisibility(visibility);
      homeCard.setVisibility(!navigating && selected == null ? View.VISIBLE : View.GONE);
      placeCard.setVisibility(!navigating && selected != null && !mapOnly ? View.VISIBLE : View.GONE);
      if (navigating) journey.setVisibility(View.GONE);
    }

    void clear() {
      Place.write(context(), "draft_destination", new ArrayList<>());
      Place.write(context(), "draft_vias", new ArrayList<>());
      mapOnly = false;
      selected = null;
      if (destinationMarker != null) {
        destinationMarker.remove();
        destinationMarker = null;
      }
      clearRoutes();
      updateChrome();
    }

    void clearRoutes() {
      if (routeLine != null) {
        routeLine.remove();
        routeLine = null;
      }
      activity(this).routes.clear();
      activity(this).activeTrip = null;
    }

    void select(Place p) {
      select(p, true);
    }

    void select(Place p, boolean newSelection) {
      if (newSelection && (selected == null || !selected.id().equals(p.id()))) {
        Place.write(context(), "draft_vias", new ArrayList<>());
        Place.prefs(context()).edit().remove("route_mode").putInt("route_index", 0).apply();
      }
      selected = p;
      mapOnly = false;
      Place.shortcut(context(), "draft_destination", p);
      Place.add(context(), "history", p);
      clearRoutes();
      if (destinationMarker != null) destinationMarker.remove();
      destinationMarker =
          map.addMarker(
              new MarkerOptions()
                  .position(p.point)
                  .title(p.name)
                  .icon(Ui.marker(context(), "\ue55f", true))
                  .anchor(.5f, .5f));
      title.setText(p.name);
      subtitle.setText(p.address);
      updateFavorite();
      updateChrome();
      map.animateCamera(CameraUpdateFactory.newLatLngZoom(p.point, 16));
    }

    void updateFavorite() {
      favorite.setText(Place.contains(context(), "favorites", selected) ? "已收藏 · 点击取消" : "收藏地点");
    }

    void assignShortcut() {
      Place place = selected;
      if (place == null) return;
      new AppDialog(context(), "设置常用地址", "\ue88a")
          .message(place.name)
          .choices(
              new String[] {"设为家", "设为公司"},
              new String[] {"从首页一键规划回家路线", "从首页一键规划通勤路线"},
              new String[] {"\ue88a", "\ue8f9"}, -1,
              w -> {
                Place.shortcut(context(), w == 0 ? "home" : "work", place);
                message(context(), w == 0 ? "已设为家" : "已设为公司");
              })
          .secondary("取消", null)
          .show();
    }

    void shortcut(String key) {
      Place p = Place.shortcut(context(), key);
      if (p != null) {
        select(p);
        showRoute();
      } else {
        PageBundle b = overlay(this);
        b.putString("purpose", key);
        startPageForResult(SearchPage.class, b, 101);
      }
    }

    void saved(String key) {
      PageBundle b = overlay(this);
      b.putString("collection", key);
      startPageForResult(SavedPage.class, b, 101);
    }

    void search(String q) {
      search(q, false);
    }

    void search(String q, boolean focusInput) {
      PageBundle b = overlay(this);
      b.putBoolean("focusInput", focusInput);
      b.putString("query", q);
      if (!q.isEmpty()) {
        b.putBoolean("nearby", true);
        LatLng center = selected == null ? CENTER : selected.point;
        b.putDouble("centerLat", center.latitude);
        b.putDouble("centerLon", center.longitude);
      }
      startPageForResult(SearchPage.class, b, 101);
    }

    void showRoute() {
      if (selected == null) {
        search("");
        return;
      }
      startPage(RoutePanel.class, overlay(this));
    }

    @Override
    protected void onResult(int request, int result, PageBundle b) {
      if (request == 101 && result == Activity.RESULT_OK && b != null) {
        select(Place.from(b));
        if (b.getBoolean("openRoute", false)) {
          MainActivity a = activity(this);
          a.navigationHandler.post(new Runnable() {
            int attempts;
            public void run() {
              if (a.destroying || ++attempts > 60) return;
              if (a.navigator.getTopPage() == HomePage.this) showRoute();
              else a.navigationHandler.postDelayed(this, 32);
            }
          });
        }
      }
    }

    void drawRoute(Trip t) {
      if (routeLine != null) routeLine.remove();
      if (t.points.isEmpty()) return;
      routeLine = new RouteStroke(context(), map, t.points, false);
      fit(t);
    }

    void fit(Trip t) {
      if (t.points.size() < 2) return;
      LatLngBounds.Builder bounds = new LatLngBounds.Builder();
      for (LatLng p : t.points) bounds.include(p);
      map.animateCamera(
          CameraUpdateFactory.newLatLngBoundsRect(
              bounds.build(),
              Ui.dp(context(), 92 + activity(this).panelWidth() + 28),
              Ui.dp(context(), 88),
              Ui.dp(context(), 50),
              Ui.dp(context(), 50)));
    }

    @Override
    public void onResume() {
      if (mapView != null) mapView.onResume();
    }

    @Override
    public void onPause() {
      if (mapView != null) mapView.onPause();
    }

    @Override
    protected void onPageDestroyed() {
      if (mapView != null) mapView.onDestroy();
      mapView = null;
      map = null;
      activity(this).home = null;
    }
  }

  public abstract static class PanelPage extends ViewPage {
    boolean closing;
    final void closePanel() {
      if (closing) return;
      closing = true;
      if (this instanceof SearchPage) ((SearchPage) this).hideKeyboard();
      PanelMotion motion = PanelMotion.named(arguments().getString("panelMotion", "depth"));
      MainActivity a = activity(this);
      a.requestedRailIndex = -1;
      navigator()
          .finishPage(
              this,
              motion,
              new com.usernav.page.engine.IPageAnimationListener() {
                public void onStarted() {}

                public void onFinished() {
                  a.schedulePanelSync();
                }
              });
    }

    @Override
    protected boolean onHandleBack() {
      closePanel();
      return true;
    }
  }

  public static class SearchPage extends PanelPage {
    final Handler handler = new Handler(Looper.getMainLooper());
    final ArrayList<Place> displayedPlaces = new ArrayList<>();
    final ArrayList<View> displayedRows = new ArrayList<>();
    Runnable pending, timeout;
    int generation;
    boolean alive, busy, committed;
    EditText input;
    LinearLayout results, mapPreview;
    ScrollView resultsScroll;
    TextView status, retry, confirm;
    android.widget.ProgressBar loading;
    Marker previewMarker;
    com.amap.api.maps.model.CameraPosition previousCamera;
    Place previewPlace;
    String purpose, lastQuery = "";

    @Override protected View createView(LayoutInflater inflater, ViewGroup container) {
      alive = true;
      Context c = context();
      activity(this).home.updateChrome();
      previousCamera = activity(this).home.map.getCameraPosition();
      purpose = arguments().getString("purpose", "");
      LinearLayout card = panel(this, purpose.equals("via") ? "添加途经点"
          : purpose.equals("home") ? "设置家的地址" : purpose.equals("work") ? "设置公司地址" : "搜索目的地");
      LinearLayout box = Ui.row(c);
      Ui.round(box, Ui.SURFACE, 26);
      Ui.pad(box, 12, 4, 8, 4);
      box.addView(Ui.icon(c, "\ue8b6", 22, Ui.GREEN, null), Ui.lp(c, 28, 48));
      input = new EditText(c);
      input.setSingleLine(true);
      input.setContentDescription("搜索地点、地址或附近服务");
      input.setFilters(new android.text.InputFilter[] {new android.text.InputFilter.LengthFilter(60)});
      input.setTextSize(15);
      input.setTextColor(Ui.TEAL);
      input.setHint("地点、地址、附近服务");
      input.setHintTextColor(Ui.MUTED);
      input.setBackgroundColor(Color.TRANSPARENT);
      Ui.pad(input, 12, 8, 12, 8);
      input.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
      Ui.feedback(input);
      input.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
          | android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI);
      box.addView(input, new LinearLayout.LayoutParams(0, Ui.dp(c, 48), 1));
      TextView clear = Ui.icon(c, "\ue5cd", 19, Ui.MUTED, "清空搜索");
      Ui.click(clear, () -> { input.setText(""); input.requestFocus(); });
      box.addView(clear, Ui.lp(c, 44, 48));
      card.addView(box);
      gap(card, 10);
      TextView scope = Ui.text(c, arguments().getBoolean("nearby", false)
          ? "附近搜索 · 半径5公里" : "上海市 · 固定演示城市", 12, Ui.MUTED);
      card.addView(scope);
      status = spaced(c, "", 12, Ui.MUTED, 14, 10);
      status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
      card.addView(status);
      loading = new android.widget.ProgressBar(c, null, android.R.attr.progressBarStyleHorizontal);
      loading.setIndeterminate(true);
      loading.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(Ui.GREEN));
      loading.setVisibility(View.GONE);
      card.addView(loading, Ui.lp(c, -1, 3));
      retry = Ui.pill(c, "重新搜索", Ui.TEAL, Ui.SOFT);
      retry.setVisibility(View.GONE);
      Ui.click(retry, this::submitSearch);
      card.addView(retry, Ui.lp(c, -1, 44));
      resultsScroll = new ScrollView(c);
      results = Ui.column(c);
      resultsScroll.addView(results);
      card.addView(resultsScroll, new LinearLayout.LayoutParams(-1, 0, 1));
      gap(card, 8);
      confirm = Ui.button(c, "先选地点，在地图上预览", this::confirmPlace);
      Ui.enabled(confirm, false);
      card.addView(confirm);
      TextView keyboardHint = spaced(c, "↑↓ 预览地点 · Enter 确认 · Esc 返回", 10, Ui.MUTED, 9, 0);
      card.addView(keyboardHint);
      input.addTextChangedListener(new TextWatcher() {
        public void beforeTextChanged(CharSequence s, int x, int n, int a) {}
        public void afterTextChanged(Editable e) {}
        public void onTextChanged(CharSequence s, int x, int b, int n) {
          generation++;
          busy = false;
          status.setTextColor(Ui.MUTED);
          resetPreview();
          clearResults();
          loading.setVisibility(View.GONE);
          retry.setVisibility(View.GONE);
          if (pending != null) handler.removeCallbacks(pending);
          if (timeout != null) handler.removeCallbacks(timeout);
          status.setText(s.toString().trim().isEmpty() ? "分类搜索" : "输入完成后自动搜索");
          String query = s.toString().trim();
          pending = () -> runSearch(query);
          handler.postDelayed(pending, 450);
        }
      });
      input.setOnEditorActionListener((v, id, event) -> {
        if (event != null && event.getAction() != KeyEvent.ACTION_DOWN) return true;
        if (id != android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
            && (event == null || event.getKeyCode() != KeyEvent.KEYCODE_ENTER)) return false;
        submitSearch();
        return true;
      });
      input.setOnKeyListener((v, key, event) -> {
        if (event.getAction() == KeyEvent.ACTION_DOWN && key == KeyEvent.KEYCODE_DPAD_DOWN
            && !displayedRows.isEmpty()) {
          displayedRows.get(0).requestFocus();
          return true;
        }
        return false;
      });
      String query = arguments().getString("query", "");
      if (query.isEmpty()) suggestions(); else input.setText(query);
      if (arguments().getBoolean("focusInput", false))
        handler.postDelayed(() -> { if (alive && !closing) focusInput(); }, 220);
      FrameLayout root = panelRoot(this, card);
      root.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
        boolean compact = bottom - top < Ui.dp(c, 420);
        scope.setVisibility(compact ? View.GONE : View.VISIBLE);
        keyboardHint.setVisibility(compact ? View.GONE : View.VISIBLE);
        confirm.setVisibility(compact && previewPlace == null ? View.GONE : View.VISIBLE);
      });
      return root;
    }

    void clearResults() {
      ListMotion.cancelAppear(results);
      results.removeAllViews();
      resultsScroll.scrollTo(0, 0);
      displayedPlaces.clear();
      displayedRows.clear();
    }

    void animateResults() {
      for (int i = 0; i < results.getChildCount(); i++)
        ListMotion.appear(results.getChildAt(i), i);
    }

    void suggestions() {
      clearResults();
      status.setText("分类搜索");
      String[] names = {"美食", "咖啡", "加油站", "充电站", "停车场", "酒店"};
      for (int i = 0; i < names.length; i += 3) {
        LinearLayout row = Ui.row(context());
        for (int j = i; j < i + 3; j++) {
          String query = names[j];
          TextView pill = Ui.pill(context(), query, Ui.TEAL, Ui.SURFACE);
          LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Ui.dp(context(), 44), 1);
          lp.setMargins(0, 0, Ui.dp(context(), 5), Ui.dp(context(), 6));
          row.addView(pill, lp);
          Ui.click(pill, () -> input.setText(query));
        }
        results.addView(row);
      }
      gap(results, 14);
      results.addView(Ui.bold(context(), "最近搜索", 14, Ui.TEAL));
      ArrayList<Place> history = Place.list(context(), "history");
      if (history.isEmpty()) {
        results.addView(spaced(context(), "选定的地点会保存在这里", 12, Ui.MUTED, 14, 16));
        for (String query : new String[] {"外滩", "东方明珠", "人民广场"})
          actionRow(context(), results, "\ue8b6", query, () -> input.setText(query));
      } else for (Place place : history) placeRow(place);
    }

    void submitSearch() {
      if (pending != null) handler.removeCallbacks(pending);
      String query = input.getText().toString().trim();
      if (query.isEmpty()) {
        status.setText("请输入地点、地址或服务名称");
        status.setTextColor(0xffa64338);
        focusInput();
        return;
      }
      hideKeyboard();
      runSearch(query);
    }

    void runSearch(String query) {
      if (!alive || closing || (busy && lastQuery.equals(query))) return;
      int token = ++generation;
      if (query.isEmpty()) { suggestions(); return; }
      busy = true;
      lastQuery = query;
      clearResults();
      resetPreview();
      retry.setVisibility(View.GONE);
      loading.setVisibility(View.VISIBLE);
      status.setText("正在搜索“" + query + "”…");
      if (!online(context())) {
        searchFailed("网络未连接，关键词已保留。连接后可重新搜索。");
        return;
      }
      if (timeout != null) handler.removeCallbacks(timeout);
      timeout = () -> {
        if (!alive || token != generation) return;
        generation++;
        searchFailed("搜索等待较久，关键词已保留，请重试。");
      };
      handler.postDelayed(timeout, 12000);
      try {
        PoiSearchV2.Query q = new PoiSearchV2.Query(query, "", "上海");
        q.setCityLimit(true);
        q.setPageSize(15);
        q.setPageNum(1);
        PoiSearchV2 search = new PoiSearchV2(context(), q);
        if (arguments().getBoolean("nearby", false))
          search.setBound(new PoiSearchV2.SearchBound(new LatLonPoint(
              arguments().getDouble("centerLat"), arguments().getDouble("centerLon")), 5000));
        search.setOnPoiSearchListener(new PoiSearchV2.OnPoiSearchListener() {
          public void onPoiSearched(PoiResultV2 result, int code) {
            if (!alive || closing || token != generation) return;
            handler.removeCallbacks(timeout);
            busy = false;
            loading.setVisibility(View.GONE);
            clearResults();
            if (code != 1000) { searchFailed(sdkError(code)); return; }
            List<PoiItemV2> pois = result == null ? null : result.getPois();
            if (pois == null || pois.isEmpty()) {
              status.setText("没有找到地点，换个关键词试试");
              actionRow(context(), results, "\ue8b6", "修改关键词", SearchPage.this::focusInput);
              animateResults();
              return;
            }
            status.setText("找到 " + pois.size() + " 个地点 · 点选可在地图预览");
            for (PoiItemV2 poi : pois)
              if (poi.getLatLonPoint() != null)
                placeRow(new Place(poi.getTitle(), poi.getSnippet(), new LatLng(
                    poi.getLatLonPoint().getLatitude(), poi.getLatLonPoint().getLongitude())));
            animateResults();
          }
          public void onPoiItemSearched(PoiItemV2 p, int code) {}
          public void onVisualSearched(VisualSearchResult r, int code) {}
        });
        search.searchPOIAsyn();
      } catch (AMapException e) {
        handler.removeCallbacks(timeout);
        searchFailed(sdkError(e.getErrorCode()));
      }
    }

    void searchFailed(String message) {
      busy = false;
      loading.setVisibility(View.GONE);
      status.setText(message);
      retry.setVisibility(View.VISIBLE);
    }

    void placeRow(Place place) {
      Context c = context();
      LinearLayout row = Ui.row(c);
      row.setContentDescription(place.name + "，" + place.address + "，预览地点");
      Ui.pad(row, 0, 12, 0, 12);
      row.addView(Ui.icon(c, "\ue55f", 22, Ui.GREEN, null), Ui.lp(c, 30, 44));
      LinearLayout col = Ui.column(c);
      Ui.pad(col, 6, 0, 6, 0);
      TextView name = Ui.bold(c, place.name, 15, Ui.TEAL);
      name.setMaxLines(2);
      col.addView(name);
      TextView address = spaced(c, place.address, 11, Ui.MUTED, 6, 0);
      address.setMaxLines(2);
      col.addView(address);
      row.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
      row.addView(Ui.icon(c, "\ue52e", 21, Ui.MUTED, null), Ui.lp(c, 24, 40));
      Ui.click(row, () -> preview(place));
      row.setOnFocusChangeListener((v, focused) -> { if (focused) preview(place); });
      int position = displayedRows.size();
      row.setOnKeyListener((v, key, event) -> {
        if (event.getAction() != KeyEvent.ACTION_DOWN) return false;
        if (key == KeyEvent.KEYCODE_ENTER || key == KeyEvent.KEYCODE_DPAD_CENTER
            || key == KeyEvent.KEYCODE_SPACE) {
          preview(place);
          confirmPlace();
          return true;
        }
        int next = key == KeyEvent.KEYCODE_DPAD_DOWN ? position + 1
            : key == KeyEvent.KEYCODE_DPAD_UP ? position - 1 : -2;
        if (next == -2) return false;
        if (next < 0) input.requestFocus();
        else if (next < displayedRows.size()) displayedRows.get(next).requestFocus();
        else confirm.requestFocus();
        return true;
      });
      displayedPlaces.add(place);
      displayedRows.add(row);
      LinearLayout item = Ui.column(c);
      item.addView(row);
      item.addView(Ui.line(c));
      results.addView(item);
    }

    void preview(Place place) {
      if (!alive || closing || (previewPlace != null && previewPlace.id().equals(place.id()))) return;
      ((InputMethodManager) context().getSystemService(INPUT_METHOD_SERVICE))
          .hideSoftInputFromWindow(input.getWindowToken(), 0);
      previewPlace = place;
      for (int i = 0; i < displayedRows.size(); i++) {
        boolean selected = displayedPlaces.get(i).id().equals(place.id());
        displayedRows.get(i).setSelected(selected);
        Ui.round(displayedRows.get(i), selected ? Ui.SOFT : Ui.CARD, 14);
      }
      HomePage home = activity(this).home;
      if (home.routeLine != null) home.routeLine.setVisible(false);
      if (previewMarker != null) previewMarker.remove();
      previewMarker = home.map.addMarker(new MarkerOptions().position(place.point)
          .icon(Ui.marker(context(), "\ue55f", true)).anchor(.5f, .5f));
      home.map.animateCamera(CameraUpdateFactory.newLatLngZoom(place.point, 16));
      if (mapPreview != null) activity(this).host.removeView(mapPreview);
      mapPreview = Ui.column(context());
      Ui.round(mapPreview, Ui.CARD, 22);
      mapPreview.setElevation(Ui.dp(context(), 6));
      Ui.pad(mapPreview, 18, 14, 18, 14);
      mapPreview.addView(Ui.text(context(), "地点预览", 11, Ui.MUTED));
      TextView name = spaced(context(), place.name, 19, Ui.TEAL, 8, 6);
      name.setMaxLines(2);
      mapPreview.addView(name);
      TextView address = Ui.text(context(), place.address, 12, Ui.MUTED);
      address.setMaxLines(2);
      mapPreview.addView(address);
      float meters = com.amap.api.maps.AMapUtils.calculateLineDistance(CENTER, place.point);
      mapPreview.addView(spaced(context(), String.format(Locale.CHINA,
          "距演示起点直线 %.1f 公里", meters / 1000f), 11, Ui.MUTED, 10, 0));
      activity(this).host.addView(mapPreview, Ui.fp(context(), 288, -2, Gravity.TOP | Gravity.LEFT,
          92 + activity(this).panelWidth() + 24, 24, 100, 0));
      mapPreview.setAlpha(0f);
      mapPreview.animate().alpha(1f).setDuration(PanelMotion.duration(mapPreview, 140)).start();
      confirm.setText(purpose.equals("via") ? "添加此途经点" : purpose.equals("home")
          ? "保存家的地址" : purpose.equals("work") ? "保存公司地址" : "去这里 · 路线规划");
      Ui.enabled(confirm, true);
    }

    void resetPreview() {
      previewPlace = null;
      HomePage home = activity(this).home;
      if (!activity(this).destroying && home != null && home.routeLine != null)
        home.routeLine.setVisible(true);
      if (previewMarker != null) { previewMarker.remove(); previewMarker = null; }
      if (mapPreview != null) {
        mapPreview.animate().cancel();
        activity(this).host.removeView(mapPreview);
        mapPreview = null;
      }
      if (confirm != null) { confirm.setText("先选地点，在地图上预览"); Ui.enabled(confirm, false); }
    }

    void confirmPlace() {
      if (previewPlace == null || closing) return;
      Place place = previewPlace;
      if (purpose.equals("home") || purpose.equals("work")) Place.shortcut(context(), purpose, place);
      PageBundle result = place.bundle();
      result.putBoolean("openRoute", purpose.isEmpty());
      committed = true;
      setResult(Activity.RESULT_OK, result);
      hideKeyboard();
      closePanel();
    }

    void focusInput() {
      input.requestFocus();
      ((InputMethodManager) context().getSystemService(INPUT_METHOD_SERVICE))
          .showSoftInput(input, InputMethodManager.SHOW_IMPLICIT);
    }

    void hideKeyboard() {
      ((InputMethodManager) context().getSystemService(INPUT_METHOD_SERVICE))
          .hideSoftInputFromWindow(input.getWindowToken(), 0);
      input.clearFocus();
    }

    @Override protected void onPageDestroyed() {
      alive = false;
      generation++;
      handler.removeCallbacksAndMessages(null);
      clearResults();
      resetPreview();
      if (!activity(this).destroying && activity(this).home != null) {
        if (!committed && previousCamera != null)
          activity(this).home.map.moveCamera(CameraUpdateFactory.newCameraPosition(previousCamera));
        activity(this).home.updateChrome();
      }
    }
  }

  public static class SavedPage extends PanelPage {
    final SwipeDeleteRow.Group swipeRows = new SwipeDeleteRow.Group();
    String key;
    LinearLayout list;
    TextView undo;
    Place removedPlace;
    int removedIndex;
    boolean deleting;

    @Override
    protected View createView(LayoutInflater inflater, ViewGroup container) {
      Context c = context();
      key = arguments().getString("collection", "favorites");
      activity(this).home.updateChrome();
      LinearLayout card = panel(this, key.equals("favorites") ? "我的收藏" : "搜索历史");
      ScrollView scroll = new ScrollView(c);
      list = Ui.column(c);
      scroll.addView(list);
      card.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
      undo = Ui.pill(c, "撤销删除", Ui.TEAL, Ui.SOFT);
      undo.setVisibility(View.GONE);
      Ui.click(undo, () -> {
        if (removedPlace == null || deleting || closing) return;
        String restoredId = removedPlace.id();
        ArrayList<Place> places = Place.list(context(), key);
        if (!Place.contains(context(), key, removedPlace))
          places.add(Math.min(removedIndex, places.size()), removedPlace);
        Place.write(context(), key, places);
        removedPlace = null;
        render();
        for (int i = 0; i < list.getChildCount(); i++)
          if (restoredId.equals(list.getChildAt(i).getTag()))
            ListMotion.appear(list.getChildAt(i), 0);
      });
      card.addView(undo, Ui.lp(c, -1, 48));
      render();
      return panelRoot(this, card);
    }

    void render() {
      swipeRows.close();
      ListMotion.cancelAppear(list);
      list.removeAllViews();
      undo.setVisibility(removedPlace == null ? View.GONE : View.VISIBLE);
      ArrayList<Place> places = Place.list(context(), key);
      if (places.isEmpty()) {
        list.addView(
            spaced(
                context(),
                key.equals("favorites") ? "还没有收藏地点\n在地点详情中点击收藏即可保存" : "还没有搜索历史\n先去搜索一个目的地吧",
                15,
                Ui.MUTED,
                30,
                30));
        list.addView(Ui.button(context(), "去搜索地点",
            () -> activity(this).fromRail(1, () -> activity(this).home.search(""))));
        return;
      }
      for (Place p : places) {
        LinearLayout row = Ui.row(context());
        Ui.pad(row, 8, 18, 8, 18);
        LinearLayout detail = Ui.column(context());
        TextView name = Ui.bold(context(), p.name, 16, Ui.TEAL);
        name.setMaxLines(2);
        detail.addView(name);
        TextView address = spaced(context(), p.address, 12, Ui.MUTED, 7, 0);
        address.setMaxLines(2);
        detail.addView(address);
        row.addView(detail, new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(Ui.icon(context(), "\ue5cc", 20, Ui.MUTED, null), Ui.lp(context(), 28, 48));
        LinearLayout content = Ui.column(context());
        content.setContentDescription(p.name + "，" + p.address + "，选择地点");
        content.addView(row);
        content.addView(Ui.line(context()));
        SwipeDeleteRow item = new SwipeDeleteRow(context(), content, p.name, swipeRows,
            () -> {
              if (deleting || closing) return;
              setResult(Activity.RESULT_OK, p.bundle());
              closePanel();
            }, () -> removePlace(p));
        item.setTag(p.id());
        list.addView(item);
      }
      list.addView(spaced(context(), "左滑显示删除按钮 · 删除后可在此页面撤销", 11, Ui.MUTED, 20, 0));
    }

    void removePlace(Place place) {
      if (deleting || closing) return;
      SwipeDeleteRow item = null;
      for (int i = 0; i < list.getChildCount(); i++) {
        View child = list.getChildAt(i);
        if (child instanceof SwipeDeleteRow && place.id().equals(child.getTag())) {
          item = (SwipeDeleteRow) child;
          break;
        }
      }
      if (item == null) return;
      ArrayList<Place> places = Place.list(context(), key);
      removedIndex = -1;
      for (int i = 0; i < places.size(); i++)
        if (places.get(i).id().equals(place.id())) { removedIndex = i; break; }
      if (removedIndex < 0) return;
      places.remove(removedIndex);
      removedPlace = place;
      // Commit on the explicit click so leaving during the animation cannot lose the deletion.
      Place.write(context(), key, places);
      deleting = true;
      Ui.enabled(undo, false);
      SwipeDeleteRow removedRow = item;
      removedRow.removeWithAnimation(() -> {
        list.removeView(removedRow);
        deleting = false;
        Ui.enabled(undo, true);
        if (Place.list(context(), key).isEmpty()) {
          render();
          for (int i = 0; i < list.getChildCount(); i++)
            ListMotion.appear(list.getChildAt(i), i);
        } else undo.setVisibility(View.VISIBLE);
        undo.announceForAccessibility("已删除" + place.name + "，可以撤销");
      });
    }

    @Override
    protected void onPageDestroyed() {
      swipeRows.close();
      ListMotion.cancelAppear(list);
      for (int i = 0; i < list.getChildCount(); i++)
        if (list.getChildAt(i) instanceof SwipeDeleteRow)
          ((SwipeDeleteRow) list.getChildAt(i)).cancelMotion();
      if (!activity(this).destroying && activity(this).home != null)
        activity(this).home.updateChrome();
    }
  }

  public static class RoutePanel extends PanelPage {
    boolean alive, busy;
    int generation, preference, selectedIndex;
    TextView status, start, viaLabel, preferenceLabel;
    LinearLayout choices;
    final Handler handler = new Handler(Looper.getMainLooper());
    final ArrayList<LinearLayout> routeCards = new ArrayList<>();
    android.widget.ProgressBar loading;
    Runnable timeout;
    String lastRequest = "";
    final ArrayList<Place> vias = new ArrayList<>();
    final String[] prefs = {"智能推荐", "躲避拥堵", "不走高速", "少收费"};

    @Override
    protected View createView(LayoutInflater inflater, ViewGroup container) {
      alive = true;
      Context c = context();
      // Old drafts may contain walking mode. All planning in the car UI is now driving.
      Place.prefs(c).edit().remove("route_mode").apply();
      preference = Math.max(0, Math.min(3, Place.prefs(c).getInt("route_preference", 0)));
      vias.addAll(Place.list(c, "draft_vias"));
      HomePage h = activity(this).home;
      h.updateChrome();
      LinearLayout card = panel(this, "路线规划");
      TextView dest = Ui.bold(c, h.selected.name, 18, Ui.TEAL);
      dest.setMaxLines(2);
      card.addView(dest);
      gap(card, 8);
      card.addView(Ui.text(c, "起点  上海市中心 · 演示", 12, Ui.MUTED));
      gap(card, 8);
      viaLabel = Ui.text(c, "＋ 添加途经点", 12, Ui.TEAL);
      Ui.pad(viaLabel, 0, 8, 0, 8);
      Ui.click(viaLabel, this::editVias);
      card.addView(viaLabel, Ui.lp(c, -1, 48));
      LinearLayout preferenceRow = Ui.row(c);
      Ui.pad(preferenceRow, 12, 0, 10, 0);
      Ui.round(preferenceRow, Ui.SURFACE, 18);
      preferenceRow.addView(Ui.icon(c, "\ue429", 21, Ui.TEAL, null), Ui.lp(c, 30, 48));
      preferenceLabel = Ui.bold(c, "路线偏好 · " + prefs[preference], 13, Ui.TEAL);
      preferenceRow.addView(preferenceLabel, new LinearLayout.LayoutParams(0, -1, 1));
      preferenceRow.addView(Ui.icon(c, "\ue5cc", 21, Ui.MUTED, null), Ui.lp(c, 24, 48));
      Ui.click(preferenceRow, this::choosePreference);
      card.addView(preferenceRow, Ui.lp(c, -1, 48));
      gap(card, 8);
      status = Ui.text(c, "正在规划路线…", 12, Ui.MUTED);
      status.setMaxLines(3);
      status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
      Ui.pad(status, 0, 6, 0, 10);
      card.addView(status);
      loading = new android.widget.ProgressBar(c, null, android.R.attr.progressBarStyleHorizontal);
      loading.setIndeterminate(true);
      loading.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(Ui.GREEN));
      card.addView(loading, Ui.lp(c, -1, 3));
      ScrollView scroll = new ScrollView(c);
      choices = Ui.column(c);
      scroll.addView(choices);
      card.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
      gap(card, 10);
      start = Ui.button(c, "规划中…", this::simulate);
      start.setEnabled(false);
      card.addView(start);
      TextView overview = Ui.text(c, "全览路线", 13, Ui.TEAL);
      overview.setGravity(Gravity.CENTER);
      Ui.click(
          overview,
          () -> {
            Trip t = activity(this).activeTrip;
            if (t != null) h.fit(t);
          });
      card.addView(overview, Ui.lp(c, -1, 35));
      calculate();
      return panelRoot(this, card);
    }

    void choosePreference() {
      new AppDialog(context(), "路线偏好", "\ue429")
          .message("按你的出行习惯规划驾车路线")
          .choices(prefs,
              new String[] {"综合考虑用时、距离与路况", "优先绕开当前拥堵路段", "优先选择普通道路", "优先减少过路费用"},
              new String[] {"\ue52e", "\ue565", "\ue531", "\ue850"},
              preference, index -> {
                if (preference == index) return;
                preference = index;
                preferenceLabel.setText("路线偏好 · " + prefs[preference]);
                calculate();
              })
          .secondary("取消", null)
          .show();
    }

    void editVias() {
      if (vias.isEmpty()) {
        addVia();
        return;
      }
      String[] items = new String[vias.size() + 1];
      items[0] = "＋ 添加途经点";
      String[] descriptions = new String[items.length], glyphs = new String[items.length];
      descriptions[0] = vias.size() < 3 ? "按添加顺序途经，最多 3 个地点" : "已达上限，请先移除一个地点";
      glyphs[0] = "\ue145";
      for (int i = 0; i < vias.size(); i++) {
        items[i + 1] = "移除 · " + vias.get(i).name;
        descriptions[i + 1] = "途经点 " + (i + 1) + " · " + vias.get(i).address;
        glyphs[i + 1] = "\ue15b";
      }
      new AppDialog(context(), "管理途经点", "\ue55f")
          .choices(items, descriptions, glyphs, -1,
              w -> {
                if (w == 0) addVia();
                else {
                  vias.remove(w - 1);
                  calculate();
                }
              })
          .secondary("完成", null)
          .show();
    }

    void addVia() {
      if (vias.size() >= 3) {
        message(context(), "最多添加3个途经点");
        return;
      }
      PageBundle b = overlay(this);
      b.putString("purpose", "via");
      startPageForResult(SearchPage.class, b, 102);
    }

    @Override
    protected void onResult(int request, int result, PageBundle b) {
      if (request == 102 && result == Activity.RESULT_OK && b != null) {
        Place place = Place.from(b);
        Place destination = activity(this).home.selected;
        boolean duplicate = com.amap.api.maps.AMapUtils.calculateLineDistance(place.point, destination.point) < 30
            || com.amap.api.maps.AMapUtils.calculateLineDistance(place.point, CENTER) < 30;
        for (Place existing : vias)
          duplicate |= com.amap.api.maps.AMapUtils.calculateLineDistance(place.point, existing.point) < 30;
        if (duplicate) {
          status.setText("此地点与起终点或已有途经点太接近，请选择其他地点。");
          if (activity(this).activeTrip != null)
            activity(this).home.fit(activity(this).activeTrip);
          message(context(), "未添加重复地点，已有路线已保留");
          return;
        }
        vias.add(place);
        calculate();
      }
      activity(this).home.updateChrome();
    }

    void calculate() {
      if (!alive) return;
      String request = "drive:" + preference;
      for (Place via : vias) request += ":" + via.id();
      if (busy && request.equals(lastRequest)) return;
      lastRequest = request;
      if (timeout != null) handler.removeCallbacks(timeout);
      busy = true;
      int token = ++generation;
      MainActivity a = activity(this);
      Place.prefs(context()).edit().putInt("route_preference", preference).apply();
      Place.write(context(), "draft_vias", vias);
      a.routes.clear();
      a.activeTrip = null;
      if (a.home.routeLine != null) {
        a.home.routeLine.remove();
        a.home.routeLine = null;
      }
      choices.removeAllViews();
      routeCards.clear();
      start.setEnabled(false);
      start.setAlpha(.45f);
      start.setText("规划中…");
      status.setText("正在规划驾车路线…");
      loading.setVisibility(View.VISIBLE);
      viaLabel.setText(vias.isEmpty() ? "＋ 添加途经点" : "途经 " + vias.size() + " 个地点 · 点击管理");
      if (!online(context())) { fail(-1); return; }
      timeout = () -> {
        if (!alive || token != generation) return;
        generation++;
        fail(-2);
      };
      handler.postDelayed(timeout, 15000);
      try {
        a.navi().calculate(a.home.selected, vias, preference, (trips, error) -> {
          if (!alive || token != generation) return;
          if (error != 0) { fail(error); return; }
          a.routes.clear();
          a.routes.addAll(trips);
          ready();
        });
      } catch (com.amap.api.maps.AMapException error) {
        fail(-3);
      }
    }

    void fail(int code) {
      busy = false;
      if (timeout != null) handler.removeCallbacks(timeout);
      loading.setVisibility(View.GONE);
      status.setText(code == -1 ? "网络未连接，目的地和途经点已保留。连接后可重新规划。"
          : code == -2 ? "规划等待较久，目的地和偏好已保留，请重试。" : code == -3 ? "导航服务初始化失败，请重试。" : sdkError(code));
      start.setText("重新规划");
      start.setEnabled(true);
      start.setAlpha(1);
    }

    void ready() {
      busy = false;
      handler.removeCallbacks(timeout);
      loading.setVisibility(View.GONE);
      MainActivity a = activity(this);
      for (java.util.Iterator<Trip> it = a.routes.iterator(); it.hasNext(); ) {
        Trip trip = it.next();
        if (trip.points.size() < 2 || trip.legs.isEmpty()) it.remove();
      }
      if (a.routes.isEmpty()) {
        status.setText("没有可用路线，点击重试或更换目的地");
        start.setText("重新规划");
        start.setEnabled(true);
        start.setAlpha(1);
        return;
      }
      renderChoices();
      selectedIndex = Math.max(0, Math.min(a.routes.size() - 1,
          Place.prefs(context()).getInt("route_index", 0)));
      selectRoute(selectedIndex);
      status.setText(
          "高德实时算路 · " + a.routes.size() + " 个方案 · " + prefs[preference]);
      start.setText("开始模拟导航");
      start.setEnabled(true);
      start.setAlpha(1);
    }

    void renderChoices() {
      MainActivity a = activity(this);
      choices.removeAllViews();
      routeCards.clear();
      for (int i = 0; i < a.routes.size(); i++) {
        int ix = i;
        Trip t = a.routes.get(i);
        LinearLayout box = Ui.column(context());
        Ui.pad(box, 14, 12, 14, 12);
        box.addView(Ui.text(context(), (i + 1) + "  " + t.label, 12, Ui.MUTED));
        box.addView(spaced(context(), t.time() + "   " + t.distance(), 20, Ui.TEAL, 8, 8));
        box.addView(
            Ui.text(
                context(),
                "约¥" + Math.round(t.tolls) + "过路费  ·  " + t.lights + "个红绿灯",
                11,
                Ui.MUTED));
        if (i > 0) {
          long delta = Math.max(1, Math.round(t.seconds / 60f))
              - Math.max(1, Math.round(a.routes.get(0).seconds / 60f));
          int lights = t.lights - a.routes.get(0).lights;
          String comparison = delta == 0 ? "与方案1用时相近" : "比方案1" + (delta > 0 ? "多" : "少") + Math.abs(delta) + "分钟";
          if (lights != 0) comparison += " · " + (lights > 0 ? "多" : "少") + Math.abs(lights) + "个红绿灯";
          box.addView(spaced(context(), comparison, 11, Ui.TEAL, 7, 0));
        }
        Ui.click(box, () -> selectRoute(ix));
        routeCards.add(box);
        choices.addView(box, Ui.lp(context(), -1, -2));
        gap(choices, 8);
      }
    }

    void selectRoute(int index) {
      if (busy || index < 0 || index >= activity(this).routes.size()) return;
      selectedIndex = index;
      MainActivity a = activity(this);
      a.activeTrip = a.routes.get(index);
      a.home.drawRoute(a.activeTrip);
      Place.prefs(context()).edit().putInt("route_index", index).apply();
      for (int i = 0; i < routeCards.size(); i++) {
        boolean selected = i == index;
        LinearLayout box = routeCards.get(i);
        box.setSelected(selected);
        Ui.outline(box, selected ? Ui.SOFT : Ui.CARD, selected ? Ui.GREEN : Ui.LINE, 18);
        Trip trip = a.routes.get(i);
        box.setContentDescription("方案" + (i + 1) + "，" + trip.time() + "，" + trip.distance()
            + (selected ? "，已选择" : "，点按选择"));
      }
    }

    void simulate() {
      if (busy) return;
      if (activity(this).activeTrip == null) {
        calculate();
        return;
      }
      Ui.enabled(start, false);
      startPage(NavigationPage.class, overlay(this, PanelMotion.MODE));
    }

    void navigationClosed() {
      if (alive && start != null && !busy) Ui.enabled(start, true);
    }

    @Override
    public void onResume() {
      super.onResume();
      navigationClosed();
      if (activity(this).home != null) activity(this).home.updateChrome();
    }

    @Override
    protected void onPageDestroyed() {
      alive = false;
      generation++;
      handler.removeCallbacksAndMessages(null);
      if (!activity(this).destroying && activity(this).home != null)
        activity(this).home.updateChrome();
    }
  }

  public static class NavigationPage extends PanelPage {
    final Handler timer = new Handler(Looper.getMainLooper());
    Trip trip;
    HomePage home;
    GuidanceHud hud;
    OverviewMap miniMap;
    boolean cameraReady;
    boolean alive, running = true, overview, muted, speechReady, previewing, previewWasRunning;
    int index, legIndex = -1, lastSpoken = -1, previewMode = -1;
    int anchorX = -1, anchorY = -1;
    double traveled, total;
    double[] cumulative;
    long lastTick;
    float travelBearing, followZoom = 17.8f;
    static final float FOLLOW_TILT = 58f;
    GuidanceAssistance lastAssistance;
    android.graphics.Bitmap previewJunction;
    com.amap.api.maps.model.CameraPosition previousCamera;
    android.speech.tts.TextToSpeech speech;
    RouteMotion motion;
    boolean sdkStarted, clockActive, arrived, headingReady;
    long lastFrameNs, lastHudAt, lastMiniAt, lastLocationAt, sceneActiveMs;
    float sceneBearing;
    int sceneFrames, sdkLocations, laneShows, laneHides;
    SdkProgress sdkProgress;
    GuidanceAssistance sdkAssistance = GuidanceAssistance.NONE;
    com.amap.api.navi.AMapNavi core;
    final android.view.Choreographer frames = android.view.Choreographer.getInstance();
    final android.view.Choreographer.FrameCallback frame = new android.view.Choreographer.FrameCallback() {
      public void doFrame(long ns) {
        if (!alive || !clockActive || !running || previewing || motion == null) return;
        if (lastFrameNs == 0 || ns - lastFrameNs >= 32_000_000L) {
          long now = android.os.SystemClock.uptimeMillis();
          float elapsed = lastFrameNs == 0 ? .033f : Math.min(.15f, (ns - lastFrameNs) / 1_000_000_000f);
          if (lastFrameNs != 0) sceneActiveMs += (ns - lastFrameNs) / 1_000_000;
          lastFrameNs = ns;
          if (trip.naviRouteId < 0) {
            traveled = Math.min(total, traveled + Math.max(total / 90.0, 12) * elapsed);
            motion.seek(traveled);
            if (traveled >= total) { arrived = true; running = false; }
          } else traveled = motion.distance(now);
          renderScene(now, elapsed);
          sceneFrames++;
          if (trip.naviRouteId < 0 && now - lastHudAt >= 250) { lastHudAt = now; renderHud(); }
        }
        if (running) frames.postFrameCallback(this);
      }
    };

    static final class SdkProgress {
      final int remaining, seconds, stepMeters, step, icon;
      final String nextRoad, currentRoad;
      SdkProgress(com.amap.api.navi.model.NaviInfo info) {
        remaining = Math.max(0, info.getPathRetainDistance());
        seconds = Math.max(0, info.getPathRetainTime());
        stepMeters = Math.max(0, info.getCurStepRetainDistance());
        step = info.getCurStep(); icon = info.getIconType();
        nextRoad = info.getNextRoadName(); currentRoad = info.getCurrentRoadName();
      }
    }

    void event(Runnable action) { timer.post(() -> { if (alive) action.run(); }); }
    final com.amap.api.navi.SimpleNaviListener sdkListener = new com.amap.api.navi.SimpleNaviListener() {
      @Override public void onLocationChange(com.amap.api.navi.model.AMapNaviLocation location) {
        if (location == null || location.getCoord() == null) return;
        LatLng point = new LatLng(location.getCoord().getLatitude(), location.getCoord().getLongitude());
        event(() -> {
          if (!clockActive || previewing || !running || motion == null) return;
          lastLocationAt = android.os.SystemClock.uptimeMillis();
          motion.update(motion.project(point), lastLocationAt);
          sdkLocations++;
        });
      }
      @Override public void onNaviInfoUpdate(com.amap.api.navi.model.NaviInfo info) {
        if (info == null) return;
        SdkProgress value = new SdkProgress(info);
        event(() -> {
          if (!clockActive || previewing || !running) return;
          sdkProgress = value;
          long now = android.os.SystemClock.uptimeMillis();
          if (motion != null && now - lastLocationAt > 1500 && trip.meters > 0)
            motion.update(total * Math.max(0, 1 - value.remaining / (double) trip.meters), now);
          renderHud();
        });
      }
      @Override public void showLaneInfo(com.amap.api.navi.model.AMapLaneInfo info) {
        GuidanceAssistance value = GuidanceAssistance.fromSdk(info);
        event(() -> {
          sdkAssistance = value; laneShows++;
          android.util.Log.i("NaviLane", "show count=" + value.lanes.size());
          if (!previewing) hud.assistance(value);
        });
      }
      @Override public void hideLaneInfo() {
        event(() -> {
          sdkAssistance = GuidanceAssistance.NONE; laneHides++;
          android.util.Log.i("NaviLane", "hide");
          if (!previewing) hud.assistance(sdkAssistance);
        });
      }
      @Override public void onEndEmulatorNavi() { event(NavigationPage.this::arrive); }
      @Override public void onArriveDestination() { event(NavigationPage.this::arrive); }
      @Override public void onGetNavigationText(String text) { event(() -> say(text)); }
      @Override public void onGetNavigationText(int type, String text) { event(() -> say(text)); }
    };
    String lastSpeech = "";
    void say(String text) {
      if (text == null || text.equals(lastSpeech) || !running || previewing || muted || !speechReady || speech == null) return;
      lastSpeech = text;
      speech.speak(text, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "navigation");
    }
    void arrive() {
      if (arrived) return;
      arrived = true; running = false;
      pauseClock();
      traveled = total;
      if (motion != null) motion.seek(total);
      render();
    }

    @Override protected View createView(LayoutInflater inflater, ViewGroup container) {
      Context c = context();
      home = activity(this).home;
      trip = activity(this).activeTrip;
      alive = true;
      previousCamera = home.map.getCameraPosition();
      home.navigationChrome(true);
      hud = new GuidanceHud(c, this::closePanel, this::showMore, this::togglePause,
          this::followVehicle, () -> zoom(1), () -> zoom(-1), this::hideJunction);
      hud.onViewportChanged = () -> {
        if (!alive) return;
        applyViewport();
        if (overview) fitOverview(); else render();
      };
      home.map.setOnMapTouchListener(event -> {
        if (alive && event.getAction() == android.view.MotionEvent.ACTION_DOWN) {
          overview = true;
          updateFollow();
        }
      });
      if (home.destinationMarker != null) home.destinationMarker.hideInfoWindow();
      home.vehicle.hideInfoWindow();
      home.vehicle.setIcon(Ui.vehicle(c));
      home.vehicle.setZIndex(100);
      Ui.click(hud.overviewCard, this::toggleFollow);
      if (trip == null || trip.points.size() < 2 || trip.legs.isEmpty()) {
        hud.overviewCard.setVisibility(View.GONE);
        hud.instruction.setText("请先规划路线");
        Ui.enabled(hud.pause, false);
        return hud;
      }
      miniMap = new OverviewMap(c, trip);
      Ui.click(miniMap, this::toggleFollow);
      hud.overviewContent.addView(miniMap, new FrameLayout.LayoutParams(-1, -1));
      motion = new RouteMotion(trip.points);
      cumulative = motion.cumulative;
      total = motion.total;
      if (trip.naviRouteId >= 0) {
        try {
          core = activity(this).navi().core;
          core.addAMapNaviListener(sdkListener);
          core.selectRouteId(trip.naviRouteId);
          core.setEmulatorNaviSpeed(60);
        } catch (com.amap.api.maps.AMapException failure) {
          running = false;
          hud.instruction.setText("导航引擎暂不可用");
          message(c, "请返回路线规划后重试");
        }
      }
      speech = new android.speech.tts.TextToSpeech(c.getApplicationContext(), status -> {
        if (!alive) return;
        speechReady = status == android.speech.tts.TextToSpeech.SUCCESS
            && speech != null && speech.setLanguage(Locale.SIMPLIFIED_CHINESE) >= 0;
      });
      render();
      return hud;
    }

    void applyViewport() {
      if (hud.getWidth() == 0) return;
      int x = overview ? hud.getWidth() / 2 : hud.anchorX();
      int y = overview ? hud.getHeight() / 2 : hud.anchorY();
      if (x != anchorX || y != anchorY) {
        home.map.setPointToCenter(x, y);
        anchorX = x;
        anchorY = y;
      }
      home.map.getUiSettings().setLogoLeftMargin(hud.logoLeft());
      home.map.getUiSettings().setLogoBottomMargin(hud.logoBottom());
    }

    void render() {
      if (!alive || motion == null) return;
      renderScene(android.os.SystemClock.uptimeMillis(), .033f);
      renderHud();
    }

    void renderScene(long now, float elapsed) {
      if (!alive || motion == null) return;
      RouteMotion.Pose pose = motion.pose(traveled);
      index = pose.index;
      travelBearing = pose.bearing;
      if (!headingReady) { sceneBearing = travelBearing; headingReady = true; }
      else sceneBearing = RouteMotion.angle(sceneBearing, travelBearing, 1f - (float) Math.exp(-elapsed / .12f));
      home.vehicle.setPosition(pose.point);
      home.vehicle.setRotateAngle(overview ? home.map.getCameraPosition().bearing - sceneBearing : 0);
      if (miniMap != null && now - lastMiniAt >= 100) {
        miniMap.position(pose.point, sceneBearing); lastMiniAt = now;
      }
      if (!overview && hud.getWidth() > 0) {
        applyViewport();
        // Marker and camera share one sample and one clock. No competing camera animator.
        home.map.moveCamera(CameraUpdateFactory.newCameraPosition(
            new com.amap.api.maps.model.CameraPosition(pose.point, followZoom, FOLLOW_TILT, sceneBearing)));
        cameraReady = true;
      }
    }

    void renderHud() {
      if (!alive || motion == null) return;
      double fraction = total <= 0 ? 0 : Math.max(0, Math.min(1, traveled / total));
      int currentLeg = sdkProgress == null ? 0 : Math.max(0, Math.min(trip.legs.size() - 1, sdkProgress.step));
      if (trip.naviRouteId < 0) for (int i = 0; i < trip.legs.size(); i++)
        if (trip.legs.get(i).pointIndex <= index) currentLeg = i;
      Trip.Leg leg = trip.legs.get(currentLeg);
      if (trip.naviRouteId < 0 && !previewing && (legIndex != currentLeg || lastAssistance != leg.assistance)) {
        hud.assistance(leg.assistance); lastAssistance = leg.assistance;
      }
      legIndex = currentLeg;
      if (!previewing) {
        int end = currentLeg + 1 < trip.legs.size() ? trip.legs.get(currentLeg + 1).pointIndex : cumulative.length - 1;
        long meters = sdkProgress == null ? Math.max(0, Math.round(cumulative[Math.min(end, cumulative.length - 1)] - traveled))
            : sdkProgress.stepMeters;
        String action = sdkProgress == null ? Trip.maneuver(leg.action) : NaviManeuver.action(sdkProgress.icon);
        String distance = meters >= 1000 ? String.format(Locale.CHINA, "%.1f 公里", meters / 1000f) : meters + " 米";
        String nextRoad = sdkProgress == null ? leg.road : sdkProgress.nextRoad;
        hud.maneuver(distance, action, nextRoad != null && !nextRoad.isEmpty() ? "进入" + nextRoad
            : leg.road != null && !leg.road.isEmpty() ? "沿" + leg.road + "行驶" : "沿路线行驶", Trip.arrow(action));
        if (trip.naviRouteId >= 0 && lastAssistance != sdkAssistance) {
          hud.assistance(sdkAssistance); lastAssistance = sdkAssistance;
        }
      }
      long seconds = sdkProgress == null ? Math.max(0, Math.round(trip.seconds * (1 - fraction))) : sdkProgress.seconds;
      float meters = sdkProgress == null ? (float) (trip.meters * (1 - fraction)) : sdkProgress.remaining;
      hud.remaining.setText(String.format(Locale.CHINA, "%d 分钟  ·  %.1f 公里",
          Math.max(0, Math.round(seconds / 60f)), meters / 1000));
      hud.eta.setText("预计 " + new java.text.SimpleDateFormat("HH:mm", Locale.CHINA)
          .format(new java.util.Date(System.currentTimeMillis() + seconds * 1000)) + " 到达");
      updatePlayback();
      if (arrived && !previewing) {
        hud.turn.setText("\ue55f"); hud.instruction.setText("已到达目的地");
        hud.road.setText(home.selected == null ? "本次演示已完成" : home.selected.name);
        hud.remaining.setText("0 分钟  ·  0.0 公里");
        hud.assistance(GuidanceAssistance.NONE);
      }
    }

    void updatePlayback() {
      boolean arrived = this.arrived;
      hud.simulation.setText(previewing ? "布局预览 · 已暂停" : arrived ? "模拟导航 · 已到达"
          : running ? "模拟导航" : "模拟导航 · 已暂停");
      hud.pause.setText(previewing ? "退出预览" : arrived ? "已到达" : running ? "暂停演示" : "继续演示");
      Ui.enabled(hud.pause, previewing || (cumulative != null && !arrived));
    }

    void togglePause() {
      if (previewing) { exitPreview(); return; }
      if (cumulative == null || arrived) return;
      running = !running;
      if (running) resumeClock();
      else {
        pauseClock();
        if (speech != null) speech.stop();
      }
      updatePlayback();
    }

    void updateFollow() {
      hud.follow.setContentDescription("跟随车辆");
      hud.follow.setSelected(!overview);
    }

    void followVehicle() {
      overview = false;
      home.map.stopAnimation();
      applyViewport();
      render();
      if (!clockActive && motion != null) {
        RouteMotion.Pose pose = motion.pose(traveled);
        home.map.animateCamera(CameraUpdateFactory.newCameraPosition(
            new com.amap.api.maps.model.CameraPosition(pose.point, followZoom, FOLLOW_TILT, sceneBearing)), 180, null);
      }
      updateFollow();
    }

    void toggleFollow() {
      overview = !overview;
      applyViewport();
      if (overview) fitOverview();
      else followVehicle();
      updateFollow();
    }

    void zoom(int delta) {
      if (overview) home.map.animateCamera(CameraUpdateFactory.zoomBy(delta));
      else {
        followZoom = Math.max(14, Math.min(19, followZoom + delta));
        render();
      }
    }

    void fitOverview() {
      if (trip == null || trip.points.size() < 2) return;
      LatLngBounds.Builder bounds = new LatLngBounds.Builder();
      for (LatLng point : trip.points) bounds.include(point);
      home.map.animateCamera(CameraUpdateFactory.newLatLngBoundsRect(bounds.build(), Ui.dp(context(), 92),
          Ui.dp(context(), 84), Ui.dp(context(), 300), Ui.dp(context(), 128)),
          new com.amap.api.maps.AMap.CancelableCallback() {
            // An outstanding overview animation must not overwrite a paused follow pose.
            @Override public void onFinish() { restoreFollow(); }
            @Override public void onCancel() { restoreFollow(); }
            private void restoreFollow() { event(() -> { if (!overview) render(); }); }
          });
    }

    void hideJunction() {
      hud.junction.setVisibility(View.GONE);
      if (previewing) previewMode = hud.lanes.getVisibility() == View.VISIBLE ? 1 : 3;
    }

    void pauseClock() {
      clockActive = false;
      frames.removeFrameCallback(frame);
      if (motion != null) motion.freeze(android.os.SystemClock.uptimeMillis());
      if (core != null && sdkStarted) core.pauseNavi();
      if (home != null && home.map != null) home.map.stopAnimation();
    }

    void resumeClock() {
      frames.removeFrameCallback(frame);
      if (!alive || !running || previewing || motion == null || arrived) return;
      if (core != null) {
        if (!sdkStarted) {
          sdkStarted = core.startNavi(com.amap.api.navi.enums.NaviType.EMULATOR);
          if (!sdkStarted) {
            running = false; hud.road.setText("导航引擎启动失败，请返回后重新规划"); updatePlayback(); return;
          }
          android.util.Log.i("NaviDemo", "SDK emulator started");
        } else core.resumeNavi();
      }
      clockActive = true; lastFrameNs = 0;
      frames.postFrameCallback(frame);
    }

    void showMore() {
      pauseClock();
      String voice = !speechReady ? "播报：系统中文语音不可用" : muted ? "开启语音播报" : "静音播报";
      new AppDialog(context(), "导航更多", "\ue5d4")
          .choices(new String[] {overview ? "跟随车辆" : "全览路线", voice, "查看路线步骤", "引导布局预览", "结束模拟导航"},
              null, new String[] {"\ue55c", "\ue050", "\ue55d", "\ue8f1", "\ue5cd"}, -1,
              which -> {
                if (!alive) return;
                if (which == 0) toggleFollow();
                else if (which == 1) {
                  if (!speechReady) { message(context(), "系统中文语音不可用"); return; }
                  muted = !muted;
                  if (muted && speech != null) speech.stop();
                  message(context(), muted ? "语音播报已静音" : "语音播报已开启");
                } else if (which == 2) showSteps();
                else if (which == 3) showPreviewChooser();
                else closePanel();
              }).onClosed(this::resumeClock).show();
    }

    void showPreviewChooser() {
      pauseClock();
      new AppDialog(context(), "引导布局预览", "\ue8f1")
          .message("预览使用示例画面，进入后暂停行程。退出预览可继续演示。")
          .choices(new String[] {"当前行程", "8 车道与路口放大图", "仅 8 车道", "仅路口放大图", "无辅助信息"},
              null, null, previewing ? previewMode + 1 : 0,
              which -> { if (which == 0) { if (previewing) exitPreview(); } else preview(which - 1); })
          .secondary("关闭", null).onClosed(this::resumeClock).show();
    }

    void preview(int mode) {
      pauseClock();
      if (speech != null) speech.stop();
      if (!previewing) previewWasRunning = running;
      previewing = true;
      previewMode = mode;
      if (previewJunction == null) {
        try (java.io.InputStream input = context().getAssets().open("guidance/junction-preview.png")) {
          previewJunction = android.graphics.BitmapFactory.decodeStream(input);
        } catch (java.io.IOException error) {
          message(context(), "放大图示例暂时无法加载");
        }
      }
      hud.assistance(new GuidanceAssistance(mode <= 1 ? GuidanceAssistance.previewLanes(8) : null,
          mode == 0 || mode == 2 ? previewJunction : null));
      hud.maneuver("300 米", "左转", "进入人民大道", "\ueba6");
      updatePlayback();
    }

    void exitPreview() {
      previewing = false;
      previewMode = -1;
      lastAssistance = null;
      running = previewWasRunning && cumulative != null && !arrived;
      if (trip.naviRouteId >= 0) hud.assistance(sdkAssistance);
      render();
      resumeClock();
    }

    void showSteps() {
      if (trip == null) return;
      pauseClock();
      String[] instructions = new String[trip.legs.size()];
      for (int i = 0; i < instructions.length; i++) instructions[i] = (i + 1) + ". " + trip.legs.get(i).instruction;
      new AppDialog(context(), "路线步骤", "\ue55d")
          .message(trip.time() + " · " + trip.distance() + " · 点击步骤预览位置")
          .choices(instructions, null, null, legIndex, which -> {
            if (previewing) {
              previewing = false;
              previewMode = -1;
              lastAssistance = null;
              running = previewWasRunning;
            }
            int selected = Math.min(trip.legs.get(which).pointIndex, cumulative.length - 1);
            if (trip.naviRouteId >= 0) {
              overview = true; applyViewport(); updateFollow();
              home.map.moveCamera(CameraUpdateFactory.newLatLngZoom(trip.points.get(selected), 17f));
            } else {
              index = selected; traveled = cumulative[index]; motion.seek(traveled); render();
            }
            resumeClock();
          }).secondary("关闭", null).onClosed(this::resumeClock).show();
    }

    @Override protected boolean onHandleBack() {
      if (previewing) { exitPreview(); return true; }
      return super.onHandleBack();
    }
    @Override public void onResume() {
      super.onResume();
      if (miniMap != null) miniMap.resume();
      resumeClock();
    }
    @Override public void onPause() {
      if (miniMap != null) miniMap.pause();
      if (home != null && home.map != null) home.map.stopAnimation();
      pauseClock();
      if (speech != null) speech.stop();
      super.onPause();
    }
    @Override protected void onPageDestroyed() {
      pauseClock();
      if (core != null) { core.removeAMapNaviListener(sdkListener); core.stopNavi(); }
      android.util.Log.i("NaviDemo", "scene frames=" + sceneFrames + " SDK positions=" + sdkLocations
          + " lane shows=" + laneShows + " hides=" + laneHides + " active_ms=" + sceneActiveMs);
      alive = false;
      if (miniMap != null) { miniMap.destroy(); miniMap = null; }
      timer.removeCallbacksAndMessages(null);
      if (speech != null) { speech.stop(); speech.shutdown(); }
      hud.junctionImage.setImageDrawable(null);
      previewJunction = null;
      if (!activity(this).destroying && home != null && home.map != null) {
        for (com.usernav.page.engine.IPageController page : navigator().getPageStack())
          if (page instanceof RoutePanel) ((RoutePanel) page).navigationClosed();
        home.map.setOnMapTouchListener(null);
        home.navigationChrome(false);
        home.map.setPointToCenter(home.root.getWidth() / 2, home.root.getHeight() / 2);
        home.map.getUiSettings().setLogoLeftMargin(Ui.dp(context(), 92 + activity(this).panelWidth() + 22));
        home.map.getUiSettings().setLogoBottomMargin(Ui.dp(context(), 12));
        home.vehicle.setPosition(CENTER);
        home.vehicle.setRotateAngle(0);
        home.vehicle.setIcon(Ui.marker(context(), "\ue569", false));
        home.map.moveCamera(CameraUpdateFactory.newCameraPosition(previousCamera));
        if (trip != null) home.fit(trip);
        home.updateChrome();
      }
    }
  }

  public static class SettingsPage extends PanelPage {
    @Override
    protected View createView(LayoutInflater inflater, ViewGroup container) {
      Context c = context();
      HomePage h = activity(this).home;
      h.updateChrome();
      LinearLayout card = panel(this, "地图与设置");
      ScrollView scroll = new ScrollView(c);
      LinearLayout body = Ui.column(c);
      scroll.addView(body);
      card.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
      body.addView(spaced(c, "地图显示", 13, Ui.MUTED, 16, 8));
      body.addView(spaced(c, "界面与地图主题", 13, Ui.MUTED, 0, 10));
      for (MapTheme option : MapTheme.values()) addTheme(body, option);
      body.addView(Ui.line(c));
      android.widget.Switch trafficSwitch = new android.widget.Switch(c);
      trafficSwitch.setText("实时路况");
      trafficSwitch.setTextColor(Ui.TEAL);
      trafficSwitch.setChecked(h.traffic);
      trafficSwitch.setThumbTintList(new android.content.res.ColorStateList(
          new int[][] {new int[] {android.R.attr.state_checked}, new int[] {}},
          new int[] {Ui.GREEN, Ui.MUTED}));
      trafficSwitch.setTrackTintList(android.content.res.ColorStateList.valueOf(Ui.LINE));
      trafficSwitch.setOnCheckedChangeListener(
          (button, checked) -> {
            h.traffic = checked;
            h.map.setTrafficEnabled(checked);
            h.trafficButton.setText(checked ? "路况 开" : "路况");
          });
      body.addView(trafficSwitch, Ui.lp(c, -1, 54));
      actionRow(c, body, "\ue3b5", "2D / 3D 视角", h::toggleView);
      body.addView(Ui.line(c));
      body.addView(spaced(c, "常用地址", 13, Ui.MUTED, 18, 6));
      actionRow(c, body, "\ue88a", "设置家的地址", () -> shortcut("home"));
      actionRow(c, body, "\ue0af", "设置公司地址", () -> shortcut("work"));
      body.addView(Ui.line(c));
      body.addView(spaced(c, "键盘操作", 13, Ui.MUTED, 18, 6));
      body.addView(spaced(c, "Ctrl + K 或 /：打开搜索\n↑↓：预览搜索地点\nEnter：确认地点或激活按钮\nTab：切换焦点 · 空格：激活按钮\nEsc：返回上一层", 12, Ui.MUTED, 0, 16));
      body.addView(Ui.line(c));
      body.addView(spaced(c, "关于薄荷导航", 13, Ui.MUTED, 18, 8));
      body.addView(
          spaced(
              c,
              "薄荷导航  "
                  + BuildConfig.VERSION_NAME
                  + "\n高德地图 SDK "
                  + MapsInitializer.getVersion()
                  + "\n\n"
                  + "地图、POI、驾车路线来自高德服务。导航演示按路线模拟移动，不读取真实 GPS。\n\n"
                  + "组队、车机空调、离线地图下载和真实 GPS 导航尚未接入。",
              12,
              Ui.MUTED,
              0,
              18));
      actionRow(
          c,
          body,
          "\ue88e",
          "高德隐私政策",
          () ->
              c.startActivity(
                  new Intent(
                      Intent.ACTION_VIEW, Uri.parse("https://lbs.amap.com/pages/privacy/"))));
      return panelRoot(this, card);
    }

    void addTheme(LinearLayout body, MapTheme option) {
      Context c = context();
      boolean selected = activity(this).theme == option;
      LinearLayout row = Ui.row(c);
      Ui.pad(row, 12, 9, 10, 9);
      Ui.outline(row, selected ? Ui.SOFT : Ui.SURFACE, selected ? Ui.GREEN : Ui.LINE, 16);
      LinearLayout swatch = Ui.column(c);
      Ui.round(swatch, option.chrome, 10);
      View accent = new View(c);
      Ui.round(accent, option.accent, 6);
      swatch.addView(accent, Ui.lp(c, 24, 24));
      Ui.pad(swatch, 6, 6, 6, 6);
      row.addView(swatch, Ui.lp(c, 36, 36));
      LinearLayout copy = Ui.column(c);
      Ui.pad(copy, 10, 0, 6, 0);
      copy.addView(Ui.bold(c, option.title, 15, Ui.TEAL));
      copy.addView(Ui.text(c, option.description, 11, Ui.MUTED));
      row.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
      row.addView(Ui.icon(c, selected ? "\ue86c" : "\ue836", 21, Ui.TEAL, null), Ui.lp(c, 24, 40));
      row.setSelected(selected);
      row.setContentDescription(option.title + "，" + option.description + (selected ? "，已选择" : ""));
      Ui.click(row, () -> activity(this).changeTheme(option));
      body.addView(row, Ui.lp(c, -1, -2));
      gap(body, 8);
    }

    void shortcut(String key) {
      PageBundle b = overlay(this);
      b.putString("purpose", key);
      startPageForResult(SearchPage.class, b, 103);
    }

    @Override
    protected void onResult(int request, int result, PageBundle b) {
      activity(this).home.updateChrome();
      if (result == Activity.RESULT_OK) message(context(), "常用地址已保存");
    }

    @Override
    protected void onPageDestroyed() {
      if (!activity(this).destroying && activity(this).home != null)
        activity(this).home.updateChrome();
    }
  }
}
