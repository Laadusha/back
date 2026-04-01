package application.controller.dto.response

data class RoutePredictionResponseDto(
    val estimatedTime: Double,              // время в секундах/минутах
    val distanceMeters: Double,             // общая дистанция
    val path: List<PointDto>                // маршрут (полилиния)
)

data class PointDto(
    val lat: Double,
    val lon: Double
)