package ru.eposyou.app.data.local

import android.content.Context
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import ru.eposyou.app.data.model.ProfileDto

enum class ThemeMode { SYSTEM, LIGHT, DARK }

enum class FontChoice(val label: String) {
    SYSTEM("Системный"),
    ARIAL_BLACK("Arial Black"),
    CUSTOM("Свой шрифт (.ttf / .otf)")
}

data class UserSession(
    val authenticationToken: String,
    val eposCookie: String,
    val userId: Long,
    val profileId: Long,
    val studentProfileId: Int,
    val fioShort: String,
    val fioFull: String = "",
    val schoolName: String,
    val className: String,
    val groupIdsCsv: String = "",
    val academicYearId: Int? = null,
    val profiles: List<ProfileDto> = emptyList()
)

data class AppPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val hideNavLabels: Boolean = false,
    val newYear2027: Boolean = false,
    val cardCornerRadiusDp: Int = 28,
    val compactCards: Boolean = false,
    val showMarkWeights: Boolean = true,
    val liquidNavAnimation: Boolean = true,
    val fontChoice: FontChoice = FontChoice.SYSTEM,
    val customFontPath: String? = null,
    val customFontName: String? = null,
    val ptpitGroupId: Int? = null,
    val ptpitGroupName: String? = null
)

class SessionStore(context: Context) {
    private val prefs = context.getSharedPreferences("epos_you_prefs", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    fun loadSession(): UserSession? {
        val cookie = prefs.getString("epos_cookie", null) ?: return null
        val authToken = prefs.getString("auth_token", null) ?: return null
        val profileId = prefs.getLong("profile_id", 0L)
        val studentId = prefs.getInt("student_profile_id", 0)
        if (cookie.isBlank() || profileId == 0L || studentId == 0) return null

        val profilesJson = prefs.getString("profiles_json", null)
        val profiles = profilesJson?.let {
            runCatching { json.decodeFromString<List<ProfileDto>>(it) }.getOrNull()
        }.orEmpty()

        val yearVal = prefs.getInt("academic_year_id", 0)
        return UserSession(
            authenticationToken = authToken,
            eposCookie = cookie,
            userId = prefs.getLong("user_id", 0L),
            profileId = profileId,
            studentProfileId = studentId,
            fioShort = prefs.getString("fio_short", "") ?: "",
            fioFull = prefs.getString("fio_full", "") ?: "",
            schoolName = prefs.getString("school_name", "") ?: "",
            className = prefs.getString("class_name", "") ?: "",
            groupIdsCsv = prefs.getString("group_ids_csv", "") ?: "",
            academicYearId = if (yearVal != 0) yearVal else null,
            profiles = profiles
        )
    }

    fun saveSession(session: UserSession) {
        prefs.edit()
            .putString("auth_token", session.authenticationToken)
            .putString("epos_cookie", session.eposCookie)
            .putLong("user_id", session.userId)
            .putLong("profile_id", session.profileId)
            .putInt("student_profile_id", session.studentProfileId)
            .putString("fio_short", session.fioShort)
            .putString("fio_full", session.fioFull)
            .putString("school_name", session.schoolName)
            .putString("class_name", session.className)
            .putString("group_ids_csv", session.groupIdsCsv)
            .putInt("academic_year_id", session.academicYearId ?: 0)
            .putString("profiles_json", json.encodeToString(session.profiles))
            .apply()
    }

    fun clearSession() {
        prefs.edit()
            .remove("auth_token")
            .remove("epos_cookie")
            .remove("user_id")
            .remove("profile_id")
            .remove("student_profile_id")
            .remove("fio_short")
            .remove("fio_full")
            .remove("school_name")
            .remove("class_name")
            .remove("group_ids_csv")
            .remove("academic_year_id")
            .remove("profiles_json")
            .apply()
    }

    fun loadPreferences(): AppPreferences {
        val theme = runCatching {
            ThemeMode.valueOf(prefs.getString("theme_mode", ThemeMode.SYSTEM.name) ?: ThemeMode.SYSTEM.name)
        }.getOrDefault(ThemeMode.SYSTEM)
        val font = runCatching {
            FontChoice.valueOf(prefs.getString("font_choice", FontChoice.SYSTEM.name) ?: FontChoice.SYSTEM.name)
        }.getOrDefault(FontChoice.SYSTEM)

        val ptpitId = prefs.getInt("ptpit_group_id", 0)
        return AppPreferences(
            themeMode = theme,
            dynamicColor = prefs.getBoolean("dynamic_color", true),
            hideNavLabels = prefs.getBoolean("hide_nav_labels", false),
            newYear2027 = prefs.getBoolean("new_year_2027", false),
            cardCornerRadiusDp = prefs.getInt("card_corner_radius_dp", 28).coerceIn(8, 36),
            compactCards = prefs.getBoolean("compact_cards", false),
            showMarkWeights = prefs.getBoolean("show_mark_weights", true),
            liquidNavAnimation = prefs.getBoolean("liquid_nav_animation", true),
            fontChoice = font,
            customFontPath = prefs.getString("custom_font_path", null),
            customFontName = prefs.getString("custom_font_name", null),
            ptpitGroupId = if (ptpitId != 0) ptpitId else null,
            ptpitGroupName = prefs.getString("ptpit_group_name", null)
        )
    }

    fun savePreferences(appPrefs: AppPreferences) {
        prefs.edit()
            .putString("theme_mode", appPrefs.themeMode.name)
            .putBoolean("dynamic_color", appPrefs.dynamicColor)
            .putBoolean("hide_nav_labels", appPrefs.hideNavLabels)
            .putBoolean("new_year_2027", appPrefs.newYear2027)
            .putInt("card_corner_radius_dp", appPrefs.cardCornerRadiusDp)
            .putBoolean("compact_cards", appPrefs.compactCards)
            .putBoolean("show_mark_weights", appPrefs.showMarkWeights)
            .putBoolean("liquid_nav_animation", appPrefs.liquidNavAnimation)
            .putString("font_choice", appPrefs.fontChoice.name)
            .putString("custom_font_path", appPrefs.customFontPath)
            .putString("custom_font_name", appPrefs.customFontName)
            .putInt("ptpit_group_id", appPrefs.ptpitGroupId ?: 0)
            .putString("ptpit_group_name", appPrefs.ptpitGroupName)
            .apply()
    }

    fun loadMarksSnapshot(): String? = prefs.getString("marks_snapshot_json", null)

    fun saveMarksSnapshot(snapshotJson: String) {
        prefs.edit().putString("marks_snapshot_json", snapshotJson).apply()
    }
}
