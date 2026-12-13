/* SPDX-License-Identifier: Apache-2.0 */
package org.lineageos.settings.touchsampling;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import org.lineageos.settings.utils.FileUtils;

public final class TouchSamplingUtils {
    public static final String HTSR_FILE =
            "/sys/devices/virtual/touch/touch_dev/bump_sample_rate";
    private static final String TAG = "TouchSamplingUtils";
    private static final String PREF_FILE = "SHAREDHTSR";
    private static final String PREF_KEY = "SHAREDHTSR";
    private static final int RESTORE_ATTEMPTS = 5;

    private static final Handler sHandler = new Handler(Looper.getMainLooper());
    private static Runnable sPendingRestore;

    private TouchSamplingUtils() {}

    public static boolean isSupported() {
        return FileUtils.isFileWritable(HTSR_FILE);
    }

    public static boolean isEnabled(Context context) {
        if (isSupported()) {
            String value = FileUtils.readOneLine(HTSR_FILE);
            if ("1".equals(value)) return true;
            if ("0".equals(value)) return false;
        }
        return context.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE)
                .getInt(PREF_KEY, 0) == 1;
    }

    public static boolean setEnabled(Context context, boolean enabled) {
        if (!isSupported()) return false;
        if (!FileUtils.writeLine(HTSR_FILE, enabled ? "1" : "0")) return false;
        cancelPendingRestore();
        context.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE).edit()
                .putInt(PREF_KEY, enabled ? 1 : 0).apply();
        return true;
    }

    /**
     * Restores the saved sampling request. The sysfs node can appear before panel
     * initialization and reject the write, so retry with a bounded delay and
     * report a late success through {@code onLateRestore}.
     */
    public static void restoreSamplingValue(Context context, Runnable onLateRestore) {
        Context app = context.getApplicationContext();
        SharedPreferences prefs = app.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE);
        // Fresh installs can leave the kernel default alone.
        if (!prefs.contains(PREF_KEY)) return;

        cancelPendingRestore();
        final int[] attempts = {RESTORE_ATTEMPTS};
        Runnable restore = new Runnable() {
            @Override
            public void run() {
                String wanted = prefs.getInt(PREF_KEY, 0) == 1 ? "1" : "0";
                if (isSupported() && (wanted.equals(FileUtils.readOneLine(HTSR_FILE))
                        || FileUtils.writeLine(HTSR_FILE, wanted))) {
                    sPendingRestore = null;
                    if (attempts[0] != RESTORE_ATTEMPTS && onLateRestore != null) {
                        onLateRestore.run();
                    }
                } else if (--attempts[0] > 0) {
                    sHandler.postDelayed(this, 1000);
                } else {
                    sPendingRestore = null;
                    Log.w(TAG, "Cannot restore touch sampling");
                }
            }
        };
        sPendingRestore = restore;
        restore.run();
    }

    private static void cancelPendingRestore() {
        if (sPendingRestore != null) {
            sHandler.removeCallbacks(sPendingRestore);
            sPendingRestore = null;
        }
    }
}
