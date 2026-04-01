package application.service.model

import org.deeplearning4j.nn.multilayer.MultiLayerNetwork

interface ModelService {

    fun predict(features: DoubleArray): Double

    fun trainAndReplaceModel(): MultiLayerNetwork
}
