package com.axonbase.core.storage;

import com.axonbase.core.hlc.HlcTimestamp;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.BiPredicate;
import java.util.function.Predicate;

/**
 * Visão somente de leitura do armazenamento como ele estava logo depois de um commit (Time Travel). Os registros
 * ({@code ns\0db\0tabela\0chave}) vêm do histórico; qualquer outra chave (índices, controle) passa direto, e por isso
 * quem usa esta visão não pode usar índices.
 */
public final class HistoricalKv implements KvBackend {

    private final VersionedKvBackend store;
    private final HlcTimestamp cut;

    public HistoricalKv(VersionedKvBackend store, HlcTimestamp lastIncluded) {
        this.store = store;
        this.cut = lastIncluded;
    }

    private static int separators(String text) {
        int count = 0;
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == '\u0000') {
                count++;
            }
        }
        return count;
    }

    /** Chave de registro: exatamente três NUL e o último segmento (a chave) não vazio. */
    private static boolean isRecordKey(String key) {
        return separators(key) == 3 && !key.endsWith("\u0000") && !key.startsWith("\u0000");
    }

    /** Prefixo de uma tabela: {@code ns\0db\0tabela\0}. */
    private static boolean isTablePrefix(String prefix) {
        return separators(prefix) == 3 && prefix.endsWith("\u0000") && !prefix.startsWith("\u0000");
    }

    @Override
    public Optional<byte[]> get(String key) {
        return isRecordKey(key) ? store.valueAt(key, cut) : store.get(key);
    }

    @Override
    public List<String> keysWithPrefix(String prefix) {
        if (!isTablePrefix(prefix)) {
            return store.keysWithPrefix(prefix);
        }
        List<String> keys = new ArrayList<>();
        store.scanAt(prefix, cut, (key, value) -> keys.add(key));
        return keys;
    }

    @Override
    public void scanPrefix(String prefix, Predicate<String> visitor) {
        if (!isTablePrefix(prefix)) {
            store.scanPrefix(prefix, visitor);
            return;
        }
        store.scanAt(prefix, cut, (key, value) -> visitor.test(key));
    }

    @Override
    public void scanEntries(String prefix, BiPredicate<String, byte[]> visitor) {
        if (isTablePrefix(prefix)) {
            store.scanAt(prefix, cut, visitor);
        } else {
            store.scanEntries(prefix, visitor);
        }
    }

    @Override
    public void put(String key, byte[] value) {
        throw new UnsupportedOperationException("a visão histórica é somente de leitura");
    }

    @Override
    public boolean putIfAbsent(String key, byte[] value) {
        throw new UnsupportedOperationException("a visão histórica é somente de leitura");
    }

    @Override
    public boolean delete(String key) {
        throw new UnsupportedOperationException("a visão histórica é somente de leitura");
    }
}
