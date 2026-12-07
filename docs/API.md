# Описание API

Базовый адрес: `http://localhost:8080`. Тело запросов и ответов в формате JSON (UTF-8), кроме выгрузки CSV. Имена полей в snake_case. Полные примеры запросов и ответов по всем сценариям ТЗ находятся в [demo-output.txt](demo-output.txt).

## Роль и компания

Аутентификации нет. Роль и компания имитируются заголовками, этот способ подходит только для локального прототипа.

- `X-Role`: `recruiter` или `company`, обязателен для всех запросов
- `X-Company-Id`: идентификатор тестовой компании, обязателен для роли company (1 или 2). Для роли recruiter не учитывается

Ошибки заголовков:

- нет `X-Role` или неизвестная роль: 400
- роль company без `X-Company-Id` или с нечисловым значением: 400
- компания с таким идентификатором не существует: 403

## Ошибки

Тело ошибки:

```json
{
  "error" : "Некорректные входные данные",
  "details" : [ "title: не должно быть пустым", "min_experience_years: должно быть не меньше 0", "salary_budget_max: должно быть положительным числом" ]
}
```

Поле `details` есть только у ошибок проверки полей и перечисляет все неверные поля.

- 400: неверные поля, тело не JSON, нечисловой идентификатор в пути, ошибка заголовков роли
- 403: роли не разрешена операция, объект принадлежит другой компании, компании не предлагали кандидата
- 404: вакансия, кандидат, кандидатура или пункт чек-листа не найдены, неизвестный маршрут
- 405: метод не поддерживается для существующего пути
- 409: недопустимый переход статуса, вакансия закрыта, повторное предложение той же пары, закрытие вакансии без кандидатуры started
- 500: непредвиденная ошибка сервера, подробности пишутся в лог

Проверки идут в порядке: заголовки роли, поля тела, роль операции, существование объекта, принадлежность компании, статус. Исключение: пустая причина отказа проверяется после прав и статуса. Ни одна отклонённая операция не меняет данные.

## Правила полей

- текстовые поля обязательны, пробельные символы по краям (включая неразрывный пробел) обрезаются, после обрезки значение не должно быть пустым, длина до 255 символов
- `min_experience_years`, `experience_years`: целое число JSON (не строка и не дробь), не меньше 0
- `salary_budget_max`, `salary_expectation`: число больше 0, не более двух знаков после запятой
- `vacancy_id`, `candidate_id` в теле: положительное целое число
- `reason`: строка до 1000 символов, после обрезки пробелов не пустая
- тело с повторяющимися ключами JSON, с данными после закрывающей скобки или с числом, которое не удаётся разобрать, отклоняется с кодом 400

## Вакансии

### POST /api/vacancies

Создать вакансию. Роль: company. Вакансия принадлежит компании из `X-Company-Id`, статус при создании `open`.

```bash
curl -X POST http://localhost:8080/api/vacancies -H 'X-Role: company' -H 'X-Company-Id: 1' \
  -H 'Content-Type: application/json' \
  -d '{"title":"Java-разработчик","specialization":"Java","min_experience_years":3,"salary_budget_max":200000}'
```

Ответ 201:

```json
{
  "vacancy_id" : 1,
  "company_id" : 1,
  "title" : "Java-разработчик",
  "specialization" : "Java",
  "min_experience_years" : 3,
  "salary_budget_max" : 200000,
  "status" : "open"
}
```

Ошибки: 400, 403 для роли recruiter.

### GET /api/vacancies

Список вакансий, упорядочен по `vacancy_id`. Рекрутер получает все вакансии, компания только свои. Ответ 200: массив объектов вакансии.

### GET /api/vacancies/{id}

Карточка вакансии. Рекрутер видит любую, компания только свою. Ответ 200: объект вакансии. Ошибки: 403 для чужой вакансии, 404.

### GET /api/vacancies/{id}/applications

Предложенные на вакансию кандидатуры с текущими статусами и данными кандидатов. Доступ как у карточки вакансии.

Ответ 200:

```json
[ {
  "application_id" : 1,
  "vacancy_id" : 1,
  "status" : "proposed",
  "candidate" : {
    "candidate_id" : 1,
    "name" : "Иван",
    "specialization" : "Java",
    "experience_years" : 4,
    "salary_expectation" : 180000
  }
} ]
```

Ошибки: 403, 404.

### GET /api/vacancies/{id}/matches

Результаты подбора для открытой вакансии. Роль: recruiter. Оцениваются все кандидаты из базы.

Ответ 200 (сокращён до одного кандидата):

```json
{
  "vacancy_id" : 1,
  "results" : [ {
    "candidate_id" : 2,
    "name" : "Анна",
    "score" : 2,
    "criteria" : [ {
      "criterion" : "specialization",
      "matched" : true,
      "points" : 1,
      "explanation" : "Специализация кандидата «Java» совпадает со специализацией вакансии «Java»"
    }, {
      "criterion" : "experience",
      "matched" : false,
      "points" : 0,
      "explanation" : "Опыт кандидата 1 (лет), требуется не меньше 3: опыта недостаточно"
    }, {
      "criterion" : "salary",
      "matched" : true,
      "points" : 1,
      "explanation" : "Зарплатные ожидания кандидата 190000 не превышают бюджет вакансии 200000"
    } ]
  } ]
}
```

`results` отсортирован по убыванию `score`, при равенстве по возрастанию `candidate_id`. Ошибки: 403 для роли company, 404, 409 для закрытой вакансии.

### POST /api/vacancies/{id}/close

Закрыть вакансию. Роль: recruiter. Тело не требуется. У вакансии должна быть хотя бы одна кандидатура в статусе started.

Ответ 200: объект вакансии со статусом `closed`. Ошибки: 403, 404, 409 если вакансия уже закрыта или нет кандидатуры started:

```json
{
  "error" : "Вакансию 1 нельзя закрыть: нет кандидатуры в статусе started"
}
```

### GET /api/vacancies/{id}/applications/export

Дополнительное задание 1. Выгрузка кандидатур вакансии в CSV. Доступ как у карточки вакансии. Ответ 200, `Content-Type: text/csv; charset=utf-8`, файл `vacancy-{id}-applications.csv`:

```
application_id,candidate_id,candidate_name,specialization,status
1,1,Иван,Java,rejected
2,2,Анна,Java,started
3,3,Олег,QA,proposed
```

Ошибки: 403, 404.

## Кандидаты

### POST /api/candidates

Создать кандидата. Роль: recruiter.

```bash
curl -X POST http://localhost:8080/api/candidates -H 'X-Role: recruiter' \
  -H 'Content-Type: application/json' \
  -d '{"name":"Иван","specialization":"Java","experience_years":4,"salary_expectation":180000}'
```

Ответ 201:

```json
{
  "candidate_id" : 1,
  "name" : "Иван",
  "specialization" : "Java",
  "experience_years" : 4,
  "salary_expectation" : 180000
}
```

Ошибки: 400, 403 для роли company.

### GET /api/candidates/{id}

Карточка кандидата. Рекрутер видит любую. Компания видит карточку только если кандидата предлагали хотя бы на одну её вакансию. Ответ 200: объект кандидата. Ошибки: 403, 404.

## Кандидатуры

Объект кандидатуры:

```json
{
  "application_id" : 2,
  "vacancy_id" : 1,
  "candidate_id" : 2,
  "status" : "accepted"
}
```

### POST /api/applications

Предложить кандидата на вакансию. Роль: recruiter.

```bash
curl -X POST http://localhost:8080/api/applications -H 'X-Role: recruiter' \
  -H 'Content-Type: application/json' -d '{"vacancy_id":1,"candidate_id":1}'
```

Ответ 201: кандидатура в статусе `proposed`. В историю записывается переход из пустого статуса в proposed. Ошибки: 400, 403, 404 для неизвестной вакансии или кандидата, 409 для закрытой вакансии или повторного предложения той же пары:

```json
{
  "error" : "Кандидат 3 уже предлагался на вакансию 2"
}
```

### POST /api/applications/{id}/accept

Принять предложение. Роль: company, владелец вакансии. Тело не требуется. Переход proposed → accepted. Ответ 200: кандидатура.

### POST /api/applications/{id}/reject

Отклонить предложение. Роль: company, владелец вакансии. Переход proposed → rejected. Причина сохраняется в истории.

```bash
curl -X POST http://localhost:8080/api/applications/1/reject -H 'X-Role: company' -H 'X-Company-Id: 1' \
  -H 'Content-Type: application/json' -d '{"reason":"Нет опыта работы с Kafka"}'
```

Ответ 200: кандидатура. Без причины или с пустой причиной ответ 400:

```json
{
  "error" : "Для отклонения обязательна непустая причина (reason)"
}
```

### POST /api/applications/{id}/confirm-offer

Подтвердить офер. Роль: company, владелец вакансии. Тело не требуется. Переход accepted → offer_confirmed и создание четырёх пунктов чек-листа в одной транзакции.

Ответ 200:

```json
{
  "application" : {
    "application_id" : 2,
    "vacancy_id" : 1,
    "candidate_id" : 2,
    "status" : "offer_confirmed"
  },
  "relocation_checklist" : [ {
    "item_id" : 1,
    "application_id" : 2,
    "item_name" : "Разрешение на работу",
    "completed" : false
  }, {
    "item_id" : 2,
    "application_id" : 2,
    "item_name" : "Виза",
    "completed" : false
  }, {
    "item_id" : 3,
    "application_id" : 2,
    "item_name" : "Жильё",
    "completed" : false
  }, {
    "item_id" : 4,
    "application_id" : 2,
    "item_name" : "Первичное обустройство",
    "completed" : false
  } ]
}
```

Повторное подтверждение и подтверждение из другого статуса возвращают 409, история и чек-лист не меняются:

```json
{
  "error" : "Недопустимый переход: кандидатура 2 в статусе proposed, для перехода в offer_confirmed требуется статус accepted"
}
```

### POST /api/applications/{id}/start

Зафиксировать выход на работу. Роль: recruiter. Тело не требуется. Переход offer_confirmed → started. Время запроса сохраняется в истории как момент выхода. Ответ 200: кандидатура.

Общие ошибки переходов: 403 для чужой роли или чужой компании, 404, 409 для недопустимого исходного статуса или закрытой вакансии:

```json
{
  "error" : "Вакансия 1 закрыта: изменение статусов кандидатур запрещено"
}
```

### GET /api/applications/{id}/history

История кандидатуры по порядку. Рекрутер видит любую, компания только по своим вакансиям. Время в UTC.

Ответ 200:

```json
[ {
  "from_status" : null,
  "to_status" : "proposed",
  "actor_role" : "recruiter",
  "changed_at" : "2026-12-07T16:31:30.532Z"
}, {
  "from_status" : "proposed",
  "to_status" : "rejected",
  "actor_role" : "company",
  "reason" : "Нет опыта работы с Kafka",
  "changed_at" : "2026-12-07T16:31:30.572Z"
} ]
```

Ошибки: 403, 404.

## Чек-лист релокации

### GET /api/applications/{id}/checklist

Пункты чек-листа кандидатуры. Роль: recruiter. Доступен в любом статусе кандидатуры и после закрытия вакансии. До подтверждения офера список `items` пустой.

```json
{
  "application_id" : 2,
  "items" : [ {
    "item_id" : 1,
    "application_id" : 2,
    "item_name" : "Разрешение на работу",
    "completed" : false
  } ]
}
```

Ошибки: 403 для роли company, 404.

### POST /api/applications/{id}/checklist/{itemId}/complete

Отметить пункт выполненным. Роль: recruiter. Тело не требуется. Повторная отметка возвращает 200 и не создаёт новых записей. Работает и после выхода на работу, и после закрытия вакансии.

Ответ 200:

```json
{
  "item_id" : 2,
  "application_id" : 2,
  "item_name" : "Виза",
  "completed" : true
}
```

Ошибки: 403, 404 если пункт не относится к этой кандидатуре.

## Аналитика

### GET /api/analytics/summary

Сводка по текущим статусам. Рекрутер получает данные по всем вакансиям, компания только по своим вакансиям и их кандидатурам. Каждая вакансия и кандидатура учитывается один раз.

Ответ 200:

```json
{
  "vacancies" : {
    "open" : 1,
    "closed" : 1
  },
  "applications" : {
    "proposed" : 2,
    "accepted" : 0,
    "rejected" : 1,
    "offer_confirmed" : 0,
    "started" : 1
  }
}
```

### GET /api/analytics/vacancies

Дополнительное задание 2. Количество предложенных кандидатур по каждой доступной вакансии, включая вакансии без предложений. Рекрутер получает все вакансии, компания свои.

Ответ 200:

```json
[ {
  "vacancy_id" : 1,
  "company_id" : 1,
  "title" : "Java-разработчик",
  "status" : "closed",
  "applications_count" : 3
}, {
  "vacancy_id" : 2,
  "company_id" : 2,
  "title" : "QA-инженер",
  "status" : "open",
  "applications_count" : 1
} ]
```
