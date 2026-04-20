package TestDataDB.TestDataDB.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ForeignKey {
    private String columnName;
    private String referencedTable;
    private String referencedColumn;
}