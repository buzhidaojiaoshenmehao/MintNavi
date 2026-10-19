package com.usernav.amapdemo;

import android.content.Context;
import android.content.SharedPreferences;
import com.amap.api.maps.model.LatLng;
import com.usernav.page.PageBundle;
import java.util.ArrayList;
import org.json.JSONArray;
import org.json.JSONObject;

/** Local favorites/history contain only places explicitly selected inside this demo. */
final class Place {
  final String name, address;
  final LatLng point;

  Place(String name, String address, LatLng point) {
    this.name = name;
    this.address = address == null ? "上海市" : address;
    this.point = point;
  }

  PageBundle bundle() {
    PageBundle b = new PageBundle();
    b.putString("name", name);
    b.putString("address", address);
    b.putDouble("lat", point.latitude);
    b.putDouble("lon", point.longitude);
    return b;
  }

  static Place from(PageBundle b) {
    return new Place(
        b.getString("name", "目的地"),
        b.getString("address", "上海市"),
        new LatLng(b.getDouble("lat"), b.getDouble("lon")));
  }

  String id() {
    return name + ":" + point.latitude + ":" + point.longitude;
  }

  JSONObject json() {
    JSONObject o = new JSONObject();
    try {
      o.put("name", name);
      o.put("address", address);
      o.put("lat", point.latitude);
      o.put("lon", point.longitude);
    } catch (Exception ignored) {
    }
    return o;
  }

  static SharedPreferences prefs(Context c) {
    return c.getSharedPreferences("navigation_places", Context.MODE_PRIVATE);
  }

  static ArrayList<Place> list(Context c, String key) {
    ArrayList<Place> out = new ArrayList<>();
    try {
      JSONArray a = new JSONArray(prefs(c).getString(key, "[]"));
      for (int i = 0; i < a.length(); i++) {
        JSONObject o = a.getJSONObject(i);
        out.add(
            new Place(
                o.getString("name"),
                o.optString("address"),
                new LatLng(o.getDouble("lat"), o.getDouble("lon"))));
      }
    } catch (Exception ignored) {
    }
    return out;
  }

  static void write(Context c, String key, ArrayList<Place> list) {
    JSONArray a = new JSONArray();
    for (Place p : list) a.put(p.json());
    prefs(c).edit().putString(key, a.toString()).apply();
  }

  static void add(Context c, String key, Place p) {
    ArrayList<Place> list = list(c, key);
    for (java.util.Iterator<Place> it = list.iterator(); it.hasNext(); )
      if (it.next().id().equals(p.id())) it.remove();
    list.add(0, p);
    if (list.size() > 30) list.remove(list.size() - 1);
    write(c, key, list);
  }

  static boolean contains(Context c, String key, Place p) {
    for (Place x : list(c, key)) if (x.id().equals(p.id())) return true;
    return false;
  }

  static boolean toggle(Context c, Place p) {
    ArrayList<Place> list = list(c, "favorites");
    boolean existed = false;
    for (java.util.Iterator<Place> it = list.iterator(); it.hasNext(); ) {
      if (it.next().id().equals(p.id())) { it.remove(); existed = true; }
    }
    if (!existed) list.add(0, p);
    write(c, "favorites", list);
    return !existed;
  }

  static Place shortcut(Context c, String key) {
    ArrayList<Place> list = list(c, key);
    return list.isEmpty() ? null : list.get(0);
  }

  static void shortcut(Context c, String key, Place p) {
    ArrayList<Place> list = new ArrayList<>();
    list.add(p);
    write(c, key, list);
  }
}
