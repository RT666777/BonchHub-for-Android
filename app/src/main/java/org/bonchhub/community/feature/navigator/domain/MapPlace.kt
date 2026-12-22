package org.bonchhub.community.feature.navigator.domain

enum class PlaceGroup(val key: String, val searchKeywords: List<String>) {
    FOOD("food", listOf("поесть", "еда", "столовая", "буфет", "кафе", "перекусить", "магазин")),
    RESTROOM("restroom", listOf("туалет", "уборная", "санузел", "wc")),
    COWORKING("coworking", listOf("коворкинг", "поработать", "позаниматься")),
    LIBRARY("library", listOf("библиотека", "книги")),
    CLASSROOM("classroom", listOf("аудитория", "учебная")),
    TRANSIT("transit", listOf("лестница", "лифт")),
    SPORT("sport", listOf("спорт", "спортзал", "физкультура")),
    STUDENT("student", listOf("студсовет", "студенческий", "клуб")),
    STUDENT_OFFICE("studentOffice", listOf("справка", "стипендия", "отдел кадров", "договор", "медпункт")),
    LAB("lab", listOf("лаборатория", "нии")),
    MUSEUM("museum", listOf("музей")),
    DEPARTMENT("department", listOf("кафедра")),
    DEANERY("deanery", listOf("деканат", "факультет", "институт")),
    ADMINISTRATION("administration", listOf("отдел", "управление", "ректорат")),
    ENTRANCE("entrance", listOf("вход", "выход", "проходная", "турникет")),
    OTHER("other", emptyList()),
    ;

    companion object {
        private val byKey = entries.associateBy(PlaceGroup::key)

        fun of(key: String?): PlaceGroup? = key?.let(byKey::get)
    }
}

data class PlaceCategory(
    val key: String,
    val title: String,
    val color: Int,
    val paintsRooms: Boolean,
)

data class PlaceLabel(
    val text: String,
    val point: MapPoint,
    val size: Float,
    val isRotated: Boolean,
)

data class PlaceLogo(
    val lightAsset: String,
    val darkAsset: String,
    val scale: Float,
)

data class PlaceContacts(
    val phone: String? = null,
    val email: String? = null,
    val website: String? = null,
    val telegram: String? = null,
) {
    val isEmpty: Boolean get() = phone == null && email == null && website == null && telegram == null
}

data class PlacePerson(
    val name: String,
    val position: String?,
    val email: String?,
    val phones: List<String>,
    val hours: String?,
    val breakTime: String?,
    val page: String?,
) {
    val isUnreachable: Boolean get() = phones.isEmpty() && email == null && page == null
}

data class PlaceInfo(
    val description: String? = null,
    val aliases: List<String> = emptyList(),
    val hours: PlaceHours = PlaceHours.None,
    val contacts: PlaceContacts = PlaceContacts(),
    val people: List<PlacePerson> = emptyList(),
)

class MapPlace(
    val node: MapNode,
    val group: PlaceGroup,
    val category: PlaceCategory?,
    val name: String?,
    val wing: Int?,
    val outline: PlaceOutline?,
    val label: PlaceLabel?,
    val logo: PlaceLogo?,
    val info: PlaceInfo,
    val amenity: Amenity?,
) {
    val id: MapNodeId get() = node.id
    val floor: Floor get() = node.floor

    val anchor: MapPoint get() = node.point

    val bounds: MapRect get() = outline?.bounds ?: MapRect.around(anchor)

    val center: MapPoint get() = outline?.bounds?.center ?: anchor

    val roomNumber: String? get() = (node.kind as? NodeKind.Room)?.number

    val roomNumberText: String?
        get() {
            val room = node.kind as? NodeKind.Room ?: return null
            return label?.text ?: room.numberText
        }

    fun copy(
        group: PlaceGroup = this.group,
        name: String? = this.name,
        info: PlaceInfo = this.info,
    ): MapPlace = MapPlace(
        node = node,
        group = group,
        category = category,
        name = name,
        wing = wing,
        outline = outline,
        label = label,
        logo = logo,
        info = info,
        amenity = amenity,
    )

    override fun equals(other: Any?): Boolean = other is MapPlace && other.id == id

    override fun hashCode(): Int = id.hashCode()

    override fun toString(): String = "MapPlace(${id.value})"
}

val NodeKind.Room.numberText: String get() = wing?.let { "$number/$it" } ?: number
