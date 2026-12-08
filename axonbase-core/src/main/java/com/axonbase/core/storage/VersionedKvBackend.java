package com.axonbase.core.storage;

import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** KV con versións por chave e batch condicional para commits otimistas. */
public interface VersionedKvBackend extends KvBackend {

    long versionOf(String key);

    /** O conteúdo sobrevive a um reinício do processo, sem precisar ser reconstruído de fora. */
    default boolean durable() {
        return false;
    }

    /**
     * Grava um lote já confirmado pelo consenso, atômico, sem esperar disco: a durabilidade é a do log
     * replicado até o próximo {@link #syncDurable()}.
     */
    default void applyReplicated(java.util.Map<String, byte[]> puts, java.util.Set<String> deletes) {
        commit(java.util.Map.of(), puts, deletes);
    }

    /** Leva ao disco tudo que já foi gravado. */
    default void syncDurable() {
        flush();
    }

    /**
     * Maior versão já atribuída a uma chave. Serve de marca d'água para backup incremental:
     * chaves alteradas depois dela têm versão maior. Backends sem contador devolvem 0, e o
     * backup cai no completo.
     */
    default long currentVersion() {
        return 0L;
    }

    /**
     * Percorre as chaves apagadas depois da versão {@code since} (têm versão registrada maior e já
     * não existem nos dados). Backends que descartam a versão ao apagar não reportam nada, e o backup
     * incremental fica sem deleções.
     */
    default void scanDeletedSince(long since, java.util.function.Predicate<String> visitor) {
    }

    /** Visitante de entradas de {@link #snapshotScan}: devolve {@code false} para parar. */
    @FunctionalInterface
    interface EntryVisitor {
        boolean visit(String key, byte[] value, long version) throws java.io.IOException;
    }

    /** Visitante de chaves apagadas de {@link #snapshotScan}: devolve {@code false} para parar. */
    @FunctionalInterface
    interface KeyVisitor {
        boolean visit(String key) throws java.io.IOException;
    }

    /**
     * Varredura de ponto no tempo para backup. Lê a marca d'água ({@link #currentVersion()}) ANTES de fixar
     * a visão, e então percorre as entradas (chave, valor e versão) dessa visão única, de modo que um commit
     * atômico aparece inteiro ou não aparece. Com {@code since > 0} só entram entradas de versão maior que
     * {@code since}, e as chaves apagadas depois dele vão para {@code deleted} (pode ser {@code null}).
     *
     * <p>Esta implementação padrão NÃO é de ponto no tempo (lê chave a chave); backends reais a sobrescrevem.</p>
     *
     * @return a marca d'água lida antes da varredura
     */
    default long snapshotScan(long since, EntryVisitor entries, KeyVisitor deleted) throws java.io.IOException {
        long mark = currentVersion();
        java.io.IOException[] failure = new java.io.IOException[1];
        scanEntries("", (key, value) -> {
            try {
                long v = versionOf(key);
                return since > 0 && v <= since || entries.visit(key, value, v);
            } catch (java.io.IOException e) {
                failure[0] = e;
                return false;
            }
        });
        if (failure[0] != null) {
            throw failure[0];
        }
        if (since > 0 && deleted != null) {
            scanDeletedSince(since, key -> {
                try {
                    return deleted.visit(key);
                } catch (java.io.IOException e) {
                    failure[0] = e;
                    return false;
                }
            });
            if (failure[0] != null) {
                throw failure[0];
            }
        }
        return mark;
    }

    default Optional<VersionedValue> getVersioned(String key) {
        // a versão antes do valor: uma escrita no meio deixa a versão velha, e o commit conflita
        long version = versionOf(key);
        return get(key).map(value -> new VersionedValue(value, version));
    }

    /**
     * Como {@link #applyReplicated(Map, Set)}, com o carimbo que o líder pôs no lote. O histórico de versões (Time
     * Travel) usa esse carimbo, igual em todos os nós; sem histórico, ele não muda nada. O carimbo
     * {@link com.axonbase.core.hlc.HlcTimestamp#NONE} manda não registrar histórico (carga de um snapshot inteiro).
     */
    default void applyReplicated(java.util.Map<String, byte[]> puts, java.util.Set<String> deletes,
                                 com.axonbase.core.hlc.HlcTimestamp stamp) {
        applyReplicated(puts, deletes);
    }

    // ---- histórico de versões (Time Travel) ----

    /** O armazenamento sabe gravar e ler o histórico de versões. */
    default boolean supportsHistory() {
        return false;
    }

    /**
     * Liga ou desliga a gravação do histórico do banco de dados {@code databasePrefix} (o prefixo
     * {@code ns\0db\0} das chaves). {@code since} é o instante a partir do qual o histórico vale e
     * {@code retentionMillis}, quanto tempo ele é guardado.
     */
    default void history(String databasePrefix, boolean on, com.axonbase.core.hlc.HlcTimestamp since,
                         long retentionMillis) {
        throw new UnsupportedOperationException("este armazenamento não guarda histórico de versões");
    }

    /** Desde quando e por quanto tempo o banco de dados grava histórico; vazio se não grava. */
    default Optional<HistoryRegistry.Entry> historyEntry(String databasePrefix) {
        return Optional.empty();
    }

    /** O último carimbo já inteiramente gravado: nenhum lote em gravação tem carimbo menor que ele. */
    default com.axonbase.core.hlc.HlcTimestamp historyWatermark() {
        return com.axonbase.core.hlc.HlcTimestamp.NONE;
    }

    /** O valor da chave logo depois do último commit de carimbo {@code lastIncluded}; vazio se a chave não existia. */
    default Optional<byte[]> valueAt(String key, com.axonbase.core.hlc.HlcTimestamp lastIncluded) {
        throw new UnsupportedOperationException("este armazenamento não guarda histórico de versões");
    }

    /** Os registros de {@code prefix} como estavam logo depois de {@code lastIncluded}, em ordem de chave. */
    default void scanAt(String prefix, com.axonbase.core.hlc.HlcTimestamp lastIncluded,
                        java.util.function.BiPredicate<String, byte[]> visitor) {
        throw new UnsupportedOperationException("este armazenamento não guarda histórico de versões");
    }

    /** Apaga o histórico vencido (no máximo {@code limit} entradas) e devolve quantas apagou. */
    default int collectHistory(long nowMillis, int limit) {
        return 0;
    }

    /** O carimbo da entrada de histórico mais antiga, ou {@code null} sem histórico. */
    default com.axonbase.core.hlc.HlcTimestamp oldestHistory() {
        return null;
    }

    /** Apaga todo o histórico e sobe o piso: o estado foi trocado por inteiro (restauração lógica). */
    default void resetHistory() {
    }

    /** Quantas entradas de histórico existem (estimativa). */
    default long historyEntries() {
        return 0L;
    }

    /** Quantos bytes o histórico ocupa em disco (estimativa); 0 em memória. */
    default long historyBytes() {
        return 0L;
    }

    /**
     * Retorna o snapshot de uma chave no timestamp dado (time travel).
     * Implementações sem ledger histórico retornam Optional.empty().
     */
    default Optional<byte[]> snapshotAt(String key, long timestampEpochMillis) {
        return Optional.empty();
    }

    /**
     * Valida todas as versións antes de aplicar deletes e puts como unha unidade.
     * Sen rangos varridos, é o caso para chamadas independentes de commit.
     */
    default void commit(Map<String, Long> expectedVersions, Map<String, byte[]> puts,
                        Set<String> deletes) {
        commit(expectedVersions, puts, deletes, Set.of());
    }

    void commit(Map<String, Long> expectedVersions, Map<String, byte[]> puts, Set<String> deletes,
                Set<String> readPrefixes);

    record VersionedValue(byte[] value, long version) {
    }
}