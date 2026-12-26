package com.cindy.shiftalarm;

import android.content.Context;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

/** 定位辅助：优先取一次新鲜定位，失败则退回最近一次已知位置。 */
public final class LocationHelper {
    public interface Callback {
        void onLocation(Location loc);
    }

    private LocationHelper() {}

    public static boolean hasPermission(Context c) {
        if (Build.VERSION.SDK_INT < 23) return true;
        return c.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION)
                == android.content.pm.PackageManager.PERMISSION_GRANTED
                || c.checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION)
                == android.content.pm.PackageManager.PERMISSION_GRANTED;
    }

    static boolean hasBackgroundPermission(Context c) {
        return hasPermission(c) && (Build.VERSION.SDK_INT < 29 ||
                c.checkSelfPermission(android.Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                        == android.content.pm.PackageManager.PERMISSION_GRANTED);
    }

    public static Location bestLastKnown(Context c) {
        try {
            LocationManager lm = (LocationManager) c.getSystemService(Context.LOCATION_SERVICE);
            if (lm == null) return null;
            Location best = null;
            String[] providers = {LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER,
                    LocationManager.PASSIVE_PROVIDER};
            for (String p : providers) {
                try {
                    Location l = lm.getLastKnownLocation(p);
                    if (l != null && (best == null || l.getTime() > best.getTime())) {
                        best = l;
                    }
                } catch (Exception ignored) {
                }
            }
            return best;
        } catch (Exception e) {
            return null;
        }
    }

    /** 异步取一次当前位置；最多等 6 秒，超时后返回最近已知位置（可能为 null）。 */
    public static void getCurrentLocation(Context c, final Callback cb) {
        if (!hasPermission(c)) {
            cb.onLocation(null);
            return;
        }
        final Context app = c.getApplicationContext();
        final Handler handler = new Handler(Looper.getMainLooper());
        final LocationManager lm;
        try {
            lm = (LocationManager) app.getSystemService(Context.LOCATION_SERVICE);
        } catch (Exception e) {
            cb.onLocation(bestLastKnown(app));
            return;
        }
        if (lm == null) {
            cb.onLocation(null);
            return;
        }

        final boolean[] done = {false};
        final Location[] last = {null};
        final LocationListener[] listenerHolder = new LocationListener[1];
        final Runnable[] timeoutHolder = new Runnable[1];

        final Runnable finish = new Runnable() {
            @Override
            public void run() {
                Runnable t = timeoutHolder[0];
                if (t != null) handler.removeCallbacks(t);
                if (listenerHolder[0] != null) {
                    try {
                        lm.removeUpdates(listenerHolder[0]);
                    } catch (Exception ignored) {
                    }
                }
            }
        };

        final Runnable timeout = new Runnable() {
            @Override
            public void run() {
                if (done[0]) return;
                done[0] = true;
                Location lastKnown = bestLastKnown(app);
                finish.run();
                cb.onLocation(last[0] != null ? last[0] : lastKnown);
            }
        };
        timeoutHolder[0] = timeout;

        LocationListener listener = new LocationListener() {
            @Override
            public void onLocationChanged(Location location) {
                if (done[0]) return;
                done[0] = true;
                last[0] = location;
                finish.run();
                cb.onLocation(location);
            }

            @Override
            public void onStatusChanged(String provider, int status, Bundle extras) {}

            @Override
            public void onProviderEnabled(String provider) {}

            @Override
            public void onProviderDisabled(String provider) {}
        };
        listenerHolder[0] = listener;

        boolean requested = false;
        for (String p : new String[]{LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER}) {
            try {
                if (lm.isProviderEnabled(p)) {
                    lm.requestLocationUpdates(p, 300L, 0f, listener, Looper.getMainLooper());
                    requested = true;
                }
            } catch (Exception ignored) {
            }
        }
        if (!requested) {
            done[0] = true;
            cb.onLocation(bestLastKnown(app));
            return;
        }
        handler.postDelayed(timeout, 6000);
    }
}
