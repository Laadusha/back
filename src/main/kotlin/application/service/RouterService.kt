package application.service

import application.client.OverpassApiReactorClient
import application.client.dto.request.OverpassRequestDto
import application.client.dto.response.OverpassResponseDto
import application.service.GeoUtils.haversineMeters
import org.springframework.stereotype.Service
import kotlin.math.cos

/**
 * Сервис маршрутизации, отвечающий за получение дорожного графа
 * из OpenStreetMap через Overpass API.
 *
 * Основные обязанности:
 * - расчет расстояния между точками
 * - построение bounding box вокруг маршрута
 * - формирование запроса к Overpass API
 * - получение дорожных данных (ways и nodes)
 *
 * Данный сервис не строит маршрут напрямую, а возвращает "сырой" граф дорог.
 */
@Service
class RouterService(
    /**
     * HTTP клиент для взаимодействия с Overpass API.
     *
     * Инкапсулирует:
     * - формирование запроса
     * - выполнение HTTP вызова
     * - десериализацию ответа
     */
    private val overpassApiClient: OverpassApiReactorClient,
) {

    /**
     * Модель прямоугольной области (Bounding Box).
     *
     * Используется для ограничения географического запроса.
     *
     * Overpass API возвращает только те дороги,
     * которые попадают внутрь данного прямоугольника.
     *
     * Поля:
     * - minLat минимальная широта (юг)
     * - minLon минимальная долгота (запад)
     * - maxLat максимальная широта (север)
     * - maxLon максимальная долгота (восток)
     */
    data class BoundingBox(
        val minLat: Double,
        val minLon: Double,
        val maxLat: Double,
        val maxLon: Double
    )

    /**
     * Основной метод сервиса.
     *
     * Выполняет полный pipeline:
     *
     * 1. Вычисляет расстояние между точками (по воздуху)
     * 2. Рассчитывает динамический buffer
     * 3. Строит bounding box
     * 4. Формирует запрос к Overpass API
     * 5. Получает дорожный граф
     *
     * @param pickupLat широта точки посадки
     * @param pickupLon долгота точки посадки
     * @param dropoffLat широта точки высадки
     * @param dropoffLon долгота точки высадки
     *
     * @return OverpassResponseDto содержащий:
     * - nodes (координаты)
     * - ways (дороги)
     */
    suspend fun getRoute(
        pickupLat: Double,
        pickupLon: Double,
        dropoffLat: Double,
        dropoffLon: Double
    ): OverpassResponseDto {

        /**
         * Шаг 1. Расчет расстояния между точками по формуле Haversine.
         *
         * Результат используется для:
         * - определения масштаба запроса
         * - вычисления buffer зоны
         */
        val distance = haversineMeters(
            pickupLat, pickupLon,
            dropoffLat, dropoffLon
        )

        /**
         * Шаг 2. Расчет динамического buffer.
         *
         * Buffer расширяет bounding box, чтобы:
         * - дороги не обрезались
         * - алгоритм маршрутизации имел альтернативные пути
         */
        val bufferMeters = calculateDynamicBuffer(distance)

        /**
         * Шаг 3. Построение bounding box.
         *
         * Bounding box охватывает:
         * - обе точки (start и end)
         * - дополнительную область вокруг них (buffer)
         */
        val bbox = buildBoundingBoxBetweenPoints(
            pickupLat,
            pickupLon,
            dropoffLat,
            dropoffLon,
            bufferMeters
        )

        /**
         * Шаг 4. Формирование DTO запроса к Overpass API.
         *
         * Включает координаты bounding box.
         */
        val request = OverpassRequestDto(
            minLat = bbox.minLat,
            minLon = bbox.minLon,
            maxLat = bbox.maxLat,
            maxLon = bbox.maxLon
        )

        /**
         * Шаг 5. Выполнение запроса к Overpass API.
         *
         * Возвращает полный набор дорожных данных внутри bounding box.
         */
        return overpassApiClient.fetchRoads(request)
    }

    /**
     * Вычисляет динамический buffer (в метрах).
     *
     * Buffer нужен для того, чтобы:
     * - избежать обрезания дорог
     * - включить альтернативные маршруты
     *
     * Логика:
     * - короткие расстояния фиксированный buffer
     * - средние расстояния пропорциональный buffer
     * - длинные расстояния уменьшенный коэффициент
     *
     * @param distanceMeters расстояние между точками
     * @return buffer в метрах
     */
//    private fun calculateDynamicBuffer(distanceMeters: Double): Double {
//        return when {
//            distanceMeters < 500 -> 200.0
//            distanceMeters < 2000 -> distanceMeters * 0.5
//            else -> distanceMeters * 0.3
//        }
//    }
    private fun calculateDynamicBuffer(distanceMeters: Double): Double {
        val rawBuffer = when {
            distanceMeters < 500 -> 50.0          // было 200
            distanceMeters < 2000 -> distanceMeters * 0.2  // было 0.5
            else -> distanceMeters * 0.1          // было 0.3
        }

        /**
         * Ограничение сверху (очень важно для Overpass)
         */
        return rawBuffer.coerceAtMost(300.0)
    }

    /**
     * Строит bounding box вокруг двух точек с учетом buffer.
     *
     * Алгоритм:
     * 1. Находит минимальные и максимальные координаты
     * 2. Добавляет buffer (в градусах)
     *
     * @param pickupLat широта старта
     * @param pickupLon долгота старта
     * @param dropoffLat широта финиша
     * @param dropoffLon долгота финиша
     * @param bufferMeters запас в метрах
     */
    private fun buildBoundingBoxBetweenPoints(
        pickupLat: Double,
        pickupLon: Double,
        dropoffLat: Double,
        dropoffLon: Double,
        bufferMeters: Double
    ): BoundingBox {

        /**
         * Перевод buffer из метров в градусы широты.
         */
        val latBuffer = metersToLat(bufferMeters)

        /**
         * Перевод buffer из метров в градусы долготы.
         *
         * Важно:
         * долгота зависит от широты из-за кривизны Земли.
         */
        val lonBuffer = metersToLon(bufferMeters, pickupLat)

        return BoundingBox(
            minLat = minOf(pickupLat, dropoffLat) - latBuffer,
            minLon = minOf(pickupLon, dropoffLon) - lonBuffer,
            maxLat = maxOf(pickupLat, dropoffLat) + latBuffer,
            maxLon = maxOf(pickupLon, dropoffLon) + lonBuffer
        )
    }

    /**
     * Перевод метров в градусы широты.
     *
     * Приближение:
     * 1 градус широты ≈ 111 км
     *
     * @param meters расстояние в метрах
     * @return значение в градусах широты
     */
    private fun metersToLat(meters: Double): Double {
        return meters / METERS_PER_DEGREE_LATITUDE
    }

    /**
     * Перевод метров в градусы долготы.
     *
     * Важно:
     * длина градуса долготы уменьшается к полюсам.
     *
     * Формула учитывает косинус широты.
     *
     * @param meters расстояние в метрах
     * @param lat широта точки
     * @return значение в градусах долготы
     */
    private fun metersToLon(meters: Double, lat: Double): Double {
        return meters / (METERS_PER_DEGREE_LATITUDE * cos(Math.toRadians(lat)))
    }

    companion object {

        /**
         * Приблизительное количество метров в одном градусе широты.
         *
         * Используется для перевода расстояния из метров в градусы широты
         * при построении географических областей (например, bounding box).
         *
         * Основано на среднем значении:
         * 1° широты ≈ 111 км (111 000 метров)
         *
         * Важно:
         * - Это приближение, так как Земля не является идеальной сферой
         * - Для широты погрешность минимальна и допустима для задач маршрутизации
         *
         * Применяется в:
         * - функции metersToLat()
         * - расчете buffer зоны вокруг маршрута
         */
        private const val METERS_PER_DEGREE_LATITUDE = 111_000.0
    }
}