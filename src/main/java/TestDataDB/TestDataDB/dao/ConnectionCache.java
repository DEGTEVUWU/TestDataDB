package TestDataDB.TestDataDB.dao;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@Slf4j
public class ConnectionCache {

    // Bidirectional map: "schema.table.column" ↔ "schema.table.column"
    private final Map<String, String> connectionMap = new ConcurrentHashMap<>();

    // Value cache: "schema.table.column" → [val1, val2, val3...]
    private final Map<String, List<Object>> valueCache = new ConcurrentHashMap<>();

    private final Object lock = new Object();

    /**
     * Регистрирует связь между двумя полями (двусторонняя)
     */
    public void registerConnection(String pk, String fk) {
        if (pk == null || fk == null) return;

        synchronized (lock) {
            connectionMap.put(pk, fk);
            connectionMap.put(fk, pk);
            log.debug("🔗 Зарегистрирована связь: {} ↔ {}", pk, fk);
        }
    }

    /**
     * Возвращает противоположную сторону связи
     */
    public String getOpposite(String key) {
        return connectionMap.get(key);
    }

    /**
     * Проверяет, есть ли поле в зарегистрированных связях
     */
    public boolean hasConnection(String key) {
        return connectionMap.containsKey(key);
    }

    /**
     * Сохраняет значение в кеш
     */
    public void cacheValue(String key, Object value) {
        if (value == null) return;

        valueCache.computeIfAbsent(key, k -> new ArrayList<>()).add(value);
        int size = valueCache.get(key).size();
        log.debug("💾 [CROSS-SCHEMA] Закэшировано значение для {} (size={}): {}", key, size, value);
    }

    /**
     * Берёт значение из кеша и конвертирует под нужный тип, и удаляет его (FIFO)
     * @return null если кеш пуст
     */
    public Object popValue(String key, String targetTypeName) {
        List<Object> values = valueCache.get(key);
        if (values == null || values.isEmpty()) {
            return null;
        }

        Object rawValue = values.remove(0);
        Object convertedValue = convertValue(rawValue, targetTypeName);

        log.trace("📤 Взято из кеша для {}: {} → {} (тип: {})",
                key, rawValue, convertedValue,
                convertedValue != null ? convertedValue.getClass().getSimpleName() : "null");

        return convertedValue;
    }

    /**
     * Конвертация значения под целевой тип колонки(рабочий кейс - строку в uuid, возможно, будут и другие, написано с запасом)
     */
    private Object convertValue(Object value, String targetTypeName) {
        if (value == null) {
            return null;
        }

        String type = targetTypeName.toLowerCase();
        Class<?> valueClass = value.getClass();

        // 🔥 Целевой тип: UUID
        if (type.contains("uuid")) {
            if (value instanceof UUID) {
                return value; // Уже UUID
            }
            if (value instanceof String) {
                try {
                    return UUID.fromString((String) value);
                } catch (IllegalArgumentException e) {
                    log.warn("⚠️ Неверный формат UUID в кеше: {}", value);
                    return UUID.randomUUID(); // Fallback
                }
            }
        }

        // 🔥 Целевой тип: VARCHAR/TEXT/CHAR
        if (type.contains("varchar") || type.contains("text") ||
                type.contains("char") || type.contains("inet")) {
            if (value instanceof UUID) {
                return value.toString(); // UUID → String
            }
            if (value instanceof String) {
                return value; // Уже String
            }
            return value.toString(); // Любое другое → String
        }

        // 🔥 Целевой тип: INTEGER/INT4
        if (type.contains("integer") || type.contains("int4") ||
                (type.contains("int") && !type.contains("big"))) {
            if (value instanceof Number) {
                return ((Number) value).intValue();
            }
            if (value instanceof String) {
                try {
                    return Integer.parseInt((String) value);
                } catch (NumberFormatException e) {
                    log.warn("⚠️ Неверный формат Integer в кеше: {}", value);
                    return 1; // Fallback
                }
            }
        }

        // 🔥 Целевой тип: BIGINT/INT8
        if (type.contains("bigint") || type.contains("int8")) {
            if (value instanceof Number) {
                return ((Number) value).longValue();
            }
            if (value instanceof String) {
                try {
                    return Long.parseLong((String) value);
                } catch (NumberFormatException e) {
                    log.warn("⚠️ Неверный формат BigInt в кеше: {}", value);
                    return 1L; // Fallback
                }
            }
        }

        // 🔥 По умолчанию — возвращаем как есть
        return value;
    }

    /**
     * Получает все значения из кеша (без удаления)
     */
    public List<Object> getValues(String key) {
        return valueCache.getOrDefault(key, new ArrayList<>());
    }

    /**
     * Очищает все кеши
     */
    public void clear() {
        synchronized (lock) {
            connectionMap.clear();
            valueCache.clear();
            log.info("🧹 ConnectionCache очищен");
        }
    }

    /**
     * Размер кеша значений (для отладки)
     */
    public int getValueCacheSize(String key) {
        List<Object> values = valueCache.get(key);
        return values != null ? values.size() : 0;
    }

    /**
     * Берёт значение из кеша по индексу (без удаления) и конвертирует под нужный тип
     * Используется для cross-schema связей, где несколько таблиц ссылаются на одну колонку
     * @return null если индекс вне диапазона
     */
    public Object getValueByIndex(String key, int index, String targetTypeName) {
        List<Object> values = valueCache.get(key);
        if (values == null || values.isEmpty() || index >= values.size()) {
            log.trace("📤 [CROSS-SCHEMA] getValueByIndex({}, {}) - индекс вне диапазона (size={})", key, index, values != null ? values.size() : 0);
            return null;
        }

        Object rawValue = values.get(index);
        Object convertedValue = convertValue(rawValue, targetTypeName);

        log.debug("📤 [CROSS-SCHEMA] Взято по индексу для {}: [{}] → {} (тип: {})",
                key, index, rawValue, convertedValue != null ? convertedValue.getClass().getSimpleName() : "null");

        return convertedValue;
    }
}