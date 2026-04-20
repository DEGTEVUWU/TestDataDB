package TestDataDB.TestDataDB.model;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TableMetadata {
    private String tableName;
    private String schema;
    private List<ColumnMetadata> columns;
    private List<ForeignKey> foreignKeys;
}