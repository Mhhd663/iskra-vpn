package com.iskra.earn

import android.app.Activity
import com.startapp.sdk.adsbase.Ad
import com.startapp.sdk.adsbase.StartAppAd
import com.startapp.sdk.adsbase.adlisteners.AdEventListener

object Ads {
    // Loads a Start.io rewarded video, shows it, and calls onReward only when the video is completed.
    fun showRewarded(act: Activity, onReward: () -> Unit, onFail: (String) -> Unit) {
        val ad = StartAppAd(act)
        var rewarded = false
        ad.setVideoListener {
            if (!rewarded) {
                rewarded = true
                onReward()
            }
        }
        ad.loadAd(StartAppAd.AdMode.REWARDED_VIDEO, object : AdEventListener {
            override fun onReceiveAd(p0: Ad?) {
                ad.showAd()
            }

            override fun onFailedToReceiveAd(p0: Ad?) {
                onFail(p0?.errorMessage ?: "")
            }
        })
    }
}
