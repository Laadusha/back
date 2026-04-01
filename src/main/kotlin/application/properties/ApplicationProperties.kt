package application.properties

import org.nd4j.linalg.activations.Activation
import org.nd4j.linalg.activations.Activation.IDENTITY
import org.nd4j.linalg.activations.Activation.RELU
import org.nd4j.linalg.lossfunctions.LossFunctions
import org.nd4j.linalg.lossfunctions.LossFunctions.LossFunction.MSE
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.validation.annotation.Validated

@Validated
@ConfigurationProperties("application")
data class ApplicationProperties(
    val model: ModelProperties,
    val route: RouteProperties,
)

data class RouteProperties(
    val overpass: OverpassProperties,
)

data class OverpassProperties(
    val baseUrl: String,
    val routeUri: String,
    val timeout: TimeoutProperties,
) {

    data class TimeoutProperties(
        val connectTimeoutMillis: Int = 10_000,
        val responseTimeoutSeconds: Long = 120,
        val readTimeoutSeconds: Long = 120,
        val writeTimeoutSeconds: Long = 120,
    )
}

data class ModelProperties(
    val inputSize: Int = 7,
    val hiddenLayers: List<HiddenLayer> = emptyList(),
    val output: OutputLayer = OutputLayer(),
    val training: Training = Training(),
    val dataSet: DataSetProperties,
) {

    data class HiddenLayer(
        val size: Int = 16,
        val activation: Activation = RELU,
    )

    data class OutputLayer(
        val size: Int = 1,
        val activation: Activation = IDENTITY,
        val lossFunction: LossFunctions.LossFunction = MSE,
    )

    data class Training(
        val epochs: Int = 30,
    )
}

data class DataSetProperties(
    val maxRows: Int,
    val dataSetFilePath: String,
    val trainedModelPath: String,
)

