package application.converter

import com.opencsv.CSVReader
import com.opencsv.CSVWriter
import java.io.FileWriter
import java.io.InputStreamReader
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/**
 * Конвертер датасета.
 *
 * Предназначен для:
 * - преобразования сырого CSV (например NYC Taxi dataset)
 * - фильтрации некорректных данных
 * - нормализации признаков
 * - подготовки финального датасета для ML модели
 *
 * На выходе формируется новый CSV с уже готовыми фичами.
 */
class DataSetConverter {

    /**
     * Основной метод конвертации датасета.
     *
     * Pipeline:
     * 1. Чтение исходного CSV из resources
     * 2. Определение индексов колонок
     * 3. Итерация по строкам
     * 4. Парсинг и фильтрация
     * 5. Нормализация данных
     * 6. Запись в новый CSV файл
     *
     * @param filePath путь к исходному файлу (resources)
     * @param newFilePath путь к новому файлу (на диске)
     */
    fun convertDataSet(filePath: String, newFilePath: String) {

        /**
         * Загружаем файл из classpath.
         */
        val inputStream = Thread.currentThread()
            .contextClassLoader
            .getResourceAsStream(filePath)
            ?: throw IllegalArgumentException("Файл $filePath не найден")

        /**
         * CSV reader и writer.
         */
        val reader = CSVReader(InputStreamReader(inputStream))
        val writer = CSVWriter(FileWriter(newFilePath))

        /**
         * Читаем заголовок.
         */
        val header = reader.readNext()

        /**
         * Определяем индексы колонок по имени.
         *
         * Это защищает от изменения порядка колонок.
         */
        val pickupIdx = header.indexOf("pickup_datetime")
        val dropoffIdx = header.indexOf("dropoff_datetime")
        val pickupLonIdx = header.indexOf("pickup_longitude")
        val pickupLatIdx = header.indexOf("pickup_latitude")
        val dropoffLonIdx = header.indexOf("dropoff_longitude")
        val dropoffLatIdx = header.indexOf("dropoff_latitude")
        val distanceIdx = header.indexOf("trip_distance")

        /**
         * Формат даты в исходном датасете.
         */
        val formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

        /**
         * Новый заголовок (уже нормализованные признаки).
         */
        writer.writeNext(
            arrayOf(
                "distance_norm",
                "hour_norm",
                "day_norm",
                "pickup_lat_norm",
                "pickup_lon_norm",
                "dropoff_lat_norm",
                "dropoff_lon_norm",
                "travel_time"
            )
        )

        var row: Array<String>?
        var total = 0   // общее количество строк
        var valid = 0   // количество валидных строк

        /**
         * Основной цикл обработки строк.
         */
        while (reader.readNext().also { row = it } != null) {

            total++

            try {
                /**
                 * Парсинг времени.
                 */
                val pickup = LocalDateTime.parse(row!![pickupIdx], formatter)
                val dropoff = LocalDateTime.parse(row!![dropoffIdx], formatter)

                /**
                 * Парсинг координат и дистанции.
                 */
                val pickupLat = row!![pickupLatIdx].toDouble()
                val pickupLon = row!![pickupLonIdx].toDouble()
                val dropoffLat = row!![dropoffLatIdx].toDouble()
                val dropoffLon = row!![dropoffLonIdx].toDouble()
                val distance = row!![distanceIdx].toDouble()

                /**
                 * Вычисляем длительность поездки (в минутах).
                 */
                val travelTime = ChronoUnit.MINUTES
                    .between(pickup, dropoff)
                    .toDouble()

                /**
                 * ===== ФИЛЬТРАЦИЯ ДАННЫХ =====
                 *
                 * Убираем:
                 * - отрицательные и слишком длинные поездки
                 * - аномальные дистанции
                 * - координаты вне целевого региона
                 */
                if (travelTime <= 0 || travelTime > 120) continue
                if (distance <= 0 || distance > 100) continue

                if (pickupLat !in 40.0..41.0 || dropoffLat !in 40.0..41.0) continue
                if (pickupLon !in -75.0..-72.0 || dropoffLon !in -75.0..-72.0) continue

                /**
                 * ===== ФОРМИРОВАНИЕ ПРИЗНАКОВ =====
                 */
                val hour = pickup.hour.toDouble()
                val day = pickup.dayOfWeek.value.toDouble()

                /**
                 * ===== НОРМАЛИЗАЦИЯ =====
                 *
                 * Приводим значения к диапазону [0..1]
                 * для стабильного обучения модели.
                 */
                val distanceNorm = distance / 100.0
                val hourNorm = hour / 24.0
                val dayNorm = day / 7.0

                val pickupLatNorm = pickupLat / 90.0
                val pickupLonNorm = pickupLon / 180.0
                val dropoffLatNorm = dropoffLat / 90.0
                val dropoffLonNorm = dropoffLon / 180.0

                /**
                 * Записываем строку в новый датасет.
                 */
                writer.writeNext(
                    arrayOf(
                        distanceNorm.toString(),
                        hourNorm.toString(),
                        dayNorm.toString(),
                        pickupLatNorm.toString(),
                        pickupLonNorm.toString(),
                        dropoffLatNorm.toString(),
                        dropoffLonNorm.toString(),
                        travelTime.toString()
                    )
                )

                valid++

            } catch (e: Exception) {
                /**
                 * Игнорируем некорректные строки:
                 * - ошибки парсинга
                 * - битые данные
                 */
                continue
            }
        }

        /**
         * Закрываем ресурсы.
         */
        reader.close()
        writer.close()

        /**
         * Логирование результата.
         */
        println("Done!")
        println("Всего: $total")
        println("Валидных: $valid")
    }
}