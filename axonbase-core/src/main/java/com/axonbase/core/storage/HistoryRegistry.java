package com.axonbase.core.storage;

import com.axonbase.core.hlc.HlcTimestamp;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Quais bancos de dados gravam histórico de versões (Time Travel). Começa vazio: com nenhum banco de dados ligado, cada
 * escrita paga só a leitura de um mapa vazio.
 *
 * <p>Um banco de dados é identificado pelo prefixo {@code ns\0db\0} das chaves físicas. Só as chaves de registro
 * ({@code ns\0db\0tabela\0chave}, exatamente três separadores NUL) entram no histórico: as de índice têm mais
 * segmentos e as de controle não têm nenhum.</p>
 */
public final class HistoryRegistry {

    /** Quando o histórico do banco de dados começou e por quanto tempo é guardado. */
    public record Entry(HlcTimestamp since, long retentionMillis) {
    }

    private final ConcurrentHashMap<String, Entry> enabled = new ConcurrentHashMap<>();

    public boolean any() {
        return !enabled.isEmpty();
    }

    public void enable(String databasePrefix, HlcTimestamp since, long retentionMillis) {
        enabled.put(databasePrefix, new Entry(since, retentionMillis));
    }

    public void disable(String databasePrefix) {
        enabled.remove(databasePrefix);
    }

    public Entry entry(String databasePrefix) {
        return enabled.get(databasePrefix);
    }

    public Map<String, Entry> snapshot() {
        return Map.copyOf(enabled);
    }

    /** O prefixo {@code ns\0db\0} de uma chave física de registro, ou {@code null} se a chave não é de registro. */
    public static String databaseOf(byte[] raw) {
        int separators = 0;
        int second = -1;
        for (int i = 0; i < raw.length; i++) {
            if (raw[i] == 0) {
                separators++;
                if (separators == 2) {
                    second = i;
                }
            }
        }
        if (separators != 3 || raw.length == 0 || raw[0] == 0) {
            return null;
        }
        return new String(raw, 0, second + 1, StandardCharsets.UTF_8);
    }

    public static String databaseOf(String key) {
        return databaseOf(key.getBytes(StandardCharsets.UTF_8));
    }

    /** A chave é de registro e o banco de dados dela grava histórico. */
    public boolean records(byte[] raw) {
        if (enabled.isEmpty()) {
            return false;
        }
        String database = databaseOf(raw);
        return database != null && enabled.containsKey(database);
    }

    public boolean records(String key) {
        return !enabled.isEmpty() && records(key.getBytes(StandardCharsets.UTF_8));
    }
}
