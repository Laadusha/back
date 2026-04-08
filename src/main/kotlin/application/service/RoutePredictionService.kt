package application.service

import application.client.dto.response.OverpassResponseDto
import application.controller.dto.request.RoutePredictionRequestDto
import application.controller.dto.response.PointDto
import application.controller.dto.response.RoutePredictionResponseDto
import application.service.GeoUtils.haversineMeters
import application.service.model.ModelService
import org.springframework.stereotype.Service
import java.time.LocalDateTime
import java.util.*
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Сервис предсказания маршрута.
 *
 * Основная задача:
 * - получить граф дорог из RouterService (через Overpass API)
 * - преобразовать его в внутреннюю структуру Graph
 * - вычислить веса ребер с помощью ML модели
 * - найти оптимальный путь (по времени) через алгоритм Dijkstra
 * - вернуть результат клиенту
 *
 * В отличие от RouterService, данный сервис:
 * - работает уже с графом
 * - применяет ML для оценки времени
 * - строит финальный маршрут
 */
@Service
class RoutePredictionService(

    /**
     * ML сервис для предсказания времени прохождения ребра.
     */
    private val modelService: ModelService,

    /**
     * Сервис получения дорожного графа из Overpass API.
     */
    private val routerService: RouterService,
) {

    /**
     * Основной метод предсказания маршрута.
     *
     * Pipeline:
     * 1. Получение графа дорог (Overpass)
     * 2. Построение внутреннего графа
     * 3. Поиск ближайших узлов к точкам
     * 4. Расчет весов ребер через ML
     * 5. Поиск кратчайшего пути (Dijkstra)
     * 6. Подсчет дистанции
     * 7. Формирование ответа
     *
     * @param request входные координаты и параметры
     * @return RoutePredictionResponseDto
     */
    suspend fun predictRoute(request: RoutePredictionRequestDto): RoutePredictionResponseDto {

        /**
         * Шаг 1. Получаем граф дорог из Overpass API.
         *
         * Возвращает:
         * - nodes (координаты)
         * - ways (связи между узлами)
         */
        val overpass = routerService.getRoute(
            request.pickupLat,
            request.pickupLon,
            request.dropoffLat,
            request.dropoffLon
        )

        /**
         * Шаг 2. Преобразуем Overpass ответ в внутренний граф.
         */
        val graph = buildGraphFromOverpass(overpass)

        /**
         * Проверка на пустой граф.
         *
         * Возможна ситуация:
         * - Overpass не вернул данных
         * - координаты вне дорог
         */
        if (graph.nodes.isEmpty()) {
            error("Graph is empty — Overpass returned no data")
        }

        /**
         * Шаг 3. Находим ближайшие узлы к координатам пользователя.
         */
        val startNode = graph.findClosestNode(request.pickupLat, request.pickupLon)
        val endNode = graph.findClosestNode(request.dropoffLat, request.dropoffLon)

        /**
         * Шаг 4. Рассчитываем веса ребер (время) через ML модель.
         */
        graph.edges.forEach { edge ->
            edge.weight = calculateEdgeWeight(edge)
        }

        /**
         * Шаг 5. Запускаем алгоритм Дейкстры.
         *
         * Результат:
         * - путь (список узлов)
         * - общее время
         */
        val (path, totalTime) = dijkstra(graph, startNode.id, endNode.id)

        /**
         * Шаг 6. Считаем расстояние по маршруту.
         */
        val totalDistance = calculatePathDistance(graph, path)

        /**
         * Шаг 7. Формируем ответ.
         */
        return RoutePredictionResponseDto(
            estimatedTime = totalTime,
            distanceMeters = totalDistance,
            path = path.map { nodeId ->
                val node = graph.nodes[nodeId]!!
                PointDto(node.lat, node.lon)
            }
        )
    }

    /**
     * Расчет веса ребра (времени прохождения) через ML модель.
     *
     * Формируем признаки:
     * - расстояние (нормализованное)
     * - время суток
     * - день недели
     * - координаты начала и конца ребра
     *
     * @param edge ребро графа
     * @return предсказанное время
     */
    private fun calculateEdgeWeight(edge: Edge): Double {

        /**
         * Текущее время.
         */
        val now = LocalDateTime.now()

        /**
         * Нормализация времени:
         * - час в диапазон [0..1]
         * - день недели в диапазон [0..1]
         */
        val hour = now.hour / 24.0
        val day = now.dayOfWeek.value / 7.0

        /**
         * Нормализация расстояния (метры → километры).
         */
        val normalizedDistance = edge.distanceMeters / METERS_TO_DATASET_DISTANCE_SCALE

        /**
         * Вектор признаков для ML модели.
         */
        val features = doubleArrayOf(
            normalizedDistance,
            hour,
            day,
            edge.from.lat,
            edge.from.lon,
            edge.to.lat,
            edge.to.lon
        )

        /**
         * Предсказание модели.
         *
         * coerceAtLeast:
         * защищает от отрицательных и нулевых значений.
         */
        return modelService.predict(features)
            .coerceAtLeast(0.1)
    }

    /**
     * Алгоритм Дейкстры для поиска оптимального маршрута.
     *
     * ВАЖНО:
     * - Вес ребра (edge.weight) = время (в минутах)
     * - Алгоритм минимизирует суммарное ВРЕМЯ, а не расстояние
     *
     * @return Pair:
     * - список узлов (путь)
     * - суммарное время маршрута (в минутах)
     */
    private fun dijkstra(
        graph: Graph,
        startNodeId: Long,
        endNodeId: Long
    ): Pair<List<Long>, Double> {

        /**
         * Минимальное время достижения каждого узла.
         *
         * key   = nodeId
         * value = время (в минутах)
         */
        val minTimeToNode = mutableMapOf<Long, Double>()
            .withDefault { Double.MAX_VALUE }

        /**
         * Для восстановления пути:
         * хранит предыдущий узел
         */
        val previousNode = mutableMapOf<Long, Long?>()

        /**
         * Очередь с приоритетом:
         * (nodeId, accumulatedTime)
         */
        val priorityQueue = PriorityQueue(compareBy<Pair<Long, Double>> { it.second })

        /**
         * Инициализация стартовой точки
         */
        minTimeToNode[startNodeId] = 0.0
        priorityQueue.add(startNodeId to 0.0)

        while (priorityQueue.isNotEmpty()) {

            val (currentNodeId, currentTime) = priorityQueue.poll()

            /**
             * Пропускаем устаревшие записи
             */
            if (currentTime > minTimeToNode.getValue(currentNodeId)) continue

            /**
             * Если дошли до цели — можно остановиться
             */
            if (currentNodeId == endNodeId) break

            /**
             * Обход соседей
             */
            for (edge in graph.adjacency[currentNodeId].orEmpty()) {

                val neighborId = edge.to.id

                /**
                 * Новое время = текущее + вес ребра (время)
                 */
                val newTime = currentTime + edge.weight

                if (newTime < minTimeToNode.getValue(neighborId)) {
                    minTimeToNode[neighborId] = newTime
                    previousNode[neighborId] = currentNodeId
                    priorityQueue.add(neighborId to newTime)
                }
            }
        }

        /**
         * Восстановление пути (идем от конца к началу)
         */
        val path = mutableListOf<Long>()
        var current: Long? = endNodeId

        while (current != null) {
            path.add(current)
            current = previousNode[current]
        }

        /**
         * Общее время маршрута
         */
        val totalTimeMinutes = minTimeToNode.getValue(endNodeId)

        /**
         * Если путь не найден
         */
        if (totalTimeMinutes == Double.MAX_VALUE) {
            error("Route not found between points")
        }

        return path.reversed() to totalTimeMinutes
    }

    /**
     * Расчет дистанции по найденному маршруту.
     *
     * Суммирует расстояния всех ребер пути.
     */
    private fun calculatePathDistance(
        graph: Graph,
        path: List<Long>
    ): Double {

        var total = 0.0

        for (i in 0 until path.size - 1) {
            val from = path[i]
            val to = path[i + 1]

            val edge = graph.adjacency[from]
                ?.firstOrNull { it.to.id == to }
                ?: error("Edge not found: $from -> $to")

            total += edge.distanceMeters
        }

        return total
    }

    /**
     * Построение графа из ответа Overpass API.
     *
     * Преобразование:
     * - node → Node
     * - way → последовательность Edge
     *
     * Также создаются обратные ребра (двусторонние дороги).
     */
    private fun buildGraphFromOverpass(response: OverpassResponseDto): Graph {
        val nodesMap = mutableMapOf<Long, Node>()
        val edges = mutableListOf<Edge>()
        val adjacency = mutableMapOf<Long, MutableList<Edge>>()

        /**
         * 1. Создание узлов.
         */
        response.elements
            .filter { it.type == "node" }
            .forEach { element ->
                nodesMap[element.id] = Node(
                    id = element.id,
                    lat = element.lat!!,
                    lon = element.lon!!
                )
            }

        /**
         * 2. Создание ребер.
         */
        response.elements
            .filter { it.type == "way" }
            .forEach { way ->

                val nodeIds = way.nodes ?: return@forEach

                for (i in 0 until nodeIds.size - 1) {

                    val from = nodesMap[nodeIds[i]] ?: continue
                    val to = nodesMap[nodeIds[i + 1]] ?: continue

                    val edge = createEdge(from, to)
                    val reverseEdge = createEdge(to, from)

                    edges.add(edge)
                    edges.add(reverseEdge)

                    adjacency.computeIfAbsent(from.id) { mutableListOf() }.add(edge)
                    adjacency.computeIfAbsent(to.id) { mutableListOf() }.add(reverseEdge)
                }
            }

        return Graph(nodesMap, edges, adjacency)
    }

    /**
     * Создание ребра между двумя узлами.
     */
    private fun createEdge(from: Node, to: Node): Edge {
        val distance = haversineMeters(from.lat, from.lon, to.lat, to.lon)
        return Edge(from, to, distance)
    }

    /**
     * ===== MODELS =====
     */

    /**
     * Узел графа.
     */
    data class Node(
        val id: Long,
        val lat: Double,
        val lon: Double
    )

    /**
     * Ребро графа.
     */
    data class Edge(
        val from: Node,
        val to: Node,
        val distanceMeters: Double,
        var weight: Double = 0.0
    )

    /**
     * Граф дорог.
     */
    data class Graph(
        val nodes: Map<Long, Node>,
        val edges: List<Edge>,
        val adjacency: Map<Long, List<Edge>>
    ) {

        /**
         * Поиск ближайшего узла к координатам.
         *
         * Используется для привязки GPS точки к графу.
         */
        fun findClosestNode(lat: Double, lon: Double): Node {
            return nodes.values.minBy {
                sqrt((it.lat - lat).pow(2) + (it.lon - lon).pow(2))
            }
        }
    }

    companion object {
        /**
         * Коэффициент нормализации расстояния для ML модели.
         *
         * Используется для приведения расстояния из метров
         * к масштабу, на котором обучалась модель.
         *
         * Формула в dataset:
         * distance_norm = distance_km / 100
         *
         * В runtime расстояние рассчитывается в метрах,
         * поэтому требуется преобразование:
         *
         * distance_norm = distance_meters / 100_000
         *
         * Где:
         * - 1000 → перевод метров в километры
         * - 100  → нормализация, использованная при обучении
         *
         * Итого:
         * 100_000 = 1000 * 100
         *
         * Важно:
         * - значение должно строго соответствовать preprocessing dataset
         * - изменение требует переобучения модели
         */
        private const val METERS_TO_DATASET_DISTANCE_SCALE = 100_000.0
    }
}