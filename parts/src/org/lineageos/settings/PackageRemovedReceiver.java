/* SPDX-License-Identifier: Apache-2.0 */
package org.lineageos.settings;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;

import androidx.preference.PreferenceManager;

import org.lineageos.settings.refreshrate.RefreshUtils;
import org.lineageos.settings.thermal.ThermalUtils;

/**
 * Per-app thermal, refresh rate and touch profiles are keyed by package name.
 * Drop them when the package is fully removed, so a later app reusing the name,
 * possibly from another signer, does not inherit them. Updates keep the profiles
 * because they do not send this broadcast.
 */
public class PackageRemovedReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null
                || !Intent.ACTION_PACKAGE_FULLY_REMOVED.equals(intent.getAction())) {
            return;
        }
        Uri data = intent.getData();
        if (data == null) return;
        String packageName = data.getSchemeSpecificPart();
        if (packageName == null || packageName.isEmpty()) return;

        Context app = context.getApplicationContext();
        ThermalUtils.dropPackage(app, packageName);
        RefreshUtils.dropPackage(app, packageName);
        // Touch tuning is stored under the package name itself.
        PreferenceManager.getDefaultSharedPreferences(app).edit()
                .remove(packageName).apply();
    }
}
