package application.configuration

import application.properties.ApplicationProperties
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Configuration

@EnableConfigurationProperties(
    ApplicationProperties::class,
)
@Configuration
class PropertiesConfiguration