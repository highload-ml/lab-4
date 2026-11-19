# Контракт безопасности ЛР3

## Область реализации

Реализованы project-service, gateway, tracking и registry. Каждый бизнес-сервис проверяет
JWT самостоятельно. Feign-клиенты передают исходный Bearer явным параметром.
В CI включены все Gradle-тесты и три smoke-сценария через Gateway.

## Вход и токены

`POST /api/v1/auth/login` принимает `{"nickname":"...","password":"..."}` и возвращает
`{"accessToken":"...","tokenType":"Bearer","expiresIn":900}` с `Cache-Control: no-store`.
Неверный пароль, неизвестный пользователь и аккаунт с обязательным сбросом дают одинаковый
`401` с detail `Invalid credentials`. Публичной регистрации нет.

Каждый защищённый запрос передаёт `Authorization: Bearer <accessToken>`.
`GET /api/v1/auth/me` возвращает `id`, `nickname`, `role`, `createdAt`.
JWT: RS256, `sub` UUID, `roles` массив глобальных ролей (сейчас одна), `iss=highload-ml`
(переопределяется `JWT_ISSUER`), `aud=[highload-ml-api]`, `iat`, `exp`, `jti`, TTL 900 секунд.
Подпись, issuer, audience, срок и UUID subject проверяются gateway и project-service.
Права преобразуются в Spring authorities `ROLE_SUPERVISOR`, `ROLE_ML_ENGINEER`, `ROLE_REVIEWER`.

Refresh/revocation не реализованы. Изменение глобальной роли, сброс пароля и удаление пользователя
не отзывают уже выданный JWT: его claims действуют до истечения 15 минут. Членство читается
из БД при каждой проверке. `/me` после удаления возвращает 404. Для восстановления доступа
после смены ключа нужен повторный login.

## Матрица прав

Супервайзер имеет административный доступ к проектам, но не обходит бизнес-инварианты.
Для остальных глобальная роль определяет действие, проектная — область доступа:

| Действие | SUPERVISOR | ML_ENGINEER | REVIEWER |
|---|---|---|---|
| Создание/изменение/удаление аккаунтов, сброс пароля | Да | Нет | Нет |
| Чтение аккаунтов | Все | Только свой | Только свой |
| Создание проекта | Да | Да | Нет |
| Чтение проекта и вложенных ресурсов | Все | Участник | Участник |
| Управление проектом и участниками | Да | OWNER | Нет |
| Изменение экспериментов и их тегов | Да | OWNER/EDITOR | Нет |
| Создание глобального тега | Да | Да | Нет |
| Чтение глобальных тегов | Да | Да | Да |
| Создание run / регистрация версии | Да | OWNER/EDITOR | Нет |
| Изменение run, метрики, артефакты | Да | Автор + OWNER/EDITOR | Нет |
| Stage/promote | Да | Нет | OWNER/EDITOR |

Теги в текущей модели глобальные, без projectId: их справочник не фильтруется по проекту.
Привязка тега к эксперименту проверяет WRITE на проект. VIEWER получает только чтение.
`ProjectService.findAll` фильтрует членство в SQL, поэтому размер страницы и total корректны.
Создание проекта принимает только `name`, `description`; владелец берётся из principal.
Лишний `ownerId` не используется. Нельзя повысить права через `UpdateUserRequest`:
весь метод обновления пользователя доступен только супервайзеру.

## Endpoint inventory

Все URL ниже требуют JWT, кроме явно отмеченных. `p`, `e`, `u`, `r`, `v`, `t`, `a`, `m` — UUID.
READ — членство; MANAGE — инженер OWNER; WRITE — инженер OWNER/EDITOR;
REVIEW — ревьюер OWNER/EDITOR. Супервайзер удовлетворяет всем четырём разрешениям.

| Метод и URL | Правило |
|---|---|
| POST `/api/v1/auth/login` | Публичный вход |
| GET `/api/v1/auth/me` | Текущий пользователь |
| POST, GET `/api/v1/users` | SUPERVISOR |
| GET `/api/v1/users/{u}` | SUPERVISOR либо свой UUID |
| PUT, DELETE `/api/v1/users/{u}` | SUPERVISOR |
| POST `/api/v1/users/{u}/reset-password` | SUPERVISOR; тело `{"password":"..."}`; 204 |
| POST `/api/v1/projects` | SUPERVISOR или ML_ENGINEER; владелец из JWT |
| GET `/api/v1/projects` | Все для SUPERVISOR, свои для остальных |
| GET `/api/v1/projects/{p}` | READ |
| PUT, DELETE `/api/v1/projects/{p}` | MANAGE |
| GET `/api/v1/projects/{p}/members[/{u}]` | READ |
| POST `/api/v1/projects/{p}/members` | MANAGE; userId — целевой участник |
| PUT, DELETE `/api/v1/projects/{p}/members/{u}` | MANAGE; последний OWNER сохраняется |
| GET `/api/v1/projects/{p}/experiments[/{e}]` | READ |
| POST `/api/v1/projects/{p}/experiments` | WRITE |
| PUT, DELETE `/api/v1/projects/{p}/experiments/{e}` | WRITE |
| PUT, DELETE `/api/v1/projects/{p}/experiments/{e}/tags/{t}` | WRITE |
| GET `/api/v1/tags[/{t}]` | Авторизованный пользователь |
| POST `/api/v1/tags` | SUPERVISOR или ML_ENGINEER |
| GET `/internal/projects/{p}` | READ |
| GET `/internal/experiments/{e}` | READ проекта эксперимента, включая исторические |
| GET `/internal/projects/{p}/members/{u}` | READ и свой UUID либо MANAGE/SUPERVISOR |
| GET `/internal/projects/{p}/access?permission=READ\|WRITE\|MANAGE\|REVIEW` | Проверить principal; 204 при успехе |
| GET `/v3/api-docs/**`, `/swagger-ui/**`, `/swagger-ui.html` | Публичная документация |
| GET `/actuator/health`, `/actuator/health/readiness`, `/actuator/health/liveness` | Публичный статус без деталей |
| Остальные `/actuator/**` | Запрещены |

Endpoints tracking/registry:

| Метод и URL | Требуемое правило |
|---|---|
| POST `/api/v1/experiments/{e}/runs` | WRITE; authorId из JWT |
| GET `/api/v1/experiments/{e}/runs`, `/api/v1/runs/{r}` | READ реального проекта |
| POST `/api/v1/runs/{r}/start`, `/complete`, `/fail` | WRITE + автор либо SUPERVISOR |
| GET `/api/v1/runs/{r}/metrics[/{m}]`, `/artifacts[/{a}]` | READ |
| POST `/api/v1/runs/{r}/metrics`, `/metrics/batch`, `/artifacts` | WRITE + автор либо SUPERVISOR |
| GET `/internal/artifacts/{a}` | READ реального проекта |
| POST `/api/v1/projects/{p}/model-versions` | WRITE; actor из JWT |
| GET `/api/v1/projects/{p}/model-versions[/{v}]`, `/production` | READ |
| POST `/api/v1/projects/{p}/model-versions/{v}/stage`, `/promote` | REVIEW |

Скобки `[/{id}]` обозначают два endpoint: список и отдельный ресурс. Остальные методы не добавляются.
Gateway блокирует `/internal/**`, не включает discovery locator, маршрутизирует `/api/v1/auth/**`
в project-service и сохраняет исходный Authorization. Config Server/Eureka не публикуют host ports.

## Контракт internal access для разработчика 2

Передать исходный JWT отдельным аргументом `@RequestHeader("Authorization") String authorization`
Feign-метода. Для WebFlux извлечь JWT из Reactor Context до `boundedElastic` и передать явно;
не использовать servlet ThreadLocal для получения пользователя после переключения потока.

`GET /internal/projects/{p}/access?permission=WRITE` возвращает 204 без тела, 401 при неверном
JWT, 403 при недостаточных правах, 404 при отсутствии проекта, 400 при неизвестном permission.
Для run получить проект через внутренние сведения об эксперименте, затем проверить WRITE;
авторство проверяет tracking по сохранённому `authorId`. Для REVIEW использовать тот же endpoint.
READ-проверка не требует активности эксперимента; запрет новых run для удалённого эксперимента
остаётся бизнес-правилом tracking. Не кэшировать положительное решение между запросами.

Ошибки безопасности — `application/problem+json`, поля `type`, `title`, `status`, `detail`;
401 содержит `WWW-Authenticate: Bearer`. Недоступность удалённой проверки — 503, без записи.
401/403 исключены из ошибок Circuit Breaker в общей конфигурации; не заменять их fallback-успехом.
`X-User-Id` и `X-Role` не являются источниками личности или прав.

## Пароли и миграция

Новые пароли: `DelegatingPasswordEncoder`, bcrypt с индивидуальной солью, префикс `{bcrypt}`.
Минимум 8 символов, максимум 72 UTF-8 байта; пароль передаётся только в login/create/reset DTO.
DTO с секретами имеют скрывающий `toString`; ответы используют отдельные модели без пароля/хэша.
Не включать body/header logging на proxy и в приложении. Вне локального окружения использовать HTTPS.

Миграция `007-security.yml` переводит ADMIN в SUPERVISOR, заменяет старые непригодные пароли
маркером `!reset-required!` и ставит `password_reset_required`. Общий пароль не назначается.
Административный reset снимает признак. Старые Liquibase changeset не изменены.

Первый аккаунт — отдельная offline-команда `account-init` с профилем bootstrap. Она запускает
миграции, блокирует таблицу users в транзакции и создаёт аккаунт только в пустой таблице.
Повторный запуск не меняет данные. Профиль recover-supervisor обновляет только явно выбранный
существующий nickname. Оба профиля требуют `web-application-type=none` и завершают контекст.
Полные команды и сценарий запуска находятся в README.

Тестовая RSA-пара в `src/test/resources/keys` публична и предназначена только для тестов.
Рабочие ключи генерируются `scripts/generate-jwt-keys.sh`; каталог secrets исключён из Git
и Docker build context. Только project-service монтирует закрытый ключ. Config Server ключи не хранит.
