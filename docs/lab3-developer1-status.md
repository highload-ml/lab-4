# ЛР3 — результат работ разработчика 1

Изменения A1–A4 и стартовый контракт находятся в рабочем дереве. Коммиты и PR не создавались.

- A1: bcrypt, SUPERVISOR, миграция старых аккаунтов, offline bootstrap/recovery, сброс пароля.
- A2: login/me, RS256 JWT, MVC Resource Server, сервисные ограничения управления пользователями, 401/403.
- A3: READ/MANAGE/WRITE/REVIEW, фильтрация проектов в БД, владелец из principal,
  защита вложенных ресурсов/internal API и блокировка конкурентного удаления последних владельцев.
- A4: JWT gateway, Swagger bearerAuth, ключи, Compose, CI, общий smoke и документация.

Контракт и endpoint inventory: [security.md](security.md). Запуск: [README](../README.md).
Теги остаются глобальными: создание — инженер/супервайзер, привязка к эксперименту — WRITE.

## Проверено

- Все шесть модулей собраны через `./gradlew assemble`.
- Docker-free тесты: 148 успешных, включая реальные JWT HTTP-тесты.
- Покрытие строк project-service: **438/551 (79.5%)**; JaCoCo-порог 70% пройден
  даже без PostgreSQL-интеграции.
- `docker compose --env-file .env.example config --quiet`, Python compile, shell syntax и `git diff --check`.

Основная команда проверки:

```sh
./gradlew test assemble :project-service:jacocoTestReport :project-service:jacocoTestCoverageVerification -x :project-service:integrationTest
```

## Ограничение окружения

Полный `./gradlew check jacocoTestReport` был запущен, но Docker вернул 500 при создании
PostgreSQL-контейнера: `error creating overlay mount ... no such file or directory`.
Сбой произошёл до запуска Spring/Liquibase. Поэтому PostgreSQL-интеграция, миграция существующей
БД и полный Compose/smoke остаются неподтверждёнными в этом окружении; тесты подготовлены
и не отключены в обычном `check`/CI. После исправления Docker повторить полный check и команды запуска из README.

## Передача разработчику 2

Tracking/registry не изменялись. Нужно реализовать B1–B4: собственную JWT-проверку, явную передачу
Authorization в Feign, проверку прав/авторства и обновление двух smoke-скриптов. Общая конфигурация
уже исключает Feign 401/403 из сбоев Circuit Breaker; Compose предоставляет сервисам открытый ключ.
Старые B smoke-шаги CI временно исключены с комментарием до адаптации; их Gradle-тесты сохранены.
До B1–B4 полная бизнес-цепочка tracking/registry не готова к использованию с новой защитой.
