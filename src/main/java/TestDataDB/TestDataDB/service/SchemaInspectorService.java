package TestDataDB.TestDataDB.service;

import TestDataDB.TestDataDB.model.ColumnMetadata;
import TestDataDB.TestDataDB.model.ForeignKey;
import TestDataDB.TestDataDB.model.TableMetadata;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class SchemaInspectorService {

    private final DataSource dataSource;

    @Value("${spring.datasource.currentSchema:public}")
    private String currentSchema;

    public TableMetadata inspectTable(String schema, String tableName) throws SQLException {
        try (Connection conn = dataSource.getConnection()) {
            DatabaseMetaData meta = conn.getMetaData();
            String cleanTableName = tableName.replace("\"", "").trim();

            log.info("🔍 Инспекция: {}.{}", schema, cleanTableName);

            List<ColumnMetadata> columns = new ArrayList<>();
            try (ResultSet rs = meta.getColumns(null, schema, cleanTableName, "%")) {
                while (rs.next()) {
                    String columnName = rs.getString("COLUMN_NAME");
                    String typeName = rs.getString("TYPE_NAME");
                    String columnDefault = rs.getString("COLUMN_DEF"); // Может быть null
                    int precision = rs.getInt("COLUMN_SIZE");
                    int scale = rs.getInt("DECIMAL_DIGITS");

                    // ✅ Определяем авто-инкремент
                    boolean isAutoIncrement = rs.getBoolean("IS_AUTOINCREMENT");
                    if (!isAutoIncrement && columnDefault != null) {
                        // PostgreSQL: SERIAL использует nextval()
                        String lowerDefault = columnDefault.toLowerCase();
                        if (lowerDefault.contains("nextval") ||
                                lowerDefault.contains("identity") ||
                                lowerDefault.contains("generated")) {
                            isAutoIncrement = true;
                        }
                    }

                    columns.add(ColumnMetadata.builder()
                            .name(columnName)
                            .typeName(typeName)
                            .isNullable(rs.getInt("NULLABLE") == DatabaseMetaData.columnNullable)
                            .isPrimaryKey(isPrimaryKey(meta, schema, cleanTableName, columnName))
                            .isAutoIncrement(isAutoIncrement)
                            .columnDefault(columnDefault)
                            .precision(precision > 0 ? precision : null)
                            .scale(scale >= 0 ? scale : null)
                            .build());
                }
            }

            if (columns.isEmpty()) {
                throw new SQLException("Таблица " + schema + "." + cleanTableName + " не найдена");
            }

            List<ForeignKey> fks = new ArrayList<>();
            try (ResultSet rs = meta.getImportedKeys(null, schema, cleanTableName)) {
                while (rs.next()) {
                    String fkColumn = rs.getString("FKCOLUMN_NAME");
                    String pkTable = rs.getString("PKTABLE_NAME");
                    String pkColumn = rs.getString("PKCOLUMN_NAME");

                    log.info("  🔗 FK: {}.{} → {}.{}",
                            cleanTableName, fkColumn, pkTable, pkColumn);

                    fks.add(ForeignKey.builder()
                            .columnName(fkColumn)
                            .referencedTable(pkTable)  // ✅ Сохраняем как есть из БД
                            .referencedColumn(pkColumn)
                            .build());
                }
            }

            log.info("✅ {}.{}: {} колонок, {} FK",
                    currentSchema, cleanTableName, columns.size(), fks.size());
            return TableMetadata.builder()
                    .tableName(cleanTableName)
                    .schema(schema)  // ✅ Добавляем поле schema в TableMetadata
                    .columns(columns)
                    .foreignKeys(fks)
                    .build();
        }
    }

    /**
     * ✅ Старый метод для обратной совместимости
     */
    public TableMetadata inspectTable(String tableName) throws SQLException {
        return inspectTable(currentSchema, tableName);
    }

    private boolean isPrimaryKey(DatabaseMetaData meta, String schema, String tableName, String columnName) throws SQLException {
        try (ResultSet rs = meta.getPrimaryKeys(null, schema, tableName)) {
            while (rs.next()) {
                if (columnName.equalsIgnoreCase(rs.getString("COLUMN_NAME"))) {
                    return true;
                }
            }
        }
        return false;
    }
}