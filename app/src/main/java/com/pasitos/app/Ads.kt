package com.pasitos.app

import android.app.Activity
import android.content.Context
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.RequestConfiguration
import com.google.android.ump.ConsentForm
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform

/**
 * Anuncios con Google AdMob. Los usuarios Premium no los ven y ni siquiera se inicia el SDK.
 * Antes de pedir anuncios se muestra el formulario de consentimiento (UMP) donde la ley lo exige (EEE, Reino Unido...).
 * No se envia a los anunciantes ningun dato de pasos, plan ni salud.
 */
object Ads {
    /** true cuando ya se puede mostrar el banner. */
    var ready by mutableStateOf(false)
        private set
    private var started = false

    fun start(act: Activity) {
        if (started) return
        started = true
        val info = UserMessagingPlatform.getConsentInformation(act)
        val params = ConsentRequestParameters.Builder().build()
        info.requestConsentInfoUpdate(
            act, params,
            ConsentInformation.OnConsentInfoUpdateSuccessListener {
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(
                    act, ConsentForm.OnConsentFormDismissedListener { initIfAllowed(act) }
                )
            },
            ConsentInformation.OnConsentInfoUpdateFailureListener { initIfAllowed(act) }
        )
        initIfAllowed(act)   // consentimiento guardado de una sesion anterior
    }

    private fun initIfAllowed(ctx: Context) {
        if (ready) return
        if (!UserMessagingPlatform.getConsentInformation(ctx).canRequestAds()) return
        MobileAds.setRequestConfiguration(
            RequestConfiguration.Builder()
                .setTagForChildDirectedTreatment(RequestConfiguration.TAG_FOR_CHILD_DIRECTED_TREATMENT_FALSE)
                .setTagForUnderAgeOfConsent(RequestConfiguration.TAG_FOR_UNDER_AGE_OF_CONSENT_FALSE)
                .setMaxAdContentRating(RequestConfiguration.MAX_AD_CONTENT_RATING_PG)
                .build()
        )
        MobileAds.initialize(ctx) {}
        ready = true
    }

    /** true si la ley obliga a ofrecer un acceso a las opciones de privacidad de anuncios. */
    fun privacyOptionsRequired(ctx: Context): Boolean =
        UserMessagingPlatform.getConsentInformation(ctx).privacyOptionsRequirementStatus ==
            ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED

    fun showPrivacyOptions(act: Activity) {
        UserMessagingPlatform.showPrivacyOptionsForm(act, ConsentForm.OnConsentFormDismissedListener { })
    }
}

/** Banner inferior. */
@Composable
fun AdBanner(modifier: Modifier = Modifier) {
    AndroidView(
        modifier = modifier.fillMaxWidth(),
        factory = { c ->
            AdView(c).apply {
                setAdSize(AdSize.BANNER)
                adUnitId = BuildConfig.ADMOB_BANNER_ID
                loadAd(AdRequest.Builder().build())
            }
        },
        onRelease = { it.destroy() }
    )
}
