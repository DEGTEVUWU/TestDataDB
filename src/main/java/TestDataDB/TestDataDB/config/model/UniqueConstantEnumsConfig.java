package TestDataDB.TestDataDB.config.model;

import jakarta.annotation.PostConstruct;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.stream.Collectors;

import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConfigurationProperties(prefix = "unique-constant-enums")
@Data
@Slf4j
public class UniqueConstantEnumsConfig {

    /**
     * Мапа: имя поля → список допустимых значений
     * Пример: reject_reason → [SIZE_NOT_FIT, BAD_QUALITY_PRODUCT, ...]
     */
    private Map<String, List<String>> fieldValues = new HashMap<>();

    /**
     * ✅ Сеттеры для конкретных полей (автоматический парсинг из YAML)
     */
    public void setRejectReason(String value) {
        if (value != null && !value.isBlank()) {
            fieldValues.put("reject_reason", parseValues(value));
        }
    }

    public void setStatus(String value) {
        if (value != null && !value.isBlank()) {
            fieldValues.put("status", parseValues(value));
        }
    }

    public void setBoxType(String value) {
        if (value != null && !value.isBlank()) {
            fieldValues.put("box.type", parseValues(value));
        }
    }

    public void setMainOwnerType(String value) {
        if (value != null && !value.isBlank()) {
            fieldValues.put("main_owner_type", parseValues(value));
        }
    }

    public void setAttachmentType(String value) {
        if (value != null && !value.isBlank()) {
            fieldValues.put("attachment_type", parseValues(value));
        }
    }


    public void setOwnerSystem(String value) {
        if (value != null && !value.isBlank()) {
            fieldValues.put("owner_system", parseValues(value));
        }
    }

    public void setDocumentType(String value) {
        if (value != null && !value.isBlank()) {
            fieldValues.put("document_type", parseValues(value));
        }
    }

    public void setCarrierType(String value) {
        if (value != null && !value.isBlank()) {
            fieldValues.put("carrier_type", parseValues(value));
        }
    }

    public void setTransportType(String value) {
        if (value != null && !value.isBlank()) {
            fieldValues.put("transport_type", parseValues(value));
        }
    }

    public void setRouteType(String value) {
        if (value != null && !value.isBlank()) {
            fieldValues.put("route_type", parseValues(value));
        }
    }

    public void setTaxType(String value) {
        if (value != null && !value.isBlank()) {
            fieldValues.put("tax_type", parseValues(value));
        }
    }

    public void setRoutesStatus(String value) {
        if (value != null && !value.isBlank()) {
            fieldValues.put("routes.status", parseValues(value));
        }
    }

    // Маппинг роутов, если нейминг будет дублироваться - переименовать на актуальный(таблица+колонка)
    public void setSource(String value) {
        if (value != null && !value.isBlank()) {
            fieldValues.put("source", parseValues(value));
        }
    }

    public void setLoadingType(String value) {
        if (value != null && !value.isBlank()) {
            fieldValues.put("loading_type", parseValues(value));
        }
    }

    public void setTax(String value) {
        if (value != null && !value.isBlank()) {
            fieldValues.put("tax_type", parseValues(value));
        }
    }

    public void setAddressType(String value) {
        if (value != null && !value.isBlank()) {
            fieldValues.put("address_type", parseValues(value));
        }
    }

    public void setTenantCode(String value) {
        if (value != null && !value.isBlank()) {
            fieldValues.put("tenant_code", parseValues(value));
        }
    }

    public void setTypeId(String value) {
        if (value != null && !value.isBlank()) {
            fieldValues.put("type_id", parseValues(value));
        }
    }

    public void setStatusHistory_NewStatus(String value) {
        if (value != null && !value.isBlank()) {
            fieldValues.put("status_history.new_status", parseValues(value));
        }
    }

    public void setServiceType(String value) {
        if (value != null && !value.isBlank()) {
            fieldValues.put("service_type", parseValues(value));
        }
    }

    public void setConsignorAddressId(String value) {
        if (value != null && !value.isBlank()) {
            fieldValues.put("consignor_address_id", parseValues(value));
        }
    }

    public void setConsigneeAddressId(String value) {
        if (value != null && !value.isBlank()) {
            fieldValues.put("consignee_address_id", parseValues(value));
        }
    }

    public void setShipmentInRouteHistory_ConsigneeId(String value) {
        if (value != null && !value.isBlank()) {
            fieldValues.put("shipment_in_route_history.consignee_id", parseValues(value));
        }
    }

    public void setShipmentInRouteHistory_ConsignorId(String value) {
        if (value != null && !value.isBlank()) {
            fieldValues.put("shipment_in_route_history.consignor_id", parseValues(value));
        }
    }

    public void setStatusHistory_InitiatorEmployeeId(String value) {
        if (value != null && !value.isBlank()) {
            fieldValues.put("status_history.initiator_employee_id", parseValues(value));
        }
    }

    public void setShipmentInCounterpartyCounterpartiesOnPointId(String value) {
        if (value != null && !value.isBlank()) {
            fieldValues.put("shipment_in_counterparty.counterparties_on_point_id", parseValues(value));
        }
    }


    /**
     * Парсит строку значений в список
     */
    private List<String> parseValues(String value) {
        return Arrays.stream(value.split(","))
                .map(String::trim)
                .filter(s -> !s.isBlank())
                .collect(Collectors.toList());
    }

    /**
     * ✅ Получает случайное значение для поля
     * Поддерживает конвертацию в UUID если тип колонки uuid
     */
    public Object getRandomValue(String fieldName, String tableName, String columnType) {
        String colLower = fieldName.toLowerCase();

        if (tableName != null && !tableName.isBlank()) {
            String tableColumnKey = tableName.toLowerCase() + "." + colLower;
            List<String> values = fieldValues.get(tableColumnKey);
            if (values != null && !values.isEmpty()) {
                String randomValue = values.get(new Random().nextInt(values.size()));
                log.trace("🎲 Выбрано значение '{}' для поля '{}.{}' из {} вариантов",
                        randomValue, tableName, fieldName, values.size());
                return convertToType(randomValue, columnType);
            }
        }

        List<String> values = fieldValues.get(colLower);
        if (values != null && !values.isEmpty()) {
            String randomValue = values.get(new Random().nextInt(values.size()));
            log.trace("🎲 Выбрано значение '{}' для поля '{}' из {} вариантов",
                    randomValue, fieldName, values.size());
            return convertToType(randomValue, columnType);
        }
        log.debug("⚠️ Значение для '{}' не найдено в конфиге", fieldName);
        return null;
    }

    /**
     * Конвертирует строковое значение в тип колонки (UUID, Integer и т.д.)
     */
    private Object convertToType(String value, String columnType) {
        if (value == null) {
            return null;
        }

        String typeLower = columnType.toLowerCase();

        // Конвертация в UUID
        if (typeLower.contains("uuid")) {
            try {
                return UUID.fromString(value.trim());
            } catch (IllegalArgumentException e) {
                log.warn("⚠️ Неверный UUID '{}', используется fallback", value);
                return UUID.fromString("7b44dca5-5c98-4497-b316-0607e5aea810");
            }
        }

        // Конвертация в Integer
        if (typeLower.contains("int") || typeLower.contains("serial") || typeLower.contains("big")) {
            try {
                return Integer.parseInt(value.trim());
            } catch (NumberFormatException e) {
                log.warn("⚠️ Неверное число '{}', используется fallback", value);
                return 1;
            }
        }

        // Конвертация в Long
        if (typeLower.contains("bigint") || typeLower.contains("int8")) {
            try {
                return Long.parseLong(value.trim());
            } catch (NumberFormatException e) {
                log.warn("⚠️ Неверное число '{}', используется fallback", value);
                return 1L;
            }
        }

        // По умолчанию возвращаем строку
        return value;
    }

    /**
     * Проверка: есть ли конфиг для поля
     * Ищет как по полному ключу (table.column), так и по имени колонки
     */
    public boolean hasValueForField(String fieldName) {
        String colLower = fieldName.toLowerCase();

        // Проверяем точное совпадение
        if (fieldValues.containsKey(colLower)) {
            return true;
        }

        // Ищем ключи, которые содержат это поле (для случаев типа "table.column")
        return fieldValues.keySet().stream()
                .anyMatch(key -> key.toLowerCase().contains("." + colLower) || key.toLowerCase().contains("_" + colLower));
    }

    @PostConstruct
    public void init() {
        log.info("🔧 UniqueConstantEnumsConfig инициализирован");
        log.info("📦 Загружено {} полей с константами:", fieldValues.size());
        fieldValues.forEach((field, values) ->
                log.info("   {} → {}", field, String.join(", ", values))
        );
    }
}