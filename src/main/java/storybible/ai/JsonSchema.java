package storybible.ai;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.util.List;

/** Describes a Java record as a JSON schema, which Ollama uses to constrain the model's answer. */
final class JsonSchema {
    private static final ObjectMapper JSON = new ObjectMapper();

    private JsonSchema() {}

    static ObjectNode of(Type type) {
        ObjectNode node = JSON.createObjectNode();
        if (type == String.class) return node.put("type", "string");
        if (type == int.class || type == Integer.class) return node.put("type", "integer");
        if (type == boolean.class || type == Boolean.class) return node.put("type", "boolean");
        if (type instanceof ParameterizedType p && p.getRawType() == List.class) {
            node.put("type", "array");
            node.set("items", of(p.getActualTypeArguments()[0]));
            return node;
        }
        if (type instanceof Class<?> c && c.isEnum()) {
            node.put("type", "string");
            var values = node.putArray("enum");
            for (Object o : c.getEnumConstants()) values.add(((Enum<?>) o).name());
            return node;
        }
        if (type instanceof Class<?> c && c.isRecord()) {
            node.put("type", "object");
            ObjectNode properties = node.putObject("properties");
            var required = node.putArray("required");
            for (RecordComponent field : c.getRecordComponents()) {
                ObjectNode schema = of(field.getGenericType());
                // The annotation can land on the accessor or the private field.
                var note = field.getAccessor().getAnnotation(JsonPropertyDescription.class);
                if (note == null) {
                    try {
                        note = c.getDeclaredField(field.getName()).getAnnotation(JsonPropertyDescription.class);
                    } catch (NoSuchFieldException impossible) {
                        throw new IllegalStateException(impossible);
                    }
                }
                if (note != null) schema.put("description", note.value());
                properties.set(field.getName(), schema);
                required.add(field.getName());
            }
            return node;
        }
        throw new IllegalArgumentException("Unsupported answer field type: " + type);
    }
}
