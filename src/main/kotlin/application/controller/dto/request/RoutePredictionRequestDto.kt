package application.controller.dto.request

/**
 * DTO запроса для предсказания маршрута.
 *
 * Используется в:
 * RoutePredictionController
 *
 * Клиент передает:
 * - координаты точки посадки
 * - координаты точки высадки
 *
 * На основании этих данных backend:
 * - загружает дороги (Overpass API)
 * - строит граф
 * - рассчитывает веса ребер через ML
 * - находит оптимальный маршрут
 */
data class RoutePredictionRequestDto(

    /**
     * Широта точки посадки (pickup).
     *
     * Диапазон допустимых значений:
     * -90 .. 90
     *
     * Пример:
     * 43.238949 (Алматы)
     */
    val pickupLat: Double,

    /**
     * Долгота точки посадки (pickup).
     *
     * Диапазон:
     * -180 .. 180
     *
     * Пример:
     * 76.889709
     */
    val pickupLon: Double,

    /**
     * Широта точки высадки (dropoff).
     *
     * Диапазон:
     * -90 .. 90
     */
    val dropoffLat: Double,

    /**
     * Долгота точки высадки (dropoff).
     *
     * Диапазон:
     * -180 .. 180
     */
    val dropoffLon: Double,
)