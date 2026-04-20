package TestDataDB.TestDataDB.config.model;

import jakarta.annotation.PostConstruct;
import java.util.HashMap;
import java.util.Map;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConfigurationProperties(prefix = "date-generation")
@Data
@Slf4j
public class DateGenerationConfig {

    /**
     * Конфигурация для каждого типа даты
     * Ключ: паттерн имени поля (created, planned, delivered...)
     * Значение: настройки генерации
     */
    private Map<String, DateFieldConfig> fields = new HashMap<>();

    /**
     * Вложенный класс с настройками для одного поля
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DateFieldConfig {
        /**
         * Сколько дней назад может быть дата (0 = только сегодня/будущее)
         */
        private Integer pastDays = 30;

        /**
         * Сколько дней вперёд может быть дата (0 = только прошлое/сегодня)
         */
        private Integer futureDays = 0;

        /**
         * Приоритет для сортировки (меньше = раньше в цепочке)
         * created=1, updated=2, planned=3, delivered=4
         */
        private Integer priority = 10;
    }

    /**
     * ✅ Получает конфиг для поля по имени колонки
     */
    public DateFieldConfig getConfigForField(String colName) {
        String colLower = colName.toLowerCase();

        // Ищем совпадение по ключам конфига
        for (Map.Entry<String, DateFieldConfig> entry : fields.entrySet()) {
            if (colLower.contains(entry.getKey().toLowerCase())) {
                log.trace("📅 Найдена конфигурация для '{}': {}", colName, entry.getKey());
                return entry.getValue();
            }
        }

        // Дефолтная конфигурация
        log.trace("📅 Конфигурация для '{}' не найдена, используем дефолт", colName);
        return new DateFieldConfig(30, 30, 10);
    }

    /**
     * Проверка: есть ли конфиг для поля
     */
    public boolean hasConfigForField(String colName) {
        String colLower = colName.toLowerCase();
        return fields.keySet().stream()
                .anyMatch(key -> colLower.contains(key.toLowerCase()));
    }

    @PostConstruct
    public void init() {
        log.info("🔧 DateGenerationConfig инициализирован");
        log.info("📦 Загружено {} конфигураций дат:", fields.size());
        fields.forEach((field, config) ->
                log.info("   {} → past: {} дней, future: {} дней, priority: {}",
                        field, config.getPastDays(), config.getFutureDays(), config.getPriority())
        );
    }
}
