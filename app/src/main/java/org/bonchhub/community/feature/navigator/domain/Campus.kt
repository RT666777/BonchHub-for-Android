package org.bonchhub.community.feature.navigator.domain

enum class Campus(val key: String) {
    BOLSHEVIKOV("b22"),

    MOIKA("m61"),
    ;

    val hasServerOverlay: Boolean get() = this == BOLSHEVIKOV

    val graphAsset: String get() = "navigator/${key}_graph.json"

    val placesAsset: String get() = "navigator/${key}_places.json"

    fun planAsset(floor: Floor): String = "navigator/${key}_floor_${floor.number}_plan.json"

    companion object {
        fun of(key: String?): Campus? = entries.firstOrNull { it.key == key }
    }
}
