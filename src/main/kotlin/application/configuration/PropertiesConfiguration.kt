package application.configuration

import application.properties.ApplicationProperties
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Configuration

/**
 * Конфигурационный класс для регистрации properties в Spring контексте.
 *
 * Назначение:
 * - включает поддержку @ConfigurationProperties
 * - регистрирует ApplicationProperties как Bean
 * - позволяет внедрять настройки через конструктор (constructor injection)
 *
 * Без этого класса:
 * - Spring не создаст бин ApplicationProperties автоматически
 *
 * Используется вместе с:
 * application.yaml / application.yml
 */
@EnableConfigurationProperties(

    /**
     * Основной класс конфигурации приложения.
     *
     * Включает:
     * - настройки модели (ML)
     * - настройки маршрутизации
     * - настройки Overpass API
     */
    ApplicationProperties::class,
)
@Configuration
class PropertiesConfiguration