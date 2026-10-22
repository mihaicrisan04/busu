package com.mihaicrisan.busucluj.map

import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import com.mapbox.maps.plugin.attribution.AttributionDialogManager
import com.mapbox.maps.plugin.attribution.AttributionParserConfig
import com.mapbox.maps.plugin.attribution.R
import com.mapbox.maps.plugin.delegates.MapAttributionDelegate

/** Mapbox's stock attribution dialog minus its telemetry opt-in row: telemetry stays off. */
class TelemetryFreeAttributionDialog(private val context: Context) : AttributionDialogManager {
    private var dialog: AlertDialog? = null

    override fun showAttribution(mapAttributionDelegate: MapAttributionDelegate) {
        val attributions = mapAttributionDelegate.parseAttributions(
            context,
            AttributionParserConfig(withTelemetryAttribution = false, withMapboxGeofencingConsent = false),
        )
        dialog = AlertDialog.Builder(context)
            .setTitle(R.string.mapbox_attributionsDialogTitle)
            .setItems(attributions.map { it.title }.toTypedArray()) { _, index ->
                openUrl(attributions[index].url)
            }
            .show()
    }

    override fun onStop() {
        dialog?.dismiss()
        dialog = null
    }

    private fun openUrl(url: String) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
        } catch (_: ActivityNotFoundException) {
        }
    }
}
