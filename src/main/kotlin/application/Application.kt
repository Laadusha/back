package application

import org.springframework.boot.SpringApplication
import org.springframework.boot.autoconfigure.SpringBootApplication
import reactor.core.publisher.Hooks

/**
 * Главный класс Spring Boot приложения.
 *
 * Аннотация @SpringBootApplication включает:
 * - @Configuration — класс конфигурации Spring
 * - @EnableAutoConfiguration — автоконфигурация Spring Boot
 * - @ComponentScan — сканирование компонентов (сервисов, контроллеров и т.д.)
 *
 * ВАЖНО:
 * Класс должен находиться в корневом пакете (application),
 * чтобы Spring корректно просканировал все под-пакеты.
 */
@SpringBootApplication
class Application

/**
 * Точка входа в приложение.
 *
 * @param args аргументы командной строки
 *
 * Основные действия:
 *
 * 1. Включение автоматической передачи контекста Reactor:
 *    Hooks.enableAutomaticContextPropagation()
 *
 *    Это необходимо для:
 *    - корректной работы корутин + WebFlux
 *    - передачи MDC (логирования)
 *    - traceId / spanId (если будет tracing)
 *
 *    Без этого:
 *    - может теряться контекст между потоками
 *    - проблемы с логами и безопасностью
 *
 * 2. Запуск Spring Boot приложения:
 *    SpringApplication.run(...)
 *
 *    Поднимает:
 *    - embedded Netty сервер
 *    - Spring context
 *    - все бины (@Service, @Controller и т.д.)
 */
fun main(args: Array<String>) {

    // Включаем propagation контекста для Reactor (важно для корутин и WebFlux)
    Hooks.enableAutomaticContextPropagation()

    // Запуск приложения
    SpringApplication.run(Application::class.java, *args)
}