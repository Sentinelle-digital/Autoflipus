package com.sentinelledigital.autoflip.data.plate

import com.sentinelledigital.autoflip.data.alerts.ServerAlertSync
import com.sentinelledigital.autoflip.domain.engine.DutchPlateReport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed interface PlateAnswer {
    data class Found(val report: DutchPlateReport) : PlateAnswer
    data object NotADutchPlate : PlateAnswer
    data object Unknown : PlateAnswer
    data object Unreachable : PlateAnswer
}

/**
 * Registre néerlandais des véhicules (RDW), données ouvertes sous licence CC0 et sans clé. Le
 * téléphone l'interroge directement : la plaque ne passe pas par le serveur Flipus.
 */
class RdwPlateApi(private val client: OkHttpClient = ServerAlertSync.defaultClient()) {

    suspend fun check(rawPlate: String, nowMs: Long = System.currentTimeMillis()): PlateAnswer {
        val plate = DutchPlateReport.normalizePlate(rawPlate) ?: return PlateAnswer.NotADutchPlate
        return withContext(Dispatchers.IO) {
            try {
                val vehicle = rows(VEHICLES, plate).firstOrNull() ?: return@withContext PlateAnswer.Unknown
                // The fuel is only a detail: the report is still useful without it.
                val fuels = try {
                    rows(FUELS, plate).mapNotNull { it["brandstof_omschrijving"] }
                } catch (_: IOException) {
                    emptyList()
                }
                val today = SimpleDateFormat("yyyyMMdd", Locale.ROOT).format(Date(nowMs))
                PlateAnswer.Found(DutchPlateReport.from(plate, vehicle, fuels, today))
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                PlateAnswer.Unreachable
            }
        }
    }

    private fun rows(dataset: String, plate: String): List<Map<String, String>> {
        val url = HttpUrl.Builder().scheme("https").host("opendata.rdw.nl")
            .addPathSegment("resource").addPathSegment("$dataset.json")
            .addQueryParameter("kenteken", plate)
            .build()
        client.newCall(Request.Builder().url(url).build()).execute().use { response ->
            if (!response.isSuccessful) throw IOException("RDW HTTP ${response.code}")
            return Json.parseToJsonElement(response.body?.string().orEmpty()).jsonArray.map { row ->
                row.jsonObject.mapNotNull { (key, value) -> (value as? JsonPrimitive)?.let { key to it.content } }.toMap()
            }
        }
    }

    private companion object {
        const val VEHICLES = "m9d7-ebf2"
        const val FUELS = "8ys7-d773"
    }
}
