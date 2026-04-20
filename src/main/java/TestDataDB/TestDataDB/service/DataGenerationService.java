package TestDataDB.TestDataDB.service;

import TestDataDB.TestDataDB.config.model.DateGenerationConfig;
import TestDataDB.TestDataDB.config.model.UniqueConstantEnumsConfig;
import TestDataDB.TestDataDB.config.model.UniquePrefixesConfig;
import TestDataDB.TestDataDB.dao.ConnectionCache;
import TestDataDB.TestDataDB.model.ColumnMetadata;
import TestDataDB.TestDataDB.model.ForeignKey;
import TestDataDB.TestDataDB.model.TableMetadata;
import jakarta.annotation.PostConstruct;

import java.util.concurrent.atomic.AtomicInteger;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import net.datafaker.Faker;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Service
@RequiredArgsConstructor
@Slf4j
public class DataGenerationService {
    private final Faker faker = new Faker();
    private final Map<String, List<Object>> generatedIdsCache = new ConcurrentHashMap<>();
    private final ThreadLocal<Map<String, Object>> currentFamilyContext =
            ThreadLocal.withInitial(ConcurrentHashMap::new);
    private Map<String, Object> hardcodedFkValues = new HashMap<>();
    private Map<String, Integer> hardcodedFieldsIdContains = new HashMap<>();
    private final ConnectionCache connectionCache;
    private final UniquePrefixesConfig uniquePrefixesConfig;
    private final DateGenerationConfig dateGenerationConfig;
    private final UniqueConstantEnumsConfig uniqueConstantEnumsConfig;

    @Setter
    @Getter
    private AtomicInteger indexElementFromCache = new AtomicInteger(0);

    @Setter
    @Getter
    private AtomicInteger countRepeatableElementsForOneParent = new AtomicInteger(0);

    @Setter
    @Getter
    private AtomicInteger crossSchemaIndex = new AtomicInteger(0);

    public ConnectionCache getConnectionCache() {
        return connectionCache;
    }

    @Value("${user.fk.id}")
    private String userId;

    @PostConstruct
    public void init() {
        log.info("🔧 Инициализация хардкод FK значений. User ID: {}", userId);
        UUID userUuid = UUID.fromString(userId);
        hardcodedFkValues = new HashMap<>();

        // shipment → users
        hardcodedFkValues.put("shipment.consignor_id", userUuid);
        hardcodedFkValues.put("shipment.consignee_id", userUuid);
        hardcodedFkValues.put("shipment.creator_id", userUuid);
        hardcodedFkValues.put("shipment.creator_employee_id", userUuid);
        hardcodedFkValues.put("shipment.order_picker_employee_id", userUuid);
        hardcodedFkValues.put("shipment_consignor_id_fkey", userUuid);
        hardcodedFkValues.put("shipment_consignee_id_fkey", userUuid);

        hardcodedFkValues.put("users.id", userUuid);

        log.info("✅ Загружено {} хардкод значений для FK", hardcodedFkValues.size());

        hardcodedFieldsIdContains = new HashMap<>();
        hardcodedFieldsIdContains.put("warehouse_contact_id", 30);
        hardcodedFieldsIdContains.put("warehouse_address_card_id", 30);
    }

    public void setCacheId(String tableName, Object id) {
        generatedIdsCache.computeIfAbsent(tableName, k -> new ArrayList<>()).add(id);
    }

    public boolean hasCachedIds(String tableName) {
        return generatedIdsCache.containsKey(tableName);
    }

    public List<Object> getCachedIds(String tableName) {
        return generatedIdsCache.getOrDefault(tableName, new ArrayList<>());
    }

    public void clearCacheIds() {
        log.debug("🧹 Кеш id очищен: {}", currentFamilyContext.get().keySet());
        this.generatedIdsCache.clear();
        this.crossSchemaIndex.set(0);
        log.debug("🧮 crossSchemaIndex сброшен");
    }

    public void clearCrossSchemaIndex() {
        this.crossSchemaIndex.set(0);
        log.debug("🧮 crossSchemaIndex сброшен");
    }

    // 🔥 Установить ID родителя для текущего потока генерации
    public void setParentId(String tableName, Object id) {
        // ✅ Нормализуем имя таблицы к нижнему регистру
        String normalizedTable = tableName.toLowerCase();
        currentFamilyContext.get().put(normalizedTable + ".id", id);
        log.debug("🔗 Контекст установлен: {}.id = {}", normalizedTable, id);
    }

    // 🔥 Получить ID родителя
    public Object getParentId(String tableName) {
        // ✅ Нормализуем имя таблицы к нижнему регистру
        String normalizedTable = tableName.toLowerCase();
        Object id = currentFamilyContext.get().get(normalizedTable + ".id");
        log.debug("🔗 Контекст запрошен: {}.id = {}", normalizedTable, id);
        return id;
    }


    // 🔥 Очистить контекст после генерации "семьи"
    public void clearFamilyContext() {
        log.debug("🧹 Контекст очищен: {}", currentFamilyContext.get().keySet());
        Map<String, Object> familyContext = currentFamilyContext.get();
        familyContext.clear();
    }

    /**
     * Генерирует уникальное значение с префиксом и цифрами
     *
     * @param fieldName имя поля (ключ в UNIQUE_PREFIXES)
     * @return строка вида "PROCS-0000000001"
     */
    private String generateUniqueValue(String fieldName) {
//        String prefix = UNIQUE_PREFIXES.getOrDefault(fieldName, "GEN-");
        String prefix = uniquePrefixesConfig.getRandomPrefix(fieldName);

        // 🔥 14 случайных цифр (от 000000000000000 до 99999999999999)
        long randomValue = faker.random().nextLong(0, 99_999_999_999_999L);

        // Форматируем с ведущими нулями
        return String.format("%s%014d", prefix, randomValue);
    }

    public Object generateValue(ColumnMetadata column, TableMetadata table, String schema, int repeatableCountForOneParent) {
        String colName = column.getName().toLowerCase();
        String typeName = column.getTypeName().toLowerCase();
        String key = schema + "." + table.getTableName().toLowerCase() + "." + colName;
        String keyWithoutSchema = table.getTableName().toLowerCase() + "." + colName;

        if (connectionCache.hasConnection(key)) {
            String oppositeKey = connectionCache.getOpposite(key);
            int currentIndex = crossSchemaIndex.getAndIncrement(); // ⚡ Atomic get and increment
            int cacheSize = connectionCache.getValueCacheSize(oppositeKey);

            log.debug("🔍 [CROSS-SCHEMA] key={} oppositeKey={} currentIndex={} cacheSize={}",
                    key, oppositeKey, currentIndex, cacheSize);

            Object cachedValue = null;
            if (cacheSize > 0) {
                // Оборачиваемся, если индекс больше размера кеша
                int safeIndex = currentIndex % cacheSize;
                cachedValue = connectionCache.getValueByIndex(oppositeKey, safeIndex, typeName);
                log.debug("🔍 [CROSS-SCHEMA] safeIndex={} ({} % {})", safeIndex, currentIndex, cacheSize);
            } else {
                log.debug("🔍 [CROSS-SCHEMA] Кеш пуст для oppositeKey={}", oppositeKey);
            }

            if (cachedValue != null) {
                log.debug("🔗 [CROSS-SCHEMA] Взято из кеша (idx={} mod {} = {}): {} → {}",
                        currentIndex, cacheSize, currentIndex % cacheSize, key, cachedValue);
                return cachedValue;
            }
            // Если кеш пуст — генерируем новое значение
        }

        // 🔥 1. Foreign Key — самый высокий приоритет
        for (ForeignKey fk : table.getForeignKeys()) {
            if (fk.getColumnName().equalsIgnoreCase(column.getName())) {
                String parentTable = fk.getReferencedTable().toLowerCase(); // ✅ Нормализуем

                // ✅ 1. Сначала пробуем взять из КОНТЕКСТА (прямая связь)
                //todo:will delete
                Object parentId = getParentId(parentTable);
                if (parentId != null) {
                    log.debug("🔗 FK из контекста: {}.{} → {}", table.getTableName(), colName, parentId);
                    return parentId;
                }

                List<Object> ids = new ArrayList<>();
                // 2. Затем из кэша
                if (generatedIdsCache.containsKey(parentTable)) {
                    ids = getCachedIds(parentTable);
                } else if (generatedIdsCache.containsKey(schema + "." + parentTable)) {
                    ids = getCachedIds(schema + "." + parentTable);
                }
                if (!ids.isEmpty()) {
                    int currentOffset = indexElementFromCache.get();
                    int currentRepeat = countRepeatableElementsForOneParent.get();

                    if (currentRepeat >= repeatableCountForOneParent) {
                        countRepeatableElementsForOneParent.set(0);
                        indexElementFromCache.set(currentOffset + 1);
                        currentOffset = indexElementFromCache.get();
                        currentRepeat = 0;
                    }

                    int safeIndex = Math.min(currentOffset, ids.size() - 1);
                    Object result = ids.get(safeIndex);

                    countRepeatableElementsForOneParent.set(currentRepeat + 1);

                    return result;
                }

                // ✅ 3. Хардкод и fallback
                if (hardcodedFkValues.containsKey(keyWithoutSchema)) {
                    return hardcodedFkValues.get(keyWithoutSchema);
                }
                if (uniqueConstantEnumsConfig.hasValueForField(colName)
                        || uniqueConstantEnumsConfig.hasValueForField(table.getTableName() + "." + colName)) {
                    Object value = uniqueConstantEnumsConfig.getRandomValue(colName, table.getTableName(), typeName);
                    if (value != null) {
                        return value;
                    }
                }
                return generateSafeFallback(fk.getReferencedColumn(), typeName);
            }
        }

        // Генерация для общих значений, исходя из их типа и иногда хардкода(для ограничения длины и прочего)
        Object value = generateByType(column, colName, typeName, table);

        // 🔥 4. Если есть cross-schema связь — сохраняем в кеш
        if (connectionCache.hasConnection(key)) {
            connectionCache.cacheValue(key, value);
            log.debug("💾 [CROSS-SCHEMA] Сохранено в кеш: {} → {}", key, value);
        }

        return value;
    }

    private Object generateByType(ColumnMetadata column, String colName,
                                  String typeName, TableMetadata table) {
        if (uniqueConstantEnumsConfig.hasValueForField(colName)
                || uniqueConstantEnumsConfig.hasValueForField(table.getTableName() + "." + colName)) {
            Object value = uniqueConstantEnumsConfig.getRandomValue(colName, table.getTableName(), typeName);
            if (value != null) {
                return value;
            }
        }

        //todo: переделать на конфиги, чтоб булевы переменные тоже хардкодились там
        if (typeName.contains("bool")) {
            if ("is_deleted".equals(colName) || "sys_isdeleted".equals(colName)) {
                return false;
            }
            if ("is_warehouse".equals(colName)) {
                return true;
            }
            return faker.bool().bool();
        }
        if (typeName.contains("uuid")) {
            return UUID.randomUUID();
        }
        if (typeName.contains("smallint") || typeName.contains("int2")) {
            return faker.random().nextInt(-128, 127);
        }
        if (typeName.contains("integer") || typeName.contains("int4") ||
                (typeName.contains("int") && !typeName.contains("big"))) {
            if (column.isPrimaryKey() || colName.contains("id")) {
                return faker.random().nextInt(1, 2_000_000_000);
            }
            if (colName.equals("loaders_amount")) {
                return faker.random().nextInt(0, 5);
            }
            return faker.random().nextInt(1, Integer.MAX_VALUE);
        }
        if (typeName.contains("bigint") || typeName.contains("int8") || typeName.contains("big")) {
            if (column.isPrimaryKey() || colName.contains("id")) {
                return Math.abs(faker.random().nextLong());
            }
            return faker.random().nextLong();
        }

        if (typeName.contains("decimal") || typeName.contains("numeric") ||
                typeName.contains("float") || typeName.contains("double") || typeName.contains("real")) {
            return generateNumericValue(column, colName);
        }
        if (typeName.contains("timestamp")) {
            return generateLocalDateTime(colName);
        }
        if (typeName.contains("date") && !typeName.contains("timestamp")) {
            return generateLocalDate(colName);
        }
        if (typeName.contains("time") && !typeName.contains("timestamp")) {
            return generateLocalTime();
        }

        // 3. Строковые типы
        if (typeName.contains("varchar") || typeName.contains("text") ||
                typeName.contains("char") || typeName.contains("inet")) {

            if (column.isPrimaryKey() || colName.contains("id")
                    && !hardcodedFieldsIdContains.containsKey(colName)) {
                return UUID.randomUUID().toString();
            }
            //todo: ref через поулчение данных о кол-ве символов
            if (colName.contains("okato_region")) {
                return "77";
            }
            if (colName.contains("tracking_number")) {
                return generateUniqueValue("tracking_number");
            }
            if (colName.contains("document_type")) {
                return "ROUTE";
            }
            if (colName.contains("owner_system")) {
                if (faker.random().nextInt(0, 1) == 0) return "PROCS";
                else return "USK";
            }
            if (colName.contains("security_code")) {
                return generateUniqueValue("security_code");
            }
            if (colName.contains("inventory_number")) {
                return generateUniqueValue("inventory_number");
            }
//            if (uniqueConstantEnumsConfig.hasValueForField(colName)
//            || uniqueConstantEnumsConfig.hasValueForField(table.getTableName() + "." + colName)) {
//                String value = uniqueConstantEnumsConfig.getRandomValue(colName, table.getTableName());
//                if (value != null) {
//                    return value;
//                }
//            }
            if (colName.contains("email")) return faker.internet().emailAddress();
            if (colName.contains("phone")) return faker.phoneNumber().phoneNumber();
            if (colName.contains("firstname") || colName.contains("first_name")) return faker.name().firstName();
            if (colName.contains("lastname") || colName.contains("last_name")) return faker.name().lastName();
            if (colName.contains("fullname") || colName.contains("full_name")) return faker.name().fullName();
            if (colName.contains("name") && !colName.contains("filename") && !colName.contains("username")) {
                return faker.name().fullName();
            }
            if (colName.equals("address")) return faker.address().fullAddress();
            if (colName.contains("city")) return faker.address().city();
            if (colName.contains("country")) return faker.address().country();
            if (colName.contains("zip") || colName.contains("postal")) return faker.address().zipCode();
            if (colName.contains("role")) {
                return faker.options().option("USER", "ADMIN", "MODERATOR", "GUEST");
            }
            if (colName.contains("type") || colName.contains("kind")) {
                return faker.options().option("B2B", "B2C", "C2C");
            }
            return faker.lorem().characters(10, 19);
        }

        if (typeName.contains("json") || typeName.contains("jsonb") || typeName.contains("xml")) {
            return "{}";
        }
        return faker.lorem().characters(10, 19);
    }

    // Safe fallback для FK: возвращаем предсказуемое значение, а не рандом
    private Object generateSafeFallback(String referencedColumn, String typeName) {
        String refColLower = referencedColumn.toLowerCase();

        // Если родительское поле — UUID
        if (refColLower.contains("uuid") || typeName.contains("uuid")) {
            return UUID.fromString("7b44dca5-5c98-4497-b316-0607e5aea810");
        }
        // Если родительское поле — числовое
        if (refColLower.contains("int") || refColLower.contains("serial") || refColLower.contains("big")) {
            return 1L;  // Простое число, которое может существовать
        }
        // Строковый fallback
        return UUID.randomUUID().toString();
    }

    private Object generateNumericValue(ColumnMetadata column, String colName) {
        Integer precision = column.getPrecision();
        Integer scale = column.getScale();

        // ✅ Если precision/scale не указаны — используем дефолт
        if (precision == null || precision <= 0) {
            precision = 10;
        }
        if (scale == null || scale < 0) {
            scale = 2;
        }

        // ✅ Вычисляем максимальное значение
        // digitsBeforeDecimal = precision - scale
        int digitsBeforeDecimal = precision - scale;

        // Максимальное значение: 10^digitsBeforeDecimal - 1
        // Например: NUMERIC(8,6) → 8-6=2 → max = 99.999999
        // Например: NUMERIC(9,6) → 9-6=3 → max = 999.999999
        double maxValue = Math.pow(10, digitsBeforeDecimal) - 0.000001;
        double minValue = 0;

        // ✅ Специальные правила для определённых полей
        if (colName.contains("price") || colName.contains("amount") || colName.contains("total")) {
            // Цены обычно от 1 до maxValue
            minValue = 1;
        }
        if (colName.contains("weight") || colName.contains("volume")) {
            // Вес/объём могут быть от 0
            minValue = 0;
        }
//        if (colName.contains("latitude")) {
//            // Широта: -90 до 90
//            return faker.number().randomDouble(scale, -90, 90);
//        }
//        if (colName.contains("longitude")) {
//            // Долгота: -180 до 180
//            return faker.number().randomDouble(scale, -180, 180);
//        }
        if (colName.contains("latitude")) {
            // Широта: -90 до 90
            return faker.number().randomDouble(scale, 0, 90);
        }
        if (colName.contains("longitude")) {
            // Долгота: -180 до 180
            return faker.number().randomDouble(scale, 0, 180);
        }
        if (colName.contains("percent") || colName.contains("rate") || colName.contains("tax")) {
            // Проценты: 0 до 100
            return faker.number().randomDouble(scale, 0, 100);
        }

        log.trace("🔢 NUMERIC: precision={}, scale={}, max={}, field={}",
                precision, scale, maxValue, colName);

        return faker.number().randomDouble(scale, (int) minValue, (int) maxValue);
    }

    private LocalDateTime generateLocalDateTime(String colName) {
        DateGenerationConfig.DateFieldConfig config = dateGenerationConfig.getConfigForField(colName);

        int pastDays = config.getPastDays();
        int futureDays = config.getFutureDays();

        LocalDateTime result;

        if (pastDays > 0 && futureDays > 0) {
            // Может быть и в прошлом, и в будущем
            boolean isPast = faker.random().nextBoolean();
            if (isPast) {
                int daysAgo = faker.random().nextInt(0, pastDays);
                result = LocalDateTime.now().minusDays(daysAgo);
                log.trace("📅 {} → {} дней назад", colName, daysAgo);
            } else {
                int daysAhead = faker.random().nextInt(0, futureDays);
                result = LocalDateTime.now().plusDays(daysAhead);
                log.trace("📅 {} → {} дней вперёд", colName, daysAhead);
            }
        } else if (pastDays > 0) {
            // Только в прошлом
            int daysAgo = faker.random().nextInt(0, pastDays);
            result = LocalDateTime.now().minusDays(daysAgo);
            log.trace("📅 {} → {} дней назад", colName, daysAgo);
        } else if (futureDays > 0) {            // Только в будущем
            int daysAhead = faker.random().nextInt(0, futureDays);
            result = LocalDateTime.now().plusDays(daysAhead);
            log.trace("📅 {} → {} дней вперёд", colName, daysAhead);
        } else {
            // Дефолт: сегодня
            result = LocalDateTime.now();
            log.trace("📅 {} → сегодня (дефолт)", colName);
        }

        // Добавляем случайное время
        result = result
                .withHour(faker.random().nextInt(0, 23))
                .withMinute(faker.random().nextInt(0, 59))
                .withSecond(faker.random().nextInt(0, 59));

        return result;
    }

    private LocalDate generateLocalDate(String colName) {
        DateGenerationConfig.DateFieldConfig config = dateGenerationConfig.getConfigForField(colName);

        int pastDays = config.getPastDays();
        int futureDays = config.getFutureDays();

        LocalDate result;

        if (pastDays > 0 && futureDays > 0) {
            boolean isPast = faker.random().nextBoolean();
            if (isPast) {
                result = LocalDate.now().minusDays(faker.random().nextInt(0, pastDays));
            } else {
                result = LocalDate.now().plusDays(faker.random().nextInt(0, futureDays));
            }
        } else if (pastDays > 0) {
            result = LocalDate.now().minusDays(faker.random().nextInt(0, pastDays));
        } else if (futureDays > 0) {
            result = LocalDate.now().plusDays(faker.random().nextInt(0, futureDays));
        } else {
            result = LocalDate.now();
        }

        log.trace("📅 {} → {}", colName, result);
        return result;
    }

    private LocalTime generateLocalTime() {
        return LocalTime.of(faker.random().nextInt(0, 24), faker.random().nextInt(0, 60));
    }
}