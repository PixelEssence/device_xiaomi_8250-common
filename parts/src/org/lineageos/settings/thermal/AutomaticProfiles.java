/*
 * SPDX-FileCopyrightText: 2026 The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.lineageos.settings.thermal;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.media.AudioManager;
import android.provider.MediaStore;
import android.telecom.TelecomManager;

/**
 * Picks the same automatic profiles as stock PowerKeeper for games, the camera
 * and calls. It only fills in for apps without a profile of their own.
 */
final class AutomaticProfiles {
    private final Context mContext;
    private final PackageManager mPackageManager;
    private final AudioManager mAudioManager;
    private final TelecomManager mTelecomManager;

    AutomaticProfiles(Context context) {
        mContext = context.getApplicationContext();
        mPackageManager = mContext.getPackageManager();
        mAudioManager = mContext.getSystemService(AudioManager.class);
        mTelecomManager = mContext.getSystemService(TelecomManager.class);
    }

    Integer sconfigFor(String packageName) {
        if (packageName == null || packageName.isEmpty()) return null;
        if (isDialer(packageName) && isInCall()) return ThermalProfiles.SCONFIG_CALLS;
        if (packageName.equals(cameraPackage())) return ThermalProfiles.SCONFIG_CAMERA;
        if (isGame(packageName)) return ThermalProfiles.SCONFIG_SUSTAINED_GAMING;
        return null;
    }

    private boolean isInCall() {
        if (mAudioManager == null) return false;
        int mode = mAudioManager.getMode();
        return mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_IN_COMMUNICATION;
    }

    private boolean isDialer(String packageName) {
        if (mTelecomManager == null) return false;
        try {
            return packageName.equals(mTelecomManager.getSystemDialerPackage())
                    || packageName.equals(mTelecomManager.getDefaultDialerPackage());
        } catch (RuntimeException e) {
            return false;
        }
    }

    private boolean isGame(String packageName) {
        try {
            ApplicationInfo info = mPackageManager.getApplicationInfo(packageName, 0);
            return info.category == ApplicationInfo.CATEGORY_GAME
                    || (info.flags & ApplicationInfo.FLAG_IS_GAME) != 0;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    private String cameraPackage() {
        Intent intent = new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA);
        ResolveInfo info = mPackageManager.resolveActivity(
                intent, PackageManager.MATCH_DEFAULT_ONLY);
        return info != null && info.activityInfo != null ? info.activityInfo.packageName : null;
    }
}
