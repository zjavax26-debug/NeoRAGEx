package com.neoragex.app.external;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/** Stores explicit, per-target-app and per-orientation touch calibration. */
public final class ExternalMacroProfileStore {
    public static final String PREFS_NAME = "neoragex_external_macro";
    public static final String KEY_PENDING = "calibration_pending";
    public static final String KEY_ENABLED = "overlay_enabled";
    public static final String KEY_PENDING_AD = "pending_ad_id";
    public static final String KEY_PENDING_CB = "pending_cb_id";
    public static final String KEY_LAST_PACKAGE = "last_target_package";

    public static final String[] CONTROLS = {
            "UP", "DOWN", "LEFT", "RIGHT", "A", "B", "C", "D", "START", "SELECT", "COIN"
    };

    private ExternalMacroProfileStore() {
    }

    public static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static String profileKey(String packageName, int orientation) {
        return "profile:" + packageName + ":" + orientation;
    }

    public static void requestCalibration(Context context, String adId, String cbId) {
        prefs(context).edit()
                .putString(KEY_PENDING_AD, adId == null ? "" : adId)
                .putString(KEY_PENDING_CB, cbId == null ? "" : cbId)
                .putBoolean(KEY_PENDING, true)
                .putBoolean(KEY_ENABLED, true)
                .apply();
    }

    public static boolean isCalibrationPending(Context context) {
        return prefs(context).getBoolean(KEY_PENDING, false);
    }

    public static void clearCalibrationRequest(Context context) {
        prefs(context).edit().putBoolean(KEY_PENDING, false)
                .remove(KEY_PENDING_AD).remove(KEY_PENDING_CB).apply();
    }

    public static boolean isEnabled(Context context) {
        return prefs(context).getBoolean(KEY_ENABLED, false);
    }

    public static void setEnabled(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply();
    }

    public static void setLastPackage(Context context, String packageName) {
        prefs(context).edit().putString(KEY_LAST_PACKAGE, packageName == null ? "" : packageName).apply();
    }

    public static String getLastPackage(Context context) {
        return prefs(context).getString(KEY_LAST_PACKAGE, "");
    }

    public static Profile load(Context context, String packageName, int orientation) {
        if (packageName == null || packageName.trim().isEmpty()) {
            return null;
        }
        String encoded = prefs(context).getString(profileKey(packageName, orientation), null);
        if (encoded == null) {
            return null;
        }
        try {
            JSONObject root = new JSONObject(encoded);
            JSONObject encodedPoints = root.getJSONObject("points");
            Map<String, Point> points = new HashMap<>();
            Iterator<String> keys = encodedPoints.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                JSONObject value = encodedPoints.getJSONObject(key);
                float x = (float) value.getDouble("x");
                float y = (float) value.getDouble("y");
                if (x >= 0f && x <= 1f && y >= 0f && y <= 1f) {
                    points.put(key, new Point(x, y));
                }
            }
            return new Profile(
                    packageName, orientation,
                    root.optInt("screenWidth", 0), root.optInt("screenHeight", 0),
                    root.optString("macroAdId", ""), root.optString("macroCbId", ""), points);
        } catch (JSONException | RuntimeException exception) {
            return null;
        }
    }

    public static void save(Context context, Profile profile) throws JSONException {
        JSONObject root = new JSONObject();
        root.put("packageName", profile.packageName);
        root.put("orientation", profile.orientation);
        root.put("screenWidth", profile.screenWidth);
        root.put("screenHeight", profile.screenHeight);
        root.put("macroAdId", profile.macroAdId);
        root.put("macroCbId", profile.macroCbId);
        JSONObject encodedPoints = new JSONObject();
        for (Map.Entry<String, Point> entry : profile.points.entrySet()) {
            JSONObject point = new JSONObject();
            point.put("x", entry.getValue().x);
            point.put("y", entry.getValue().y);
            encodedPoints.put(entry.getKey(), point);
        }
        root.put("points", encodedPoints);
        prefs(context).edit()
                .putString(profileKey(profile.packageName, profile.orientation), root.toString())
                .putString(KEY_LAST_PACKAGE, profile.packageName)
                .putBoolean(KEY_ENABLED, true)
                .apply();
    }

    public static final class Point {
        public final float x;
        public final float y;

        public Point(float x, float y) {
            this.x = Math.max(0f, Math.min(1f, x));
            this.y = Math.max(0f, Math.min(1f, y));
        }
    }

    public static final class Profile {
        public final String packageName;
        public final int orientation;
        public final int screenWidth;
        public final int screenHeight;
        public final String macroAdId;
        public final String macroCbId;
        public final Map<String, Point> points;

        public Profile(String packageName, int orientation, int screenWidth, int screenHeight,
                       String macroAdId, String macroCbId, Map<String, Point> points) {
            this.packageName = packageName;
            this.orientation = orientation == Configuration.ORIENTATION_PORTRAIT
                    ? Configuration.ORIENTATION_PORTRAIT : Configuration.ORIENTATION_LANDSCAPE;
            this.screenWidth = screenWidth;
            this.screenHeight = screenHeight;
            this.macroAdId = macroAdId == null ? "" : macroAdId;
            this.macroCbId = macroCbId == null ? "" : macroCbId;
            this.points = Collections.unmodifiableMap(new HashMap<>(points));
        }
    }
}
