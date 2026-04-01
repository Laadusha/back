package application.service.model

import org.deeplearning4j.nn.conf.NeuralNetConfiguration
import org.deeplearning4j.nn.multilayer.MultiLayerNetwork
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.stereotype.Service
import kotlin.math.max

@Service
@ConditionalOnProperty(prefix = "application", name = ["model.type"], havingValue = "MOCK")
class MockModelService : ModelService {

    override fun predict(features: DoubleArray): Double {
        val distance = features[0]          // метры
        val hourNorm = features[1]          // 0..1
        val dayNorm = features[2]           // 0..1

        val hour = hourNorm * 24
        val day = dayNorm * 7

        // базовая скорость (м/с) ~ 40 км/ч
        var speed = 11.0

        // имитация пробок (часы пик)
        if (hour in 7.0..10.0 || hour in 17.0..20.0) {
            speed *= 0.5
        }

        // ночь — быстрее
        if (hour in 0.0..6.0) {
            speed *= 1.3
        }

        // выходные — меньше пробок
        if (day >= 5.0) {
            speed *= 1.2
        }

        // защита от деления на 0
        speed = max(speed, 1.0)

        // ⏱ время = расстояние / скорость
        val timeSeconds = distance / speed

        // возвращаем минуты (как в твоей модели)
        return timeSeconds / 60.0
    }

    override fun trainAndReplaceModel(): MultiLayerNetwork {
        return MultiLayerNetwork(NeuralNetConfiguration.Builder().list().build())
    }
}
