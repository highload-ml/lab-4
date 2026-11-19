# Состояние работ разработчика 1

На 22 октября 2026 года реализация A1–A4 и общего bootstrap находится в рабочем дереве.
Код сохранён без коммитов и без создания PR: это один пакет изменений, готовый к ревью и
дальнейшему разбиению по A1–A4 при необходимости.

| Этап | Что реализовано | Проверка |
|---|---|---|
| Bootstrap | Gradle multi-project, Boot 4.1.1/Cloud 2025.1.3 BOM, шесть запускаемых модулей, исходная ЛР1 в `legacy-lab1/`, [контракты](contracts.md) | `./gradlew assemble` |
| A1 | Отдельный MVC/JPA project-service, миграции только project, своя БД, прежние публичные URL, Lombok Entity, soft delete экспериментов | 72 unit/HTTP теста прошли; PostgreSQL-тесты подготовлены |
| A2 | GET `/internal/projects`, `/internal/experiments`, `/internal/.../members` с малыми DTO и ProblemDetail | HTTP/unit тесты прошли; реальный DB-тест подготовлен |
| A3 | Eureka, native Config Server, клиенты с обязательным config import и отдельными файлами в `config/` | Тесты и живой старт JAR с регистрацией tracking/registry прошли |
| A4 | Явные lb-маршруты Gateway, общий Swagger, Dockerfile, Compose, CI и smoke-сценарий | 3 route-теста, `docker compose config`, живой маршрут к tracking/registry прошли |

`./gradlew test assemble :project-service:jacocoTestReport -x :project-service:integrationTest --offline`
прошёл. Без интеграционных тестов project-service имеет 307/438 покрытых строк, то есть 70.1%.
Порог 70% проверяется задачей `:project-service:check` после интеграционных тестов;
отчёт без БД уже превышает порог, но полный `check` остаётся неподтверждённым.

`./gradlew check jacocoTestReport` запускает 13 классов PostgreSQL/Testcontainers, но текущий
Docker возвращает 500 при создании overlay mount (`/var/lib/docker/overlay2/...-init/merged:
no such file or directory`). Сбой происходит до загрузки Spring и Liquibase. Повтор на уже
кешированном `postgres:15-alpine` дал ту же ошибку. Полный Compose старт также не проверен
в этом окружении. При исправном Docker необходимо выполнить:

```sh
./gradlew clean check jacocoTestReport
cp .env.example .env  # затем заменить учебные пароли

docker compose up --build --wait
python3 scripts/smoke.py
```

Smoke script проверяет публичный проектный сценарий. Tracking/registry сейчас имеют только
bootstrap; бизнес-функции и Python-клиент принадлежат B1–B5. После их реализации следует
дополнить smoke полным сценарием до production model version.

Для нестандартного образа PostgreSQL в тестах: `TEST_POSTGRES_IMAGE=postgres:17-alpine`.
