package com.limelight.ui;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

import com.limelight.R;

/** Shares the PC-host upgrade prompt across unsupported in-stream features. */
public final class StarCoreFeatureGuide {
    private static final Uri STARCORE_PAGE = Uri.parse("https://www.axixi.top/products/starcore");

    private StarCoreFeatureGuide() {}

    public static void show(Activity activity, int featureName) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            return;
        }

        AppDialog.showMessage(activity, activity.getString(R.string.starcore_feature_guide_title),
                activity.getString(R.string.starcore_feature_guide_message, activity.getString(featureName)),
                activity.getString(R.string.starcore_feature_guide_open), () -> openProductPage(activity),
                activity.getString(R.string.dialog_action_close), null, false);
    }

    /** Opens the StarCore product page in the browser. */
    public static void openProductPage(Activity activity) {
        try {
            activity.startActivity(new Intent(Intent.ACTION_VIEW, STARCORE_PAGE));
        } catch (ActivityNotFoundException | SecurityException error) {
            Toast.makeText(activity, R.string.starcore_feature_guide_no_browser, Toast.LENGTH_SHORT).show();
        }
    }
}
