package application.client.dto.response

data class OverpassResponseDto(val elements: List<ElementDto>)

data class ElementDto(
    val type: String,
    val id: Long,
    val lat: Double?,
    val lon: Double?,
    val nodes: List<Long>?,
    val tags: Map<String, String>? = null
)