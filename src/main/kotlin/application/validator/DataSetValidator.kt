package application.validator

import application.domain.RowData
import org.springframework.stereotype.Component

@Component
class DataSetValidator {

    fun validateDataSet(dataSet: List<String>) {
        dataSet.forEach(this::validateRow)
    }

    private fun validateRow(row: String) {
        val parts = row.split(",")

        require(parts.size == 8) {
            "Неверное количество колонок: ${parts.size}"
        }

        val values = parts.mapIndexed { index, value ->
            val clean = value.replace("\"", "").trim()

            clean.toDoubleOrNull()
                ?: throw IllegalArgumentException("Не число в колонке $index: '$value'")
        }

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

        val (distance, hour, day, pickupLat, pickupLon, dropoffLat, dropoffLon, travelTime) = rowData

        // 1. Нормализованные признаки [0,1]
        require(distance in 0.0..1.0) { "distance вне диапазона: $distance" }
        require(hour in 0.0..1.0) { "hour вне диапазона: $hour" }
        require(day in 0.0..1.0) { "day вне диапазона: $day" }

        // 2. Координаты (у тебя нормализованы около [-1,1])
        require(pickupLat in -1.0..1.0) { "pickupLat вне диапазона: $pickupLat" }
        require(pickupLon in -1.0..1.0) { "pickupLon вне диапазона: $pickupLon" }
        require(dropoffLat in -1.0..1.0) { "dropoffLat вне диапазона: $dropoffLat" }
        require(dropoffLon in -1.0..1.0) { "dropoffLon вне диапазона: $dropoffLon" }

        // 3. Target
        require(travelTime > 0) { "travel_time <= 0: $travelTime" }

        // 4. NaN / Infinity
        require(values.none { it.isNaN() || it.isInfinite() }) {
            "Есть NaN или Infinity"
        }

        println("✅ Строка валидна")
    }
}