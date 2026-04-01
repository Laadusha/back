package application.client

import application.client.dto.request.OverpassRequestDto
import application.client.dto.response.OverpassResponseDto
import kotlinx.coroutines.reactive.awaitSingle
import org.springframework.stereotype.Component
import org.springframework.web.reactive.function.client.WebClient

@Component
class OverpassApiReactorClient(
    private val overpassWebClient: WebClient,
) {

    suspend fun fetchRoads(request: OverpassRequestDto): OverpassResponseDto =
        overpassWebClient.post()
            .uri("/interpreter")
            .bodyValue(buildQuery(request))
            .retrieve()
            .bodyToMono(OverpassResponseDto::class.java)
            .awaitSingle()

    private fun buildQuery(request: OverpassRequestDto): String =
        """
        [out:json];
        way["highway"~"primary|secondary|tertiary|residential"]
        (${request.minLat},${request.minLon},${request.maxLat},${request.maxLon});
        (._;>;);
        out body;
    """.trimIndent()
}
