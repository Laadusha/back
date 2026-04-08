package application.validator

import application.domain.RowData
import org.springframework.stereotype.Component

/**
 * Валидатор датасета.
 *
 * Назначение:
 * - проверка корректности входных данных перед обучением модели
 * - защита от:
 *   - битых строк
 *   - неверных типов данных
 *   - выхода значений за допустимые диапазоны
 *
 * Используется в:
 * DeepLearning4jModelService перед обучением
 */
@Component
class DataSetValidator {

    /**
     * Валидация всего датасета.
     *
     * Проходит по всем строкам и валидирует каждую.
     *
     * @param dataSet список строк CSV (без header)
     */
    fun validateDataSet(dataSet: List<String>) {

        /**
         * Проверяем каждую строку.
         */
        dataSet.forEach(this::validateRow)
    }

    /**
     * Валидация одной строки датасета.
     *
     * Проверяет:
     * - количество колонок
     * - числовые значения
     * - диапазоны значений
     * - отсутствие NaN / Infinity
     *
     * @param row строка CSV
     */
    private fun validateRow(row: String) {

        /**
         * Разбиваем строку по разделителю.
         */
        val parts = row.split(",")

        /**
         * Проверка количества колонок.
         *
         * Ожидается:
         * distance, hour, day, pickupLat, pickupLon, dropoffLat, dropoffLon, travelTime
         */
        require(parts.size == 8) {
            "Неверное количество колонок: ${parts.size}"
        }

        /**
         * Преобразуем значения в Double.
         *
         * Также:
         * - убираем кавычки
         * - обрезаем пробелы
         */
        val values = parts.mapIndexed { index, value ->

            val clean = value.replace("\"", "").trim()

            clean.toDoubleOrNull()
                ?: throw IllegalArgumentException(
                    "Не число в колонке $index: '$value'"
                )
        }

        /**
         * Преобразуем в доменную модель.
         */
        val rowData = RowData(
            values[0],
            values[1],
            values[2],
            values[3],
            values[4],
            values[5],
            values[6],
            values[7]
        )

        /**
         * Деструктуризация для удобства.
         */
        val (
            distance,
            hour,
            day,
            pickupLat,
            pickupLon,
            dropoffLat,
            dropoffLon,
            travelTime
        ) = rowData

        /**
         * ===== ПРОВЕРКИ =====
         */

        /**
         * 1. Нормализованные признаки должны быть в диапазоне [0,1].
         */
        require(distance in 0.0..1.0) {
            "distance вне диапазона: $distance"
        }

        require(hour in 0.0..1.0) {
            "hour вне диапазона: $hour"
        }

        require(day in 0.0..1.0) {
            "day вне диапазона: $day"
        }

        /**
         * 2. Координаты (нормализованные).
         *
         * Обычно находятся в диапазоне [-1, 1]
         */
        require(pickupLat in -1.0..1.0) {
            "pickupLat вне диапазона: $pickupLat"
        }

        require(pickupLon in -1.0..1.0) {
            "pickupLon вне диапазона: $pickupLon"
        }

        require(dropoffLat in -1.0..1.0) {
            "dropoffLat вне диапазона: $dropoffLat"
        }

        require(dropoffLon in -1.0..1.0) {
            "dropoffLon вне диапазона: $dropoffLon"
        }

        /**
         * 3. Целевая переменная (target).
         *
         * Время поездки должно быть положительным.
         */
        require(travelTime > 0) {
            "travel_time <= 0: $travelTime"
        }

        /**
         * 4. Проверка на NaN и Infinity.
         */
        require(values.none { it.isNaN() || it.isInfinite() }) {
            "Есть NaN или Infinity"
        }

        /**
         * Лог успешной валидации строки.
         */
        println("Строка валидна")
    }
}