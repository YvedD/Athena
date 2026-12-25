package be.npmiddenkust.athena

import android.util.Log
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.json.JSONArray
import org.json.JSONException
import java.io.IOException
import java.util.concurrent.TimeUnit

internal object HomeAddressGeocoder {
    private const val TAG = "HomeAddressGeocoder"
    private const val SEARCH_URL = "https://nominatim.openstreetmap.org/search"
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .callTimeout(30, TimeUnit.SECONDS)
        .build()

    fun geocode(street: String, postalCode: String, municipality: String): HomeLocation {
        val addressLabel = listOf(street.trim(), postalCode.trim(), municipality.trim())
            .filter(String::isNotBlank)
            .joinToString(", ")
        if (street.isBlank() || postalCode.isBlank() || municipality.isBlank()) {
            throw IllegalArgumentException(
                "Vul eerst straat, postnummer en woonplaats in bij de instellingen."
            )
        }
        val url = SEARCH_URL.toHttpUrl().newBuilder()
            .addQueryParameter("street", street.trim())
            .addQueryParameter("postalcode", postalCode.trim())
            .addQueryParameter("city", municipality.trim())
            .addQueryParameter("country", "Belgium")
            .addQueryParameter("countrycodes", "be")
            .addQueryParameter("format", "jsonv2")
            .addQueryParameter("limit", "1")
            .build()
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Athena-Android/1.0 (be.npmiddenkust.athena)")
            .header("Accept", "application/json")
            .build()
        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("Adres opzoeken is mislukt (HTTP ${response.code}).")
                }
                val body = response.body?.string()
                    ?: throw IOException("De adreszoekdienst gaf geen antwoord.")
                val first = JSONArray(body).optJSONObject(0)
                    ?: throw IOException("Geen locatie gevonden voor het opgeslagen woonadres.")
                val latitude = first.optString("lat").toDoubleOrNull()
                    ?: throw IOException("De adreszoekdienst gaf geen geldige breedtegraad.")
                val longitude = first.optString("lon").toDoubleOrNull()
                    ?: throw IOException("De adreszoekdienst gaf geen geldige lengtegraad.")
                if (!latitude.isFinite() || latitude !in -90.0..90.0 ||
                    !longitude.isFinite() || longitude !in -180.0..180.0
                ) {
                    throw IOException("De adreszoekdienst gaf ongeldige coördinaten.")
                }
                return HomeLocation(latitude, longitude, addressLabel)
            }
        } catch (error: JSONException) {
            Log.e(TAG, "Ongeldige geocoderrespons", error)
            throw IOException("De adreszoekdienst gaf een ongeldige respons.", error)
        } catch (error: IOException) {
            Log.e(TAG, "Woonadres geocoderen mislukt", error)
            throw error
        }
    }
}
