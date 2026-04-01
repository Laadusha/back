package application.controller

import application.controller.dto.request.RoutePredictionRequestDto
import application.controller.dto.response.RoutePredictionResponseDto
import application.service.RoutePredictionService
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/route-predictions")
class RoutePredictionController(
    private val routePredictionService : RoutePredictionService
) {

    @PostMapping
    suspend fun predictRoute(@RequestBody request: RoutePredictionRequestDto): RoutePredictionResponseDto =
        routePredictionService.predictRoute(request)
}
