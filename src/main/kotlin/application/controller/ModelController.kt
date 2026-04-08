package application.controller

import application.service.model.ModelService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

/**
 * REST контроллер для управления ML моделью.
 *
 * Назначение:
 * - предоставляет endpoint для запуска обучения модели
 * - обучение выполняется асинхронно (в фоне)
 * - не блокирует HTTP поток
 *
 * API:
 * POST /model
 */
@RestController
@RequestMapping("/model")
class ModelController(

    /**
     * Сервис модели (может быть:
     * - DeepLearning4jModelService
     * - MockModelService
     */
    private val modelService: ModelService,
) {

    /**
     * CoroutineScope для фоновых задач.
     *
     * SupervisorJob:
     * - ошибки в одной корутине не падают весь scope
     *
     * Dispatchers.Default:
     * - пул потоков для CPU-bound задач (подходит для ML обучения)
     */
    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.Default
    )

    /**
     * Endpoint для запуска обучения модели.
     *
     * Особенности:
     * - обучение запускается асинхронно
     * - HTTP ответ возвращается сразу
     * - обучение продолжается в фоне
     *
     * Поведение:
     * 1. Клиент отправляет POST /model
     * 2. Сервер сразу отвечает (200 OK)
     * 3. В фоне запускается обучение
     *
     * Ошибки:
     * - не пробрасываются в HTTP ответ
     * - логируются в консоль
     */
    @PostMapping
    suspend fun train() {

        /**
         * Запуск фоновой задачи обучения.
         */
        scope.launch {

            try {
                /**
                 * Основной процесс:
                 * - загрузка датасета
                 * - обучение модели
                 * - сохранение модели
                 * - обновление модели в памяти
                 */
                modelService.trainAndReplaceModel()

            } catch (e: Exception) {

                /**
                 * Логирование ошибки.
                 *
                 * Важно:
                 * - не влияет на HTTP ответ
                 * - не останавливает приложение
                 */
                println("Ошибка обучения: ${e.message}")
            }
        }
    }
}