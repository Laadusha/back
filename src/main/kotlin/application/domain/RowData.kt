package application.domain

data class RowData(
    val distance: Double,
    val hour: Double,
    val day: Double,
    val pickupLat: Double,
    val pickupLon: Double,
    val dropoffLat: Double,
    val dropoffLon: Double,
    val travelTime: Double
)