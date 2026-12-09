package com.axonbase.jdbc;

import com.axonbase.value.AxonValue;

import java.math.BigDecimal;
import java.sql.*;
import java.time.Instant;
import java.util.*;

/**
 * Backend do ResultSet JDBC. Não implementa ResultSet diretamente;
 * é envolvido por {@link JdbcProxy} que trata os métodos não implementados.
 */
public class AxonResultSetBackend {
    private final List<Map<String, AxonValue>> rows = new ArrayList<>();
    private final List<String> columns = new ArrayList<>();
    private int rowIndex = -1;
    private boolean closed;
    private boolean lastWasNull;
    private Statement owner;
    private int fetchSize;

    public AxonResultSetBackend(AxonValue value) {
        if (value == null) return;
        if (value.isArray()) {
            for (AxonValue item : value.asArray()) {
                if (item.isObject()) {
                    Map<String, AxonValue> row = new LinkedHashMap<>();
                    for (var entry : item.asObject().entrySet()) {
                        row.put(entry.getKey(), entry.getValue());
                        if (!columns.contains(entry.getKey())) columns.add(entry.getKey());
                    }
                    rows.add(row);
                } else {
                    Map<String, AxonValue> row = new LinkedHashMap<>();
                    row.put("value", item);
                    if (!columns.contains("value")) columns.add("value");
                    rows.add(row);
                }
            }
        } else if (value.isObject()) {
            Map<String, AxonValue> row = value.asObject();
            for (String key : row.keySet()) if (!columns.contains(key)) columns.add(key);
            rows.add(row);
        } else {
            Map<String, AxonValue> row = new LinkedHashMap<>();
            row.put("value", value);
            if (!columns.contains("value")) columns.add("value");
            rows.add(row);
        }
    }

    private String idTable;
    private Set<String> idLabels = Set.of();

    /** Resultado de um SELECT traduzido: colunas na ordem do SQL e o {@code id} sem o nome da tabela. */
    AxonResultSetBackend(AxonValue value, SqlRecordIds.Shape shape) {
        this(value);
        if (shape == null || !rows.stream().allMatch(row -> shape.labels().containsAll(row.keySet()))) return;
        // o Hibernate lê por posição, e um campo ausente no registro não pode deslocar as demais colunas
        columns.clear();
        columns.addAll(shape.labels());
        idTable = shape.table();
        idLabels = shape.idLabels();
    }

    private AxonValue key(AxonValue v) {
        if (!(v.isString() || v.isRecordId())) return v;
        String text = v.isString() ? v.asString() : v.asRecordId().toString();
        if (!text.startsWith(idTable + ":")) return v;
        return AxonValue.str(text.substring(idTable.length() + 1));
    }

    public ResultSetMetaData getMetaData() throws SQLException {
        return JdbcProxy.create(ResultSetMetaData.class, new AxonResultSetMetaData(columns));
    }

    public boolean next() {
        if (closed) throw new IllegalStateException("ResultSet is closed");
        rowIndex++; return rowIndex < rows.size();
    }
    public void close() { closed = true; rows.clear(); columns.clear(); }
    public boolean isClosed() { return closed; }
    public boolean wasNull() { return lastWasNull; }

    /** Aplica o {@code setMaxRows} do statement; zero é sem limite. */
    void limit(int maxRows) {
        if (maxRows > 0 && rows.size() > maxRows) rows.subList(maxRows, rows.size()).clear();
    }

    private Map<String, AxonValue> currentRow() throws SQLException {
        if (closed) throw new SQLException("ResultSet is closed");
        if (rowIndex < 0 || rowIndex >= rows.size()) {
            throw new SQLException("no current row: cursor " + (rowIndex < 0 ? "before first" : "after last"));
        }
        return rows.get(rowIndex);
    }
    private AxonValue col(String label) throws SQLException {
        Map<String, AxonValue> row = currentRow();
        AxonValue v = row.get(label);
        if (v == null && label.indexOf('.') > 0) v = row.get(label.substring(label.indexOf('.') + 1));
        lastWasNull = v == null || v.isNull() || v.isNone();
        return !lastWasNull && idLabels.contains(label) ? key(v) : v;
    }
    private String colLabel(int i) throws SQLException {
        if (i < 1 || i > columns.size()) {
            throw new SQLException("column index " + i + " out of range [1.." + columns.size() + "]");
        }
        return columns.get(i - 1);
    }

    public String getString(int i) throws SQLException { return getString(colLabel(i)); }
    public String getString(String label) throws SQLException {
        AxonValue v = col(label);
        if (lastWasNull) return null;
        if (v.isString()) return v.asString();
        if (v.isDatetime()) return v.asInstant().toString();
        return v.isRecordId() ? v.asRecordId().toString() : v.toString();
    }
    public int getInt(int i) throws SQLException { return (int) getLong(i); }
    public int getInt(String label) throws SQLException { return (int) getLong(label); }
    public long getLong(int i) throws SQLException { return getLong(colLabel(i)); }
    public long getLong(String label) throws SQLException {
        AxonValue v = col(label);
        if (lastWasNull) return 0;
        if (v.isNumber()) return v.asLong();
        return number(label, v).longValue();
    }
    public double getDouble(int i) throws SQLException { return getDouble(colLabel(i)); }
    public double getDouble(String label) throws SQLException {
        AxonValue v = col(label);
        if (lastWasNull) return 0;
        if (v.isNumber()) return v.asDouble();
        return number(label, v).doubleValue();
    }
    public boolean getBoolean(int i) throws SQLException { return getBoolean(colLabel(i)); }
    public boolean getBoolean(String label) throws SQLException {
        AxonValue v = col(label);
        if (lastWasNull) return false;
        if (v.isBool()) return v.asBool();
        if (v.isString() && (v.asString().equalsIgnoreCase("true") || v.asString().equalsIgnoreCase("false"))) {
            return Boolean.parseBoolean(v.asString());
        }
        return number(label, v).signum() != 0;
    }
    /** Converte texto ou booleano em número; o que não for conversível é erro, e não zero. */
    private static BigDecimal number(String label, AxonValue v) throws SQLException {
        if (v.isNumber()) return v.asDecimal();
        if (v.isBool()) return v.asBool() ? BigDecimal.ONE : BigDecimal.ZERO;
        if (v.isString()) {
            try {
                return new BigDecimal(v.asString().trim());
            } catch (NumberFormatException e) {
                throw new SQLException("column " + label + " is not a number", e);
            }
        }
        throw new SQLException("column " + label + " is not a number");
    }
    public Object getObject(int i) throws SQLException { return getObject(colLabel(i)); }
    public Object getObject(String label) throws SQLException {
        AxonValue v = col(label); if (v == null) return null;
        return switch (v.type()) {
            case STRING -> v.asString(); case NUMBER -> v.isInteger() ? v.asLong() : v.asDouble();
            case BOOL -> v.asBool(); case NULL, NONE -> null;
            case RECORD_ID -> v.asRecordId().toString(); case ARRAY, SET -> v.asArray();
            case OBJECT -> v.asObject(); case DATETIME -> java.util.Date.from(v.asInstant());
            default -> v.toString();
        };
    }
    /** Statement que produziu o cursor; fica nulo nos resultados de metadados. */
    void owner(Statement statement) { this.owner = statement; }

    public Statement getStatement() { return owner; }

    // Perguntas que DataGrip, DBeaver e Hibernate fazem ao cursor antes de ler valores.
    public int getType() { return ResultSet.TYPE_SCROLL_INSENSITIVE; }
    public int getConcurrency() { return ResultSet.CONCUR_READ_ONLY; }
    public int getHoldability() { return ResultSet.CLOSE_CURSORS_AT_COMMIT; }
    public int getFetchDirection() { return ResultSet.FETCH_FORWARD; }
    public void setFetchDirection(int direction) throws SQLException {
        if (direction != ResultSet.FETCH_FORWARD && direction != ResultSet.FETCH_REVERSE
            && direction != ResultSet.FETCH_UNKNOWN) {
            throw new SQLException("invalid fetch direction: " + direction);
        }
    }
    public int getFetchSize() { return fetchSize; }
    public void setFetchSize(int rows) throws SQLException {
        if (rows < 0) throw new SQLException("invalid fetch size: " + rows);
        this.fetchSize = rows;
    }
    public SQLWarning getWarnings() throws SQLException { ensureOpen(); return null; }
    public void clearWarnings() throws SQLException { ensureOpen(); }

    private void ensureOpen() throws SQLException {
        if (closed) throw new SQLException("ResultSet is closed");
    }

    // Números em outros tamanhos e em decimal exato.
    public short getShort(int i) throws SQLException { return getShort(colLabel(i)); }
    public short getShort(String label) throws SQLException { return (short) getLong(label); }
    public byte getByte(int i) throws SQLException { return getByte(colLabel(i)); }
    public byte getByte(String label) throws SQLException { return (byte) getLong(label); }
    public float getFloat(int i) throws SQLException { return getFloat(colLabel(i)); }
    public float getFloat(String label) throws SQLException { return (float) getDouble(label); }
    public BigDecimal getBigDecimal(int i) throws SQLException { return getBigDecimal(colLabel(i)); }
    public BigDecimal getBigDecimal(String label) throws SQLException {
        AxonValue v = col(label);
        return lastWasNull ? null : number(label, v);
    }
    public BigDecimal getBigDecimal(int i, int scale) throws SQLException { return getBigDecimal(colLabel(i), scale); }
    public BigDecimal getBigDecimal(String label, int scale) throws SQLException {
        BigDecimal value = getBigDecimal(label);
        return value == null ? null : value.setScale(scale, java.math.RoundingMode.HALF_UP);
    }

    public String getNString(int i) throws SQLException { return getString(i); }
    public String getNString(String label) throws SQLException { return getString(label); }
    public byte[] getBytes(int i) throws SQLException { return getBytes(colLabel(i)); }
    public byte[] getBytes(String label) throws SQLException {
        String text = getString(label);
        return text == null ? null : text.getBytes(java.nio.charset.StandardCharsets.UTF_8);
    }

    // Datas: um datetime do servidor ou um texto ISO-8601 com fuso.
    private Instant instant(String label) throws SQLException {
        AxonValue v = col(label);
        if (lastWasNull) return null;
        if (v.isDatetime()) return v.asInstant();
        if (v.isString()) {
            String text = v.asString().trim();
            try {
                return Instant.parse(text);
            } catch (java.time.format.DateTimeParseException e) {
                try {
                    return java.time.OffsetDateTime.parse(text).toInstant();
                } catch (java.time.format.DateTimeParseException ignored) {
                    throw new SQLException("column " + label + " is not a date", e);
                }
            }
        }
        throw new SQLException("column " + label + " is not a date");
    }
    public Timestamp getTimestamp(int i) throws SQLException { return getTimestamp(colLabel(i)); }
    public Timestamp getTimestamp(String label) throws SQLException {
        Instant at = instant(label);
        return at == null ? null : Timestamp.from(at);
    }
    public Timestamp getTimestamp(int i, Calendar zone) throws SQLException { return getTimestamp(i); }
    public Timestamp getTimestamp(String label, Calendar zone) throws SQLException { return getTimestamp(label); }
    public java.sql.Date getDate(int i) throws SQLException { return getDate(colLabel(i)); }
    public java.sql.Date getDate(String label) throws SQLException {
        Instant at = instant(label);
        return at == null ? null : new java.sql.Date(at.toEpochMilli());
    }
    public java.sql.Date getDate(int i, Calendar zone) throws SQLException { return getDate(i); }
    public java.sql.Date getDate(String label, Calendar zone) throws SQLException { return getDate(label); }
    public Time getTime(int i) throws SQLException { return getTime(colLabel(i)); }
    public Time getTime(String label) throws SQLException {
        Instant at = instant(label);
        return at == null ? null : new Time(at.toEpochMilli());
    }
    public Time getTime(int i, Calendar zone) throws SQLException { return getTime(i); }
    public Time getTime(String label, Calendar zone) throws SQLException { return getTime(label); }

    public <T> T getObject(int i, Class<T> type) throws SQLException { return getObject(colLabel(i), type); }
    @SuppressWarnings("unchecked")
    public <T> T getObject(String label, Class<T> type) throws SQLException {
        if (type == null) throw new SQLException("type is required");
        col(label);
        if (lastWasNull) return null;
        Object value;
        if (type == String.class) value = getString(label);
        else if (type == Long.class || type == long.class) value = getLong(label);
        else if (type == Integer.class || type == int.class) value = getInt(label);
        else if (type == Short.class || type == short.class) value = getShort(label);
        else if (type == Byte.class || type == byte.class) value = getByte(label);
        else if (type == Double.class || type == double.class) value = getDouble(label);
        else if (type == Float.class || type == float.class) value = getFloat(label);
        else if (type == Boolean.class || type == boolean.class) value = getBoolean(label);
        else if (type == BigDecimal.class) value = getBigDecimal(label);
        else if (type == Timestamp.class) value = getTimestamp(label);
        else if (type == java.sql.Date.class) value = getDate(label);
        else if (type == Time.class) value = getTime(label);
        else if (type == Instant.class) value = instant(label);
        else if (type == Object.class) value = getObject(label);
        else throw new SQLException("conversion to " + type.getName() + " is not supported");
        return (T) value;
    }

    public int findColumn(String label) throws SQLException {
        int idx = columns.indexOf(label);
        if (idx < 0) throw new SQLException("column not found: " + label);
        return idx + 1;
    }
    public int getRow() { return rowIndex + 1; }

    public boolean first() { rowIndex = 0; return rowIndex < rows.size(); }
    public boolean last() { rowIndex = rows.size() - 1; return rowIndex >= 0; }
    public boolean absolute(int row) { rowIndex = row - 1; return rowIndex >= 0 && rowIndex < rows.size(); }
    public boolean relative(int rows) { return absolute(rowIndex + 1 + rows); }
    public boolean previous() { rowIndex--; return rowIndex >= 0; }
    public void beforeFirst() { rowIndex = -1; }
    public void afterLast() { rowIndex = rows.size(); }
    public boolean isBeforeFirst() { return rowIndex < 0 && !rows.isEmpty(); }
    public boolean isAfterLast() { return rowIndex >= rows.size(); }
    public boolean isFirst() { return rowIndex == 0; }
    public boolean isLast() { return rowIndex == rows.size() - 1; }
}