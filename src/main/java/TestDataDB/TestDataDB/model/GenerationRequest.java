package TestDataDB.TestDataDB.model;

import java.util.List;
import java.util.Map;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GenerationRequest {
    private List<TableGroup> tables;

    @Builder.Default
    private Integer rows = 100; // Базовое кол-во "корневых" записей

    // Конфигурация логирования полей в файлы (опционально)
    private List<FieldLoggingConfig> fieldLogging;

    @Builder.Default
    private String outputDir = "./output";

    // Настройка связей (дочерняя таблица -> кол-во на родителя)
    // Пример: {"pack": 5, "item": 10} → 1 shipment = 5 pack = 50 item
    private Map<String, Integer> childRecordsPerParent;

    @Builder.Default
    private Boolean truncateBefore = false;

    private List<CrossSchemaConnection> connections;
}