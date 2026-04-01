package application.service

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
    private val modelService: ModelService
) {

    /**
     * ===== MAIN =====
     */
    fun predictRoute(request: RoutePredictionRequestDto): RoutePredictionResponseDto {
        val graph = buildSimpleGraph(request)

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

        val features = doubleArrayOf(
            edge.distance,
            hour,
            day,
            edge.from.lat,
            edge.from.lon,
            edge.to.lat,
            edge.to.lon
        )

        return modelService.predict(features)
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

    /**
     * ===== GRAPH =====
     */
    private fun buildSimpleGraph(request: RoutePredictionRequestDto): Graph {

        var idCounter = 1L

        val start = Node(idCounter++, request.pickupLat, request.pickupLon)
        val mid = Node(
            idCounter++,
            (request.pickupLat + request.dropoffLat) / 2,
            (request.pickupLon + request.dropoffLon) / 2
        )
        val end = Node(idCounter++, request.dropoffLat, request.dropoffLon)

        val nodes = mapOf(
            start.id to start,
            mid.id to mid,
            end.id to end
        )

        val edges = listOf(
            createEdge(start, mid),
            createEdge(mid, end),
            createEdge(start, end)
        )

        val adjacency = mutableMapOf<Long, MutableList<Edge>>()

        edges.forEach { edge ->
            adjacency.computeIfAbsent(edge.from.id) { mutableListOf() }
                .add(edge)
        }

        return Graph(nodes, edges, adjacency)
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