package com.amnex.uc34.equipment.common;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/** Small helper around the Boot-managed Jackson 3 mapper for JSON stored in text columns. */
@Component
public class Json {
    private static final TypeReference<LinkedHashMap<String, Double>> DOUBLE_MAP = new TypeReference<>() { };
    private final JsonMapper mapper;

    public Json(JsonMapper mapper) {
        this.mapper = mapper;
    }

    public String write(Object o) {
        return mapper.writeValueAsString(o);
    }

    public <T> T read(String s, Class<T> type) {
        return mapper.readValue(s, type);
    }

    public Map<String, Double> doubleMap(String s) {
        return s == null || s.isBlank() ? new LinkedHashMap<>() : mapper.readValue(s, DOUBLE_MAP);
    }
}
