package TestDataDB.TestDataDB.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ColumnMetadata {
    private String name;
    private String typeName;
    private boolean isNullable;
    private boolean isPrimaryKey;
    private boolean isAutoIncrement;
    private String columnDefault;

    // Поля для NUMERIC/DECIMAL
    private Integer precision;  // Общее количество цифр
    private Integer scale;      // Количество цифр после запятой
}