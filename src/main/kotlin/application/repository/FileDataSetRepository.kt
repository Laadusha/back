package application.repository

import application.properties.ApplicationProperties
import org.springframework.stereotype.Repository
import java.io.BufferedReader
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.io.InputStreamReader

@Repository
class FileDataSetRepository(
    private val properties: ApplicationProperties,
) {

    fun getDataSet(): List<String> {
        val inputStream = object {}.javaClass.classLoader
            .getResourceAsStream(properties.model.dataSet.dataSetFilePath)
            ?: throw IllegalArgumentException("Файл не найден в resources")

        return BufferedReader(InputStreamReader(inputStream))
            .readLines()
            .drop(HEADER_LINES_TO_SKIP)
            .take(properties.model.dataSet.maxRows)
    }

    /**
     *   НОВОЕ: загрузка модели
     *
     * 1. Сначала пытаемся из resources
     * 2. Если нет — из файловой системы
     */
    fun getModelInputStream(): InputStream? {
        val path = properties.model.dataSet.trainedModelPath

        // 1. Пробуем resources
        val resourceStream = object {}.javaClass.classLoader
            .getResourceAsStream(path)

        if (resourceStream != null) {
            println("Модель найдена в resources: $path")
            return resourceStream
        }

        // 2. Пробуем файловую систему
        val file = File(path)
        if (file.exists()) {
            println("Модель найдена в файловой системе: ${file.absolutePath}")
            return FileInputStream(file)
        }

        println("Модель не найдена нигде")
        return null
    }

    companion object {
        private const val HEADER_LINES_TO_SKIP = 1
    }
}