package com.labs.dm.auto_tethering.service.tethering;

import android.content.Context;
import android.os.Build;

/**
 * Selects the most capable rootless {@link TetheringBackend} for the current Android version.
 */
public final class TetheringBackendFactory {

    private TetheringBackendFactory() {
    }

    public static TetheringBackend create(Context context) {
        if (ShizukuTetheringBackend.isAvailable()) {
            return new ShizukuTetheringBackend(context);
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return new LegacyTetheringBackend(context);
        }
        return new FallbackTetheringBackend(context);
    }
}
