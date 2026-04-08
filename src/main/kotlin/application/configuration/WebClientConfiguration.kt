package application.configuration

import application.properties.ApplicationProperties
import application.properties.OverpassProperties
import io.netty.channel.ChannelOption
import io.netty.handler.timeout.ReadTimeoutHandler
import io.netty.handler.timeout.WriteTimeoutHandler
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.http.client.reactive.ReactorClientHttpConnector
import org.springframework.web.reactive.function.client.WebClient
import reactor.netty.http.client.HttpClient
import java.time.Duration

/**
 * Конфигурация WebClient для работы с внешними HTTP сервисами.
 *
 * В данном случае используется для:
 * - вызова Overpass API (OpenStreetMap)
 *
 * Основные задачи:
 * - настройка таймаутов
 * - конфигурация HTTP клиента (Reactor Netty)
 * - установка базового URL
 * - настройка заголовков
 */
@Configuration
class WebClientConfiguration(

    /**
     * Конфигурационные свойства приложения.
     *
     * Используются для:
     * - baseUrl Overpass API
     * - таймаутов HTTP клиента
     */
    properties: ApplicationProperties,
) {

    private val overpassProperties: OverpassProperties = properties.route.overpass

    /**
     * Bean WebClient для работы с Overpass API.
     *
     * Используется в:
     * OverpassApiReactorClient
     *
     * @param builder стандартный WebClient.Builder от Spring
     * @return настроенный WebClient
     */
    @Bean
    fun overpassWebClient(builder: WebClient.Builder): WebClient {

        /**
         * Настройка низкоуровневого HTTP клиента (Reactor Netty).
         *
         * Здесь задаются все таймауты.
         */
        val httpClient = HttpClient.create()

            /**
             * Таймаут установки TCP соединения.
             *
             * Если соединение не установлено за указанное время — ошибка.
             */
            .option(
                ChannelOption.CONNECT_TIMEOUT_MILLIS,
                overpassProperties.timeout.connectTimeoutMillis
            )

            /**
             * Общий таймаут ожидания ответа от сервера.
             *
             * Если сервер не отвечает — соединение закрывается.
             */
            .responseTimeout(
                Duration.ofSeconds(
                    overpassProperties.timeout.responseTimeoutSeconds
                )
            )

            /**
             * Дополнительные таймауты на уровне сокета.
             *
             * ReadTimeoutHandler:
             * - если нет данных от сервера
             *
             * WriteTimeoutHandler:
             * - если не удается отправить запрос
             */
            .doOnConnected { conn ->
                conn.addHandlerLast(
                    ReadTimeoutHandler(
                        overpassProperties.timeout.readTimeoutSeconds.toInt()
                    )
                )
                conn.addHandlerLast(
                    WriteTimeoutHandler(
                        overpassProperties.timeout.writeTimeoutSeconds.toInt()
                    )
                )
            }

        /**
         * Сборка WebClient.
         */
        return builder

            /**
             * Базовый URL Overpass API.
             *
             * Пример:
             * https://overpass-api.de/api
             */
            .baseUrl(overpassProperties.baseUrl)

            /**
             * Подключаем кастомный HTTP клиент.
             */
            .clientConnector(ReactorClientHttpConnector(httpClient))

            /**
             * Устанавливаем заголовок Content-Type.
             *
             * Overpass API ожидает text/plain (не JSON).
             */
            .defaultHeader(
                HttpHeaders.CONTENT_TYPE,
                MediaType.TEXT_PLAIN_VALUE
            )

            /**
             * Настройка лимита буфера для чтения HTTP-ответа в WebClient.
             *
             * По умолчанию Spring WebFlux ограничивает размер ответа (~256 KB),
             * что недостаточно для работы с Overpass API, где ответы могут быть
             * значительно больше (несколько мегабайт).
             *
             * Данный блок увеличивает максимальный размер данных,
             * которые могут быть загружены в память при десериализации ответа.
             *
             * Формула:
             * bufferSize (MB) * 1024 * 1024 = размер в байтах
             *
             * Пример:
             * bufferSize = 50 → 50 * 1024 * 1024 = 52 428 800 байт (~50 MB)
             *
             * Зачем это нужно:
             * - Overpass API возвращает большие JSON (nodes + ways)
             * - без увеличения лимита возникает DataBufferLimitException
             *
             * Важно:
             * - слишком маленькое значение → ошибка при больших запросах
             * - слишком большое значение → риск высокого потребления памяти
             *
             * Рекомендации:
             * - использовать совместно с ограничением bounding box
             * - контролировать размер запросов
             * - не увеличивать без необходимости
             */
            .codecs { config ->
                config.defaultCodecs()
                    .maxInMemorySize(overpassProperties.bufferSize * 1024 * 1024)
            }

            /**
             * Финальная сборка клиента.
             */
            .build()
    }
}