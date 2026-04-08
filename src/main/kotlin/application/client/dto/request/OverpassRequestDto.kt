package application.client.dto.request

/**
 * DTO запроса к Overpass API.
 *
 * Представляет bounding box (прямоугольную область),
 * в пределах которой будет выполняться поиск дорог.
 *
 * Используется в:
 * - OverpassApiReactorClient
 * - RouterService
 *
 * Формирует часть Overpass QL запроса:
 * (minLat, minLon, maxLat, maxLon)
 */
data class OverpassRequestDto(

    /**
     * Минимальная широта (нижняя граница области).
     *
     * Определяет южную границу bounding box.
     *
     * Диапазон:
     * -90 .. 90
     */
    val minLat: Double,

    /**
     * Минимальная долгота (левая граница области).
     *
     * Определяет западную границу bounding box.
     *
     * Диапазон:
     * -180 .. 180
     */
    val minLon: Double,

    /**
     * Максимальная широта (верхняя граница области).
     *
     * Определяет северную границу bounding box.
     *
     * Диапазон:
     * -90 .. 90
     */
    val maxLat: Double,

    /**
     * Максимальная долгота (правая граница области).
     *
     * Определяет восточную границу bounding box.
     *
     * Диапазон:
     * -180 .. 180
     */
    val maxLon: Double,
)