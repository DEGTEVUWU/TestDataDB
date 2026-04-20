package TestDataDB.TestDataDB.config.model;

import jakarta.annotation.PostConstruct;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.stream.Collectors;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConfigurationProperties(prefix = "unique-prefixes")
@Data
@Slf4j
public class UniquePrefixesConfig {

    /**
     * Мапа: имя поля → список префиксов
     * Заполняется из application.yml автоматически
     */
    private Map<String, List<String>> fieldPrefixes = new HashMap<>();

    /**
     * ✅ Конвертирует строку "PROCS-,USK-,CDEK-" в List<String>
     * Вызывается Spring автоматически при биндинге
     */
    public void setTrackingNumber(String value) {
        if (value != null && !value.isBlank()) {
            fieldPrefixes.put("tracking_number", parsePrefixes(value));
        }
    }

    public void setSecurityCode(String value) {
        if (value != null && !value.isBlank()) {
            fieldPrefixes.put("security_code", parsePrefixes(value));
        }
    }

    public void setInventoryNumber(String value) {
        if (value != null && !value.isBlank()) {
            fieldPrefixes.put("inventory_number", parsePrefixes(value));
        }
    }

    /**
     * Парсит строку префиксов в список
     */
    private List<String> parsePrefixes(String value) {
        return Arrays.stream(value.split(","))
                .map(String::trim)
                .filter(s -> !s.isBlank())
                .collect(Collectors.toList());
    }

    /**
     * ✅ Получает случайный префикс для поля
     */
    public String getRandomPrefix(String fieldName) {
        List<String> prefixes = fieldPrefixes.get(fieldName.toLowerCase());

        if (prefixes == null || prefixes.isEmpty()) {
            log.debug("⚠️ Префикс для '{}' не найден, используем дефолт 'GEN-'", fieldName);
            return "GEN-";
        }

        // Выбираем случайный префикс из списка
        String prefix = prefixes.get(new Random().nextInt(prefixes.size()));
        log.trace("🎲 Выбран префикс '{}' для поля '{}' из {} вариантов",
                prefix, fieldName, prefixes.size());

        return prefix;
    }

    /**
     * Проверка: есть ли префикс для поля
     */
    public boolean hasPrefix(String fieldName) {
        return fieldPrefixes.containsKey(fieldName.toLowerCase());
    }

    @PostConstruct
    public void init() {
        log.info("🔧 UniquePrefixesConfig инициализирован");
        log.info("📦 Загружено {} полей с префиксами:", fieldPrefixes.size());
        fieldPrefixes.forEach((field, prefixes) ->
                log.info("   {} → {}", field, String.join(", ", prefixes))
        );
    }
}
