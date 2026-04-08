package application.client

import application.client.dto.request.OverpassRequestDto
import application.client.dto.response.OverpassResponseDto
import application.properties.ApplicationProperties
import application.properties.OverpassProperties
import com.github.benmanes.caffeine.cache.Cache
import kotlinx.coroutines.reactive.awaitSingle
import org.springframework.stereotype.Component
import org.springframework.web.reactive.function.client.WebClient
import org.springframework.web.reactive.function.client.WebClientResponseException
import reactor.util.retry.Retry
import java.io.IOException
import java.time.Duration

/**
 * Клиент для работы с Overpass API (OpenStreetMap).
 *
 * Назначение:
 * - отправка запросов к Overpass API
 * - получение дорожной сети (roads)
 * - возврат данных в формате DTO
 *
 * Используется в:
 * RouterService
 *
 * Технологии:
 * - WebClient (Spring WebFlux)
 * - Kotlin coroutines (suspend)
 */
@Component
class OverpassApiReactorClient(

    /**
     * Конфигурационные свойства приложения.
     *
     * Используются для:
     * - baseUrl Overpass API
     * - таймаутов HTTP клиента
     */
    properties: ApplicationProperties,

    /**
     * Преднастроенный WebClient.
     *
     * Конфигурируется в WebClientConfig:
     * - baseUrl
     * - таймауты
     * - заголовки
     */
    private val overpassWebClient: WebClient,

    /**
     * Кеш Overpass API.
     */
    private val cache: Cache<OverpassRequestDto, OverpassResponseDto>,
) {

    private val overpassProperties: OverpassProperties = properties.route.overpass

    /**
     * Выполняет запрос к Overpass API для получения дорог.
     *
     * Шаги:
     * 1. Формирует Overpass QL запрос
     * 2. Отправляет POST запрос
     * 3. Получает JSON ответ
     * 4. Десериализует в OverpassResponseDto
     *
     * @param request bounding box (область поиска)
     * @return ответ Overpass API
     *
     * suspend:
     * - неблокирующий вызов
     * - используется awaitSingle()
     */
    suspend fun fetchRoads(request: OverpassRequestDto): OverpassResponseDto {
        /**
         * 1. Проверка кеша
         */

        val key = normalizeCacheKey(request)

        val cached = runCatching {
            cache.getIfPresent(key)
        }.getOrNull()

        if (cached != null) {
            println("CACHE HIT")
            return cached
        }

        /**
         * 2. Запрос к Overpass
         */
        val response = overpassWebClient
            /**
             * POST запрос к Overpass API.
             */
            .post()

            /**
             * Endpoint Overpass.
             *
             * Итоговый URL:
             * {baseUrl}/interpreter
             */
            .uri("/interpreter")

            /**
             * Тело запроса (Overpass QL).
             */
            .bodyValue(buildQuery(request))

            /**
             * Отправка запроса и получение ответа.
             */
            .retrieve()

            /**
             * Преобразование JSON → DTO.
             */
            .bodyToMono(OverpassResponseDto::class.java)

            /**
             * Retry стратегия для вызова Overpass API.
             *
             * Назначение:
             * - повысить устойчивость к временным сбоям сети и сервера
             * - автоматически повторять запрос при нестабильности Overpass
             *
             * Основные параметры:
             *
             * 1. Retry.backoff(3, 2s)
             *    - максимум 3 повторные попытки
             *    - используется экспоненциальная задержка:
             *      1 попытка → сразу
             *      2 попытка → через ~2 секунды
             *      3 попытка → через ~4 секунды
             *
             * 2. maxBackoff(10s)
             *    - ограничивает максимальную задержку между попытками
             *    - даже при экспоненциальном росте не превысит 10 секунд
             *
             * 3. filter { throwable }
             *    - определяет, какие ошибки считаются временными и требуют retry
             *
             *    Повтор выполняется ТОЛЬКО для:
             *
             *    a) WebClientResponseException (HTTP ошибки):
             *       - 429 Too Many Requests        → превышен лимит запросов
             *       - 500 Internal Server Error    → ошибка сервера
             *       - 502 Bad Gateway              → проблемы прокси
             *       - 503 Service Unavailable      → сервис недоступен
             *       - 504 Gateway Timeout          → таймаут upstream
             *
             *    b) IOException:
             *       - сетевые ошибки (разрыв соединения, timeout, DNS и т.д.)
             *
             *    Все остальные ошибки НЕ ретраятся:
             *    - ошибки десериализации
             *    - логические ошибки приложения
             *
             * 4. doBeforeRetry { retrySignal }
             *    - вызывается перед каждой повторной попыткой
             *    - используется для логирования
             *
             *    retrySignal содержит:
             *    - totalRetries() → сколько уже было попыток
             *    - failure()      → причина ошибки
             *
             * Поведение:
             * - если ошибка проходит filter → выполняется повтор
             * - если превышен лимит попыток → ошибка пробрасывается дальше
             *
             * Важно:
             * - retry НЕ защищает от некорректных запросов
             * - retry работает только для временных (transient) ошибок
             * - избыточный retry может увеличить нагрузку на Overpass API
             */
            .retryWhen(
                Retry.backoff(
                    overpassProperties.retryMaxAttempt,
                    Duration.ofSeconds(overpassProperties.retryDelayMinBackoffSeconds)
                )
                    .filter(this::isRetryableError)
                    .doBeforeRetry { retrySignal ->
                        println(
                            "Retry #${retrySignal.totalRetries() + 1} " +
                                "due to: ${retrySignal.failure().message}"
                        )
                    }
            )

            /**
             * Ожидание результата в корутине.
             */
            .awaitSingle()

        /**
         * 3. Сохраняем в кеш
         */

        runCatching {
            cache.put(key, response)
        }

        return response
    }

    /**
     * Формирует Overpass QL запрос.
     *
     * Запрос:
     * - ищет дороги (way)
     * - фильтрует по типу highway
     * - ограничивает область bounding box
     *
     * Включает:
     * - primary (магистрали)
     * - secondary
     * - tertiary
     * - residential (жилые улицы)
     *
     * Важно:
     * (._;>;)
     * - подтягивает все связанные nodes для ways
     *
     * out body:
     * - возвращает полную структуру элементов
     *
     * @param request bounding box координаты
     * @return строка запроса Overpass QL
     */
    private fun buildQuery(request: OverpassRequestDto): String =
        """
        [out:json];
        way["highway"~"primary|secondary|tertiary|residential"]
        (${request.minLat},${request.minLon},${request.maxLat},${request.maxLon});
        (._;>;);
        out body;
    """.trimIndent()


    /**
     *    Повтор выполняется ТОЛЬКО для:
     *
     *    a) WebClientResponseException (HTTP ошибки):
     *       - 429 Too Many Requests        → превышен лимит запросов
     *       - 500 Internal Server Error    → ошибка сервера
     *       - 502 Bad Gateway              → проблемы прокси
     *       - 503 Service Unavailable      → сервис недоступен
     *       - 504 Gateway Timeout          → таймаут upstream
     *
     *    b) IOException:
     *       - сетевые ошибки (разрыв соединения, timeout, DNS и т.д.)
     *
     *    Все остальные ошибки НЕ ретраятся:
     *    - ошибки десериализации
     *    - логические ошибки приложения
     */
    private fun isRetryableError(throwable: Throwable): Boolean =
        when (throwable) {
            is WebClientResponseException -> {
                // Повторяем только временные HTTP ошибки
                throwable.statusCode.value() in RETRYABLE_STATUS_CODES
            }

            is IOException -> true // сетевые ошибки
            else -> false
        }

    /**
     * Нормализация bounding box для повышения cache hit rate.
     *
     * Проблема:
     * - координаты приходят с высокой точностью (Double)
     * - даже минимальное отличие → разный ключ кеша
     *
     * Решение:
     * - округляем координаты до фиксированной точности
     *
     * Эффект:
     * - увеличивает вероятность cache hit
     * - уменьшает количество запросов к Overpass API
     *
     * Важно:
     * - слишком грубое округление → потеря точности (дороги могут "обрезаться")
     * - слишком точное → кеш бесполезен
     *
     * Рекомендуемая точность:
     * - 4 знака после запятой ≈ ~11 метров
     */
    private fun normalizeCacheKey(request: OverpassRequestDto): OverpassRequestDto {
        fun round(value: Double): Double {
            val scale = 10_000.0
            return kotlin.math.round(value * scale) / scale
        }

        return request.copy(
            minLat = round(request.minLat),
            minLon = round(request.minLon),
            maxLat = round(request.maxLat),
            maxLon = round(request.maxLon)
        )
    }

    companion object {
        private val RETRYABLE_STATUS_CODES = setOf(429, 500, 502, 503, 504)
    }
}