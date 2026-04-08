package application.properties

import org.nd4j.linalg.activations.Activation
import org.nd4j.linalg.activations.Activation.IDENTITY
import org.nd4j.linalg.activations.Activation.RELU
import org.nd4j.linalg.lossfunctions.LossFunctions
import org.nd4j.linalg.lossfunctions.LossFunctions.LossFunction.MSE
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.validation.annotation.Validated

/**
 * Главный класс конфигурации приложения.
 *
 * Загружает настройки из application.yaml с префиксом "application".
 *
 * Используется для:
 * - конфигурации ML модели
 * - настройки маршрутизации
 * - настройки HTTP клиента (Overpass API)
 *
 * Аннотация @Validated позволяет использовать валидацию полей (если добавлены ограничения).
 */
@Validated
@ConfigurationProperties("application")
data class ApplicationProperties(

    /**
     * Настройки модели машинного обучения.
     */
    val model: ModelProperties,

    /**
     * Настройки маршрутизации и внешних API.
     */
    val route: RouteProperties,
)

/**
 * Конфигурация routing слоя.
 *
 * Включает параметры работы с Overpass API.
 */
data class RouteProperties(

    /**
     * Настройки подключения к Overpass API.
     */
    val overpass: OverpassProperties,
)

/**
 * Конфигурация клиента Overpass API.
 *
 * Используется при создании WebClient.
 */
data class OverpassProperties(


    /**
     * Настройки кеша Overpass API.
     */
    val cache: OverpassCacheProperties,

    /**
     * Базовый URL Overpass API.
     *
     * Пример:
     * https://overpass-api.de/api
     */
    val baseUrl: String,

    /**
     * URI endpoint для запросов.
     *
     * Обычно:
     * /interpreter
     */
    val routeUri: String,

    /**
     * Таймауты HTTP клиента.
     */
    val timeout: TimeoutProperties,

    /**
     * Максимальное количество попыток повторного выполнения запроса (retry).
     *
     * Определяет, сколько раз система попробует повторить запрос
     * при возникновении временных ошибок (например:
     * - сетевые ошибки
     * - 5xx ошибки сервера
     * - 429 Too Many Requests).
     *
     * Используется в механизме Retry (например, Retry.backoff / retryWhen).
     *
     * Пример:
     * retryMaxAttempt = 3 означает:
     * - 1 основной запрос
     * - + 3 повторные попытки при ошибке
     *
     * Важно:
     * - слишком маленькое значение → снижает устойчивость к временным сбоям
     * - слишком большое значение → увеличивает нагрузку на внешний API
     *   и может привести к задержкам ответа
     *
     * Рекомендуемое значение:
     * - 2–5 для внешних API (например, Overpass)
     */
    val retryMaxAttempt: Long,

    /**
     * Минимальная задержка между попытками повторного выполнения запроса (retry).
     *
     * Используется как базовое значение (initial backoff) для экспоненциальной стратегии Retry.
     *
     * Применение:
     * Retry.backoff(retryMaxAttempt, Duration.ofSeconds(retryDelayMinBackoffSeconds))
     *
     * Это означает:
     * - первая повторная попытка будет выполнена через указанное количество секунд
     * - каждая следующая попытка увеличивает задержку экспоненциально (×2)
     *
     * Пример:
     * retryDelayMinBackoffSeconds = 2 →
     * - Retry #1 → 2 секунды
     * - Retry #2 → 4 секунды
     * - Retry #3 → 8 секунд
     *
     * Важно:
     * - слишком маленькое значение → агрессивные retry, риск перегрузки API (429)
     * - слишком большое значение → увеличивает общее время ответа
     *
     * Рекомендуемые значения:
     * - 1–3 секунды для внешних API (например, Overpass)
     *
     * Связано с:
     * - retryMaxAttempt (общее количество попыток)
     * - maxBackoff (ограничение максимальной задержки)
     */
    val retryDelayMinBackoffSeconds: Long,

    /**
     * Максимальный размер буфера для чтения HTTP-ответа (в мегабайтах).
     *
     * Используется при настройке WebClient:
     * ограничивает объем данных, который может быть загружен в память
     * при получении ответа от внешнего API (например, Overpass).
     *
     * Применение:
     * config.defaultCodecs().maxInMemorySize(bufferSize * 1024 * 1024)
     *
     * Это означает:
     * - значение задается в МБ
     * - внутри переводится в байты
     *
     * Пример:
     * bufferSize = 50 → максимум 50 MB ответа в памяти
     *
     * Важно:
     * - слишком маленькое значение → DataBufferLimitException
     *   (ответ обрезается и возникает ошибка)
     * - слишком большое значение → риск высокого потребления памяти
     *   и возможных OutOfMemoryError при нагрузке
     *
     * Рекомендуемые значения:
     * - 10–50 MB для обычных запросов
     * - 50–100 MB для больших Overpass запросов (сложные bbox)
     *
     * Связано с:
     * - размером bounding box
     * - плотностью дорожной сети (город vs сельская местность)
     */
    val bufferSize: Int,
) {

    /**
     * Конфигурация caffeine cache.
     *
     */
    data class OverpassCacheProperties(
        /**
         * Максимальный размер кеша (количество записей).
         *
         * Ограничивает потребление памяти.
         */
        val maxSize: Long,

        /**
         * Время жизни записи в кеше (TTL) в минутах.
         *
         * После истечения запись считается устаревшей
         * и будет перезапрошена из Overpass API.
         */
        val expireAfterWriteMinutes: Long
    )

    /**
     * Конфигурация таймаутов HTTP клиента.
     *
     * Используется при настройке Reactor Netty HttpClient.
     */
    data class TimeoutProperties(

        /**
         * Таймаут установки TCP соединения (в миллисекундах).
         *
         * Если соединение не установлено за это время — ошибка.
         */
        val connectTimeoutMillis: Int = 10_000,

        /**
         * Максимальное время ожидания ответа от сервера (в секундах).
         *
         * Главный timeout всего HTTP запроса.
         */
        val responseTimeoutSeconds: Long = 120,

        /**
         * Таймаут чтения данных (в секундах).
         *
         * Если сервер не отправляет данные — соединение закрывается.
         */
        val readTimeoutSeconds: Long = 120,

        /**
         * Таймаут записи запроса (в секундах).
         *
         * Ограничивает время отправки данных на сервер.
         */
        val writeTimeoutSeconds: Long = 120,
    )
}

/**
 * Конфигурация ML модели.
 *
 * Позволяет полностью управлять архитектурой нейросети через YAML.
 */
data class ModelProperties(

    /**
     * Размер входного слоя.
     *
     * Должен совпадать с количеством признаков.
     */
    val inputSize: Int = 7,

    /**
     * Список скрытых слоев.
     *
     * Порядок в списке = порядок в сети.
     */
    val hiddenLayers: List<HiddenLayer> = emptyList(),

    /**
     * Конфигурация выходного слоя.
     */
    val output: OutputLayer = OutputLayer(),

    /**
     * Параметры обучения.
     */
    val training: Training = Training(),

    /**
     * Настройки датасета и модели.
     */
    val dataSet: DataSetProperties,
) {

    /**
     * Описание скрытого слоя нейросети.
     */
    data class HiddenLayer(

        /**
         * Количество нейронов в слое.
         */
        val size: Int = 16,

        /**
         * Функция активации слоя.
         *
         * Пример:
         * RELU, TANH, SIGMOID
         */
        val activation: Activation = RELU,
    )

    /**
     * Конфигурация выходного слоя.
     */
    data class OutputLayer(

        /**
         * Количество выходов.
         *
         * Для регрессии обычно 1.
         */
        val size: Int = 1,

        /**
         * Функция активации.
         *
         * Для регрессии обычно IDENTITY.
         */
        val activation: Activation = IDENTITY,

        /**
         * Функция потерь.
         *
         * Для регрессии обычно MSE.
         */
        val lossFunction: LossFunctions.LossFunction = MSE,
    )

    /**
     * Параметры обучения модели.
     */
    data class Training(

        /**
         * Количество эпох обучения.
         */
        val epochs: Int = 30,
    )
}

/**
 * Конфигурация датасета и модели.
 *
 * Используется:
 * - FileDataSetRepository
 * - ModelService
 */
data class DataSetProperties(

    /**
     * Максимальное количество строк для загрузки из датасета.
     *
     * Позволяет ограничить размер данных.
     */
    val maxRows: Int,

    /**
     * Путь к CSV файлу внутри resources.
     *
     * Пример:
     * data/ml_dataset.csv
     */
    val dataSetFilePath: String,

    /**
     * Путь к сохраненной модели.
     *
     * Может быть:
     * - внутри resources
     * - или внешний путь (например: /opt/models/model.zip)
     */
    val trainedModelPath: String,
)