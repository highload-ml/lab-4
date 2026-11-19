# Решения bootstrap

- Java 21, Spring Boot 4.1.1, Spring Cloud BOM 2025.1.3, springdoc 3.1.0.
  [Официальная матрица](https://spring.io/projects/spring-cloud/) допускает Boot 4.1.x
  начиная с Cloud 2025.1.2. Compatibility verifier не отключён.
- Обычный Gradle multi-project, без собственных Gradle-плагинов и общих доменных модулей.
- Circuit Breaker: Spring Cloud CircuitBreaker + Resilience4j. Hystrix не подключаем:
  [проект находится в maintenance mode](https://github.com/Netflix/Hystrix).
  Реализация Feign/Breaker и таблица параметров принадлежат B4.
  [Документация CircuitBreaker](https://spring.io/projects/spring-cloud-circuitbreaker).
- Config Server использует native filesystem, а клиенты обязательный configserver import:
  недоступный Config Server останавливает запуск вместо скрытого использования неверной БД.
  [Native backend](https://docs.spring.io/spring-cloud-config/reference/server/environment-repository/file-system-backend.html).
  Переменные DB_PASSWORD разрешаются в окружении клиента. Секреты не хранятся в config-repo/.
- Eureka и Config Server стартуют независимо, чтобы избежать циклической зависимости.
  В конфигурации клиентов локально только имя и адрес Config Server; прочие настройки в config-repo/.
- Gateway использует `lb://` и явные маршруты. Автоматическая публикация всех путей Eureka выключена.
  [Пространство настроек Gateway 5](https://docs.spring.io/spring-cloud-gateway/reference/spring-cloud-gateway-server-webflux/configuration.html)
  — `spring.cloud.gateway.server.webflux`.
- PostgreSQL: один локальный контейнер, три базы и три роли; только project-service имеет
  перенесённые миграции. Tracking/registry bootstrap не заявляет о готовности R2DBC/JPA логики.
- Исходная ЛР1 сохранена в `legacy-lab1/` и включается через `-PincludeLegacy`.
  Это исходник для B1–B5 и отдельное приложение, не участник Compose.

## Доверенная сеть

Gateway — публичная точка входа. Бизнес-сервисы и PostgreSQL не публикуют порты хоста.
Eureka/Config привязаны к 127.0.0.1 для локальной диагностики. Внутренние HTTP API пока без
аутентификации согласно лабораторному scope; прямой доступ разрешён только доверенной сети.
Project-service принимает forwarded-заголовки только от этой сети. При размещении за внешним
reverse proxy требуется определить его доверенную границу отдельно.

## Проверка конфигурации после изменения

1. Изменить, например, `app.pagination.max-page-size` в `config-repo/project-service/application-dev.yml`.
2. Проверить `curl http://localhost:8888/project-service/default`.
3. Перезапустить `docker compose restart project-service`.
4. Выполнить список с size выше нового предела через Gateway.

Refresh/Bus и hot reload клиента намеренно не добавлены. Сервер читает native-файлы при запросе.
