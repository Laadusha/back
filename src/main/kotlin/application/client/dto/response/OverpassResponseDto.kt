package application.client.dto.response

/**
 * DTO ответа от Overpass API.
 *
 * Представляет корневой объект JSON ответа.
 *
 * Структура ответа Overpass:
 * {
 *   "elements": [ ... ]
 * }
 *
 * Где elements содержит:
 * - nodes (точки)
 * - ways (дороги)
 */
data class OverpassResponseDto(

    /**
     * Список элементов карты.
     *
     * Может содержать:
     * - type = "node"
     * - type = "way"
     */
    val elements: List<ElementDto>
)

/**
 * Универсальный элемент Overpass API.
 *
 * Один объект может быть:
 * - узлом (node)
 * - дорогой (way)
 *
 * Используется при построении графа дорог.
 */
data class ElementDto(

    /**
     * Тип элемента.
     *
     * Возможные значения:
     * - "node" — точка с координатами
     * - "way" — дорога (список node id)
     */
    val type: String,

    /**
     * Уникальный идентификатор элемента в OSM.
     */
    val id: Long,

    /**
     * Широта.
     *
     * Используется только для type = "node".
     *
     * Для "way" всегда null.
     */
    val lat: Double?,

    /**
     * Долгота.
     *
     * Используется только для type = "node".
     *
     * Для "way" всегда null.
     */
    val lon: Double?,

    /**
     * Список id узлов (node), которые образуют дорогу.
     *
     * Используется только для type = "way".
     *
     * Пример:
     * [123, 456, 789]
     *
     * Это означает:
     * node(123) → node(456) → node(789)
     */
    val nodes: List<Long>?,

    /**
     * Дополнительные атрибуты (метаданные).
     *
     * Пример:
     * - "highway" = "residential"
     * - "name" = "Main Street"
     * - "oneway" = "yes"
     *
     * Может использоваться для:
     * - фильтрации дорог
     * - учета одностороннего движения
     * - определения типа дороги
     */
    val tags: Map<String, String>? = null
)