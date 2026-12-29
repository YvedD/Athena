package be.npmiddenkust.athena

import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException

@Serializable
private data class NominatimResult(
    val lat: String? = null,
    val lon: String? = null
)

object HomeAddressGeocoder {
    private const val SEARCH_URL = "https://nominatim.openstreetmap.org/search"

    private val httpClient by lazy {
        AthenaHttpClient.clientFor(
            readTimeoutSeconds = 20L,
            callTimeoutSeconds = 30L,
            connectTimeoutSeconds = 12L
        )
    }

    suspend fun geocode(
        street: String,
        postalCode: String,
        municipality: String
    ): HomeLocation {
        val addressLabel = listOf(street.trim(), postalCode.trim(), municipality.trim())
            .filter(String::isNotBlank)
            .joinToString(", ")
        if (street.isBlank() || postalCode.isBlank() || municipality.isBlank()) {
            throw IllegalArgumentException(
                "Vul eerst straat, postnummer en woonplaats in bij de instellingen."
            )
        }

        val response = httpClient.get(SEARCH_URL) {
            parameter("street", street.trim())
            parameter("postalcode", postalCode.trim())
            parameter("city", municipality.trim())
            parameter("country", "Belgium")
            parameter("countrycodes", "be")
            parameter("format", "jsonv2")
            parameter("limit", "1")
            header(HttpHeaders.UserAgent, "Athena-KMP/1.0 (be.npmiddenkust.athena)")
            header(HttpHeaders.Accept, "application/json")
        }
        if (!response.status.isSuccess()) {
            throw RuntimeException("Adres opzoeken is mislukt (HTTP ${response.status.value}).")
        }
        val body = response.bodyAsText()
        if (body.isBlank()) {
            throw RuntimeException("De adreszoekdienst gaf geen antwoord.")
        }
        val results = try {
            AthenaHttpClient.json.decodeFromString<List<NominatimResult>>(body)
        } catch (error: SerializationException) {
            throw RuntimeException("De adreszoekdienst gaf een ongeldige respons.", error)
        }
        val first = results.firstOrNull()
            ?: throw RuntimeException("Geen locatie gevonden voor het opgeslagen woonadres.")
        val latitude = first.lat?.toDoubleOrNull()
            ?: throw RuntimeException("De adreszoekdienst gaf geen geldige breedtegraad.")
        val longitude = first.lon?.toDoubleOrNull()
            ?: throw RuntimeException("De adreszoekdienst gaf geen geldige lengtegraad.")
        if (!GeoMath.isValidCoordinate(latitude, longitude)) {
            throw RuntimeException("De adreszoekdienst gaf ongeldige coördinaten.")
        }
        return HomeLocation(latitude, longitude, addressLabel)
    }
}
