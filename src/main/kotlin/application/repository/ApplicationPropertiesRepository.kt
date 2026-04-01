package application.repository

import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory
import com.fasterxml.jackson.module.kotlin.readValue
import com.fasterxml.jackson.module.kotlin.registerKotlinModule
import application.properties.ApplicationProperties

private const val CONFIG_FILE_NAME = "application.yml"

object ApplicationPropertiesRepository {

    private val applicationProperties: ApplicationProperties by lazy {
        loadConfig()
    }

    fun getConfig(): ApplicationProperties =
        applicationProperties

    private fun loadConfig(): ApplicationProperties {
        val mapper = ObjectMapper(YAMLFactory())
            .registerKotlinModule()

        val inputStream = Thread.currentThread().contextClassLoader
            .getResourceAsStream(CONFIG_FILE_NAME)
            ?: throw IllegalArgumentException("$CONFIG_FILE_NAME не найден")

        return inputStream.use {
            mapper.readValue(inputStream)
        }
    }
}