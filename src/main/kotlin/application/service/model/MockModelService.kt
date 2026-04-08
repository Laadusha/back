package application.service.model

import org.deeplearning4j.nn.conf.NeuralNetConfiguration
import org.deeplearning4j.nn.multilayer.MultiLayerNetwork
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.stereotype.Service
import kotlin.math.max

/**
 * Mock реализация ModelService.
 *
 * Работает в тех же единицах, что и ML модель:
 * - на вход получает НОРМАЛИЗОВАННОЕ расстояние (distance_norm)
 * - внутри восстанавливает метры
 *
 * Это гарантирует консистентность с dataset и runtime.
 */
@Service
@ConditionalOnProperty(
    prefix = "application",
    name = ["model.type"],
    havingValue = "MOCK"
)
class MockModelService : ModelService {

    override fun predict(features: DoubleArray): Double {

        /**
         * distance_norm из модели:
         * distance_norm = distance_meters / 100_000
         */
        val distanceNorm = features[0]

        /**
         * Восстанавливаем метры.
         */
        val distanceMeters = distanceNorm * METERS_TO_DATASET_DISTANCE_SCALE

        /**
         * Нормализованные признаки.
         */
        val hourNorm = features[1]
        val dayNorm = features[2]

        /**
         * Денормализация.
         */
        val hour = hourNorm * 24
        val day = dayNorm * 7

        /**
         * Базовая скорость ~ 40 км/ч = 11 м/с
         */
        var speed = BASE_SPEED_MPS

        /**
         * Часы пик
         */
        if (hour in 7.0..10.0 || hour in 17.0..20.0) {
            speed *= PEAK_HOUR_FACTOR
        }

        /**
         * Ночь
         */
        if (hour in 0.0..6.0) {
            speed *= NIGHT_FACTOR
        }

        /**
         * Выходные
         */
        if (day >= 5.0) {
            speed *= WEEKEND_FACTOR
        }

        speed = max(speed, MIN_SPEED_MPS)

        /**
         * time = distance / speed
         */
        val timeSeconds = distanceMeters / 5.5

        return timeSeconds / SECONDS_IN_MINUTE
    }

    override fun trainAndReplaceModel(): MultiLayerNetwork {
        return MultiLayerNetwork(
            NeuralNetConfiguration.Builder()
                .list()
                .build()
        )
    }

    companion object {

        /**
         * Тот же коэффициент, что и в RoutePredictionService.
         */
        private const val METERS_TO_DATASET_DISTANCE_SCALE = 100_000.0

        /**
         * Базовая скорость (м/с).
         */
        private const val BASE_SPEED_MPS = 11.0

        /**
         * Коэффициенты среды.
         */
        private const val PEAK_HOUR_FACTOR = 0.5
        private const val NIGHT_FACTOR = 1.3
        private const val WEEKEND_FACTOR = 1.2

        /**
         * Минимальная скорость.
         */
        private const val MIN_SPEED_MPS = 1.0

        /**
         * Секунд в минуте.
         */
        private const val SECONDS_IN_MINUTE = 60.0
    }
}