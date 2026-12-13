/*
 * Copyright (C) 2020 The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.lineageos.settings.refreshrate;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.UserHandle;
import android.provider.Settings;
import android.util.Log;

import androidx.preference.PreferenceManager;

public final class RefreshUtils {
    private static final String TAG = "RefreshUtils";

    private static final String REFRESH_CONTROL = "refresh_control";
    private static final String REFRESH_STANDARD = "refresh.standard=";
    private static final String REFRESH_EXTREME = "refresh.extreme=";
    private static final String[] PROFILE_PREFIXES = {REFRESH_STANDARD, REFRESH_EXTREME};

    private static final String PREF_OVERRIDE_ACTIVE = "refresh_override_active";
    private static final String PREF_BASE_MIN = "refresh_base_min";
    private static final String PREF_BASE_PEAK = "refresh_base_peak";
    private static final String PREF_APPLIED_MIN = "refresh_applied_min";
    private static final String PREF_APPLIED_PEAK = "refresh_applied_peak";

    protected static final int STATE_DEFAULT = 0;
    protected static final int STATE_STANDARD = 1;
    protected static final int STATE_EXTREME = 2;

    private static final float REFRESH_STATE_STANDARD = 60f;
    private static final float REFRESH_STATE_EXTREME = 120f;

    private final Context mContext;
    private final SharedPreferences mSharedPrefs;

    public RefreshUtils(Context context) {
        mContext = context.getApplicationContext();
        mSharedPrefs = PreferenceManager.getDefaultSharedPreferences(mContext);
    }

    public static void startService(Context context) {
        context.startServiceAsUser(new Intent(context, RefreshService.class),
                UserHandle.CURRENT);
    }

    private void writeValue(String profiles) {
        mSharedPrefs.edit().putString(REFRESH_CONTROL, profiles).apply();
    }

    private static boolean validProfiles(String[] profiles) {
        if (profiles.length != PROFILE_PREFIXES.length) return false;
        for (int i = 0; i < profiles.length; i++) {
            if (!profiles[i].startsWith(PROFILE_PREFIXES[i])) return false;
        }
        return true;
    }

    private String getValue() {
        String value = mSharedPrefs.getString(REFRESH_CONTROL, null);
        if (value != null && !value.isEmpty() && validProfiles(value.split(":", -1))) {
            return value;
        }

        // A damaged preference must never reach the indexed accessors below.
        value = String.join(":", PROFILE_PREFIXES);
        writeValue(value);
        return value;
    }

    private static boolean hasPackage(String profile, String packageName) {
        if (packageName == null || packageName.isEmpty()) return false;
        int separator = profile.indexOf('=');
        if (separator < 0) return false;
        for (String entry : profile.substring(separator + 1).split(",")) {
            if (packageName.equals(entry)) return true;
        }
        return false;
    }

    private static String removePackage(String profile, String packageName) {
        int separator = profile.indexOf('=');
        if (separator < 0 || packageName == null || packageName.isEmpty()) return profile;
        StringBuilder result = new StringBuilder(profile.substring(0, separator + 1));
        for (String entry : profile.substring(separator + 1).split(",")) {
            if (!entry.isEmpty() && !packageName.equals(entry)) {
                result.append(entry).append(',');
            }
        }
        return result.toString();
    }

    protected void writePackage(String packageName, int mode) {
        if (packageName == null || packageName.isEmpty()) return;
        String[] modes = getValue().split(":", -1);
        for (int i = 0; i < modes.length; i++) {
            modes[i] = removePackage(modes[i], packageName);
        }

        if (mode == STATE_STANDARD || mode == STATE_EXTREME) {
            modes[mode - 1] += packageName + ",";
        }
        writeValue(String.join(":", modes));
        // Re-apply immediately instead of waiting for the next task change.
        startService(mContext);
    }

    protected int getStateForPackage(String packageName) {
        String[] modes = getValue().split(":", -1);
        if (hasPackage(modes[0], packageName)) return STATE_STANDARD;
        if (hasPackage(modes[1], packageName)) return STATE_EXTREME;
        return STATE_DEFAULT;
    }

    /**
     * Drop the per-app profile when its package is fully removed, so a later
     * app reusing the name does not inherit it.
     */
    public void clearPackage(String packageName) {
        if (getStateForPackage(packageName) != STATE_DEFAULT) {
            writePackage(packageName, STATE_DEFAULT);
        }
    }

    public static void dropPackage(Context context, String packageName) {
        new RefreshUtils(context).clearPackage(packageName);
    }

    private String readRate(String key) {
        return Settings.System.getString(mContext.getContentResolver(), key);
    }

    // Older builds stored these baselines as floats. Keep them until that override ends.
    private String baseline(String key) {
        Object value = mSharedPrefs.getAll().get(key);
        if (value instanceof String) return (String) value;
        if (value instanceof Float) return value.toString();
        return null;
    }

    private static boolean sameRate(String value, Float applied) {
        if (value == null) return applied == null;
        if (applied == null) return false;
        try {
            return Float.compare(Float.parseFloat(value), applied) == 0;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private boolean writeRates(String min, String peak) {
        String oldMin = readRate(Settings.System.MIN_REFRESH_RATE);
        String oldPeak = readRate(Settings.System.PEAK_REFRESH_RATE);

        if (!Settings.System.putString(mContext.getContentResolver(),
                Settings.System.MIN_REFRESH_RATE, min)) {
            return false;
        }
        if (!Settings.System.putString(mContext.getContentResolver(),
                Settings.System.PEAK_REFRESH_RATE, peak)) {
            Settings.System.putString(mContext.getContentResolver(),
                    Settings.System.MIN_REFRESH_RATE, oldMin);
            Settings.System.putString(mContext.getContentResolver(),
                    Settings.System.PEAK_REFRESH_RATE, oldPeak);
            return false;
        }
        return true;
    }

    public boolean setGlobalRefreshRate(float rate) {
        String value = Float.toString(rate);
        if (!writeRates(value, value)) return false;
        if (mSharedPrefs.getBoolean(PREF_OVERRIDE_ACTIVE, false)) {
            mSharedPrefs.edit()
                    .putString(PREF_BASE_MIN, value)
                    .putString(PREF_BASE_PEAK, value)
                    .apply();
        }
        return true;
    }

    private void captureBaselineIfNeeded() {
        if (mSharedPrefs.getBoolean(PREF_OVERRIDE_ACTIVE, false)) return;
        mSharedPrefs.edit()
                .putString(PREF_BASE_MIN, readRate(Settings.System.MIN_REFRESH_RATE))
                .putString(PREF_BASE_PEAK, readRate(Settings.System.PEAK_REFRESH_RATE))
                .putBoolean(PREF_OVERRIDE_ACTIVE, true)
                .apply();
    }

    /**
     * If the user (or the system) changed the rates while an override was active,
     * adopt the new values as the baseline instead of restoring the old ones.
     */
    private void preserveExternalChanges() {
        if (!mSharedPrefs.getBoolean(PREF_OVERRIDE_ACTIVE, false)) return;

        SharedPreferences.Editor editor = mSharedPrefs.edit();
        boolean changed = false;

        String min = readRate(Settings.System.MIN_REFRESH_RATE);
        String peak = readRate(Settings.System.PEAK_REFRESH_RATE);
        Float appliedMin = mSharedPrefs.contains(PREF_APPLIED_MIN)
                ? mSharedPrefs.getFloat(PREF_APPLIED_MIN, 0f) : null;
        if (mSharedPrefs.contains(PREF_APPLIED_PEAK) && !sameRate(min, appliedMin)) {
            editor.putString(PREF_BASE_MIN, min);
            changed = true;
        }
        if (mSharedPrefs.contains(PREF_APPLIED_PEAK)
                && !sameRate(peak, mSharedPrefs.getFloat(PREF_APPLIED_PEAK, 0f))) {
            editor.putString(PREF_BASE_PEAK, peak);
            changed = true;
        }
        if (changed) editor.apply();
    }

    protected boolean restoreDefaultRates() {
        if (!mSharedPrefs.getBoolean(PREF_OVERRIDE_ACTIVE, false)) return true;

        preserveExternalChanges();
        if (!writeRates(baseline(PREF_BASE_MIN), baseline(PREF_BASE_PEAK))) {
            Log.w(TAG, "Cannot restore user refresh-rate baseline");
            return false;
        }

        mSharedPrefs.edit()
                .remove(PREF_OVERRIDE_ACTIVE)
                .remove(PREF_BASE_MIN)
                .remove(PREF_BASE_PEAK)
                .remove(PREF_APPLIED_MIN)
                .remove(PREF_APPLIED_PEAK)
                .apply();
        return true;
    }

    protected boolean setRefreshRate(String packageName) {
        int state = getStateForPackage(packageName);
        if (state == STATE_DEFAULT) return restoreDefaultRates();

        preserveExternalChanges();
        captureBaselineIfNeeded();
        float targetPeak = state == STATE_STANDARD
                ? REFRESH_STATE_STANDARD : REFRESH_STATE_EXTREME;
        // Leave an unset minimum to the platform unless an explicit minimum needs capping.
        Float baseMin = null;
        String savedMin = baseline(PREF_BASE_MIN);
        if (savedMin != null) {
            try {
                baseMin = Float.parseFloat(savedMin);
            } catch (NumberFormatException e) {
                Log.w(TAG, "Ignoring invalid refresh baseline " + savedMin);
            }
        }
        Float targetMin = baseMin == null ? null : Math.min(baseMin, targetPeak);

        if (!writeRates(targetMin == null ? null : targetMin.toString(),
                Float.toString(targetPeak))) {
            Log.w(TAG, "Cannot apply per-app refresh rate for " + packageName);
            restoreDefaultRates();
            return false;
        }
        SharedPreferences.Editor editor = mSharedPrefs.edit();
        if (targetMin == null) {
            editor.remove(PREF_APPLIED_MIN);
        } else {
            editor.putFloat(PREF_APPLIED_MIN, targetMin);
        }
        editor.putFloat(PREF_APPLIED_PEAK, targetPeak).apply();
        return true;
    }
}
