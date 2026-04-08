package application.repository

import application.properties.ApplicationProperties
import org.springframework.stereotype.Repository
import java.io.BufferedReader
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.io.InputStreamReader

/**
 * Репозиторий для работы с файловыми ресурсами приложения.
 *
 * Основные задачи:
 * - чтение датасета из resources
 * - загрузка обученной модели (из resources или файловой системы)
 *
 * Используется:
 * - ModelService (для обучения и загрузки модели)
 */
@Repository
class FileDataSetRepository(

    /**
     * Конфигурация приложения.
     *
     * Содержит:
     * - путь к датасету
     * - путь к модели
     * - лимит строк
     */
    private val properties: ApplicationProperties,
) {

    /**
     * Получение датасета из resources.
     *
     * Логика:
     * 1. Загружаем файл из classpath (resources)
     * 2. Читаем все строки
     * 3. Удаляем заголовок (header)
     * 4. Ограничиваем количество строк (maxRows)
     *
     * @return список строк датасета
     *
     * Исключения:
     * - IllegalArgumentException если файл не найден
     */
    fun getDataSet(): List<String> {

        /**
         * Получаем InputStream из resources.
         *
         * classLoader ищет файл внутри:
         * src/main/resources
         */
        val inputStream = object {}.javaClass.classLoader
            .getResourceAsStream(properties.model.dataSet.dataSetFilePath)
            ?: throw IllegalArgumentException("Файл не найден в resources")

        /**
         * Читаем файл построчно.
         */
        return BufferedReader(InputStreamReader(inputStream))
            .readLines()

            /**
             * Пропускаем заголовок CSV (например: distance,hour,...).
             */
            .drop(HEADER_LINES_TO_SKIP)

            /**
             * Ограничиваем размер датасета.
             *
             * Это важно:
             * - для ускорения обучения
             * - для экономии памяти
             */
            .take(properties.model.dataSet.maxRows)
    }

    /**
     * Получение InputStream модели.
     *
     * Стратегия поиска:
     * 1. Сначала ищем модель в resources
     * 2. Если не нашли — ищем в файловой системе
     *
     * Это позволяет:
     * - хранить модель внутри jar (resources)
     * - или использовать внешнюю модель (например после обучения)
     *
     * @return InputStream модели или null если не найдена
     */
    fun getModelInputStream(): InputStream? {

        /**
         * Путь к модели из конфигурации.
         */
        val path = properties.model.dataSet.trainedModelPath

        /**
         * 1. Попытка загрузки из resources.
         */
        val resourceStream = object {}.javaClass.classLoader
            .getResourceAsStream(path)

        if (resourceStream != null) {
            println("Модель найдена в resources: $path")
            return resourceStream
        }

        /**
         * 2. Попытка загрузки из файловой системы.
         */
        val file = File(path)

        if (file.exists()) {
            println("Модель найдена в файловой системе: ${file.absolutePath}")
            return FileInputStream(file)
        }

        /**
         * Если модель не найдена.
         */
        println("Модель не найдена нигде")
        return null
    }

    companion object {

        /**
         * Количество строк для пропуска в начале файла.
         *
         * Обычно это header CSV.
         */
        private const val HEADER_LINES_TO_SKIP = 1
    }
}