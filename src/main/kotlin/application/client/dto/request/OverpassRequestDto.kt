package application.client.dto.request

data class OverpassRequestDto(
    val minLat: Double,
    val minLon: Double,
    val maxLat: Double,
    val maxLon: Double,
)