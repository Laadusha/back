package application.converter

import com.opencsv.CSVReader
import com.opencsv.CSVWriter
import java.io.FileWriter
import java.io.InputStreamReader
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

class DataSetConverter {

    fun convertDataSet(filePath: String, newFilePath: String) {
        val inputStream = Thread.currentThread()
            .contextClassLoader
            .getResourceAsStream(filePath)
            ?: throw IllegalArgumentException("Файл $filePath не найден")

        val reader = CSVReader(InputStreamReader(inputStream))
        val writer = CSVWriter(FileWriter(newFilePath))

        val header = reader.readNext()

        val pickupIdx = header.indexOf("pickup_datetime")
        val dropoffIdx = header.indexOf("dropoff_datetime")
        val pickupLonIdx = header.indexOf("pickup_longitude")
        val pickupLatIdx = header.indexOf("pickup_latitude")
        val dropoffLonIdx = header.indexOf("dropoff_longitude")
        val dropoffLatIdx = header.indexOf("dropoff_latitude")
        val distanceIdx = header.indexOf("trip_distance")

        val formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

        // новый header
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
        var total = 0
        var valid = 0

        while (reader.readNext().also { row = it } != null) {
            total++

            try {
                val pickup = LocalDateTime.parse(row!![pickupIdx], formatter)
                val dropoff = LocalDateTime.parse(row!![dropoffIdx], formatter)

                val pickupLat = row!![pickupLatIdx].toDouble()
                val pickupLon = row!![pickupLonIdx].toDouble()
                val dropoffLat = row!![dropoffLatIdx].toDouble()
                val dropoffLon = row!![dropoffLonIdx].toDouble()
                val distance = row!![distanceIdx].toDouble()

                val travelTime = ChronoUnit.MINUTES.between(pickup, dropoff).toDouble()

                // ФИЛЬТРЫ
                if (travelTime <= 0 || travelTime > 120) continue
                if (distance <= 0 || distance > 100) continue

                if (pickupLat !in 40.0..41.0 || dropoffLat !in 40.0..41.0) continue
                if (pickupLon !in -75.0..-72.0 || dropoffLon !in -75.0..-72.0) continue

                // признаки
                val hour = pickup.hour.toDouble()
                val day = pickup.dayOfWeek.value.toDouble()

                // НОРМАЛИЗАЦИЯ

                val distanceNorm = distance / 100.0
                val hourNorm = hour / 24.0
                val dayNorm = day / 7.0

                val pickupLatNorm = pickupLat / 90.0
                val pickupLonNorm = pickupLon / 180.0
                val dropoffLatNorm = dropoffLat / 90.0
                val dropoffLonNorm = dropoffLon / 180.0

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
                continue
            }
        }

        reader.close()
        writer.close()

        println("✅ Done!")
        println("Всего: $total")
        println("Валидных: $valid")
    }
}