package com.iskra.earn

import android.app.Application
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.startapp.sdk.adsbase.StartAppSDK

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        if (FirebaseApp.getApps(this).isEmpty()) {
            FirebaseApp.initializeApp(
                this,
                FirebaseOptions.Builder()
                    .setProjectId(BuildConfig.FB_PROJECT)
                    .setApiKey(BuildConfig.FB_API_KEY)
                    .setApplicationId(BuildConfig.FB_APP_ID)
                    .build()
            )
        }
        StartAppSDK.init(this, BuildConfig.STARTIO_ID, false)
        StartAppSDK.setTestAdsEnabled(BuildConfig.TEST_ADS)
    }
}
