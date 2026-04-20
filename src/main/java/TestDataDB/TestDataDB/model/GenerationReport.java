package TestDataDB.TestDataDB.model;


import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GenerationReport {
    private String status; // SUCCESS / FAILED
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private List<String> processedTables;
    private List<TableResult> tableResults;
    private String error;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TableResult {
        private String tableName;
        private long rowsGenerated;
        private long durationMs;
    }

    public void addTableResult(String tableName, long rows, long duration) {
        if (tableResults == null) tableResults = new ArrayList<>();
        tableResults.add(TableResult.builder()
                .tableName(tableName)
                .rowsGenerated(rows)
                .durationMs(duration)
                .build());
    }
}