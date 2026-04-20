package TestDataDB.TestDataDB.service;

import TestDataDB.TestDataDB.model.ColumnMetadata;
import TestDataDB.TestDataDB.model.FieldLoggingConfig;
import TestDataDB.TestDataDB.model.TableMetadata;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class DataInserterService {

    private final JdbcTemplate jdbcTemplate;
    private final DataGenerationService generationService;
    private final FileLoggingService fileLoggingService;

    @Value("${spring.datasource.currentSchema:public}")
    private String currentSchema;

    @Value("${app.batch-size:1000}")
    private int batchSize;

    @Value("${app.output-dir:./output}")
    private String outputDir;

    private List<FieldLoggingConfig> loggingConfigs = new ArrayList<>();

    /**
     * Установка конфигурации логирования перед генерацией
     */
    public void setLoggingConfigs(List<FieldLoggingConfig> configs) {
        this.loggingConfigs = configs != null ? configs : new ArrayList<>();
        log.info("📝 ================================================");
        log.info("📝 Установлено {} конфигураций логирования", this.loggingConfigs.size());

        for (int i = 0; i < this.loggingConfigs.size(); i++) {
            FieldLoggingConfig config = this.loggingConfigs.get(i);
            log.info("  Конфиг #{}: table={}, field={}, separators={}",
                    i + 1, config.getTable(), config.getField(), config.getSeparators());
        }
        log.info("📝 ================================================");

        if (!this.loggingConfigs.isEmpty()) {
            fileLoggingService.init(outputDir);
            fileLoggingService.initFieldMapping(this.loggingConfigs);
            log.info("📝 Инициализирован FileLoggingService, outputDir={}", outputDir);
        }
    }


    /**
     * Вставляет данные и возвращает список сгенерированных ID
     */
    @Transactional
    public List<Object> insertData(TableMetadata table, String schema, int allCount, int repeatableCountForOneParent) {
        Set<String> seenColumnNames = new HashSet<>();
        List<ColumnMetadata> insertableColumns = table.getColumns().stream()
                .filter(c -> !c.isPrimaryKey() || !c.isAutoIncrement())
                .filter(c -> seenColumnNames.add(c.getName().toLowerCase()))
                .toList();

        // Находим колонку ID (чтобы вернуть её значения)
        ColumnMetadata pkColumn = table.getColumns().stream()
                .filter(ColumnMetadata::isPrimaryKey)
                .findFirst()
                .orElse(null);

        if (insertableColumns.isEmpty()) {
            throw new IllegalStateException("Нет колонок для вставки в таблицу " + table.getTableName());
        }
        log.info("📝 {}.{}: {} записей, PK={}, crossSchemaIndex={}", schema, table.getTableName(), allCount,
                pkColumn != null ? pkColumn.getName() : "НЕТ",
                generationService.getCrossSchemaIndex().get());

        String sql = buildInsertSql(schema, table.getTableName(), insertableColumns);
        List<Object[]> batchArgs = new ArrayList<>();
        List<Object> generatedIds = new ArrayList<>(); // 🔥 Сюда собираем ID

        for (int i = 0; i < allCount; i++) {
            Object[] params = new Object[insertableColumns.size()];
            Object currentId = null;
            Map<String, Object> rowForLogging = new HashMap<>();

            for (int j = 0; j < insertableColumns.size(); j++) {
                ColumnMetadata col = insertableColumns.get(j);

                // Лог для cross-schema связей
                String colKey = schema + "." + table.getTableName().toLowerCase() + "." + col.getName().toLowerCase();
                if (generationService.getConnectionCache().hasConnection(colKey)) {
                    String oppositeKey = generationService.getConnectionCache().getOpposite(colKey);
                    log.debug("🔄 {}.{} колонка {} (cross-schema: {})",
                            schema, table.getTableName(), col.getName(), oppositeKey);
                }

                Object value = generationService.generateValue(col, table, schema, repeatableCountForOneParent);
                params[j] = value;

                if (pkColumn != null && col.getName().equalsIgnoreCase(pkColumn.getName())) {
                    currentId = value;
                    generationService.setCacheId(schema + "." + table.getTableName(), value); // ✅ Только PK!
                }
                rowForLogging.put(col.getName(), value);
            }

            if (currentId != null) {
                generatedIds.add(currentId);
            }

            batchArgs.add(params);

            // 🔥 Логирование после каждой записи (если настроено)
            if (!loggingConfigs.isEmpty()) {
                logRowIfConfigured(schema, table.getTableName(), rowForLogging);
            }
            if (batchArgs.size() >= batchSize) {
                executeBatch(sql, batchArgs, table.getTableName());
                batchArgs.clear();
            }
        }

        if (!batchArgs.isEmpty()) {
            executeBatch(sql, batchArgs, table.getTableName());
        }

        log.info("✅ {}.{} вставлено: {} записей, ID сохранено: {}",
                schema, table.getTableName(), allCount, generatedIds.size());
        return generatedIds; // 🔥 Возвращаем ID
    }

    /**
     * ✅ Старый метод для обратной совместимости
     */
    @Transactional
    public List<Object> insertData(TableMetadata table, int count) {
        return insertData(table, null, count, 0);  // Будет использовать схему из TableMetadata
    }

    /**
     * Проверка и логирование строки по конфигурации
     */
    private void logRowIfConfigured(String schema, String tableName, Map<String, Object> row) {
        if (loggingConfigs.isEmpty()) {
            return;
        }

        // 🔥 Вызываем новый метод, который сам группирует по сепараторам
        fileLoggingService.logRow(schema, tableName, row, loggingConfigs);
    }

    private void executeBatch(String sql, List<Object[]> batchArgs, String tableName) {
        try {
            int[] results = jdbcTemplate.batchUpdate(sql, batchArgs);
            log.debug("✅ Вставлено {} записей в {}", results.length, tableName);
        } catch (Exception e) {
            log.error("❌ Ошибка вставки в {}: {}", tableName, e.getMessage());
            if (!batchArgs.isEmpty()) {
                log.error("Пример параметров: {}", Arrays.toString(batchArgs.get(0)));
            }
            throw e;
        }
    }

    private String buildInsertSql(String schema, String tableName, List<ColumnMetadata> columns) {
        String cols = columns.stream()
                .map(c -> "\"" + c.getName() + "\"")
                .collect(Collectors.joining(", "));
        String placeholders = columns.stream()
                .map(c -> "?")
                .collect(Collectors.joining(", "));

        return String.format("INSERT INTO %s.%s (%s) VALUES (%s)",
                schema, tableName, cols, placeholders);
    }
}
