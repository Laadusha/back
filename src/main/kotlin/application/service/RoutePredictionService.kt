package application.service

import application.client.dto.response.OverpassResponseDto
import application.controller.dto.request.RoutePredictionRequestDto
import application.controller.dto.response.PointDto
import application.controller.dto.response.RoutePredictionResponseDto
import application.service.model.ModelService
import org.springframework.stereotype.Service
import java.time.LocalDateTime
import java.util.*
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

@Service
class RoutePredictionService(
    private val modelService: ModelService,
    private val routerService: RouterService,
) {

    /**
     * ===== MAIN =====
     */
    suspend fun predictRoute(request: RoutePredictionRequestDto): RoutePredictionResponseDto {
        // Получаем реальные дороги
        val overpass = routerService.getRoute(
            request.pickupLat,
            request.pickupLon,
            request.dropoffLat,
            request.dropoffLon
        )

        // 2. Строим граф из OSM
        val graph = buildGraphFromOverpass(overpass)

        if (graph.nodes.isEmpty()) {
            error("Graph is empty — Overpass returned no data")
        }

        val startNode = graph.findClosestNode(request.pickupLat, request.pickupLon)
        val endNode = graph.findClosestNode(request.dropoffLat, request.dropoffLon)

        // ML веса
        graph.edges.forEach { edge ->
            edge.weight = calculateEdgeWeight(edge)
        }

        // Dijkstra
        val (path, totalTime) = dijkstra(graph, startNode.id, endNode.id)

        // дистанция по маршруту
        val totalDistance = calculatePathDistance(graph, path)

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
     * ===== ML =====
     */
    private fun calculateEdgeWeight(edge: Edge): Double {
        val now = LocalDateTime.now()

        val hour = now.hour / 24.0
        val day = now.dayOfWeek.value / 7.0

        val normalizedDistance = edge.distance / 1000.0

        val features = doubleArrayOf(
            normalizedDistance,
            hour,
            day,
            edge.from.lat,
            edge.from.lon,
            edge.to.lat,
            edge.to.lon
        )

        return modelService.predict(features)
            .coerceAtLeast(0.1)
    }

    /**
     * ===== DIJKSTRA (Long) =====
     */
    private fun dijkstra(
        graph: Graph,
        start: Long,
        end: Long
    ): Pair<List<Long>, Double> {

        val distances = mutableMapOf<Long, Double>().withDefault { Double.MAX_VALUE }
        val previous = mutableMapOf<Long, Long?>()

        val queue = PriorityQueue(compareBy<Pair<Long, Double>> { it.second })

        distances[start] = 0.0
        queue.add(start to 0.0)

        while (queue.isNotEmpty()) {
            val (current, currentDist) = queue.poll()

            // защита от устаревших значений
            if (currentDist > distances.getValue(current)) continue

            if (current == end) break

            for (edge in graph.adjacency[current].orEmpty()) {

                val neighbor = edge.to.id
                val newDist = currentDist + edge.weight

                if (newDist < distances.getValue(neighbor)) {
                    distances[neighbor] = newDist
                    previous[neighbor] = current
                    queue.add(neighbor to newDist)
                }
            }
        }

        // восстановление пути
        val path = mutableListOf<Long>()
        var current: Long? = end

        while (current != null) {
            path.add(current)
            current = previous[current]
        }

        val distance = distances.getValue(end)

        if (distance == Double.MAX_VALUE) {
            error("Route not found between points")
        }

        return path.reversed() to distances.getValue(end)
    }

    /**
     * ===== DISTANCE =====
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

            total += edge.distance
        }

        return total
    }

    private fun buildGraphFromOverpass(response: OverpassResponseDto): Graph {
        val nodesMap = mutableMapOf<Long, Node>()
        val edges = mutableListOf<Edge>()
        val adjacency = mutableMapOf<Long, MutableList<Edge>>()

        // 1. Собираем все nodes
        response.elements
            .filter { it.type == "node" }
            .forEach { element ->
                nodesMap[element.id] = Node(
                    id = element.id,
                    lat = element.lat!!,
                    lon = element.lon!!
                )
            }

        // 2. Собираем дороги (ways → edges)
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
     * ===== EDGE =====
     */
    private fun createEdge(from: Node, to: Node): Edge {
        val distance = haversine(from.lat, from.lon, to.lat, to.lon)
        return Edge(from, to, distance)
    }

    /**
     * ===== HAVERSINE =====
     */
    private fun haversine(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double
    ): Double {

        val R = 6371000.0

        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)

        val a = sin(dLat / 2).pow(2.0) +
            cos(Math.toRadians(lat1)) *
            cos(Math.toRadians(lat2)) *
            sin(dLon / 2).pow(2.0)

        val c = 2 * atan2(sqrt(a), sqrt(1 - a))

        return R * c
    }

    /**
     * ===== MODELS =====
     */
    data class Node(
        val id: Long,
        val lat: Double,
        val lon: Double
    )

    data class Edge(
        val from: Node,
        val to: Node,
        val distance: Double,
        var weight: Double = 0.0
    )

    data class Graph(
        val nodes: Map<Long, Node>,
        val edges: List<Edge>,
        val adjacency: Map<Long, List<Edge>>
    ) {
        fun findClosestNode(lat: Double, lon: Double): Node {
            return nodes.values.minBy {
                sqrt((it.lat - lat).pow(2) + (it.lon - lon).pow(2))
            }
        }
    }
}