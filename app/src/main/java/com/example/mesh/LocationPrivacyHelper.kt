package com.example.mesh

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import kotlin.math.round

/**
 * Privacy-first foreground-only location capture helper.
 * Complies with Google Play policies: prefers COARSE location (~1.1km grid),
 * requests exact GPS only when explicitly opted-in, and never uses background location.
 */
class LocationPrivacyHelper(private val context: Context) {

    fun hasCoarsePermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    fun hasFinePermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    fun captureCurrentLocation(preferExact: Boolean, label: String): Result<LocationSharePayload> {
        val canFine = hasFinePermission()
        val canCoarse = hasCoarsePermission()
        if (!canFine && !canCoarse) {
            return Result.failure(SecurityException("Location permission not granted."))
        }

        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return Result.failure(IllegalStateException("Location service unavailable on this device."))

        val providers = buildList {
            if (preferExact && canFine) add(LocationManager.GPS_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
            if (canFine) add(LocationManager.GPS_PROVIDER)
            add(LocationManager.PASSIVE_PROVIDER)
        }.distinct()

        var best: Location? = null
        for (provider in providers) {
            val loc = runCatching { lm.getLastKnownLocation(provider) }.getOrNull() ?: continue
            if (best == null || loc.time > best.time) {
                best = loc
            }
        }

        if (best == null) {
            return Result.failure(
                IllegalStateException(
                    "No recent GPS/network fix found on this device. Enable Location services or move near an open window and retry.",
                ),
            )
        }

        val useExact = preferExact && canFine
        val lat = if (useExact) roundTo(best.latitude, 5) else roundTo(best.latitude, 2)
        val lng = if (useExact) roundTo(best.longitude, 5) else roundTo(best.longitude, 2)

        return Result.success(
            LocationSharePayload(
                precision = if (useExact) "EXACT" else "COARSE",
                latitude = lat,
                longitude = lng,
                label = label.trim().take(60),
                capturedAt = System.currentTimeMillis(),
            ),
        )
    }

    companion object {
        fun roundTo(value: Double, decimals: Int): Double {
            var factor = 1.0
            repeat(decimals) { factor *= 10.0 }
            return round(value * factor) / factor
        }
    }
}
