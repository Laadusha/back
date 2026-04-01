package application.configuration

import application.properties.ApplicationProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.web.reactive.function.client.WebClient

@Configuration
class WebClientConfig(
    private val properties: ApplicationProperties,
) {

    @Bean
    fun overpassWebClient(builder: WebClient.Builder): WebClient {
        return builder
            .baseUrl(properties.route.overpass.baseUrl)
            .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.TEXT_PLAIN_VALUE)
            .build()
    }
}