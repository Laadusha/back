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

/**
 * Реализация ModelService на базе DeepLearning4j.
 *
 * Основные обязанности:
 * - хранение модели в памяти
 * - загрузка модели при старте приложения
 * - обучение модели
 * - предсказание значений
 *
 * Включается только если в конфигурации:
 * application.model.type=DEEP_LEARNING
 */
@Service
@ConditionalOnProperty(prefix = "application", name = ["model.type"], havingValue = "DEEP_LEARNING")
class DeepLearning4jModelService(

    /**
     * Валидатор датасета.
     * Проверяет корректность входных данных перед обучением.
     */
    private val validator: DataSetValidator,

    /**
     * Конфигурационные параметры приложения.
     * Содержит настройки модели, путей и обучения.
     */
    private val properties: ApplicationProperties,

    /**
     * Репозиторий для загрузки датасета и модели из resources.
     */
    private val fileDataSetRepository: FileDataSetRepository,

    ) : ModelService {

    /**
     * Хранилище модели в памяти.
     *
     * Используется AtomicReference для:
     * - потокобезопасности
     * - возможности атомарной замены модели после обучения
     */
    private val modelRef = AtomicReference<MultiLayerNetwork>()

    /**
     * Инициализация при старте приложения.
     *
     * Логика:
     * 1. Пытаемся загрузить модель из resources (model.zip)
     * 2. Если модель есть → загружаем
     * 3. Если нет → создаем пустую (необученную) модель
     *
     * Вызывается автоматически Spring через @PostConstruct.
     */
    @PostConstruct
    fun init() {

        /**
         * Получаем InputStream модели из resources.
         */
        val inputStream = fileDataSetRepository.getModelInputStream()

        /**
         * Выбор сценария:
         * - загрузка модели
         * - создание новой
         */
        val model = if (inputStream != null) {
            println("Найдена модель, загружаем...")

            /**
             * Восстановление модели из потока.
             */
            inputStream.use {
                ModelSerializer.restoreMultiLayerNetwork(it)
            }

        } else {
            println("Модель не найдена, создаем новую...")
            createEmptyModel()
        }

        /**
         * Устанавливаем модель в память.
         */
        modelRef.set(model)

        println("Модель готова к работе")
    }

    /**
     * Предсказание значения.
     *
     * Используется в RoutePredictionService для:
     * - вычисления веса ребра (времени)
     *
     * @param features входной вектор признаков
     * @return предсказанное значение
     */
    override fun predict(features: DoubleArray): Double {

        /**
         * Получаем текущую модель.
         */
        val model = getModel()

        /**
         * Преобразуем массив в ND4J формат (матрица 1xN).
         */
        val input = Nd4j.create(arrayOf(features))

        /**
         * Выполняем forward pass.
         */
        val output = model.output(input)

        /**
         * Возвращаем первое значение.
         */
        return output.getDouble(0)
    }

    /**
     * Обучение модели и замена в runtime.
     *
     * Pipeline:
     * 1. Загрузка датасета
     * 2. Валидация
     * 3. Подготовка features и labels
     * 4. Создание модели
     * 5. Обучение
     * 6. Сохранение модели
     * 7. Замена модели в памяти
     *
     * @return обученная модель
     */
    override fun trainAndReplaceModel(): MultiLayerNetwork {

        /**
         * Загружаем датасет из файла.
         */
        val lines = fileDataSetRepository.getDataSet()

        /**
         * Валидируем данные.
         */
        validator.validateDataSet(lines)

        val featuresList = mutableListOf<DoubleArray>()
        val labelsList = mutableListOf<Double>()

        /**
         * Парсинг CSV.
         *
         * Формат строки:
         * distance, hour, day, pickupLat, pickupLon, dropoffLat, dropoffLon, travelTime
         */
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

            /**
             * Формируем признаки.
             */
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

            /**
             * Формируем целевое значение.
             */
            labelsList.add(travelTime)
        }

        println("Данные загружены: ${featuresList.size}")

        /**
         * Преобразуем в ND4J структуры.
         */
        val features = Nd4j.create(featuresList.toTypedArray())
        val labels = Nd4j.create(labelsList.toDoubleArray(), intArrayOf(labelsList.size, 1))

        val dataset = DataSet(features, labels)

        /**
         * Создаем новую модель.
         */
        val model = createEmptyModel()

        println("Начало обучения...")

        /**
         * Цикл обучения.
         *
         * Количество эпох берется из конфигурации.
         */
        for (epoch in 0 until properties.model.training.epochs) {
            model.fit(dataset)
            println("Epoch $epoch завершен")
        }

        println("Обучение завершено")

        /**
         * Сохраняем модель на диск.
         */
        val modelFile = File(properties.model.dataSet.trainedModelPath)
        ModelSerializer.writeModel(model, modelFile, true)

        println("Модель сохранена: ${modelFile.absolutePath}")

        /**
         * Атомарно заменяем модель в памяти.
         */
        modelRef.set(model)

        println("Модель в памяти обновлена")

        return model
    }

    /**
     * Получение текущей модели.
     *
     * Если модель не инициализирована — выбрасывается ошибка.
     */
    private fun getModel(): MultiLayerNetwork =
        modelRef.get() ?: error("Model not initialized")

    /**
     * Создание пустой (необученной) модели.
     *
     * Архитектура полностью конфигурируется через properties:
     * - input size
     * - hidden layers
     * - output layer
     */
    private fun createEmptyModel(): MultiLayerNetwork {

        val listBuilder = NeuralNetConfiguration.Builder().list()

        /**
         * Первый скрытый слой.
         */
        val firstLayer = properties.model.hiddenLayers.first()

        listBuilder.layer(
            DenseLayer.Builder()
                .nIn(properties.model.inputSize)
                .nOut(firstLayer.size)
                .activation(firstLayer.activation)
                .build()
        )

        /**
         * Остальные скрытые слои.
         */
        properties.model.hiddenLayers.drop(1).forEach { layer ->
            listBuilder.layer(
                DenseLayer.Builder()
                    .nOut(layer.size)
                    .activation(layer.activation)
                    .build()
            )
        }

        /**
         * Выходной слой.
         */
        listBuilder.layer(
            OutputLayer.Builder(properties.model.output.lossFunction)
                .activation(properties.model.output.activation)
                .nOut(properties.model.output.size)
                .build()
        )

        /**
         * Создание и инициализация модели.
         */
        val model = MultiLayerNetwork(listBuilder.build())

        model.init()

        return model
    }

    companion object {

        /**
         * Разделитель CSV.
         */
        private const val CSV_DELIMITER = ","
    }
}