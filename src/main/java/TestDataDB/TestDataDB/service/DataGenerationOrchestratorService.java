package TestDataDB.TestDataDB.service;

import TestDataDB.TestDataDB.dao.ConnectionCache;
import TestDataDB.TestDataDB.model.CrossSchemaConnection;
import TestDataDB.TestDataDB.model.FieldLoggingConfig;
import TestDataDB.TestDataDB.model.ForeignKey;
import TestDataDB.TestDataDB.model.GenerationReport;
import TestDataDB.TestDataDB.model.TableGroup;
import TestDataDB.TestDataDB.model.TableMetadata;
import TestDataDB.TestDataDB.util.TopologicalSorter;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class DataGenerationOrchestratorService {

    private final SchemaInspectorService schemaInspector;
    private final DataInserterService dataInserterService;
    private final DataGenerationService generationService;
    private final FileLoggingService fileLoggingService;
    private final ConnectionCache connectionCache;
    private final JdbcTemplate jdbcTemplate;

    public GenerationReport generateData(
            List<TableGroup> tableGroups,
            int rowsPerTable,
            Map<String, Integer> relations,
            List<FieldLoggingConfig> fieldLogging,
            String outputDir,
            List<CrossSchemaConnection> connections,
            Boolean truncateBefore
    ) {
        GenerationReport report = GenerationReport.builder().startTime(LocalDateTime.now()).build();

        try {
            connectionCache.clear();

            // Регистрируем cross-schema связи
            if (connections != null) {
                for (CrossSchemaConnection conn : connections) {
                    connectionCache.registerConnection(conn.getPk(), conn.getFk());
                }
                log.info("🔗 Зарегистрировано {} cross-schema связей", connections.size());
            }

            dataInserterService.setLoggingConfigs(fieldLogging);

            Map<String, List<TableMetadata>> schemaTables = new HashMap<>();
            // Обрабатываем каждую схему отдельно
            for (TableGroup group : tableGroups) {
                String schema = group.getSchema();
                List<String> tableNames = group.getTables();
                log.info("📁 Обработка схемы: {}, таблиц: {}", schema, tableNames.size());

                List<TableMetadata> tables = new ArrayList<>();
                for (String tableName : tableNames) {
                    TableMetadata metadata = schemaInspector.inspectTable(schema, tableName);
                    tables.add(metadata);
                }

                // Сохраняем все таблицы в одной схеме в мапу
                if (!schemaTables.containsKey(schema)) {
                    schemaTables.put(schema, tables);
                } else {
                    List<TableMetadata> existingTables = schemaTables.get(schema);
                    existingTables.addAll(tables);
                }
            }

            for (Map.Entry<String, List<TableMetadata>> entry : schemaTables.entrySet()) {
                String schema = entry.getKey();
                List<TableMetadata> tables = entry.getValue();
                // Сортируем: родители раньше детей (shipment → pack → item)
                List<TableMetadata> sortedTables = TopologicalSorter.sort(tables);


                // Раскомментировать, если нужно очистить перед генерацией
//                if (Boolean.TRUE.equals(truncateBefore)) {
//                    for (TableMetadata table : sortedTables) {
//                        truncateTable(schema, table.getTableName());
//                    }
//                }

                // Иерархическая генерация
                if (relations != null && !relations.isEmpty()) {
                    generateHierarchical(sortedTables, schema, rowsPerTable, relations, report);
                } else {
                    generateFlat(sortedTables, schema, rowsPerTable, report);
                }

                report.setStatus("SUCCESS");
                log.info("🎉 Генерация завершена успешно");
            }
        } catch (Exception e) {
            log.error("❌ Ошибка при генерации данных", e);
            report.setStatus("FAILED");
            report.setError(e.getMessage());
        } finally {
            report.setEndTime(LocalDateTime.now());
            fileLoggingService.closeAll();
        }
        return report;
    }

    private void truncateTable(String schema, String tableName) {
        try {
            jdbcTemplate.execute(String.format("TRUNCATE TABLE %s.%s RESTART IDENTITY CASCADE", schema, tableName));
            log.info("🗑️ Очищена таблица: {}.{}", schema, tableName);
        } catch (Exception e) {
            log.warn("⚠️ Не удалось очистить таблицу {}.{}: {}", schema, tableName, e.getMessage());
        }
    }

    /**
     * Находит родительскую таблицу через FK в пределах списка. Нужен для адекватной генерации сложной иерархии
     * (пример: A -> B, A -> C, B -> D)
     */
    private TableMetadata findParentTableInList(TableMetadata childTable, List<TableMetadata> allTables) {
        if (childTable.getForeignKeys() == null || childTable.getForeignKeys().isEmpty()) {
            return null;
        }

        for (ForeignKey fk : childTable.getForeignKeys()) {
            String parentTableName = fk.getReferencedTable().toLowerCase();
            for (TableMetadata table : allTables) {
                if (table.getTableName().toLowerCase().equals(parentTableName)) {
                    log.debug("🔗 Найдена родительская таблица для {}: {}",
                            childTable.getTableName(), table.getTableName());
                    return table;
                }
            }
        }
        return null;
    }

    // 🔥 Новый метод: Генерация "Семействами"
    private void generateHierarchical(List<TableMetadata> tables, String schema,
                                      int rootCount, Map<String, Integer> relations,
                                      GenerationReport report) throws SQLException {
        if (tables.isEmpty()) return;

        TableMetadata rootTable = tables.get(0);
        log.info("🌳 Иерархическая генерация. Корень: {}, Записей: {}", rootTable.getTableName(), rootCount);
        log.info("📋 Порядок обработки таблиц: {}", tables.stream().map(t -> t.getTableName()).collect(java.util.stream.Collectors.joining(" → ")));

        // 1. Генерируем корневые записи (например, Shipments)
        long start = System.currentTimeMillis();
        List<Object> rootIds = dataInserterService.insertData(rootTable, schema, rootCount, 0);
        report.addTableResult(schema + "." + rootTable.getTableName(), rootCount, System.currentTimeMillis() - start);

        // 2. Проходимся по детям рекурсивно
        for (int i = 1; i < tables.size(); i++) {
            TableMetadata childTable = tables.get(i);
            TableMetadata parentTable = findParentTableInList(childTable, tables);

            if (parentTable == null) {
                // Нет FK к другим таблицам в списке — генерируем как корневую
                log.info("⚠️ {}.{} не имеет FK к другим таблицам, генерируем как корневую",
                        schema, childTable.getTableName());
                long childStart = System.currentTimeMillis();
                int totalChildren = relations.getOrDefault(childTable.getTableName(), rootCount);
                dataInserterService.insertData(childTable, schema, totalChildren, 0);
                report.addTableResult(schema + "." + childTable.getTableName(), totalChildren,
                        System.currentTimeMillis() - childStart);
                continue;
            }

            List<Object> parentIds = new ArrayList<>();
            if (generationService.hasCachedIds(parentTable.getTableName())) {
                parentIds = generationService.getCachedIds(parentTable.getTableName());
            } else if (generationService.hasCachedIds(schema + "." + parentTable.getTableName())) {
                parentIds = generationService.getCachedIds(schema + "." + parentTable.getTableName());
            }
            if (parentIds == null || parentIds.isEmpty()) {
                log.error("❌ Нет ID в кеше для родительской таблицы: {}", parentTable.getTableName());
                continue;
            }

            // Сколько детей на одного родителя? (дефолт 1, если не указано)
            int childrenPerParent = relations.getOrDefault(childTable.getTableName(), 1);
            int totalChildren = parentIds.size() * childrenPerParent;

            log.info("🔗 Генерация {}.{}: {} записей ({} на родителя)",
                    schema, childTable.getTableName(), totalChildren, childrenPerParent);

            long childStart = System.currentTimeMillis();

            List<Object> ids = dataInserterService.insertData(childTable, schema, totalChildren, childrenPerParent);

            // 🔥 Для КАЖДОГО родителя создаём пачку детей
//            for (int j = 0; j < totalChildren; j++) {
//                String parentTableName = parentTable.getTableName().toLowerCase();
//                generationService.setParentId(parentTableName, parentId);

//                for (int j = 0; j < childrenPerParent; j++) {
//            List<Object> ids = dataInserterService.insertData(childTable, schema, totalChildren, childrenPerParent);
//                }
//                generationService.clearFamilyContext();
//            }

            report.addTableResult(schema + "." + childTable.getTableName(), totalChildren,
                    System.currentTimeMillis() - childStart);

            generationService.setIndexElementFromCache(new AtomicInteger(0));
            generationService.setCountRepeatableElementsForOneParent(new AtomicInteger(0));

        }
        generationService.clearCacheIds();
    }

    private void generateFlat(List<TableMetadata> tables, String schema,
                              int rowsPerTable, GenerationReport report) {
        for (TableMetadata table : tables) {
            long start = System.currentTimeMillis();
            dataInserterService.insertData(table, schema, rowsPerTable, 0);
            report.addTableResult(schema + "." + table.getTableName(), rowsPerTable,
                    System.currentTimeMillis() - start);
        }
    }
}