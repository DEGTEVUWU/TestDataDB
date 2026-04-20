package TestDataDB.TestDataDB.util;

import TestDataDB.TestDataDB.model.ForeignKey;
import TestDataDB.TestDataDB.model.TableMetadata;
import lombok.extern.slf4j.Slf4j;

import java.util.*;

@Slf4j
public class TopologicalSorter {

    public static List<TableMetadata> sort(List<TableMetadata> tables) {
        if (tables.size() <= 1) {
            return tables;
        }

        // ✅ Ключ: schema.table
        Map<String, TableMetadata> lookup = new HashMap<>();
        Map<String, Set<String>> dependencies = new HashMap<>();

        for (TableMetadata table : tables) {
            String key = getTableKey(table);
            lookup.put(key, table);
            dependencies.put(key, new HashSet<>());
        }

        for (TableMetadata table : tables) {
            String tableKey = getTableKey(table);
            for (ForeignKey fk : table.getForeignKeys()) {
                // Ищем родителя по имени таблицы (в рамках той же схемы)
                for (String candidateKey : lookup.keySet()) {
                    if (candidateKey.endsWith("." + fk.getReferencedTable().toLowerCase())) {
                        dependencies.get(tableKey).add(candidateKey);
                        break;
                    }
                }
            }
        }

        return kahnSort(dependencies, lookup);
    }

    private static String getTableKey(TableMetadata table) {
        String schema = table.getSchema() != null ? table.getSchema().toLowerCase() : "public";
        return schema + "." + table.getTableName().toLowerCase();
    }

    private static List<TableMetadata> kahnSort(
            Map<String, Set<String>> dependencies,
            Map<String, TableMetadata> lookup) {

        Map<String, Integer> inDegree = new HashMap<>();
        Map<String, List<String>> reverseGraph = new HashMap<>();

        for (String table : dependencies.keySet()) {
            inDegree.put(table, dependencies.get(table).size());
            for (String dep : dependencies.get(table)) {
                reverseGraph.computeIfAbsent(dep, k -> new ArrayList<>()).add(table);
            }
        }

        Queue<String> queue = new LinkedList<>();
        for (String table : inDegree.keySet()) {
            if (inDegree.get(table) == 0) {
                queue.offer(table);
            }
        }

        List<TableMetadata> result = new ArrayList<>();
        while (!queue.isEmpty()) {
            String current = queue.poll();
            result.add(lookup.get(current));

            for (String dependent : reverseGraph.getOrDefault(current, List.of())) {
                inDegree.put(dependent, inDegree.get(dependent) - 1);
                if (inDegree.get(dependent) == 0) {
                    queue.offer(dependent);
                }
            }
        }

        if (result.size() != dependencies.size()) {
            log.warn("⚠️ Обнаружен цикл в зависимостях таблиц!");
        }

        return result;
    }
}