package application.controller.dto.request

data class RoutePredictionRequestDto(
    val pickupLat: Double,
    val pickupLon: Double,
    val dropoffLat: Double,
    val dropoffLon: Double,
)