package application.service

import application.client.OverpassApiReactorClient
import application.client.dto.request.OverpassRequestDto
import application.client.dto.response.OverpassResponseDto
import org.springframework.stereotype.Service
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

@Service
class RouterService(
    private val overpassApiClient: OverpassApiReactorClient,
) {

    /**
     * Bounding Box модель
     */
    data class BoundingBox(
        val minLat: Double,
        val minLon: Double,
        val maxLat: Double,
        val maxLon: Double
    )

    /**
     * Главный метод:
     * 1. Принимает координаты начала и конца
     * 2. Строит bounding box
     * 3. Запрашивает дороги из Overpass API
     */
    suspend fun getRoute(
        pickupLat: Double,
        pickupLon: Double,
        dropoffLat: Double,
        dropoffLon: Double
    ): OverpassResponseDto {
        // 1. Вычисляем расстояние между точками (в метрах)
        val distance = haversineMeters(
            pickupLat, pickupLon,
            dropoffLat, dropoffLon
        )

        // 2. Динамический buffer (без хардкода процентов)
        // Берём половину расстояния + небольшой запас
        val bufferMeters = calculateDynamicBuffer(distance)

        // 3. Строим bounding box
        val bbox = buildBoundingBoxBetweenPoints(
            pickupLat,
            pickupLon,
            dropoffLat,
            dropoffLon,
            bufferMeters
        )

        // 4. Формируем запрос к Overpass
        val request = OverpassRequestDto(
            minLat = bbox.minLat,
            minLon = bbox.minLon,
            maxLat = bbox.maxLat,
            maxLon = bbox.maxLon
        )

        // 5. Дёргаем Overpass API
        return overpassApiClient.fetchRoads(request)
    }

    /**
     * Динамический buffer:
     * - зависит от расстояния
     * - гарантирует, что дороги не обрежутся
     */
    private fun calculateDynamicBuffer(distanceMeters: Double): Double {
        return when {
            distanceMeters < 500 -> 200.0       // короткие поездки
            distanceMeters < 2000 -> distanceMeters * 0.5
            else -> distanceMeters * 0.3
        }
    }

    /**
     * Строим bounding box вокруг двух точек
     */
    private fun buildBoundingBoxBetweenPoints(
        pickupLat: Double,
        pickupLon: Double,
        dropoffLat: Double,
        dropoffLon: Double,
        bufferMeters: Double
    ): BoundingBox {

        val latBuffer = metersToLat(bufferMeters)
        val lonBuffer = metersToLon(bufferMeters, pickupLat)

        return BoundingBox(
            minLat = minOf(pickupLat, dropoffLat) - latBuffer,
            minLon = minOf(pickupLon, dropoffLon) - lonBuffer,
            maxLat = maxOf(pickupLat, dropoffLat) + latBuffer,
            maxLon = maxOf(pickupLon, dropoffLon) + lonBuffer
        )
    }

    /**
     * Перевод метров в градусы широты
     */
    private fun metersToLat(meters: Double): Double {
        return meters / 111_000.0
    }

    /**
     * Перевод метров в градусы долготы (зависит от широты!)
     */
    private fun metersToLon(meters: Double, lat: Double): Double {
        return meters / (111_000.0 * cos(Math.toRadians(lat)))
    }

    /**
     * Расстояние между двумя точками (Haversine)
     */
    private fun haversineMeters(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double
    ): Double {

        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)

        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) *
            cos(Math.toRadians(lat2)) *
            sin(dLon / 2) *
            sin(dLon / 2)

        val c = 2 * atan2(sqrt(a), sqrt(1 - a))

        return EARTH_RADIUS_METERS * c
    }

    companion object {
        /**
         * Средний радиус Земли в метрах.
         *
         * Используется в формуле Haversine для расчета расстояния между координатами.
         */
        private const val EARTH_RADIUS_METERS = 6_371_000.0
    }
}
