package com.axonbase.core.storage;

import com.axonbase.core.catalog.RecordId;
import com.axonbase.value.AxonValue;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Utilidades para o índice colunar: codificación de valores en orde
 * lexicográfica (sortable encoding) e construción de claves KV.
 *
 * <p>Formato de clave:</p>
 * <pre>
 *   CI|{ns}|{db}|{table}|{index}|{column}|{typeByte}{encodedData}{rowKey}
 * </pre>
 * A chave serve só para ordenar e achar entradas: ela não é decodificada (ver {@link #columnKey}).
 */
public final class ColumnarIndex {

    private ColumnarIndex() {}

    public static final byte TYPE_NULL = 0x00;
    public static final byte TYPE_BOOL = 0x01;
    public static final byte TYPE_LONG = 0x02;
    public static final byte TYPE_DOUBLE = 0x03;
    public static final byte TYPE_STRING = 0x04;
    public static final byte TYPE_ARRAY = 0x05;
    public static final byte TYPE_OBJECT = 0x06;

    // ---- entradas com valor (varredura só pelo índice) ----

    /** Prefixo de todas as colunas de um índice: {@code CI|{ns}|{db}|{table}|{index}|}. */
    public static String indexPrefix(String ns, String db, String table, String index) {
        return "CI|" + ns + "|" + db + "|" + table + "|" + index + "|";
    }

    /**
     * Chave do marcador que diz que as entradas do índice guardam o valor e a chave da linha (formato novo).
     * Sem o marcador (índices criados antes) as agregações leem os documentos, como sempre.
     */
    public static String readyKey(String ns, String db, String table, String index) {
        return "CIV|" + ns + "|" + db + "|" + table + "|" + index;
    }

    /** Entrada lida do índice: a chave da linha e o valor da coluna com o tipo original. */
    public record Entry(String rowKey, AxonValue value) {
    }

    private static final byte ENTRY_V1 = 1;
    private static final byte TAG_NULL = 'Z';
    private static final byte TAG_TRUE = 'T';
    private static final byte TAG_FALSE = 'F';
    private static final byte TAG_LONG = 'L';
    private static final byte TAG_STRING = 'S';
    private static final byte TAG_JSON = 'J';

    /**
     * Valor guardado na entrada do índice: a chave da linha e o valor da coluna com o tipo original. A chave do
     * índice é uma String feita de bytes ordenáveis e não dá para decodificá-la com segurança, então os agregados
     * leem o valor daqui. Formato: versão, tamanho da chave da linha (2 bytes), chave da linha, tag do tipo e dado.
     * Inteiros, textos, booleanos e nulos têm tag própria (leitura sem JSON); o resto vai como JSON.
     */
    public static byte[] entryValue(String rowKey, AxonValue value) {
        byte[] row = rowKey.getBytes(StandardCharsets.UTF_8);
        byte tag;
        byte[] payload;
        if (value == null || value.isNull() || value.isNone()) {
            tag = TAG_NULL;
            payload = new byte[0];
        } else if (value.isBool()) {
            tag = value.asBool() ? TAG_TRUE : TAG_FALSE;
            payload = new byte[0];
        } else if (value.isString()) {
            tag = TAG_STRING;
            payload = value.asString().getBytes(StandardCharsets.UTF_8);
        } else if (value.isNumber() && value.isInteger()) {
            tag = TAG_LONG;
            payload = ByteBuffer.allocate(8).putLong(value.asLong()).array();
        } else {
            tag = TAG_JSON;
            payload = com.axonbase.value.AxonJson.encode(value);
        }
        ByteBuffer buf = ByteBuffer.allocate(1 + 2 + row.length + 1 + payload.length);
        buf.put(ENTRY_V1).putShort((short) row.length).put(row).put(tag).put(payload);
        return buf.array();
    }

    /** Lê uma entrada nova; {@code null} para entradas vazias (formato antigo) ou ilegíveis. */
    public static Entry decodeEntry(byte[] bytes) {
        if (bytes == null || bytes.length < 4 || bytes[0] != ENTRY_V1) {
            return null;
        }
        try {
            ByteBuffer buf = ByteBuffer.wrap(bytes);
            buf.get();
            int rowLen = buf.getShort() & 0xFFFF;
            byte[] row = new byte[rowLen];
            buf.get(row);
            byte tag = buf.get();
            byte[] payload = new byte[buf.remaining()];
            buf.get(payload);
            AxonValue value = switch (tag) {
                case TAG_NULL -> AxonValue.nul();
                case TAG_TRUE -> AxonValue.bool(true);
                case TAG_FALSE -> AxonValue.bool(false);
                case TAG_LONG -> AxonValue.num(ByteBuffer.wrap(payload).getLong());
                case TAG_STRING -> AxonValue.str(new String(payload, StandardCharsets.UTF_8));
                case TAG_JSON -> com.axonbase.value.AxonJson.decode(payload);
                default -> null;
            };
            return value == null ? null : new Entry(new String(row, StandardCharsets.UTF_8), value);
        } catch (RuntimeException e) {
            return null;
        }
    }

    // ---- igualdade ----

    /**
     * Começos de chave onde pode haver uma linha com {@code coluna = wanted}: o do próprio valor e, porque o motor
     * compara número com texto numérico pelo valor, o de todos os textos (para um número) ou o do número (para um
     * texto numérico). Cada começo alcança também outros valores (ver {@link #columnKey}).
     */
    public static List<String> equalityPrefixes(String ns, String db, String table, String index, String column,
                                                AxonValue wanted) {
        List<String> prefixes = new ArrayList<>(2);
        prefixes.add(valuePrefix(ns, db, table, index, column, wanted));
        if (wanted.isNumber()) {
            prefixes.add(columnPrefix(ns, db, table, index, column) + (char) TYPE_STRING);
        } else if (wanted.isString()) {
            java.math.BigDecimal number = asNumber(wanted);
            if (number != null) {
                prefixes.add(valuePrefix(ns, db, table, index, column, AxonValue.num(number)));
            }
        }
        return prefixes;
    }

    /** A chave de um valor sem a parte da linha: a de uma linha de texto vazio, menos a marca de texto. */
    private static String valuePrefix(String ns, String db, String table, String index, String column,
                                      AxonValue value) {
        String key = columnKey(ns, db, table, index, column, value, new RecordId(table, AxonValue.str("")));
        return key.substring(0, key.length() - 1);
    }

    /**
     * {@code true} só quando a linha da entrada com certeza não passa em {@code coluna = wanted}: dois textos
     * diferentes, ou números (ou textos numéricos) de valor diferente. Nos demais casos quem decide é o WHERE, sobre
     * o registro.
     */
    public static boolean certainlyDiffers(AxonValue stored, AxonValue wanted) {
        if (stored.isString() && wanted.isString()) {
            return !stored.asString().equals(wanted.asString());
        }
        if (!(stored.isNumber() || stored.isString()) || !(wanted.isNumber() || wanted.isString())) {
            return false;
        }
        java.math.BigDecimal left = asNumber(stored);
        java.math.BigDecimal right = asNumber(wanted);
        return left == null || right == null || left.compareTo(right) != 0;
    }

    /** O número que um valor numérico ou textual representa na comparação do motor, ou {@code null}. */
    private static java.math.BigDecimal asNumber(AxonValue value) {
        if (value.isNumber()) {
            return value.asDecimal();
        }
        try {
            return new java.math.BigDecimal(value.asString());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    // ---- key construction ----

    /** Prefixo para varrer toda a columna: {@code CI|{ns}|{db}|{table}|{index}|{column}|}. */
    public static String columnPrefix(String ns, String db, String table, String index, String column) {
        return "CI|" + ns + "|" + db + "|" + table + "|" + index + "|" + column + "|";
    }

    /**
     * Clave completa co valor codificado en orde sortable e o rowKey.
     * <pre>
     *   {prefix}{typeByte}{encodedData}{rowKey}
     * </pre>
     *
     * <p>Os bytes são lidos como UTF-8, o que perde informação: valores diferentes podem dar o mesmo começo de
     * chave. Da chave não se tira nem o valor nem a linha; os dois estão em {@link #entryValue}.</p>
     */
    public static String columnKey(String ns, String db, String table, String index,
                                    String column, AxonValue value, RecordId rid) {
        // em bytes: um nome acentuado ocupa mais bytes do que letras
        byte[] prefix = columnPrefix(ns, db, table, index, column).getBytes(StandardCharsets.UTF_8);
        byte[] encoded = encodeSortable(value);
        byte[] rowBytes = rid.key().keyString().getBytes(StandardCharsets.UTF_8);
        ByteBuffer buf = ByteBuffer.allocate(prefix.length + encoded.length + rowBytes.length);
        buf.put(prefix);
        buf.put(encoded);
        buf.put(rowBytes);
        return new String(buf.array(), StandardCharsets.UTF_8);
    }

    // ---- sortable encoding ----

    /**
     * Codifica un AxonValue en bytes que preservan a orde lexicográfica.
     *
     * <p>Para números enteiros (long) usa big-endian co bit de signo invertido
     * para que os negativos vaian antes que os positivos. Para flotantes (double)
     * inverte o bit de signo para o mesmo efecto. As strings codifícanse como
     * UTF-8 con prefixo de lonxitude de 2 bytes.</p>
     */
    public static byte[] encodeSortable(AxonValue value) {
        if (value == null || value.isNull()) {
            return new byte[]{TYPE_NULL};
        }
        if (value.isNone()) {
            return new byte[]{TYPE_NULL};
        }
        if (value.isBool()) {
            return new byte[]{TYPE_BOOL, value.asBool() ? (byte) 1 : 0};
        }
        if (value.isNumber()) {
            java.math.BigDecimal dec = value.asDecimal();
            try {
                long longVal = dec.longValueExact();
                return encodeLong(longVal);
            } catch (ArithmeticException e) {
                return encodeDouble(dec.doubleValue());
            }
        }
        if (value.isString()) {
            return encodeString(value.asString());
        }
        if (value.isArray()) {
            return encodeJson(value, TYPE_ARRAY);
        }
        if (value.isObject()) {
            return encodeJson(value, TYPE_OBJECT);
        }
        return encodeString(value.toString());
    }

    private static byte[] encodeLong(long v) {
        long flipped = v ^ Long.MIN_VALUE;
        return ByteBuffer.allocate(9)
            .put(TYPE_LONG)
            .putLong(flipped)
            .array();
    }

    private static byte[] encodeDouble(double v) {
        long bits = Double.doubleToRawLongBits(v);
        long flipped = (bits & Long.MIN_VALUE) == 0 ? bits ^ Long.MAX_VALUE : bits ^ Long.MIN_VALUE;
        return ByteBuffer.allocate(9)
            .put(TYPE_DOUBLE)
            .putLong(bits) // simpler: just use raw bits, works for positive numbers
            .array();
    }

    private static byte[] encodeString(String s) {
        byte[] utf8 = s.getBytes(StandardCharsets.UTF_8);
        return ByteBuffer.allocate(3 + utf8.length)
            .put(TYPE_STRING)
            .putShort((short) utf8.length)
            .put(utf8)
            .array();
    }

    private static byte[] encodeJson(AxonValue value, byte type) {
        byte[] json = com.axonbase.value.AxonJson.encode(value);
        return ByteBuffer.allocate(5 + json.length)
            .put(type)
            .putInt(json.length)
            .put(json)
            .array();
    }
}
