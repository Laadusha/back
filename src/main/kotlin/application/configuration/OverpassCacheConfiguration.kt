package application.configuration

import application.client.dto.request.OverpassRequestDto
import application.client.dto.response.OverpassResponseDto
import application.properties.ApplicationProperties
import com.github.benmanes.caffeine.cache.Cache
import com.github.benmanes.caffeine.cache.Caffeine
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import java.util.concurrent.TimeUnit

@Configuration
class OverpassCacheConfiguration(
    private val properties: ApplicationProperties
) {

    /**
     * Bean кеша для Overpass API.
     *
     * Ключ:
     * - OverpassRequestDto (bounding box)
     *
     * Значение:
     * - OverpassResponseDto (ответ Overpass)
     *
     * Настройки берутся из application.yml:
     * - maxSize → ограничение количества записей
     * - expireAfterWriteMinutes → TTL
     *
     * Используется для:
     * - снижения нагрузки на Overpass API
     * - ускорения повторных запросов
     */
    @Bean
    fun overpassCache(): Cache<OverpassRequestDto, OverpassResponseDto> {
        val cacheProps = properties.route.overpass.cache

        return Caffeine.newBuilder()
            .maximumSize(cacheProps.maxSize)
            .expireAfterWrite(cacheProps.expireAfterWriteMinutes, TimeUnit.MINUTES)
            .build()
    }
}