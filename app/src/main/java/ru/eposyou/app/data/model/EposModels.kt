package ru.eposyou.app.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonPrimitive

@Serializable
data class SessionDto(
    @SerialName("id") val userId: Long = 0L,
    @SerialName("email") val email: String? = null,
    @SerialName("first_name") val firstName: String? = null,
    @SerialName("last_name") val lastName: String? = null,
    @SerialName("middle_name") val middleName: String? = null,
    @SerialName("authentication_token") val authenticationToken: String = "",
    @SerialName("profiles") val profiles: List<ProfileDto> = emptyList()
)

@Serializable
data class ProfileData(
    @SerialName("id") val id: Long = 0L,
    @SerialName("first_name") val firstName: String? = null,
    @SerialName("last_name") val lastName: String? = null,
    @SerialName("middle_name") val middleName: String? = null,
    @SerialName("profiles") val profiles: List<ProfileDto> = emptyList()
)

@Serializable
data class ProfileDto(
    @SerialName("id") val id: Long = 0L,
    @SerialName("type") val type: String? = null,
    @SerialName("agreement_accepted") val agreementAccepted: Boolean? = null,
    @SerialName("school") val school: SchoolDto? = null
)

@Serializable
data class SchoolDto(
    @SerialName("id") val id: Int = 0,
    @SerialName("name") val name: String? = null,
    @SerialName("short_name") val shortName: String? = null
)

@Serializable
data class LoginEomDto(
    @SerialName("authToken") val authToken: String = "",
    @SerialName("userId") val userId: Long = 0L,
    @SerialName("profileId") val profileId: Long = 0L
)

@Serializable
data class AuthResponse(
    @SerialName("redirect") val redirect: String? = null,
    @SerialName("mobile_token") val mobileToken: String? = null,
    @SerialName("cookies") val cookies: CookieData? = null
)

@Serializable
data class CookieData(
    @SerialName("profile_id") val profileId: String = "",
    @SerialName("long_token") val longToken: String = "",
    @SerialName("kc_token") val kcToken: String? = null,
    @SerialName("auth_token") val authToken: String = "",
    @SerialName("aid") val aid: String = "",
    @SerialName("is_auth") val isAuth: Boolean = false,
    @SerialName("from_sudir") val fromSudir: Boolean = false
) {
    fun toCookieHeader(): String = buildList {
        if (profileId.isNotBlank()) add("profile_id=$profileId")
        if (longToken.isNotBlank()) add("long_token=$longToken")
        if (!kcToken.isNullOrBlank()) add("kc_token=$kcToken")
        if (authToken.isNotBlank()) add("auth_token=$authToken")
        if (aid.isNotBlank()) add("aid=$aid")
        add("is_auth=$isAuth")
        add("from_sudir=$fromSudir")
    }.joinToString("; ")
}

@Serializable
data class StudentData(
    @SerialName("id") val id: Int = 0,
    @SerialName("school_id") val schoolId: Int = 0,
    @SerialName("user_id") val userId: Int = 0,
    @SerialName("user_name") val userName: String = "",
    @SerialName("short_name") val shortName: String = "",
    @SerialName("class_unit") val classUnit: ClassUnit? = null,
    @SerialName("groups") val groups: List<SchoolGroup> = emptyList()
)

@Serializable
data class SchoolGroup(
    @SerialName("id") val id: Int = 0,
    @SerialName("name") val name: String = ""
)

@Serializable
data class PeriodSchedule(
    @SerialName("id") val id: Int? = null,
    @SerialName("academic_year_id") val academicYearId: Int? = null,
    @SerialName("name") val name: String? = null
)

@Serializable
data class ClassUnit(
    @SerialName("id") val id: Int = 0,
    @SerialName("name") val name: String = ""
)

@Serializable
data class ProgressSubject(
    @SerialName("subject_name") val subjectName: String? = null,
    @SerialName("avg_five") val avgFive: JsonPrimitive? = null,
    @SerialName("year_mark") val yearMark: JsonPrimitive? = null,
    @SerialName("periods") val periods: List<MarkPeriod>? = null
) {
    val avgFiveText: String? get() = avgFive?.content?.takeIf { it.isNotBlank() && it != "null" }
    val yearMarkText: String? get() = yearMark?.content?.takeIf { it.isNotBlank() && it != "null" }
}

@Serializable
data class MarkPeriod(
    @SerialName("name") val name: String? = null,
    @SerialName("start") val start: String? = null,
    @SerialName("end") val end: String? = null,
    @SerialName("start_iso") val startIso: String? = null,
    @SerialName("end_iso") val endIso: String? = null,
    @SerialName("avg_five") val avgFive: JsonPrimitive? = null,
    @SerialName("final_mark") val finalMark: JsonPrimitive? = null,
    @SerialName("is_year_mark") val isYearMark: Boolean? = null,
    @SerialName("marks") val marks: List<MarkItem>? = null
) {
    val avgFiveText: String? get() = avgFive?.content?.takeIf { it.isNotBlank() && it != "null" }
    val finalMarkText: String? get() = finalMark?.content?.takeIf { it.isNotBlank() && it != "null" }
}

@Serializable
data class MarkItem(
    @SerialName("values") val values: List<MarkValue>? = null,
    @SerialName("weight") val weight: Int? = null,
    @SerialName("is_exam") val isExam: Boolean? = null,
    @SerialName("date") val date: String? = null,
    @SerialName("topic_name") val topicName: String? = null,
    @SerialName("control_form_name") val controlFormName: String? = null
) {
    /** Strictly 5-point scale only. */
    fun fiveDisplay(): String {
        val first = values?.firstOrNull() ?: return ""
        val fiveStr = first.five?.content?.takeIf { it.isNotBlank() && it != "null" }
        val origStr = first.original?.content?.takeIf { it.isNotBlank() && it != "null" }
        return fiveStr ?: origStr.orEmpty()
    }
}

@Serializable
data class MarkValue(
    @SerialName("five") val five: JsonPrimitive? = null,
    @SerialName("original") val original: JsonPrimitive? = null
)

@Serializable
data class DiaryMarkModel(
    @SerialName("id") val id: Int? = null,
    @SerialName("schedule_lesson_id") val scheduleLessonId: Int? = null,
    @SerialName("subject_id") val subjectId: Int? = null,
    @SerialName("date") val date: String? = null,
    @SerialName("values") val values: List<DiaryGradeSystem>? = null
) {
    fun fiveDisplay(): String {
        val grade = values?.firstOrNull()?.grade ?: return ""
        val fiveStr = grade.five?.content?.takeIf { it.isNotBlank() && it != "null" }
        val origStr = grade.original?.content?.takeIf { it.isNotBlank() && it != "null" }
        return fiveStr ?: origStr.orEmpty()
    }
}

@Serializable
data class DiaryGradeSystem(
    @SerialName("grade") val grade: MarkValue? = null
)

@Serializable
data class ScheduleItem(
    @SerialName("id") val id: Int = 0,
    @SerialName("day_number") val dayNumber: Int? = null,
    @SerialName("lesson_number") val lessonNumber: Int? = null,
    @SerialName("lesson_name") val lessonName: String? = null,
    @SerialName("subject_id") val subjectId: Int = 0,
    @SerialName("subject_name") val subjectName: String? = null,
    @SerialName("room_name") val roomName: String? = null,
    @SerialName("duration") val duration: Int? = null,
    @SerialName("iso_date_time") val isoDateTime: String? = null,
    @SerialName("lesson_type") val lessonType: String? = null,
    @SerialName("replaced") val replaced: Boolean? = null,
    @SerialName("cancelled") val cancelled: Boolean? = null,
    @SerialName("homeworks_to_give") val homeworksToGive: List<ScheduleHomework>? = null,
    @SerialName("homeworks_to_verify") val homeworksToVerify: List<ScheduleHomework>? = null
)

@Serializable
data class ScheduleHomework(
    @SerialName("id") val id: Int? = null,
    @SerialName("description") val description: String? = null,
    @SerialName("subject_name") val subjectName: String? = null
)

@Serializable
data class HomeworkResponseItem(
    @SerialName("id") val id: Int = 0,
    @SerialName("comment") val comment: String? = null,
    @SerialName("is_ready") val isReady: Boolean? = null,
    @SerialName("homework_entry") val homeworkEntry: HomeworkEntry? = null
)

@Serializable
data class HomeworkEntry(
    @SerialName("id") val id: Int? = null,
    @SerialName("description") val description: String? = null,
    @SerialName("duration") val duration: Int? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("homework") val homework: HomeworkMeta? = null
)

@Serializable
data class HomeworkMeta(
    @SerialName("id") val id: Int? = null,
    @SerialName("subject_id") val subjectId: Int? = null,
    @SerialName("subject_name") val subjectName: String? = null,
    @SerialName("subject") val subject: SubjectInfo? = null,
    @SerialName("date_assigned_on") val dateAssignedOn: String? = null,
    @SerialName("date_prepared_for") val datePreparedFor: String? = null
)

@Serializable
data class SubjectInfo(
    @SerialName("id") val id: Int? = null,
    @SerialName("name") val name: String? = null
)

@Serializable
data class PtpitGroup(
    @SerialName("id") val id: Int = 0,
    @SerialName("name") val name: String = "",
    @SerialName("child") val child: List<PtpitGroup> = emptyList()
)

@Serializable
data class PtpitTeacher(
    @SerialName("id") val id: Int = 0,
    @SerialName("surname") val surname: String? = null,
    @SerialName("name") val name: String? = null,
    @SerialName("second_name") val secondName: String? = null
)

@Serializable
data class PtpitLesson(
    @SerialName("id") val id: Int = 0,
    @SerialName("date") val date: String = "",
    @SerialName("num") val num: Int? = null,
    @SerialName("subgroup") val subgroup: Int? = null,
    @SerialName("room_name") val roomName: String? = null,
    @SerialName("subject_name") val subjectName: String? = null,
    @SerialName("index") val index: String? = null,
    @SerialName("time_start") val timeStart: String? = null,
    @SerialName("time_end") val timeEnd: String? = null,
    @SerialName("teacher_surname") val teacherSurname: String? = null,
    @SerialName("teacher_name") val teacherName: String? = null,
    @SerialName("teacher_secondname") val teacherSecondName: String? = null,
    @SerialName("teachers") val teachers: List<PtpitTeacher> = emptyList(),
    @SerialName("note") val note: String? = null,
    @SerialName("is_highlighted") val isHighlighted: Boolean? = null
) {
    fun teacherFullName(): String {
        val fromList = teachers.mapNotNull { t ->
            listOfNotNull(
                t.surname?.trim()?.takeIf(String::isNotEmpty),
                t.name?.trim()?.takeIf(String::isNotEmpty),
                t.secondName?.trim()?.takeIf(String::isNotEmpty)
            ).joinToString(" ").takeIf(String::isNotEmpty)
        }.distinct()
        if (fromList.isNotEmpty()) return fromList.joinToString(", ")
        return listOfNotNull(
            teacherSurname?.trim()?.takeIf(String::isNotEmpty),
            teacherName?.trim()?.takeIf(String::isNotEmpty),
            teacherSecondName?.trim()?.takeIf(String::isNotEmpty)
        ).joinToString(" ")
    }
}

private val SUBJECT_CODE_PREFIX_REGEX =
    Regex("""^\s*(?:[А-ЯЁA-Z]{1,6}(?:[.\s]+\d+)+)\.?\s*(?:[-–—]\s*)?""")

/** Strips leading curriculum index codes such as "ОП.07 ", "ООД.02 ", "МДК.05.02 ". */
fun cleanSubjectTitle(raw: String?): String {
    val base = raw.orEmpty()
        .replace("*Д*", "", ignoreCase = true)
        .trim()
    if (base.isEmpty()) return ""
    val stripped = SUBJECT_CODE_PREFIX_REGEX.replaceFirst(base, "").trim()
    return stripped.ifEmpty { base }
}
