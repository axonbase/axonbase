package com.axonbase.core.storage;

import com.axonbase.common.Messages;

import com.axonbase.core.hlc.HlcTimestamp;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Backend de memoria baseado nun {@link TreeMap}. As chaves ordean
 * lexicográficamente, o que permite varrido por prefixo. Para o MVP, todo
 * o estado vive no mapa en memoria.
 */
public final class MemoryBackend implements VersionedKvBackend {

    private final TreeMap<String, byte[]> data = new TreeMap<>();
    private final TreeMap<String, Long> versions = new TreeMap<>();
    private long clock;

    /** Imagem anterior de uma chave: o valor, ou a ausência dele. */
    private record Image(boolean present, byte[] value) {
    }

    private final HistoryRegistry registry = new HistoryRegistry();
    /** Histórico de versões: por chave, a imagem anterior a cada escrita, por carimbo. Vazio com o recurso desligado. */
    private final TreeMap<String, TreeMap<HlcTimestamp, Image>> undo = new TreeMap<>();
    private HlcTimestamp lastStamp = HlcTimestamp.NONE;

    /** Um carimbo novo, sempre maior que o anterior. */
    private HlcTimestamp nextStamp() {
        long physical = Math.max(System.currentTimeMillis(), lastStamp.physical());
        int logical = physical == lastStamp.physical() ? lastStamp.logical() + 1 : 0;
        lastStamp = new HlcTimestamp(physical, logical);
        return lastStamp;
    }

    private void remember(String key, HlcTimestamp stamp) {
        if (stamp.isNone() || !registry.records(key)) {
            return;
        }
        byte[] old = data.get(key);
        undo.computeIfAbsent(key, k -> new TreeMap<>()).put(stamp, new Image(old != null, old == null ? null : old.clone()));
    }

    private void rememberRange(RangeDelete.Range range, HlcTimestamp stamp) {
        if (!registry.any()) {
            return;
        }
        for (String key : new ArrayList<>(data.subMap(range.from(), true, range.to(), false).keySet())) {
            remember(key, stamp);
        }
    }

    @Override
    public synchronized Optional<byte[]> get(String key) {
        byte[] v = data.get(key);
        return v == null ? Optional.empty() : Optional.of(v.clone());
    }

    @Override
    public synchronized void put(String key, byte[] value) {
        HlcTimestamp stamp = registry.any() ? nextStamp() : null;
        if (RangeDelete.isMarker(key)) {
            RangeDelete.Range range = RangeDelete.parse(key, value);
            if (stamp != null) {
                rememberRange(range, stamp);
            }
            deleteRange(range);
        } else if (stamp != null) {
            remember(key, stamp);
        }
        data.put(key, value.clone());
        versions.put(key, ++clock);
    }

    @Override
    public synchronized boolean putIfAbsent(String key, byte[] value) {
        if (data.containsKey(key)) {
            return false;
        }
        put(key, value);
        return true;
    }

    /** Como no RocksDB, some o dado e a versão de cada chave da faixa. */
    private void deleteRange(RangeDelete.Range range) {
        data.subMap(range.from(), true, range.to(), false).clear();
        versions.subMap(range.from(), true, range.to(), false).clear();
    }

    @Override
    public synchronized boolean delete(String key) {
        if (!data.containsKey(key)) {
            return false;
        }
        if (registry.any()) {
            remember(key, nextStamp());
        }
        data.remove(key);
        versions.put(key, ++clock);
        return true;
    }

    @Override
    public synchronized List<String> keysWithPrefix(String prefix) {
        List<String> keys = new ArrayList<>();
        for (String k : data.tailMap(prefix).keySet()) {
            if (k.startsWith(prefix)) {
                keys.add(k);
            } else {
                break;
            }
        }
        return keys;
    }

    @Override
    public long snapshotScan(long since, EntryVisitor entries, KeyVisitor deleted) throws java.io.IOException {
        long mark;
        List<Object[]> puts = new ArrayList<>();
        List<String> gone = new ArrayList<>();
        synchronized (this) {
            mark = clock;
            for (var e : data.entrySet()) {
                long v = versions.getOrDefault(e.getKey(), 0L);
                if (since <= 0 || v > since) {
                    puts.add(new Object[] {e.getKey(), e.getValue().clone(), v});
                }
            }
            if (since > 0 && deleted != null) {
                versions.forEach((k, v) -> {
                    if (v > since && !data.containsKey(k)) {
                        gone.add(k);
                    }
                });
            }
        }
        for (Object[] p : puts) {
            if (!entries.visit((String) p[0], (byte[]) p[1], (Long) p[2])) {
                return mark;
            }
        }
        for (String k : gone) {
            if (!deleted.visit(k)) {
                break;
            }
        }
        return mark;
    }

    @Override
    public void scanDeletedSince(long since, java.util.function.Predicate<String> visitor) {
        List<String> deleted = new ArrayList<>();
        synchronized (this) {
            versions.forEach((k, v) -> {
                if (v > since && !data.containsKey(k)) {
                    deleted.add(k);
                }
            });
        }
        for (String k : deleted) {
            if (!visitor.test(k)) {
                return;
            }
        }
    }

    @Override
    public synchronized long currentVersion() {
        return clock;
    }

    @Override
    public synchronized long versionOf(String key) {
        return versions.getOrDefault(key, 0L);
    }

@Override
    public synchronized void commit(java.util.Map<String, Long> expectedVersions,
                                    java.util.Map<String, byte[]> puts, java.util.Set<String> deletes) {
        commit(expectedVersions, puts, deletes, java.util.Set.of());
    }

    @Override
    public synchronized void commit(java.util.Map<String, Long> expectedVersions,
                                    java.util.Map<String, byte[]> puts, java.util.Set<String> deletes,
                                    java.util.Set<String> readPrefixes) {
        commit(expectedVersions, puts, deletes, readPrefixes, null);
    }

    @Override
    public synchronized void applyReplicated(java.util.Map<String, byte[]> puts, java.util.Set<String> deletes,
                                             HlcTimestamp stamp) {
        commit(java.util.Map.of(), puts, deletes, java.util.Set.of(), stamp);
    }

    /** O carimbo do líder passa a ser o último, para os carimbos locais seguintes continuarem acima dele. */
    private HlcTimestamp stampFrom(HlcTimestamp given) {
        lastStamp = HlcTimestamp.max(lastStamp, given);
        return given;
    }

    private void commit(java.util.Map<String, Long> expectedVersions,
                        java.util.Map<String, byte[]> puts, java.util.Set<String> deletes,
                        java.util.Set<String> readPrefixes, HlcTimestamp historyStamp) {
        for (var expected : expectedVersions.entrySet()) {
            if (versionOf(expected.getKey()) != expected.getValue()) {
                throw new VersionConflictException(Messages.get("storage_version_conflict", expected.getKey().replace('\u0000', '/')), expected.getKey());
            }
        }
        for (String prefix : readPrefixes) {
            for (String key : keysWithPrefix(prefix)) {
                if (expectedVersions.containsKey(key) || puts.containsKey(key) || deletes.contains(key)
                    || RangeDelete.in(puts).stream().anyMatch(r -> r.contains(key))) {
                    continue;
                }
                throw new VersionConflictException(Messages.get("storage_phantom_read", prefix, key), key);
            }
        }
        HlcTimestamp at = registry.any() ? (historyStamp != null ? stampFrom(historyStamp) : nextStamp()) : null;
        for (RangeDelete.Range range : RangeDelete.in(puts)) {
            if (at != null) {
                rememberRange(range, at);
            }
            deleteRange(range);
        }
        for (String key : deletes) {
            if (at != null) {
                remember(key, at);
            }
            if (data.remove(key) != null) {
                versions.put(key, ++clock);
            }
        }
        for (var put : puts.entrySet()) {
            if (at != null && !RangeDelete.isMarker(put.getKey())) {
                remember(put.getKey(), at);
            }
            data.put(put.getKey(), put.getValue().clone());
            versions.put(put.getKey(), ++clock);
        }
    }

    // ---- histórico de versões (Time Travel) ----

    @Override
    public boolean supportsHistory() {
        return true;
    }

    @Override
    public synchronized void history(String databasePrefix, boolean on, HlcTimestamp since, long retentionMillis) {
        if (on) {
            registry.enable(databasePrefix, since, retentionMillis);
        } else {
            registry.disable(databasePrefix);
        }
    }

    @Override
    public Optional<HistoryRegistry.Entry> historyEntry(String databasePrefix) {
        return Optional.ofNullable(registry.entry(databasePrefix));
    }

    @Override
    public synchronized HlcTimestamp historyWatermark() {
        // um carimbo novo: tudo que for gravado depois fica estritamente acima dele
        return nextStamp();
    }

    @Override
    public synchronized Optional<byte[]> valueAt(String key, HlcTimestamp lastIncluded) {
        var changes = undo.get(key);
        if (changes != null) {
            var after = changes.higherEntry(lastIncluded);
            if (after != null) {
                Image image = after.getValue();
                return image.present() ? Optional.of(image.value().clone()) : Optional.empty();
            }
        }
        return get(key);
    }

    @Override
    public void scanAt(String prefix, HlcTimestamp lastIncluded, java.util.function.BiPredicate<String, byte[]> visitor) {
        List<String> keys = new ArrayList<>();
        List<byte[]> values = new ArrayList<>();
        synchronized (this) {
            TreeSet<String> union = new TreeSet<>(keysWithPrefix(prefix));
            for (String key : undo.tailMap(prefix).keySet()) {
                if (!key.startsWith(prefix)) {
                    break;
                }
                union.add(key);
            }
            for (String key : union) {
                Optional<byte[]> value = valueAt(key, lastIncluded);
                if (value.isPresent()) {
                    keys.add(key);
                    values.add(value.get());
                }
            }
        }
        for (int i = 0; i < keys.size(); i++) {
            if (!visitor.test(keys.get(i), values.get(i))) {
                return;
            }
        }
    }

    @Override
    public synchronized int collectHistory(long nowMillis, int limit) {
        int removed = 0;
        for (var perKey : undo.entrySet()) {
            String database = HistoryRegistry.databaseOf(perKey.getKey());
            var entry = database == null ? null : registry.entry(database);
            long cutoff = entry == null ? Long.MAX_VALUE : nowMillis - entry.retentionMillis();
            var it = perKey.getValue().entrySet().iterator();
            while (it.hasNext() && removed < limit) {
                if (it.next().getKey().physical() < cutoff) {
                    it.remove();
                    removed++;
                }
            }
        }
        undo.values().removeIf(TreeMap::isEmpty);
        return removed;
    }

    @Override
    public synchronized long historyEntries() {
        return undo.values().stream().mapToLong(TreeMap::size).sum();
    }

    @Override
    public synchronized HlcTimestamp oldestHistory() {
        HlcTimestamp oldest = null;
        for (var perKey : undo.values()) {
            HlcTimestamp first = perKey.firstKey();
            if (oldest == null || first.compareTo(oldest) < 0) {
                oldest = first;
            }
        }
        return oldest;
    }
}
