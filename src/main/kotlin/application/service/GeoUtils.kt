package application.service

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

object GeoUtils {

    /**
     * Средний радиус Земли в метрах.
     *
     * Используется в геодезических расчетах.
     */
    private const val EARTH_RADIUS_METERS = 6_371_000.0

    /**
     * Расчет расстояния между двумя координатами по формуле Haversine.
     *
     * Учитывает кривизну Земли.
     *
     * Используется для:
     * - оценки расстояния между точками
     * - определения масштаба запроса
     *
     * @return расстояние в метрах
     */
    fun haversineMeters(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double
    ): Double {

        /**
         * Разница координат в радианах.
         */
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)

        /**
         * Основная формула Haversine.
         */
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) *
            cos(Math.toRadians(lat2)) *
            sin(dLon / 2) *
            sin(dLon / 2)

        /**
         * Угловое расстояние.
         */
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))

        /**
         * Перевод в метры через радиус Земли.
         */
        return EARTH_RADIUS_METERS * c
    }
}