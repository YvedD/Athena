package be.npmiddenkust.athena

import android.app.Activity
import android.app.Application
import android.content.pm.ActivityInfo
import android.os.Bundle

/**
 * Centrale [Application]-klasse voor Athena.
 *
 * Laat tablets (`smallestScreenWidthDp >= 600`) vrij roteren tussen portrait en landscape,
 * terwijl telefoons (`< 600dp`) hun vertrouwde portrait-oriëntatie behouden.
 */
class AthenaApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        registerActivityLifecycleCallbacks(
            object : ActivityLifecycleCallbacks {
                override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
                    val isTablet = activity.resources.configuration.smallestScreenWidthDp >= 600
                    activity.requestedOrientation = if (isTablet) {
                        ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                    } else {
                        ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                    }
                }

                override fun onActivityStarted(activity: Activity) = Unit
                override fun onActivityResumed(activity: Activity) = Unit
                override fun onActivityPaused(activity: Activity) = Unit
                override fun onActivityStopped(activity: Activity) = Unit
                override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
                override fun onActivityDestroyed(activity: Activity) = Unit
            },
        )
    }
}
