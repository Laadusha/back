package application.controller

import application.controller.dto.request.RoutePredictionRequestDto
import application.controller.dto.response.RoutePredictionResponseDto
import application.service.RoutePredictionService
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

/**
 * REST контроллер для предсказания маршрутов.
 *
 * Назначение:
 * - принимает запрос от клиента с координатами поездки
 * - делегирует вычисления в RoutePredictionService
 * - возвращает результат (время, дистанция, путь)
 *
 * Работает по REST API:
 * POST /route-predictions
 */
@RestController
@RequestMapping("/route-predictions")
class RoutePredictionController(

    /**
     * Сервис, содержащий бизнес-логику построения маршрута.
     */
    private val routePredictionService: RoutePredictionService
) {

    /**
     * Endpoint для предсказания маршрута.
     *
     * Принимает:
     * - координаты посадки
     * - координаты высадки
     *
     * Обрабатывает:
     * - построение графа дорог
     * - расчет весов через ML модель
     * - поиск оптимального маршрута
     *
     * @param request DTO с входными параметрами маршрута
     * @return DTO с результатом:
     * - estimatedTime (время)
     * - distanceMeters (дистанция)
     * - path (список координат маршрута)
     *
     * suspend:
     * - используется, так как внутри вызывается WebClient (Overpass API)
     * - позволяет не блокировать поток
     */
    @PostMapping
    suspend fun predictRoute(
        @RequestBody request: RoutePredictionRequestDto
    ): RoutePredictionResponseDto =

        /**
         * Делегируем выполнение сервису.
         */
        routePredictionService.predictRoute(request)
}