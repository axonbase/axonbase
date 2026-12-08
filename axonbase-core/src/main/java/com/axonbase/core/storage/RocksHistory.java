package com.axonbase.core.storage;

import com.axonbase.core.hlc.HlcTimestamp;
import org.rocksdb.ColumnFamilyHandle;
import org.rocksdb.ReadOptions;
import org.rocksdb.RocksDB;
import org.rocksdb.RocksDBException;
import org.rocksdb.RocksIterator;
import org.rocksdb.Slice;
import org.rocksdb.Snapshot;
import org.rocksdb.WriteBatch;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Optional;
import java.util.function.BiPredicate;

/**
 * Histórico de versões (Time Travel) do {@link RocksDbBackend}, como um log de desfazer: cada escrita grava a imagem
 * ANTERIOR da chave, com o carimbo do commit, no mesmo lote atômico da própria escrita.
 *
 * <p>O estado de uma chave no instante T é a imagem anterior da primeira entrada com carimbo maior que T; sem uma
 * entrada depois de T, vale o valor atual. Assim nada precisa ser guardado quando o recurso é ligado (só vale dali em
 * diante), e uma chave apagada ou criada depois de T sai naturalmente (imagem "ausente").</p>
 *
 * <p>Duas famílias de colunas: {@code history} (chave física + {@code \0} + carimbo de 12 bytes; valor = marca + bytes)
 * e {@code history_time} (carimbo + chave física; sem valor), que só serve à coleta por retenção.</p>
 */
final class RocksHistory {

    static final String HISTORY_CF = "history";
    static final String TIME_CF = "history_time";
    private static final byte PRESENT = 1;
    private static final byte ABSENT = 0;
    /** Separador NUL e carimbo (8 de milissegundos e 4 do contador lógico) depois da chave física. */
    private static final int SUFFIX = 13;
    private static final byte[] NO_VALUE = new byte[0];
    private static final byte[] FLOOR_KEY = "!history-floor".getBytes(StandardCharsets.UTF_8);

    private final HistoryRegistry registry = new HistoryRegistry();
    private volatile RocksDB db;
    private volatile ColumnFamilyHandle data;
    private volatile ColumnFamilyHandle history;
    private volatile ColumnFamilyHandle time;

    HistoryRegistry registry() {
        return registry;
    }

    /** Liga o histórico às famílias de colunas abertas (na abertura e depois de uma troca por restauração). */
    void bind(RocksDB database, ColumnFamilyHandle dataHandle, ColumnFamilyHandle historyHandle,
              ColumnFamilyHandle timeHandle) {
        this.db = database;
        this.data = dataHandle;
        this.history = historyHandle;
        this.time = timeHandle;
        try {
            byte[] stored = database.get(FLOOR_KEY);
            if (stored != null && stored.length >= 12) {
                registry.raiseFloor(new HlcTimestamp(ByteBuffer.wrap(stored, 0, 8).getLong(),
                    ByteBuffer.wrap(stored, 8, 4).getInt()));
            }
        } catch (RocksDBException e) {
            throw new RuntimeException(e);
        }
    }

    /** O piso do nó vai para o disco: depois de um reinício ele continua valendo. */
    void raiseFloor(HlcTimestamp stamp) {
        if (!registry.raiseFloor(stamp)) {
            return;
        }
        try {
            db.put(FLOOR_KEY, ByteBuffer.allocate(12).putLong(stamp.physical()).putInt(stamp.logical()).array());
        } catch (RocksDBException e) {
            throw new RuntimeException(e);
        }
    }

    /**
     * Apaga todo o histórico e sobe o piso: o estado foi trocado por inteiro (restauração lógica) e as imagens
     * antigas não correspondem mais a ele.
     */
    void reset(HlcTimestamp floorAfter) throws RocksDBException {
        byte[] from = new byte[] {0};
        byte[] to = new byte[64];
        Arrays.fill(to, (byte) 0xFF);
        db.deleteRange(history, from, to);
        db.deleteRange(time, from, to);
        raiseFloor(floorAfter);
    }

    // ---- gravação ----

    /** Acrescenta ao lote a imagem anterior de {@code raw}, se o banco de dados dela grava histórico. */
    void undo(WriteBatch batch, byte[] raw, HlcTimestamp stamp) throws RocksDBException {
        if (stamp.isNone() || !registry.records(raw)) {
            return;
        }
        add(batch, raw, db.get(data, raw), stamp);
    }

    /** A imagem anterior de cada chave de registro dentro da faixa que o lote vai apagar. */
    void undoRange(WriteBatch batch, RangeDelete.Range range, HlcTimestamp stamp) throws RocksDBException {
        if (stamp.isNone() || !registry.any()) {
            return;
        }
        byte[] from = range.from().getBytes(StandardCharsets.UTF_8);
        byte[] to = range.to().getBytes(StandardCharsets.UTF_8);
        try (Slice upper = new Slice(to); ReadOptions options = new ReadOptions().setIterateUpperBound(upper)
            .setFillCache(false); RocksIterator it = db.newIterator(data, options)) {
            for (it.seek(from); it.isValid(); it.next()) {
                byte[] key = it.key();
                if (registry.records(key)) {
                    add(batch, key, it.value(), stamp);
                }
            }
        }
    }

    private void add(WriteBatch batch, byte[] raw, byte[] previous, HlcTimestamp stamp) throws RocksDBException {
        byte[] key = historyKey(raw, stamp);
        byte[] value;
        if (previous == null) {
            value = new byte[] {ABSENT};
        } else {
            value = new byte[previous.length + 1];
            value[0] = PRESENT;
            System.arraycopy(previous, 0, value, 1, previous.length);
        }
        batch.put(history, key, value);
        batch.put(time, timeKey(raw, stamp), NO_VALUE);
    }

    // ---- leitura ----

    /**
     * O valor de {@code raw} logo depois do último commit de carimbo {@code lastIncluded}; vazio se a chave não existia.
     * Lê as duas famílias de colunas numa só visão do RocksDB, para que uma escrita concorrente não apareça pela metade.
     */
    Optional<byte[]> valueAt(byte[] raw, HlcTimestamp lastIncluded) {
        RocksDB database = db;
        Snapshot snapshot = database.getSnapshot();
        try (ReadOptions options = new ReadOptions().setSnapshot(snapshot);
             RocksIterator it = database.newIterator(history, options)) {
            it.seek(historyKey(raw, after(lastIncluded)));
            if (it.isValid() && isEntryOf(it.key(), raw)) {
                return image(it.value());
            }
            byte[] current = database.get(data, options, raw);
            return current == null ? Optional.empty() : Optional.of(current);
        } catch (RocksDBException e) {
            throw new RuntimeException(e);
        } finally {
            database.releaseSnapshot(snapshot);
        }
    }

    /**
     * Percorre os registros de {@code prefix} como estavam logo depois de {@code lastIncluded}, em ordem de chave,
     * até o visitante devolver {@code false}. Une, por chave, a varredura dos dados atuais com a do histórico.
     */
    void scanAt(String prefix, HlcTimestamp lastIncluded, BiPredicate<String, byte[]> visitor) {
        RocksDB database = db;
        byte[] from = prefix.getBytes(StandardCharsets.UTF_8);
        byte[] bound = upperBound(from);
        Snapshot snapshot = database.getSnapshot();
        try (Slice upper = bound == null ? null : new Slice(bound);
             ReadOptions options = bounded(new ReadOptions().setSnapshot(snapshot).setFillCache(false), upper);
             RocksIterator current = database.newIterator(data, options);
             RocksIterator past = database.newIterator(history, options)) {
            current.seek(from);
            past.seek(from);
            Pending change = nextChange(past, lastIncluded);
            while (current.isValid() || change != null) {
                int order;
                if (change == null) {
                    order = -1;
                } else if (!current.isValid()) {
                    order = 1;
                } else {
                    order = Arrays.compareUnsigned(current.key(), change.base());
                }
                if (order < 0) {
                    if (!visitor.test(text(current.key()), current.value())) {
                        return;
                    }
                    current.next();
                } else {
                    if (change.present() && !visitor.test(text(change.base()), change.value())) {
                        return;
                    }
                    if (order == 0) {
                        current.next();
                    }
                    change = nextChange(past, lastIncluded);
                }
            }
        } finally {
            database.releaseSnapshot(snapshot);
        }
    }

    /** A próxima chave do histórico com uma entrada depois de {@code lastIncluded}, e a imagem dessa entrada. */
    private static Pending nextChange(RocksIterator past, HlcTimestamp lastIncluded) {
        while (past.isValid()) {
            byte[] key = past.key();
            if (key.length < SUFFIX) {
                past.next();
                continue;
            }
            byte[] base = Arrays.copyOf(key, key.length - SUFFIX);
            HlcTimestamp stamp = stampOf(key);
            if (stamp.compareTo(lastIncluded) > 0) {
                byte[] value = past.value();
                // as demais entradas desta chave não interessam: vai para a primeira chave seguinte
                byte[] next = Arrays.copyOf(base, base.length + 1);
                next[base.length] = 1;
                past.seek(next);
                boolean present = value.length > 0 && value[0] == PRESENT;
                return new Pending(base, present, present ? Arrays.copyOfRange(value, 1, value.length) : NO_VALUE);
            }
            past.seek(historyKey(base, after(lastIncluded)));
        }
        return null;
    }

    private record Pending(byte[] base, boolean present, byte[] value) {
    }

    // ---- coleta ----

    /**
     * Apaga as entradas mais velhas que o limite de cada banco de dados, no máximo {@code limit} por chamada.
     * As entradas estão em ordem de carimbo; a varredura para no primeiro carimbo que nenhum banco de dados aceita
     * apagar ({@code scanUntilMillis}).
     *
     * @param cutoffMillis por banco de dados ({@code ns\0db\0}), o instante antes do qual as entradas vencem;
     *                     {@code null} para um banco de dados sem histórico ligado, cujas entradas todas vencem
     * @return quantas entradas foram apagadas
     */
    int collect(java.util.function.Function<String, Long> cutoffMillis, long scanUntilMillis, int limit)
            throws RocksDBException {
        RocksDB database = db;
        int removed = 0;
        try (ReadOptions options = new ReadOptions().setFillCache(false);
             RocksIterator it = database.newIterator(time, options);
             WriteBatch batch = new WriteBatch();
             org.rocksdb.WriteOptions writeOptions = new org.rocksdb.WriteOptions()) {
            for (it.seekToFirst(); it.isValid() && removed < limit; it.next()) {
                byte[] key = it.key();
                if (key.length < SUFFIX) {
                    continue;
                }
                HlcTimestamp stamp = new HlcTimestamp(ByteBuffer.wrap(key, 0, 8).getLong(),
                    ByteBuffer.wrap(key, 8, 4).getInt());
                if (stamp.physical() >= scanUntilMillis) {
                    break;
                }
                byte[] raw = Arrays.copyOfRange(key, 12, key.length);
                String databasePrefix = HistoryRegistry.databaseOf(raw);
                Long cutoff = databasePrefix == null ? null : cutoffMillis.apply(databasePrefix);
                if (cutoff != null && stamp.physical() >= cutoff) {
                    continue;
                }
                batch.delete(history, historyKey(raw, stamp));
                batch.delete(time, key);
                removed++;
            }
            if (removed > 0) {
                database.write(writeOptions, batch);
            }
        }
        return removed;
    }

    /** O carimbo mais antigo ainda guardado, ou {@code null} sem entradas. */
    HlcTimestamp oldest() {
        RocksDB database = db;
        try (RocksIterator it = database.newIterator(time)) {
            it.seekToFirst();
            if (!it.isValid() || it.key().length < SUFFIX) {
                return null;
            }
            byte[] key = it.key();
            return new HlcTimestamp(ByteBuffer.wrap(key, 0, 8).getLong(), ByteBuffer.wrap(key, 8, 4).getInt());
        }
    }

    // ---- codificação ----

    static byte[] historyKey(byte[] raw, HlcTimestamp stamp) {
        return ByteBuffer.allocate(raw.length + SUFFIX).put(raw).put((byte) 0).putLong(stamp.physical())
            .putInt(stamp.logical()).array();
    }

    static byte[] timeKey(byte[] raw, HlcTimestamp stamp) {
        return ByteBuffer.allocate(12 + raw.length).putLong(stamp.physical()).putInt(stamp.logical()).put(raw).array();
    }

    private static HlcTimestamp stampOf(byte[] historyKey) {
        ByteBuffer in = ByteBuffer.wrap(historyKey, historyKey.length - 12, 12);
        return new HlcTimestamp(in.getLong(), in.getInt());
    }

    /** O primeiro carimbo depois de {@code stamp}. */
    static HlcTimestamp after(HlcTimestamp stamp) {
        return stamp.logical() < Integer.MAX_VALUE
            ? new HlcTimestamp(stamp.physical(), stamp.logical() + 1)
            : new HlcTimestamp(stamp.physical() + 1, 0);
    }

    private static boolean isEntryOf(byte[] historyKey, byte[] raw) {
        if (historyKey.length != raw.length + SUFFIX || historyKey[raw.length] != 0) {
            return false;
        }
        return Arrays.equals(historyKey, 0, raw.length, raw, 0, raw.length);
    }

    private static Optional<byte[]> image(byte[] value) {
        if (value.length == 0 || value[0] != PRESENT) {
            return Optional.empty();
        }
        return Optional.of(Arrays.copyOfRange(value, 1, value.length));
    }

    private static String text(byte[] key) {
        return new String(key, StandardCharsets.UTF_8);
    }

    private static ReadOptions bounded(ReadOptions options, Slice upper) {
        return upper == null ? options : options.setIterateUpperBound(upper);
    }

    /** O menor valor maior que toda chave que começa com {@code prefix}; {@code null} se não existe. */
    private static byte[] upperBound(byte[] prefix) {
        for (int i = prefix.length - 1; i >= 0; i--) {
            if ((prefix[i] & 0xFF) != 0xFF) {
                byte[] bound = Arrays.copyOf(prefix, i + 1);
                bound[i]++;
                return bound;
            }
        }
        return null;
    }
}
