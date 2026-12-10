package com.nexusvr.app.vr.environment

/**
 * One selectable VR environment. [kind] PROCEDURAL_GRADIENT environments are
 * honest placeholders (gradient + optional starfield skybox) for the modeled
 * scenes in the full spec (luxury apartment, cyberpunk city, etc.) — those
 * require real 3D/photographic assets this project doesn't ship. EQUIRECT_PHOTO
 * is fully real: any 2:1 panorama the user imports is mapped onto a sphere.
 */
data class Environment(
    val id: String,
    val displayName: String,
    val kind: Kind,
    val topColor: FloatArray = floatArrayOf(0f, 0f, 0f),
    val bottomColor: FloatArray = floatArrayOf(0f, 0f, 0f),
    val starfield: Boolean = false
) {
    enum class Kind { PROCEDURAL_GRADIENT, EQUIRECT_PHOTO }

    override fun equals(other: Any?): Boolean = other is Environment && other.id == id
    override fun hashCode(): Int = id.hashCode()
}

object EnvironmentCatalog {
    val DARK_ROOM = Environment(
        id = "dark_room",
        displayName = "Dark Room",
        kind = Environment.Kind.PROCEDURAL_GRADIENT,
        topColor = floatArrayOf(0.02f, 0.02f, 0.03f),
        bottomColor = floatArrayOf(0.0f, 0.0f, 0.0f)
    )

    val MINIMALIST_STUDIO = Environment(
        id = "minimalist_studio",
        displayName = "Minimalist Studio",
        kind = Environment.Kind.PROCEDURAL_GRADIENT,
        topColor = floatArrayOf(0.78f, 0.78f, 0.8f),
        bottomColor = floatArrayOf(0.55f, 0.55f, 0.58f)
    )

    val SPACE_STATION = Environment(
        id = "space",
        displayName = "Space",
        kind = Environment.Kind.PROCEDURAL_GRADIENT,
        topColor = floatArrayOf(0.01f, 0.01f, 0.04f),
        bottomColor = floatArrayOf(0.03f, 0.02f, 0.08f),
        starfield = true
    )

    val OCEAN = Environment(
        id = "ocean",
        displayName = "Ocean",
        kind = Environment.Kind.PROCEDURAL_GRADIENT,
        topColor = floatArrayOf(0.4f, 0.72f, 0.95f),
        bottomColor = floatArrayOf(0.02f, 0.12f, 0.28f)
    )

    val MOUNTAIN = Environment(
        id = "mountain",
        displayName = "Mountain Landscape",
        kind = Environment.Kind.PROCEDURAL_GRADIENT,
        topColor = floatArrayOf(0.55f, 0.75f, 0.95f),
        bottomColor = floatArrayOf(0.85f, 0.88f, 0.9f)
    )

    val ALL_BUILTIN = listOf(DARK_ROOM, MINIMALIST_STUDIO, SPACE_STATION, OCEAN, MOUNTAIN)

    fun byId(id: String): Environment = ALL_BUILTIN.find { it.id == id } ?: DARK_ROOM

    fun customPanorama(uri: String): Environment = Environment(
        id = "custom:$uri",
        displayName = "Custom Photo",
        kind = Environment.Kind.EQUIRECT_PHOTO
    )
}
