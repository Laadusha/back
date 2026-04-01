package application.service.model

import application.properties.ApplicationProperties
import application.repository.FileDataSetRepository
import application.utils.cleanDouble
import application.validator.DataSetValidator
import jakarta.annotation.PostConstruct
import org.deeplearning4j.nn.conf.NeuralNetConfiguration
import org.deeplearning4j.nn.conf.layers.DenseLayer
import org.deeplearning4j.nn.conf.layers.OutputLayer
import org.deeplearning4j.nn.multilayer.MultiLayerNetwork
import org.deeplearning4j.util.ModelSerializer
import org.nd4j.linalg.dataset.DataSet
import org.nd4j.linalg.factory.Nd4j
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.stereotype.Service
import java.io.File
import java.util.concurrent.atomic.AtomicReference

@Service
@ConditionalOnProperty(prefix = "application", name = ["model.type"], havingValue = "DEEP_LEARNING")
class DeepLearning4jModelService(
    private val validator: DataSetValidator,
    private val properties: ApplicationProperties,
    private val fileDataSetRepository: FileDataSetRepository,
) : ModelService {

    /**
     * Храним модель в памяти (thread-safe)
     */
    private val modelRef = AtomicReference<MultiLayerNetwork>()

    /**
     * Инициализация при старте приложения
     *
     * 1. Если есть model.zip → загружаем
     * 2. Если нет → создаем пустую модель
     */
    @PostConstruct
    fun init() {
        val inputStream = fileDataSetRepository.getModelInputStream()

        val model = if (inputStream != null) {
            println("Найдена модель, загружаем...")

            inputStream.use {
                ModelSerializer.restoreMultiLayerNetwork(it)
            }

        } else {
            println("Модель не найдена, создаем новую...")
            createEmptyModel()
        }

        modelRef.set(model)

        println("Модель готова к работе")
    }

    /**
     * Предсказание (используется routing сервисом)
     */
    override fun predict(features: DoubleArray): Double {
        val model = getModel()

        val input = Nd4j.create(arrayOf(features))
        val output = model.output(input)

        return output.getDouble(0)
    }

    /**
     *   ГЛАВНЫЙ МЕТОД ОБУЧЕНИЯ (будет дергаться через REST)
     *
     *   После обучения:
     * - модель сохраняется
     * - модель в памяти обновляется
     */
    override fun trainAndReplaceModel(): MultiLayerNetwork {
        val lines = fileDataSetRepository.getDataSet()

        validator.validateDataSet(lines)

        val featuresList = mutableListOf<DoubleArray>()
        val labelsList = mutableListOf<Double>()

        for (line in lines) {
            val parts = line.split(CSV_DELIMITER)

            val distance = parts[0].cleanDouble()
            val hour = parts[1].cleanDouble()
            val day = parts[2].cleanDouble()
            val pickupLat = parts[3].cleanDouble()
            val pickupLon = parts[4].cleanDouble()
            val dropoffLat = parts[5].cleanDouble()
            val dropoffLon = parts[6].cleanDouble()
            val travelTime = parts[7].cleanDouble()

            featuresList.add(
                doubleArrayOf(
                    distance,
                    hour,
                    day,
                    pickupLat,
                    pickupLon,
                    dropoffLat,
                    dropoffLon
                )
            )

            labelsList.add(travelTime)
        }

        println("Данные загружены: ${featuresList.size}")

        val features = Nd4j.create(featuresList.toTypedArray())
        val labels = Nd4j.create(labelsList.toDoubleArray(), intArrayOf(labelsList.size, 1))

        val dataset = DataSet(features, labels)

        val model = createEmptyModel()

        println("Начало обучения...")

        for (epoch in 0 until properties.model.training.epochs) {
            model.fit(dataset)
            println("Epoch $epoch завершен")
        }

        println("Обучение завершено")

        // сохраняем модель
        val modelFile = File(properties.model.dataSet.trainedModelPath)
        ModelSerializer.writeModel(model, modelFile, true)

        println("Модель сохранена: ${modelFile.absolutePath}")

        // ГЛАВНОЕ — атомарно подменяем модель в памяти
        modelRef.set(model)

        println("Модель в памяти обновлена")

        return model
    }

    /**
     * Получение текущей модели (используется в routing)
     */
    private fun getModel(): MultiLayerNetwork =
        modelRef.get() ?: error("Model not initialized")

    /**
     * Создание НЕ обученной модели
     */
    private fun createEmptyModel(): MultiLayerNetwork {
        val listBuilder = NeuralNetConfiguration.Builder().list()

        // Первый слой (с input size)
        val firstLayer = properties.model.hiddenLayers.first()

        listBuilder.layer(
            DenseLayer.Builder()
                .nIn( properties.model.inputSize)
                .nOut(firstLayer.size)
                .activation(firstLayer.activation)
                .build()
        )

        // Остальные hidden layers
        properties.model.hiddenLayers.drop(1).forEach { layer ->
            listBuilder.layer(
                DenseLayer.Builder()
                    .nOut(layer.size)
                    .activation(layer.activation)
                    .build()
            )
        }

        // Output layer
        listBuilder.layer(
            OutputLayer.Builder(properties.model.output.lossFunction)
                .activation(properties.model.output.activation)
                .nOut(properties.model.output.size)
                .build()
        )

        val model = MultiLayerNetwork(listBuilder.build())

        model.init()
        return model
    }

    companion object {
        private const val CSV_DELIMITER = ","
    }
}