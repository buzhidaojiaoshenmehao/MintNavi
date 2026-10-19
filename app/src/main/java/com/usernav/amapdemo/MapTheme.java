package com.usernav.amapdemo;

import android.content.Context;
import com.amap.api.maps.AMap;
import com.amap.api.maps.model.CustomMapStyleOptions;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;

/** A single persisted choice controls both native surfaces and the SDK basemap. */
enum MapTheme {
  MINT("mint", "薄荷清晨", "薄荷绿界面 · 灰白道路底图", 0xff00c985, 0xff064c55,
      0xff617f84, 0xfff4f6f6, 0xffffffff, 0xffe7faf1, 0xffdcebe7, 0xff064c55,
      AMap.MAP_TYPE_NORMAL, true),
  SKY("sky", "晴空蓝天", "晴空蓝界面 · 浅蓝城市底图", 0xff65b8ff, 0xff163c67,
      0xff61758c, 0xfff0f5fb, 0xffffffff, 0xffe1efff, 0xffd5e2f0, 0xff163c67,
      AMap.MAP_TYPE_NORMAL, true),
  SAND("sand", "暖砂日光", "暖砂金界面 · 暖砂道路底图", 0xffeebb6b, 0xff584124,
      0xff82715b, 0xfff8f4ed, 0xfffffcf6, 0xfffaecd5, 0xffe8ddcb, 0xff584124,
      AMap.MAP_TYPE_NORMAL, true),
  NIGHT("night", "月影夜航", "深色界面 · 深蓝夜航底图", 0xff65d5dc, 0xffe4f3f4,
      0xffa4bac3, 0xff101b27, 0xff1c2c3b, 0xff243f4b, 0xff365160, 0xff10232f,
      AMap.MAP_TYPE_NORMAL, true);

  final String id, title, description;
  final int accent, ink, muted, surface, card, soft, line, chrome, mapType;
  final boolean custom;

  MapTheme(String id, String title, String description, int accent, int ink, int muted,
      int surface, int card, int soft, int line, int chrome, int mapType, boolean custom) {
    this.id = id; this.title = title; this.description = description;
    this.accent = accent; this.ink = ink; this.muted = muted; this.surface = surface;
    this.card = card; this.soft = soft; this.line = line; this.chrome = chrome;
    this.mapType = mapType; this.custom = custom;
  }

  static MapTheme load(Context context) {
    String id = context.getSharedPreferences("appearance", Context.MODE_PRIVATE)
        .getString("theme", MINT.id);
    for (MapTheme theme : values()) if (theme.id.equals(id)) return theme;
    return MINT;
  }

  void save(Context context) {
    context.getSharedPreferences("appearance", Context.MODE_PRIVATE).edit()
        .putString("theme", id).apply();
  }

  boolean apply(AMap map, Context context) {
    map.setCustomMapStyle(new CustomMapStyleOptions().setEnable(false));
    map.setMapType(mapType);
    // The free style export retains bright SDK buildings. Keep night maps consistently dark.
    map.showBuildings(this != NIGHT);
    try (InputStream style = context.getAssets().open("map-style/" + id + "/style.data");
        InputStream extra = context.getAssets().open("map-style/" + id + "/style_extra.data")) {
      map.setCustomMapStyle(new CustomMapStyleOptions().setEnable(true)
          .setMapType(mapType).setStyleData(bytes(style)).setStyleExtraData(bytes(extra)));
      return true;
    } catch (java.io.IOException error) { return false; }
  }

  private static byte[] bytes(InputStream input) throws java.io.IOException {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    byte[] buffer = new byte[4096];
    int count;
    while ((count = input.read(buffer)) != -1) out.write(buffer, 0, count);
    return out.toByteArray();
  }
}
