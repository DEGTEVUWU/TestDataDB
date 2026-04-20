package TestDataDB.TestDataDB.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.ArrayList;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FieldLoggingConfig {

    // Схема БД (например, "degtev4")
    private String schema;

    // Таблица (например, "shipment")
    private String table;

    // Поле для логирования (например, "tracking_number")
    // Или "all" для логирования всех полей
    @JsonProperty("field")
    private String field;

    // Список сепараторов (например, ["'", "\""])
    // Для каждого сепаратора создаётся отдельный файл
    @Builder.Default
    @JsonProperty("separators")
    private List<String> separators = new ArrayList<>();  // ✅ Нет дефолта!
}