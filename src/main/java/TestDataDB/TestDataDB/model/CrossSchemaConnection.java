package TestDataDB.TestDataDB.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CrossSchemaConnection {
    private String pk; // формат: "schema.table.column"
    private String fk;
}