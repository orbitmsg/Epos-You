package ru.eposyou.app.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import ru.eposyou.app.data.model.PtpitGroup
import ru.eposyou.app.data.model.PtpitLesson
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit

class PtpitClient {
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    companion object {
        private const val API_BASE = "https://api.ptpit.ru"
    }

    suspend fun fetchGroups(): List<PtpitGroup> = withContext(Dispatchers.IO) {
        val today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        val nextMonth = LocalDate.now().plusMonths(1).format(DateTimeFormatter.ISO_LOCAL_DATE)
        val url = "$API_BASE/groups?filters=start_date:dlte:$nextMonth|end_date:dgte:$today|parent:isnull"

        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .get()
            .build()

        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@withContext emptyList()
            val body = resp.body?.string().orEmpty()
            val top = runCatching { json.decodeFromString<List<PtpitGroup>>(body) }.getOrDefault(emptyList())
            top.flatMap { g -> listOf(g) + g.child }
        }
    }

    suspend fun fetchTimetable(groupId: Int, weekStartIso: String): List<PtpitLesson> = withContext(Dispatchers.IO) {
        val url = "$API_BASE/timetable/groups/$groupId/$weekStartIso"
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .get()
            .build()

        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@withContext emptyList()
            val body = resp.body?.string().orEmpty()
            runCatching { json.decodeFromString<List<PtpitLesson>>(body) }.getOrDefault(emptyList())
        }
    }
}
