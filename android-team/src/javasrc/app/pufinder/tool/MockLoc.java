package app.pufinder.tool;

import android.app.AppOpsManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.location.Criteria;
import android.location.Location;
import android.location.LocationManager;
import android.os.Build;
import android.os.Process;
import android.os.SystemClock;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * 远程定位引擎：把用户设定的经纬度注入系统的 GPS / NETWORK provider，
 * 使其它应用（包括 PU 官方客户端）读到的定位就是选定坐标。
 * 仅在用户把本应用设为「模拟位置信息应用」后可用（进阶用法，直接签到不需要这一步）。
 */
public final class MockLoc {

    public static final String PREFS = "pu_loc";
    public static final String DEF_LAT = "32.205100";
    public static final String DEF_LNG = "118.717200";
    private static final String[] PROVIDERS = new String[] {"gps", "network"};

    private static double mLat = 0d;
    private static double mLng = 0d;
    private static boolean mActive = false;

    private MockLoc() {
    }

    public static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static double lat() {
        return mLat;
    }

    public static double lng() {
        return mLng;
    }

    public static boolean active() {
        return mActive;
    }

    public static void remember(Context c, double lat, double lng, String name) {
        SharedPreferences.Editor e = prefs(c).edit();
        e.putString("lat", Double.toString(lat));
        e.putString("lng", Double.toString(lng));
        if (name != null) {
            e.putString("name", name);
        }
        e.apply();
        mLat = lat;
        mLng = lng;
    }

    public static String name(Context c) {
        return prefs(c).getString("name", "");
    }

    public static boolean mockAllowed(Context c) {
        try {
            AppOpsManager am = (AppOpsManager) c.getSystemService(Context.APP_OPS_SERVICE);
            if (am == null) {
                return false;
            }
            int uid = Process.myUid();
            int mode;
            if (Build.VERSION.SDK_INT >= 29) {
                mode = am.unsafeCheckOpNoThrow("android:mock_location", uid, c.getPackageName());
            } else {
                mode = am.checkOpNoThrow("android:mock_location", uid, c.getPackageName());
            }
            return mode == AppOpsManager.MODE_ALLOWED;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 注册测试 provider 并推一次坐标；返回 false 表示未获模拟定位授权或系统拒绝。 */
    public static boolean start(Context app, double lat, double lng) {
        mLat = lat;
        mLng = lng;
        LocationManager lm = (LocationManager) app.getSystemService(Context.LOCATION_SERVICE);
        if (lm == null) {
            return false;
        }
        boolean ok = false;
        for (int i = 0; i < PROVIDERS.length; i++) {
            String p = PROVIDERS[i];
            try {
                try {
                    lm.addTestProvider(p, false, false, false, false, true, true, true,
                            Criteria.POWER_LOW, Criteria.ACCURACY_FINE);
                } catch (IllegalArgumentException already) {
                    // 已经注册过，忽略
                }
                lm.setTestProviderEnabled(p, true);
                ok = true;
            } catch (SecurityException se) {
                mActive = false;
                return false;
            } catch (Throwable t) {
                // 该 provider 在本机不可用，继续下一个
            }
        }
        if (!ok) {
            return false;
        }
        mActive = true;
        push(app);
        return true;
    }

    /** 反复推送同一坐标，压住真实 GPS 的回填。 */
    public static void push(Context app) {
        if (!mActive) {
            return;
        }
        LocationManager lm = (LocationManager) app.getSystemService(Context.LOCATION_SERVICE);
        if (lm == null) {
            return;
        }
        long now = System.currentTimeMillis();
        for (int i = 0; i < PROVIDERS.length; i++) {
            String p = PROVIDERS[i];
            try {
                Location l = new Location(p);
                l.setLatitude(mLat);
                l.setLongitude(mLng);
                l.setAltitude(21.0d);
                l.setAccuracy(6.0f);
                l.setTime(now);
                l.setElapsedRealtimeNanos(SystemClock.elapsedRealtimeNanos());
                l.setSpeed(0.0f);
                l.setBearing(0.0f);
                if (Build.VERSION.SDK_INT >= 26) {
                    l.setVerticalAccuracyMeters(3.0f);
                    l.setSpeedAccuracyMetersPerSecond(0.3f);
                    l.setBearingAccuracyDegrees(5.0f);
                }
                lm.setTestProviderLocation(p, l);
            } catch (Throwable t) {
                // ignore
            }
        }
    }

    public static void stop(Context app) {
        mActive = false;
        LocationManager lm = (LocationManager) app.getSystemService(Context.LOCATION_SERVICE);
        if (lm == null) {
            return;
        }
        for (int i = 0; i < PROVIDERS.length; i++) {
            String p = PROVIDERS[i];
            try {
                lm.setTestProviderEnabled(p, false);
            } catch (Throwable t) {
                // ignore
            }
            try {
                lm.removeTestProvider(p);
            } catch (Throwable t) {
                // ignore
            }
        }
    }

    public static JSONArray presets(Context c) {
        try {
            return new JSONArray(prefs(c).getString("presets", "[]"));
        } catch (Throwable t) {
            return new JSONArray();
        }
    }

    /* ---------- 按活动隔离的坐标预设：每个活动一套，互不影响 ---------- */
    private static String scopeKey(String scope) {
        String s = scope == null ? "" : scope.trim();
        if (s.length() == 0) {
            s = "_free";
        }
        return "presets::" + s;
    }

    public static JSONArray presetsOf(Context c, String scope) {
        try {
            return new JSONArray(prefs(c).getString(scopeKey(scope), "[]"));
        } catch (Throwable t) {
            return new JSONArray();
        }
    }

    public static void addPresetOf(Context c, String scope, String name, double lat, double lng) {
        try {
            JSONArray arr = presetsOf(c, scope);
            JSONArray out = new JSONArray();
            out.put(new JSONObject().put("n", name).put("lat", lat).put("lng", lng));
            for (int i = 0; i < arr.length() && out.length() < 20; i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) {
                    continue;
                }
                if (Math.abs(o.optDouble("lat") - lat) < 1e-9d
                        && Math.abs(o.optDouble("lng") - lng) < 1e-9d) {
                    continue;
                }
                out.put(o);
            }
            prefs(c).edit().putString(scopeKey(scope), out.toString()).apply();
        } catch (Throwable t) {
            // ignore
        }
    }

    public static void dropPresetOf(Context c, String scope, int index) {
        try {
            JSONArray arr = presetsOf(c, scope);
            JSONArray out = new JSONArray();
            for (int i = 0; i < arr.length(); i++) {
                if (i != index) {
                    out.put(arr.get(i));
                }
            }
            prefs(c).edit().putString(scopeKey(scope), out.toString()).apply();
        } catch (Throwable t) {
            // ignore
        }
    }

    public static void addPreset(Context c, String name, double lat, double lng) {
        try {
            JSONArray arr = presets(c);
            JSONArray out = new JSONArray();
            out.put(new JSONObject().put("n", name).put("lat", lat).put("lng", lng));
            for (int i = 0; i < arr.length() && out.length() < 20; i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) {
                    continue;
                }
                if (Math.abs(o.optDouble("lat") - lat) < 1e-9d
                        && Math.abs(o.optDouble("lng") - lng) < 1e-9d) {
                    continue;
                }
                out.put(o);
            }
            prefs(c).edit().putString("presets", out.toString()).apply();
        } catch (Throwable t) {
            // ignore
        }
    }

    public static void dropPreset(Context c, int index) {
        try {
            JSONArray arr = presets(c);
            JSONArray out = new JSONArray();
            for (int i = 0; i < arr.length(); i++) {
                if (i != index) {
                    out.put(arr.get(i));
                }
            }
            prefs(c).edit().putString("presets", out.toString()).apply();
        } catch (Throwable t) {
            // ignore
        }
    }

    public static String info(Context c) {
        try {
            return new JSONObject()
                    .put("on", mActive)
                    .put("lat", mLat == 0d ? Double.parseDouble(prefs(c).getString("lat", DEF_LAT)) : mLat)
                    .put("lng", mLng == 0d ? Double.parseDouble(prefs(c).getString("lng", DEF_LNG)) : mLng)
                    .put("name", name(c))
                    .put("allowed", mockAllowed(c))
                    .toString();
        } catch (Throwable t) {
            return "{\"on\":false,\"lat\":0,\"lng\":0,\"name\":\"\",\"allowed\":false}";
        }
    }
}
