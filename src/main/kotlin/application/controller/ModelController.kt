package application.controller

import application.service.model.ModelService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/model")
class ModelController(
    private val modelService: ModelService,
) {

    // отдельный scope для фоновых задач
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @PostMapping
    suspend fun train() {
        // запускаем обучение в фоне
        scope.launch {
            try {
                modelService.trainAndReplaceModel()
            } catch (e: Exception) {
                println("Ошибка обучения: ${e.message}")
            }
        }
    }
}