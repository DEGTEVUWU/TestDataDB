package TestDataDB.TestDataDB.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class FileLoggingService {

    // 🔥 Кэш Writer'ов: ключ = имя файла (один файл на сепаратор)
    private final Map<String, BufferedWriter> writersCache = new ConcurrentHashMap<>();

    // 🔥 Кэш полей для каждого сепаратора (чтобы знать порядок колонок)
    private final Map<String, List<String>> fieldsPerSeparator = new ConcurrentHashMap<>();

    private String baseOutputDir = "./output";

    public void init(String outputDir) {
        this.baseOutputDir = outputDir;
        try {
            Path dir = Paths.get(outputDir);
            if (!Files.exists(dir)) {
                Files.createDirectories(dir);
                log.info("📁 Создана директория для логов: {}", outputDir);
            }
        } catch (IOException e) {
            log.error("❌ Ошибка создания директории: {}", e.getMessage());
        }
    }

    /**
     * 🔥 Инициализация конфигурации полей по сепараторам
     * Вызывается ОДИН раз перед генерацией
     */
    public void initFieldMapping(List<TestDataDB.TestDataDB.model.FieldLoggingConfig> configs) {
        fieldsPerSeparator.clear();

        for (TestDataDB.TestDataDB.model.FieldLoggingConfig config : configs) {
            String field = config.getField();
            List<String> separators = config.getSeparators();

            if (field == null || separators == null) {
                continue;
            }

            // 🔥 Для каждого сепаратора добавляем поле в список
            for (String separator : separators) {
                if (separator == null) {
                    continue;
                }
                String fileName = buildFileName(config.getSchema(), config.getTable(), separator);
                fieldsPerSeparator.computeIfAbsent(fileName, k -> new ArrayList<>()).add(field);
            }
        }

        log.info("📝 Инициализировано {} файлов для логирования", fieldsPerSeparator.size());
        for (Map.Entry<String, List<String>> entry : fieldsPerSeparator.entrySet()) {
            log.info("  Файл: {} → поля: {}", entry.getKey(), entry.getValue());
        }
    }

    /**
     * 🔥 Логирование строки: все поля для каждого сепаратора
     * Один файл на сепаратор, все поля в одной строке через запятую
     */
    public void logRow(String schema, String table, Map<String, Object> row,
                       List<TestDataDB.TestDataDB.model.FieldLoggingConfig> configs) {
        if (configs == null || configs.isEmpty()) {
            return;
        }

        if (row == null || row.isEmpty()) {
            return;
        }

        // 🔥 Собираем уникальные сепараторы и поля для каждого
        Map<String, List<String>> separatorToFields = new HashMap<>();
        Map<String, String> fieldToValue = new HashMap<>();

        for (TestDataDB.TestDataDB.model.FieldLoggingConfig config : configs) {
            if (!config.getTable().equalsIgnoreCase(table)) {
                continue;
            }
            if (config.getSchema() != null &&
                    !config.getSchema().equalsIgnoreCase(schema)) {
                continue;
            }

            String field = config.getField();
            if (field == null) {
                continue;
            }

            // Получаем значение поля
            Object value = findValueIgnoreCase(row, field);
            if (value == null) {
                continue;
            }

            fieldToValue.put(field.toLowerCase(), value.toString());

            // Добавляем поле к каждому сепаратору
            for (String separator : config.getSeparators()) {
                if (separator != null) {
                    separatorToFields.computeIfAbsent(separator, k -> new ArrayList<>()).add(field);
                }
            }
        }

        // 🔥 Для КАЖДОГО сепаратора пишем в СВОЙ файл
        for (Map.Entry<String, List<String>> entry : separatorToFields.entrySet()) {
            String separator = entry.getKey();
            List<String> fields = entry.getValue();

            String fileName = buildFileName(schema, table, separator);

            try {
                BufferedWriter writer = getOrCreateWriter(fileName);
                String line;
                synchronized (writer) {
                    // 🔥 Формируем строку: все поля через запятую, каждое в сепараторе
                    line = fields.stream()
                            .map(f -> wrapValue(fieldToValue.get(f.toLowerCase()), separator))
                            .collect(Collectors.joining(", "));

                    // 🔥 ДОБАВЛЯЕМ ЗАПЯТУЮ В КОНЕЦ СТРОКИ
                    writer.write(line + ",");
                    writer.newLine();
                    writer.flush();
                }
                log.debug("📝 Записано в {}: {}", fileName, line + ",");
            } catch (IOException e) {
                log.error("❌ Ошибка записи в файл {}: {}", fileName, e.getMessage(), e);
            }
        }
    }

    /**
     * 🔥 Поиск значения в Map без учёта регистра ключа
     */
    private Object findValueIgnoreCase(Map<String, Object> row, String fieldName) {
        if (row.containsKey(fieldName)) {
            return row.get(fieldName);
        }
        for (Map.Entry<String, Object> entry : row.entrySet()) {
            if (entry.getKey().equalsIgnoreCase(fieldName)) {
                return entry.getValue();
            }
        }
        return null;
    }

    /**
     * 🔥 Обёртываем значение в сепаратор
     */
    private String wrapValue(String value, String separator) {
        return separator + value + separator;
    }

    /**
     * 🔥 Имя файла: schema_table_sep_HEX.txt
     * Один файл на сепаратор (не на поле!)
     */
    private String buildFileName(String schema, String table, String separator) {
        String hexSeparator = separator.chars()
                .mapToObj(c -> String.format("%02X", c))
                .collect(Collectors.joining());

        return String.format("%s_%s_sep_%s.txt",
                schema.toLowerCase(),
                table.toLowerCase(),
                hexSeparator);
    }

    /**
     * Получение или создание Writer'а
     */
    private BufferedWriter getOrCreateWriter(String fileName) throws IOException {
        return writersCache.computeIfAbsent(fileName, key -> {
            try {
                Path filePath = Paths.get(baseOutputDir, fileName);
                return Files.newBufferedWriter(filePath,
                        StandardOpenOption.CREATE,
                        StandardOpenOption.APPEND);
            } catch (IOException e) {
                log.error("❌ Ошибка создания Writer для {}: {}", fileName, e.getMessage());
                throw new RuntimeException(e);
            }
        });
    }

    /**
     * Закрытие всех Writer'ов
     */
    public void closeAll() {
        writersCache.forEach((fileName, writer) -> {
            try {
                writer.close();
                log.info("📁 Закрыт файл: {}", fileName);
            } catch (IOException e) {
                log.error("❌ Ошибка закрытия файла {}: {}", fileName, e.getMessage());
            }
        });
        writersCache.clear();
        fieldsPerSeparator.clear();
    }
}