package ru.eposyou.app.data.remote

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import ru.eposyou.app.data.model.AuthResponse
import ru.eposyou.app.data.model.DiaryMarkModel
import ru.eposyou.app.data.model.HomeworkResponseItem
import ru.eposyou.app.data.model.PeriodSchedule
import ru.eposyou.app.data.model.ProfileData
import ru.eposyou.app.data.model.ProgressSubject
import ru.eposyou.app.data.model.ScheduleItem
import ru.eposyou.app.data.model.StudentData
import java.io.IOException
import java.util.concurrent.TimeUnit

class EposApiException(val code: Int, message: String) : IOException(message)

data class EposAuthResult(
    val cookie: String,
    val profileId: Long,
    val refreshToken: String
)

class EposClient {
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    companion object {
        const val EPOS_BASE = "https://edu-epos.permkrai.ru"

        fun gosuslugiOAuthUrl(deviceKey: String): String =
            "$EPOS_BASE/authenticate/oauth?app=phone&mode=epos&sub_provider=esia&device_key=$deviceKey"
    }

    suspend fun authenticateWithToken(token: String): EposAuthResult = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("$EPOS_BASE/authenticate")
            .header("Accept", "application/json")
            .header("token", token)
            .get()
            .build()

        http.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            Log.d("EposYou", "GET $EPOS_BASE/authenticate (tokenLen=${token.length}) -> ${resp.code} (${body.length} chars)")
            if (!resp.isSuccessful) {
                Log.e("EposYou", "AUTH ERR -> ${resp.code}: ${body.take(300)}")
                throw EposApiException(resp.code, "Ошибка входа в ЭПОС (${resp.code})")
            }
            Log.d("EposYou", "AUTH OK body=${body.take(300)}")
            val authResp = json.decodeFromString<AuthResponse>(body)
            val cookiesObj = authResp.cookies
            val cookieFromBody = cookiesObj?.toCookieHeader().orEmpty()
            val setCookies = resp.headers("Set-Cookie")
                .mapNotNull { it.substringBefore(';').trim().takeIf(String::isNotEmpty) }

            val mergedCookie = buildList {
                if (cookieFromBody.isNotBlank()) add(cookieFromBody)
                addAll(setCookies)
            }.joinToString("; ")

            val profileId = cookiesObj?.profileId?.toLongOrNull() ?: 0L
            val refreshToken = authResp.mobileToken
                ?.takeIf { it.isNotBlank() }
                ?: cookiesObj?.longToken?.takeIf { it.isNotBlank() }
                ?: token

            EposAuthResult(
                cookie = mergedCookie.ifBlank { "auth_token=${cookiesObj?.authToken ?: token}" },
                profileId = profileId,
                refreshToken = refreshToken
            )
        }
    }

    suspend fun fetchAclUser(cookie: String, profileId: Long): ProfileData? = withContext(Dispatchers.IO) {
        if (profileId == 0L) return@withContext null
        val url = "$EPOS_BASE/acl/api/users".toHttpUrl().newBuilder()
            .addQueryParameter("ids", profileId.toString())
            .build()

        runCatching { executeGet<List<ProfileData>>(url.toString(), cookie).firstOrNull() }.getOrNull()
    }

    suspend fun fetchStudents(cookie: String, profileId: Long): List<StudentData> = withContext(Dispatchers.IO) {
        val url = "$EPOS_BASE/core/api/student_profiles".toHttpUrl().newBuilder()
            .apply {
                if (profileId != 0L) {
                    addQueryParameter("user_profile_id", profileId.toString())
                }
            }
            .addQueryParameter("by_user", "true")
            .addQueryParameter("with_groups", "true")
            .build()

        executeGet(url.toString(), cookie)
    }

    suspend fun fetchPeriodSchedules(cookie: String, studentId: Int): List<PeriodSchedule> = withContext(Dispatchers.IO) {
        val url = "$EPOS_BASE/core/api/periods_schedules".toHttpUrl().newBuilder()
            .addQueryParameter("student_profile_id", studentId.toString())
            .build()

        runCatching { executeGet<List<PeriodSchedule>>(url.toString(), cookie) }.getOrDefault(emptyList())
    }

    suspend fun fetchProgress(
        cookie: String,
        studentId: Int,
        academicYearId: Int?
    ): List<ProgressSubject> = withContext(Dispatchers.IO) {
        val url = "$EPOS_BASE/reports/api/progress/json".toHttpUrl().newBuilder()
            .addQueryParameter("student_profile_id", studentId.toString())
            .apply {
                if (academicYearId != null) {
                    addQueryParameter("academic_year_id", academicYearId.toString())
                }
            }
            .build()

        executeGet(url.toString(), cookie)
    }

    suspend fun fetchMarksByStudent(
        cookie: String,
        studentId: Int,
        fromDateDdMmYyyy: String,
        toDateDdMmYyyy: String
    ): List<DiaryMarkModel> = withContext(Dispatchers.IO) {
        val url = "$EPOS_BASE/core/api/marks".toHttpUrl().newBuilder()
            .addQueryParameter("created_at_from", fromDateDdMmYyyy)
            .addQueryParameter("created_at_to", toDateDdMmYyyy)
            .addQueryParameter("student_profile_id", studentId.toString())
            .addQueryParameter("page", "1")
            .addQueryParameter("per_page", "500")
            .build()

        runCatching { executeGet<List<DiaryMarkModel>>(url.toString(), cookie) }.getOrDefault(emptyList())
    }

    suspend fun fetchSchedule(
        cookie: String,
        studentId: Int,
        fromDate: String,
        toDate: String,
        groupIdsCsv: String
    ): List<ScheduleItem> = withContext(Dispatchers.IO) {
        val url = "$EPOS_BASE/jersey/api/schedule_items".toHttpUrl().newBuilder()
            .addQueryParameter("per_page", "200")
            .addQueryParameter("from", fromDate)
            .addQueryParameter("to", toDate)
            .addQueryParameter("student_profile_id", studentId.toString())
            .apply {
                if (groupIdsCsv.isNotBlank()) {
                    addQueryParameter("group_id", groupIdsCsv)
                }
            }
            .addQueryParameter("with_lesson_info", "1")
            .addQueryParameter("with_course_calendar_info", "true")
            .addQueryParameter("with_group_class_subject_info", "true")
            .addQueryParameter("with_rooms_info", "true")
            .build()

        executeGet(url.toString(), cookie)
    }

    suspend fun fetchHomeworks(
        cookie: String,
        studentId: Int,
        fromDateDdMmYyyy: String,
        toDateDdMmYyyy: String
    ): List<HomeworkResponseItem> = withContext(Dispatchers.IO) {
        val url = "$EPOS_BASE/core/api/student_homeworks".toHttpUrl().newBuilder()
            .addQueryParameter("student_profile_id", studentId.toString())
            .addQueryParameter("page", "1")
            .addQueryParameter("per_page", "200")
            .addQueryParameter("begin_date", fromDateDdMmYyyy)
            .addQueryParameter("end_date", toDateDdMmYyyy)
            .addQueryParameter("begin_prepared_date", fromDateDdMmYyyy)
            .addQueryParameter("end_prepared_date", toDateDdMmYyyy)
            .build()

        executeGet(url.toString(), cookie)
    }

    private inline fun <reified T> executeGet(url: String, cookie: String): T {
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("cookie", cookie)
            .get()
            .build()

        http.newCall(request).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            Log.d("EposYou", "GET $url -> ${resp.code} (${body.length} chars)")
            if (!resp.isSuccessful) {
                Log.e("EposYou", "ERR $url -> ${resp.code}: ${body.take(300)}")
                throw EposApiException(resp.code, "HTTP ${resp.code}: ${body.take(120)}")
            }
            return try {
                json.decodeFromString(body)
            } catch (e: Exception) {
                Log.e("EposYou", "JSON ERR $url: ${e.message}\nBODY: ${body.take(500)}")
                throw e
            }
        }
    }
}
