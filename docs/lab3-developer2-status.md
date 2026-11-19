# ЛР3 — результат работ разработчика 2

Ветка: `feature/lab3-reactive-authorization`. Изменения оформлены отдельными коммитами
по конфигурации, bootstrap, tracking, registry и сквозной проверке. PR не создавался.

- Config repository: `config-repo/application-dev.yml` и `<service>/application-dev.yml`,
  как в leomag/configs-repo; native backend читает корень и каталог приложения.
- B1: Resource Server RS256 в обоих WebFlux-сервисах, роли, Problem Details 401/403,
  явная передача Actor/Bearer в сервисы и Feign без ThreadLocal.
- B2: автор run из JWT; READ/WRITE реального проекта; изменение только автором;
  защита метрик, артефактов и internal API. Проверки до локальных транзакций.
- B3: регистрация для инженера, stage/promote для ревьюера; проверка источника;
  транзакции нумерации и публикации сохранены. Actor ID удалены из входных DTO.
- B4: JWT-aware smoke, Swagger bearerAuth, проверки реальных подписей,
  конкурентных запросов двух пользователей и Circuit Breaker для 401/403.

Для общей приёмки также исправлены старые JWT-фикстуры project-service,
добавлен отсутствовавший генератор ключей, обновлены README и CI.
Исправлены права PostgreSQL init-скрипта и отключён Config Server import для offline-профилей.
Private key имеет права 0600; APP_UID/APP_GID позволяют читать bind mount владельцу.

Проверено: `./gradlew check jacocoTestReport assemble --continue --offline` — успешно,
272 теста, без failures/errors/skips. Покрытие строк: project 98,2%, tracking 97,5%, registry 98,6%.
Также прошли `git diff --check`, Python compile, shell syntax и Compose config.

Сквозная проверка выполнена в отдельном Compose-проекте на порту 18080:
все шесть образов собраны Dockerfile, все семь сервисов healthy, bootstrap с пустой БД
и повторный bootstrap успешны. Все три сценария (`smoke.py`, `tracking-smoke.py`,
`registry-smoke.py`) прошли через реальный Gateway. Проверены отказ постороннему,
VIEWER, актуальность членства, запрет run для ревьюера и stage/promote для инженера.
Тестовые контейнеры и том удалены; пользовательские окружения не затрагивались.
