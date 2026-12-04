package com.axonbase.value;

import com.axonbase.common.Messages;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Valor dinámico central de AxonBase.
 * <p>
 * Modela os tipos de dato da linguaxe AxonQL: {@code none}, {@code null},
 * {@code bool}, {@code number} (int/float/decimal), {@code string},
 * {@code duration}, {@code datetime}, {@code uuid}, {@code array},
 * {@code set}, {@code object}, {@code bytes}, {@code table},
 * {@code record} e {@code range}.
 * <p>
 * A implementación é unha clase selada que delega en {@link AxonType},
 * inmutable e cunha orde total definida.
 */
public final class AxonValue implements Comparable<AxonValue> {

    /**
     * Tipo do valor. Orde total por tipo: None &lt; Null &lt; Bool &lt; Number
     * &lt; String &lt; Duration &lt; Datetime &lt; Uuid &lt; Array &lt; Set
     * &lt; Object &lt; Bytes &lt; RecordId &lt; Table.
     */
    public enum AxonType {
        NONE, NULL, BOOL, NUMBER, STRING, DURATION, DATETIME, UUID,
        ARRAY, SET, OBJECT, BYTES, RECORD_ID, TABLE
    }

    private final AxonType type;
    private final Object value;

    private AxonValue(AxonType type, Object value) {
        this.type = type;
        this.value = value;
    }

    // ------------------------------------------------------------------
    // Tipos primitivos
    // ------------------------------------------------------------------

    public static AxonValue none() {
        return new AxonValue(AxonType.NONE, null);
    }

    public static AxonValue nul() {
        return new AxonValue(AxonType.NULL, null);
    }

    public static AxonValue bool(boolean b) {
        return new AxonValue(AxonType.BOOL, b);
    }

    public static AxonValue num(long n) {
        return new AxonValue(AxonType.NUMBER, n);
    }

    public static AxonValue num(double d) {
        return new AxonValue(AxonType.NUMBER, d);
    }

    public static AxonValue num(BigDecimal dec) {
        return new AxonValue(AxonType.NUMBER, dec);
    }

    public static AxonValue str(String s) {
        if (s == null) {
            throw new NullPointerException(Messages.get("value_string_null"));
        }
        return new AxonValue(AxonType.STRING, s);
    }

    public static AxonValue uuid(UUID u) {
        if (u == null) {
            throw new NullPointerException(Messages.get("value_uuid_null"));
        }
        return new AxonValue(AxonType.UUID, u);
    }

    public static AxonValue datetime(Instant t) {
        if (t == null) {
            throw new NullPointerException(Messages.get("value_datetime_null"));
        }
        return new AxonValue(AxonType.DATETIME, t);
    }

    public static AxonValue duration(long millis) {
        return new AxonValue(AxonType.DURATION, new Duration(millis));
    }

    public static AxonValue array(List<AxonValue> arr) {
        return new AxonValue(AxonType.ARRAY, List.copyOf(arr));
    }

    public static AxonValue set(List<AxonValue> arr) {
        return new AxonValue(AxonType.SET, List.copyOf(arr));
    }

    public static AxonValue object(Map<String, AxonValue> obj) {
        return new AxonValue(AxonType.OBJECT, Collections.unmodifiableMap(new LinkedHashMap<>(obj)));
    }

    public static AxonValue bytes(byte[] data) {
        return new AxonValue(AxonType.BYTES, data.clone());
    }

    public static AxonValue table(String name) {
        return new AxonValue(AxonType.TABLE, name);
    }

    public static AxonValue record(String table, Object key) {
        return new AxonValue(AxonType.RECORD_ID, new RecordId(table, key));
    }

    // ------------------------------------------------------------------
    // Accesores
    // ------------------------------------------------------------------

    public AxonType type() {
        return type;
    }

    public Object raw() {
        return value;
    }

    /**
     * Codificación estable do key para claves de almacenamento. Diferencia
     * strings de números e evita a ambigüidade de representación con comillas.
     */
    public String keyString() {
        return switch (type) {
            case NUMBER -> "n" + asDecimal().stripTrailingZeros().toPlainString();
            case STRING -> "s" + asString();
            default -> "x" + toString();
        };
    }

    public UUID asUuidValue() {
        require(AxonType.UUID);
        return (UUID) value;
    }

    public Instant asInstant() {
        require(AxonType.DATETIME);
        return (Instant) value;
    }

    public Duration asDuration() {
        require(AxonType.DURATION);
        return (Duration) value;
    }

    public boolean isNone() {
        return type == AxonType.NONE;
    }

    public boolean isNull() {
        return type == AxonType.NULL;
    }

    public boolean isNumber() {
        return type == AxonType.NUMBER;
    }

    public boolean isInteger() {
        return type == AxonType.NUMBER && value instanceof Long;
    }

    public boolean isString() {
        return type == AxonType.STRING;
    }

    public boolean isArray() {
        return type == AxonType.ARRAY;
    }

    public boolean isObject() {
        return type == AxonType.OBJECT;
    }

    public boolean isRecordId() {
        return type == AxonType.RECORD_ID;
    }

    public boolean isBool() {
        return type == AxonType.BOOL;
    }

    public boolean isDatetime() {
        return type == AxonType.DATETIME;
    }

    public boolean isDuration() {
        return type == AxonType.DURATION;
    }

    public boolean isUuid() {
        return type == AxonType.UUID;
    }

    public boolean isBytes() {
        return type == AxonType.BYTES;
    }

    public boolean isTable() {
        return type == AxonType.TABLE;
    }

    // ------------------------------------------------------------------
    // Conversión a tipos concretos
    // ------------------------------------------------------------------

    public boolean asBool() {
        require(AxonType.BOOL);
        return (Boolean) value;
    }

    public String asString() {
        require(AxonType.STRING);
        return (String) value;
    }

    public long asLong() {
        require(AxonType.NUMBER);
        return ((Number) value).longValue();
    }

    public double asDouble() {
        require(AxonType.NUMBER);
        return ((Number) value).doubleValue();
    }

    public BigDecimal asDecimal() {
        require(AxonType.NUMBER);
        Number n = (Number) value;
        if (n instanceof BigDecimal dec) {
            return dec;
        }
        if (n instanceof Double d) {
            return BigDecimal.valueOf(d);
        }
        return BigDecimal.valueOf(n.longValue());
    }

    @SuppressWarnings("unchecked")
    public List<AxonValue> asArray() {
        require(AxonType.ARRAY);
        return (List<AxonValue>) value;
    }

    public boolean isSet() {
        return type == AxonType.SET;
    }

    @SuppressWarnings("unchecked")
    public List<AxonValue> asSet() {
        require(AxonType.SET);
        return (List<AxonValue>) value;
    }

    @SuppressWarnings("unchecked")
    public Map<String, AxonValue> asObject() {
        require(AxonType.OBJECT);
        return (Map<String, AxonValue>) value;
    }

    public RecordId asRecordId() {
        require(AxonType.RECORD_ID);
        return (RecordId) value;
    }

    public String asTable() {
        require(AxonType.TABLE);
        return (String) value;
    }

    private void require(AxonType t) {
        if (type != t) {
            throw new IllegalStateException(Messages.get("value_type_mismatch", t, type));
        }
    }

    // ------------------------------------------------------------------
    // Identidade do record
    // ------------------------------------------------------------------

    /** Identidade de record: unha táboa e unha clave. */
    public record RecordId(String table, Object key) {
        public RecordId {
            if (table == null || table.isBlank()) {
                throw new IllegalArgumentException(Messages.get("value_record_table_blank"));
            }
            if (key == null) {
                throw new IllegalArgumentException(Messages.get("value_record_key_null"));
            }
        }

        @Override
        public String toString() {
            return table + ":" + renderKey(key);
        }

        /**
         * Igualdade pela identidade lógica: o literal {@code pessoa:ana} guarda a chave como {@link AxonValue},
         * enquanto o que sai de uma travessia de grafo ou do armazenamento traz a chave crua. Os dois são o
         * mesmo registro, então a comparação desembrulha a chave e separa número de texto.
         */
        @Override
        public boolean equals(Object o) {
            return o instanceof RecordId r && table.equals(r.table) && identityKey(key).equals(identityKey(r.key));
        }

        @Override
        public int hashCode() {
            return 31 * table.hashCode() + identityKey(key).hashCode();
        }
    }

    private static String identityKey(Object key) {
        Object raw = key instanceof AxonValue kv && kv.type() == AxonType.NUMBER ? renderKey(kv) : key;
        if (raw instanceof Number || (key instanceof AxonValue kv2 && kv2.type() == AxonType.NUMBER)) {
            return "n" + new java.math.BigDecimal(raw.toString()).stripTrailingZeros().toPlainString();
        }
        return "s" + renderKey(key);
    }

    /** Converte a clave do record a forma simples sen comillas. */
    private static String renderKey(Object key) {
        if (key instanceof AxonValue kv) {
            return switch (kv.type()) {
                case STRING -> kv.asString();
                case NUMBER -> kv.isInteger()
                    ? Long.toString(kv.asLong())
                    : Double.toString(kv.asDouble());
                case UUID -> kv.asUuidValue().toString();
                default -> kv.toString();
            };
        }
        return String.valueOf(key);
    }

    // ------------------------------------------------------------------
    // equals / hashCode / compareTo
    // ------------------------------------------------------------------

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof AxonValue other)) {
            return false;
        }
        // NULL e NONE não têm valor interno: Objects.equals trata os dois lados nulos como iguais
        return type == other.type && java.util.Objects.equals(comparablePayload(), other.comparablePayloadTuple());
    }

    /** Igualdade de carga útil en forma comparable. */
    private Object comparablePayload() {
        switch (type) {
            case NUMBER -> {
                return normalizeNumber((Number) value);
            }
            case ARRAY, SET -> {
                return List.copyOf(((List<AxonValue>) value));
            }
            case OBJECT -> {
                return normalizeObject((Map<String, AxonValue>) value);
            }
            default -> {
                return value;
            }
        }
    }

    private Object comparablePayloadTuple() {
        if (type == AxonType.NUMBER) {
            return normalizeNumber((Number) value);
        }
        if (type == AxonType.ARRAY || type == AxonType.SET) {
            return List.copyOf((List<AxonValue>) value);
        }
        if (type == AxonType.OBJECT) {
            return normalizeObject((Map<String, AxonValue>) value);
        }
        return value;
    }

    private static Object normalizeNumber(Number n) {
        if (n instanceof BigDecimal dec) {
            return dec.stripTrailingZeros();
        }
        if (n instanceof Double d) {
            return BigDecimal.valueOf(d).stripTrailingZeros();
        }
        return BigDecimal.valueOf(n.longValue()).stripTrailingZeros();
    }

    private static Map<String, AxonValue> normalizeObject(Map<String, AxonValue> m) {
        return new LinkedHashMap<>(m);
    }

    @Override
    public int hashCode() {
        return 31 * type.hashCode() + java.util.Objects.hashCode(comparablePayload());
    }

    /**
     * O valor com cada ligação a registro trocada pelo texto {@code tabela:chave}, que é como versões até a 1.0.3 a
     * gravavam: serve para agrupar e comparar juntos o texto antigo e a ligação. A chave de texto com cara de número
     * continua ligação, para {@code t:'1'} não se confundir com {@code t:1}. Sem ligações, devolve o próprio valor.
     */
    public AxonValue linksAsText() {
        switch (type) {
            case RECORD_ID -> {
                RecordId id = (RecordId) value;
                return isNumericTextKey(id.key()) ? this : str(id.toString());
            }
            case ARRAY, SET -> {
                List<AxonValue> items = asListMe();
                List<AxonValue> out = items.stream().map(AxonValue::linksAsText).toList();
                for (int i = 0; i < out.size(); i++) {
                    if (out.get(i) != items.get(i)) {
                        return type == AxonType.ARRAY ? array(out) : set(out);
                    }
                }
                return this;
            }
            case OBJECT -> {
                Map<String, AxonValue> out = new LinkedHashMap<>();
                boolean changed = false;
                for (Map.Entry<String, AxonValue> e : asObject().entrySet()) {
                    AxonValue text = e.getValue().linksAsText();
                    changed |= text != e.getValue();
                    out.put(e.getKey(), text);
                }
                return changed ? object(out) : this;
            }
            default -> {
                return this;
            }
        }
    }

    /** Chave de registro que é um texto escrito como um número, como em {@code t:'1'}. */
    static boolean isNumericTextKey(Object key) {
        Object raw = key instanceof AxonValue v ? (v.type == AxonType.STRING ? v.value : null) : key;
        if (!(raw instanceof String text)) {
            return false;
        }
        try {
            new BigDecimal(text);
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    @Override
    public int compareTo(AxonValue o) {
        if (type != o.type) {
            // a ligação ordena junto dos textos, onde as versões anteriores a punham
            if (type == AxonType.RECORD_ID && o.type == AxonType.STRING) {
                return value.toString().compareTo(o.asString());
            }
            if (type == AxonType.STRING && o.type == AxonType.RECORD_ID) {
                return asString().compareTo(o.value.toString());
            }
            return rank(type) - rank(o.type);
        }
        return switch (type) {
            case NONE, NULL -> 0;
            case BOOL -> Boolean.compare(asBool(), o.asBool());
            case NUMBER -> asDecimal().compareTo(o.asDecimal());
            case STRING -> asString().compareTo(o.asString());
            case UUID -> asUuidValue().compareTo(o.asUuidValue());
            case DATETIME -> asInstant().compareTo(o.asInstant());
            case DURATION -> asDuration().compareTo(o.asDuration());
            case TABLE -> asTable().compareTo(o.asTable());
            case RECORD_ID -> asRecordId().toString().compareTo(o.asRecordId().toString());
            case ARRAY, SET -> compareLists(asListMe(), asList(o));
            case OBJECT -> compareObjects(asObject(), o.asObject());
            case BYTES -> java.util.Arrays.compare((byte[]) value, (byte[]) o.value);
            default -> 0;
        };
    }

    private static int rank(AxonType t) {
        return (t == AxonType.RECORD_ID ? AxonType.STRING : t).ordinal();
    }

    private List<AxonValue> asListMe() {
        return (List<AxonValue>) value;
    }

    private List<AxonValue> asList(AxonValue o) {
        return (List<AxonValue>) o.value;
    }

    private static int compareLists(List<AxonValue> a, List<AxonValue> b) {
        int len = Math.min(a.size(), b.size());
        for (int i = 0; i < len; i++) {
            int c = a.get(i).compareTo(b.get(i));
            if (c != 0) {
                return c;
            }
        }
        return Integer.compare(a.size(), b.size());
    }

    private static int compareObjects(Map<String, AxonValue> a, Map<String, AxonValue> b) {
        if (a.size() != b.size()) {
            return Integer.compare(a.size(), b.size());
        }
        for (Map.Entry<String, AxonValue> e : a.entrySet()) {
            AxonValue bv = b.get(e.getKey());
            if (bv == null) {
                return 1;
            }
            int c = e.getValue().compareTo(bv);
            if (c != 0) {
                return c;
            }
        }
        return 0;
    }

    // ------------------------------------------------------------------
    // Serialización string (estilo AxonQL)
    // ------------------------------------------------------------------

    @Override
    public String toString() {
        return switch (type) {
            case NONE -> "NONE";
            case NULL -> "null";
            case BOOL -> Boolean.toString((Boolean) value);
            case NUMBER -> ((Number) value).toString();
            case STRING -> quote((String) value);
            case UUID -> ((UUID) value).toString();
            case DATETIME -> "d'" + ((Instant) value).toString() + "'";
            case DURATION -> ((Duration) value).toString();
            case ARRAY, SET -> stringifySeq((List<AxonValue>) value);
            case OBJECT -> stringifyObject((Map<String, AxonValue>) value);
            case BYTES -> "b'" + java.util.HexFormat.of().formatHex((byte[]) value) + "'";
            case TABLE -> ((String) value);
            case RECORD_ID -> value.toString();
        };
    }

    private static String quote(String s) {
        return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    private static String stringifySeq(List<AxonValue> seq) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < seq.size(); i++) {
            if (i > 0) {
                sb.append(", ");
            }
            sb.append(seq.get(i));
        }
        return sb.append(']').toString();
    }

    private static String stringifyObject(Map<String, AxonValue> obj) {
        StringBuilder sb = new StringBuilder("{");
        var it = obj.entrySet().iterator();
        while (it.hasNext()) {
            var e = it.next();
            sb.append(quote(e.getKey())).append(": ").append(e.getValue());
            if (it.hasNext()) {
                sb.append(", ");
            }
        }
        return sb.append('}').toString();
    }

    /**
     * Value interno de duración: millisegundos e unidades. Simple para o MVP.
     */
    public record Duration(long millis) implements Comparable<Duration> {
        @Override
        public String toString() {
            return millis + "ms";
        }

        @Override
        public int compareTo(Duration o) {
            return Long.compare(millis, o.millis());
        }
    }
}
