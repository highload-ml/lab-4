# Файловое API и привязка артефактов

| Метод и путь | Запрос | Успешный ответ |
|---|---|---|
| `POST /api/v1/projects/{projectId}/files` | `multipart/form-data`, одна часть `file` | `201 Created` и JSON с `fileId`, `fileName`, `contentType` и `sizeBytes` |
| `GET /api/v1/projects/{projectId}/files/{fileId}/content` | Bearer JWT | `200 OK`, поток байтов с `Content-Type` и `Content-Disposition: attachment` |
| `GET /internal/projects/{projectId}/files/{fileId}` | JWT пользователя, переданный Tracking | `200 OK` и JSON с `fileId`, `projectId`, `fileName`, `contentType` и `sizeBytes` готового файла |
| `POST /api/v1/runs/{runId}/artifacts` | JSON с `name`, `type` и `fileId` для нового способа регистрации | `201 Created`, существующие поля артефакта и добавочное поле `fileId` |

Идентификаторы — строки UUID. `sizeBytes` — целое число байтов, определённое
сервисом при загрузке. Файловый сервис хранит метаданные в PostgreSQL, байты
в приватном S3-бакете SeaweedFS (`weed mini`) под серверным ключом. Том
`seaweed-data` сохраняет объекты между перезапусками Compose. Идентификатор доступен клиенту после
сохранения байтов и метаданных. Скачивание и чтение метаданных выдаются
только для готовых файлов.

## Права и ошибки

- Загрузка требует права `WRITE` проекта. Оно доступно инженеру с ролью
  `OWNER` или `EDITOR` в проекте и супервайзеру.
- Скачивание и внутренний запрос метаданных требуют `READ`. Оно доступно
  участникам проекта и супервайзеру. Внутренний маршрут доступен сервисам
  внутри Compose.
- Tracking применяет действующие проверки записи артефакта, определяет проект
  по run и запрашивает метаданные через внутренний маршрут с исходным JWT.
  Файл должен принадлежать проекту run, независимо от прав пользователя
  в других проектах.

| Статус | Условие |
|---|---|
| `400 Bad Request` | Невалидный запрос, отсутствует часть `file` или смешаны способы регистрации |
| `401 Unauthorized` | JWT отсутствует или недействителен |
| `403 Forbidden` | У пользователя недостаточно прав для операции |
| `404 Not Found` | Проект или run отсутствует, либо файл отсутствует среди готовых файлов указанного проекта |
| `413 Content Too Large` | Файл превышает настраиваемый лимит файлового сервиса |

## Совместимость с ЛР №3

Tracking принимает один из двух форматов регистрации.

- `name`, `type`, `path`, `sizeBytes` — существующий способ. Артефакт сохраняет
  внешний путь и размер из запроса. `fileId` в ответе может быть `null`.
- `name`, `type`, `fileId` — новый способ. Tracking сохраняет `fileId`
  и фактический размер из File Service. `path` в ответе может быть `null`.

Если запрос с `fileId` также содержит `path` или `sizeBytes`, Tracking
возвращает `400`. В миграции требуется добавить nullable-колонку `file_id`
и разрешить `NULL` в `path` для записей с `file_id`. Старые записи сохраняют
путь и доступны по прежнему `artifactId`. API Registry продолжает принимать
`artifactId`.

## Пример работы через Gateway

Для примера нужны `curl`, `jq`, файл `model.bin` и переменные `TOKEN`,
`PROJECT_ID`, `RUN_ID` с действующим JWT, проектом и run для записи артефакта.

```bash
BASE_URL=${BASE_URL:-http://localhost:8080}
FILES_URL="$BASE_URL/api/v1/projects/$PROJECT_ID/files"
ARTIFACTS_URL="$BASE_URL/api/v1/runs/$RUN_ID/artifacts"

metadata=$(curl -fsS -H "Authorization: Bearer $TOKEN" \
  -F 'file=@model.bin;type=application/octet-stream' "$FILES_URL")
FILE_ID=$(jq -er '.fileId' <<< "$metadata")

jq -n --arg fileId "$FILE_ID" '{name:"model.bin",type:"MODEL",fileId:$fileId}' |
  curl -fsS -H "Authorization: Bearer $TOKEN" \
    -H 'Content-Type: application/json' --data-binary @- "$ARTIFACTS_URL"

curl -fsS -H "Authorization: Bearer $TOKEN" \
  -o model.download.bin "$FILES_URL/$FILE_ID/content"
cmp model.bin model.download.bin
```

Пользователь с действующим `OTHER_TOKEN` без доступа к проекту получает
`403` при скачивании.

```bash
curl -sS -o /dev/null -w '%{http_code}\n' \
  -H "Authorization: Bearer $OTHER_TOKEN" "$FILES_URL/$FILE_ID/content"
```

Для проверки границы проектов выдать пользователю право записи в run другого
проекта, затем отправить туда тот же `fileId`. Ожидается `404`, запись
артефакта в другом проекте отсутствует.
