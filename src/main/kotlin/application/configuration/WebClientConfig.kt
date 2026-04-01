package application.configuration

import application.properties.ApplicationProperties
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

@Configuration
class WebClientConfig(
    private val properties: ApplicationProperties,
) {

    @Bean
    fun overpassWebClient(builder: WebClient.Builder): WebClient {
        val httpClient = HttpClient.create()
            .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, properties.route.overpass.timeout.connectTimeoutMillis)
            .responseTimeout(Duration.ofSeconds(properties.route.overpass.timeout.responseTimeoutSeconds))
            .doOnConnected { conn ->
                conn.addHandlerLast(ReadTimeoutHandler(properties.route.overpass.timeout.readTimeoutSeconds.toInt()))
                conn.addHandlerLast(WriteTimeoutHandler(properties.route.overpass.timeout.writeTimeoutSeconds.toInt()))
            }

        return builder
            .baseUrl(properties.route.overpass.baseUrl)
            .clientConnector(ReactorClientHttpConnector(httpClient))
            .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.TEXT_PLAIN_VALUE)
            .build()
    }
}