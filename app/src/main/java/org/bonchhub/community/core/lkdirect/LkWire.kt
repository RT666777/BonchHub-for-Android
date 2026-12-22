package org.bonchhub.community.core.lkdirect

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class LkFileLink(
    @SerialName("file_name") val fileName: String,
    @SerialName("file_url") val fileUrl: String,
)

@Serializable
data class LkMessage(
    val id: String,
    val date: String,
    val time: String,
    val subject: String,
    val sender: String,
    val fileName: String?,
    val fileLink: String?,
    val files: List<LkFileLink>,
    val content: String,
)

@Serializable
data class LkRecipient(val id: String, val name: String)

@Serializable
data class LkAttestationTerm(
    val value: String,
    val label: String,
    @SerialName("is_selected") val isSelected: Boolean,
)

@Serializable
data class LkAttestationEntry(
    val index: String,
    val discipline: String,
    val grade: String,
    val reason: String,
    val teacher: String,
)

@Serializable
data class LkAttestationSection(val title: String, val entries: List<LkAttestationEntry>)

@Serializable
data class LkAttestations(
    val terms: List<LkAttestationTerm>,
    @SerialName("attestations") val sections: List<LkAttestationSection>,
)

@Serializable
data class LkStudyPlanRow(
    val course: Int,
    val semester: Int,
    val code: String,
    val name: String,
    @SerialName("hours_total") val hoursTotal: Int?,
    @SerialName("hours_audit") val hoursAudit: Int?,
    val exam: Boolean,
    val zachet: Boolean,
    @SerialName("zachet_with_grade") val zachetWithGrade: Boolean,
    @SerialName("course_project") val courseProject: Boolean,
    @SerialName("course_work") val courseWork: Boolean,
)

@Serializable
data class LkZachetkaRow(
    val course: Int,
    val semester: Int,
    val name: String,
    val hours: Int?,
    val control: String,
    val grade: String,
    @SerialName("grade_value") val gradeValue: Int?,
    val teachers: List<String>,
    val date: String?,
)

data class LkUchGrafikRow(val course: Int, val semester: Int, val name: String)

@Serializable
data class LkGroupFileEntry(
    val id: String,
    val sender: String,
    val date: String,
    val time: String,
    val subject: String,
    val message: String,
    @SerialName("message_markdown") val messageMarkdown: String?,
    val files: List<LkFileLink>,
    val source: String,
)

@Serializable
data class LkJournalMark(val date: String, val subject: String, val mark: String)

sealed interface LkAttendanceState {
    data object Open : LkAttendanceState
    data class Pending(val opensAt: String?) : LkAttendanceState
    data class Marked(val time: String) : LkAttendanceState
    data object Unknown : LkAttendanceState
}

data class LkAttendanceSlot(
    val lessonDate: String?,
    val time: String,
    val subject: String,
    val type: String,
    val state: LkAttendanceState,
    val raspId: String?,
    val weekId: String?,
)

data class LkAvailableLesson(
    val raspId: String,
    val weekId: String,
    val subject: String,
    val time: String,
    val type: String?,
)

data class LkManualMark(val success: Boolean, val message: String, val time: String?)

data class LkAcademic(val course: Int?, val semester: Int?, val subjects: List<String>)
