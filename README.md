# TestDataDB — Генератор тестовых данных для PostgreSQL

[![Java](https://img.shields.io/badge/Java-17+-blue.svg)](https://openjdk.java.net/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.x-brightgreen.svg)](https://spring.io/projects/spring-boot)
[![PostgreSQL](https://img.shields.io/badge/PostgreSQL-12+-blue.svg)](https://www.postgresql.org/)

## 📖 Описание проекта

**TestDataDB** — это инструмент для автоматической генерации реалистичных тестовых данных в существующую базу данных PostgreSQL.

### Основные возможности

| Возможность | Описание |
|-------------|----------|
| 🌳 **Иерархическая генерация** | Умное создание связанных данных с учётом FK (shipment → pack → item) |
| 🔗 **Cross-schema связи** | Поддержка связей между разными схемами БД |
| 🎯 **Контроль дочерних записей** | Настройка количества детей на родителя (N паков на шипмент) |
| 📝 **Логирование полей** | Выгрузка ключевых полей в файлы для удобной отладки |
| ⚡ **Batch вставка** | Оптимизированная вставка большими пачками (1000+ записей) |
| 📅 **Умные даты** | Генерация дат с учётом логики (создание в прошлом, доставка в будущем) |
| 🔒 **Уникальные префиксы** | Гарантированная уникальность tracking_number, security_code и т.д. |

---

## 🚀 Установка и запуск

### Требования

- Java 17+
- Maven 3.8+
- PostgreSQL 12+
- Доступ к целевой БД

### 1. Клонирование и сборка

```bash
# Перейти в папку с клонированным или распакованным проектом
cd TestDataDB

# Собрать проект
mvn clean package -DskipTests
```

### 2. Настройка конфигурации

Отредактируйте `src/main/resources/application.yml`:

```yaml
spring:
  datasource:
    url: jdbc:postgresql://localhost:5432/your_database
    username: your_username
    password: your_password
    currentSchema: your_schema
```

### 3. Запуск приложения

```bash
# Запуск через Maven(для Windows,  для других ОС - подбирайте актуальный синтаксис)
mvn spring-boot:run "-Dspring-boot.run.profiles=local"

# Или через JAR
java -jar target/TestDataDB-0.0.1-SNAPSHOT.jar

# При запуске через IDE добавить в CLI-arguments\env
--spring.profiles.active=local
```

### 4. Генерация данных (API)

```bash
# Отправить POST запрос с конфигурацией
#  Или использовать Postman\Insomnia
curl -X POST http://localhost:8900/api/generate \
  -H "Content-Type: application/json" \
  -d @generate-request.json
```

---

## ⚙️ Конфигурация

### 3.1 Входные параметры (JSON запрос)

Файл `generate-request.json` определяет **что** и **как** генерировать.

#### Структура запроса

```json
{
  "tables": [...],
  "rows": 100,
  "childRecordsPerParent": {...},
  "connections": [...],
  "fieldLogging": [...],
  "outputDir": "./output",
  "truncateBefore": false
}
```

#### Подробное описание полей

| Поле | Тип | Обязательно | Описание |
|------|-----|-------------|----------|
| `tables` | Array | ✅ Да | Список таблиц для генерации, сгруппированных по схемам |
| `rows` | Integer | ✅ Да | Базовое количество записей для корневых таблиц |
| `childRecordsPerParent` | Object | ❌ Нет | Количество дочерних записей на одного родителя |
| `connections` | Array | ❌ Нет | Cross-schema связи между таблицами разных схем |
| `fieldLogging` | Array | ❌ Нет | Поля для логирования в отдельные файлы |
| `outputDir` | String | ❌ Нет | Директория для выгрузки логов (по умолчанию `./output`) |
| `truncateBefore` | Boolean | ❌ Нет | Очищать таблицы перед генерацией (`true`/`false`) |

---

#### Пример: `tables`

Группировка таблиц по схемам. **Порядок НЕ важен** — таблицы сортируются топологически (родители перед детьми).

```json
"tables": [
  {
    "schema": "degtev4",
    "tables": ["shipment", "pack", "item", "status_history", "connected_documents"]
  },
  {
    "schema": "degtev2",
    "tables": ["routes", "shipments_in_routes"]
  }
]
```

| Параметр | Описание |
|----------|----------|
| `schema` | Имя схемы PostgreSQL |
| `tables` | Список таблиц в схеме (порядок не критичен, сортировка автоматическая) |

---

#### Пример: `childRecordsPerParent`

Контроль количества дочерних записей на одного родителя.

```json
"childRecordsPerParent": {
  "connected_documents": 2,
  "pack": 2,
  "item": 2
}
```

| Параметр | Описание | Пример |
|----------|----------|--------|
| `pack` | Количество упаковок на 1 доставку | 2 → у каждого шипмента будет 2 пака |
| `item` | Количество товаров на 1 упаковку | 2 → у каждого пака будет 2 айтема |
| `connected_documents` | Количество документов на 1 доставку | 2 → у каждого шипмента будет 2 документа |

**Формула расчёта:**
```
Итого записей = количество_родителей × childRecordsPerParent
```

---

#### Пример: `connections`

Cross-schema связи между таблицами из разных схем.

```json
"connections": [
  {
    "pk": "degtev2.routes.id",
    "fk": "degtev4.connected_documents.document_id"
  },
  {
    "pk": "degtev2.shipments_in_routes.tracking_number",
    "fk": "degtev4.shipment.tracking_number"
  }
]
```

| Параметр | Описание |
|----------|----------|
| `pk` | Первичный ключ в таблице-источнике (схема.таблица.колонка) |
| `fk` | Внешний ключ в таблице-приёмнике (схема.таблица.колонка) |

**Как работает:**
1. Сначала генерируется таблица с `pk` (например, `routes`)
2. ID сохраняются в кэш
3. При генерации таблицы с `fk` (например, `connected_documents`) значения берутся из кэша

---

#### Пример: `fieldLogging`

Логирование ключевых полей в отдельные файлы для отладки.

```json
"fieldLogging": [
  {
    "schema": "degtev4",
    "table": "shipment",
    "field": "tracking_number",
    "separators": ["'", "\""]
  },
  {
    "schema": "degtev2",
    "table": "routes",
    "field": "id",
    "separators": ["'", "\""]
  }
]
```

| Параметр | Описание                                                                   |
|----------|----------------------------------------------------------------------------|
| `schema` | Имя схемы                                                                  |
| `table` | Имя таблицы                                                                |
| `field` | Имя поля для логирования                                                   |
| `separators` | Разделители вокруг значения (для удобного копирования в SQL или в Postman) |

**Результат:**
```
./output/degtev4.shipment.tracking_number.log
'PROCS-123456789'
'PROCS-987654321'
```
Для каждой указанной таблицы будет создан файл по указанному в настройках пути. Файлов будет столько, сколько разных сепараторов было указано.
Сделано для удобства копирования одной кнопкой в разные приложения. То есть при указании
```  
"fieldLogging": [
  {
    "schema": "degtev2",
    "table": "routes",
    "field": "id",
    "separators": ["'", "\""]
  }
]
```
будет создано 2 файла degtev2_routes_sep_22 и degtev2_routes_sep_27, где будут храниться id, вида
```   
"30b228eb-a239-44c7-919e-5f59b15f6564",
"1dfb1b62-bb4e-4b7b-a906-f7c5d42c8713"
и
'30b228eb-a239-44c7-919e-5f59b15f6564',
'1dfb1b62-bb4e-4b7b-a906-f7c5d42c8713'
```
Обычно требуется сохранение только одного поля для мониторинга или чего-то подобного, поэтому, при необходимости записать сразу несколько полей из одной таблицы,
нужно дублировать json и указывать разные поля. Пример:
```  
{
	"schema": "degtev4",
	"table": "shipment",
	"field": "tracking_number",
	"separators": [	"'",	"\""]
},
{
	"schema": "degtev4",
	"table": "shipment",
	"field": "id",
	"separators": [	"'",	"\""]
},
```
Вывод:
```  
'PROCS-20951883931876', '9f8bd4ac-430d-4f56-b4c4-8ed9cfa5ce2c',
'PROCS-21374537743846', '91e5459a-2695-46a5-9ced-8f101ac012dc'
и
"PROCS-20951883931876", "9f8bd4ac-430d-4f56-b4c4-8ed9cfa5ce2c",
"PROCS-21374537743846", "91e5459a-2695-46a5-9ced-8f101ac012dc"
```
---

#### Пример: `truncateBefore`

```json
"truncateBefore": false
```

| Значение | Описание |
|----------|----------|
| `true` | Очистить все таблицы перед генерацией (`TRUNCATE ... CASCADE`) |
| `false` | Добавлять данные к существующим (возможны дубликаты!) |

⚠️ **Внимание:**   
При `true` данные будут **безвозвратно удалены**!  
В текущем коде очистка таблиц отключена. Ее можно включить по желанию, но, думаю, только на личных тестовых схемах.


---

### 3.2 Конфигурация приложения (YAML)

Файл `application.yml` определяет **параметры подключения и поведения** приложения.

#### База данных

```yaml
spring:
  datasource:
    url: jdbc:postgresql://localhost:5432/your_database
    username: testuser
    password: your_password
    currentSchema: your_test_schema
```

| Параметр | Описание | Пример |
|----------|----------|--------|
| `url` | JDBC URL подключения к PostgreSQL | `jdbc:postgresql://host:5432/db` |
| `username` | Пользователь БД | `testuser` |
| `password` | Пароль пользователя | `secret` |
| `currentSchema` | Схема по умолчанию | `degtev4` |

---

#### Параметры генерации

```yaml
app:
  batch-size: 1000        # Записей в одном batch-запросе
  rows-count: 50000       # Записей по умолчанию (если не указано в запросе)
  output-dir: ./output    # Директория для логов
```

| Параметр | Описание | Рекомендация |
|----------|----------|--------------|
| `batch-size` | Размер пачки для вставки | 500-2000 (больше = быстрее, но больше памяти) |
| `rows-count` | Количество записей по умолчанию | 1000-100000 |
| `output-dir` | Путь для выгрузки логов | `./output` |

---

#### Пользователь для FK

```yaml
user.fk.id: "7b44dca5-5c98-4497-b316-0607e5aea810"
```

| Параметр | Описание |
|----------|----------|
| `user.fk.id` | UUID пользователя для полей `consignor_id`, `consignee_id`, `creator_id` |

💡 **Совет:** Создайте одного тестового пользователя заранее и используйте его ID везде, если в вашей задаче не предусмотрено тестирование именно пользователей.
Я сделал это для удобства.

---

#### Уникальные префиксы

```yaml
unique-prefixes:
  tracking_number: PROCS-
  security_code: SEC-
  inventory_number: INV
```

| Параметр | Описание | Пример результата |
|----------|----------|-------------------|
| `tracking_number` | Префикс для трек-номеров | `PROCS-123456789` |
| `security_code` | Префикс для кодов безопасности | `SEC-ABC123` |
| `inventory_number` | Префикс для инвентарных номеров | `INV-987654` |

---

#### Перечисления (Enums)

```yaml
unique-constant-enums:
  reject_reason: SIZE_NOT_FIT,BAD_QUALITY_PRODUCT,WRONG_CONTENT,REJECT_CLIENT,ANOTHER
  typepacking: BOXES,PACKET,PALLET
  status: IN_TRANSIT
  document_type: ROUTE
```

| Параметр | Описание |
|----------|----------|
| `reject_reason` | Возможные причины отклонения |
| `typepacking` | Типы упаковки |
| `status` | Статусы доставок |
| `document_type` | Типы документов |

**Формат:** Список значений через запятую (случайный выбор при генерации).

---

#### Генерация дат

```yaml
date-generation:
  fields:
    created:
      past-days: 10
      future-days: 0
      priority: 1
    planned:
      past-days: 0
      future-days: 5
      priority: 10
    delivered:
      past-days: 3
      future-days: 0
      priority: 20
```

| Параметр | Описание | Пример |
|----------|----------|--------|
| `past-days` | Сколько дней в прошлое от сегодня | `10` → дата от 10 дней назад до сегодня |
| `future-days` | Сколько дней в будущее от сегодня | `5` → дата от сегодня до 5 дней вперёд |
| `priority` | Приоритет при коллизиях имён полей | `1` = выше приоритет |

**Группы полей:**

| Группа | Поля | Диапазон |
|--------|------|----------|
| **Создание** | `created`, `creation` | Прошлое (10 дней) |
| **Обновление** | `updated`, `update` | Прошлое (8 дней) |
| **Плановые** | `planned`, `plan`, `scheduled` | Будущее (5 дней) |
| **Доставка** | `delivered`, `delivery`, `completed` | Прошлое (3 дня) |

---

#### Логирование

```yaml
logging:
  level:
    com.TestDataDB.TestDataDB: DEBUG
    org.springframework.jdbc.core: DEBUG
```

| Уровень | Описание |
|---------|----------|
| `DEBUG` | Подробные логи генерации и SQL запросов |
| `INFO` | Только основные события (рекомендуется для prod) |
| `ERROR` | Только ошибки |

---

## 📊 Пример полного запроса

```json
{
  "tables": [
    {
      "schema": "degtev4",
      "tables": ["shipment", "pack", "item", "status_history", "connected_documents"]
    },
    {
      "schema": "degtev2",
      "tables": ["routes", "shipments_in_routes"]
    }
  ],
  "rows": 100,
  "childRecordsPerParent": {
    "pack": 2,
    "item": 2,
    "connected_documents": 2
  },
  "connections": [
    {
      "pk": "degtev2.routes.id",
      "fk": "degtev4.connected_documents.document_id"
    },
    {
      "pk": "degtev2.shipments_in_routes.tracking_number",
      "fk": "degtev4.shipment.tracking_number"
    }
  ],
  "fieldLogging": [
    {
      "schema": "degtev4",
      "table": "shipment",
      "field": "tracking_number",
      "separators": ["'", "\""]
    },
    {
      "schema": "degtev4",
      "table": "status_history",
      "field": "id",
      "separators": ["'"]
    },
    {
      "schema": "degtev2",
      "table": "routes",
      "field": "id",
      "separators": ["'", "\""]
    },
    {
      "schema": "degtev4",
      "table": "connected_documents",
      "field": "id",
      "separators": ["'"]
    },
    {
      "schema": "degtev4",
      "table": "pack",
      "field": "id",
      "separators": ["'"]
    },
    {
      "schema": "degtev4",
      "table": "item",
      "field": "id",
      "separators": ["'"]
    },
    {
      "schema": "degtev4",
      "table": "connected_documents",
      "field": "document_id",
      "separators": ["'"]
    },
    {
      "schema": "degtev2",
      "table": "shipments_in_routes",
      "field": "tracking_number",
      "separators": ["'"]
    }
  ],
  "outputDir": "./output",
  "truncateBefore": false
}
```

**Результат:**
- 100 маршрутов (`routes`)
- 100 доставок рейса (`shipments_in_routes`)
- 100 доставок (`shipment`)
- 200 упаковок (`pack` = 100 × 2)
- 400 товаров (`item` = 200 × 2)
- 200 документов (`connected_documents` = 100 × 2)
- 100 историй статусов (`status_history`)

---

## 📊 Возможные проблемы\неожиданное поведение
- Будьте аккуратны, если вы создаете кросс-схемные связи и связи внутри одной схемы. Могут быть проблемы с кол-вом.   
  Пример:  
  Если создать 100 доставок с схеме track2 и связать их c доставками в рейсе в схеме route,
```  
{
	"pk": "degtev2.shipments_in_routes.tracking_number",
	"fk": "degtev4.shipment.tracking_number"
} 
```
однако указать также кол-во дочерних элементов для таблицы route.routes через
```  
"childRecordsPerParent": {
	"shipments_in_routes": 2
}
```
То возможен рассинхрон, так как количество значений для связанных столбцов будут отличаться(100 против 200).
Я не тестировал этот кейс и не знаю, как произойдет связывание в итоге,  может быть это будет работать частично.
Рекомендую следить за связями между схемами и количеством записей в задействованных в ней таблицах.
---