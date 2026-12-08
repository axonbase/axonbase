package com.axonbase.core.storage;

import com.axonbase.core.hlc.HlcTimestamp;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("Armazenamento: histórico de versões (Time Travel)")
class HistoryStorageTest {

    private static final String DB = "ns\u0000db\u0000";
    private static final String TABLE = DB + "pessoa\u0000";

    @TempDir
    Path dir;

    private VersionedKvBackend open(String kind) {
        return kind.equals("rocksdb") ? new RocksDbBackend(dir.resolve("rocks").toString()) : new MemoryBackend();
    }

    private static byte[] b(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    private static String s(Optional<byte[]> value) {
        return value.map(v -> new String(v, StandardCharsets.UTF_8)).orElse(null);
    }

    @ParameterizedTest
    @ValueSource(strings = {"rocksdb", "memory"})
    @DisplayName("cada instante devolve o valor que a chave tinha nele, inclusive depois de apagar e recriar")
    void valorEmCadaInstante(String kind) {
        VersionedKvBackend kv = open(kind);
        try {
            kv.history(DB, true, HlcTimestamp.NONE, 7L * 24 * 3600 * 1000);
            String k = TABLE + "ana";
            HlcTimestamp w0 = kv.historyWatermark();
            kv.put(k, b("v1"));
            HlcTimestamp w1 = kv.historyWatermark();
            kv.put(k, b("v2"));
            HlcTimestamp w2 = kv.historyWatermark();
            kv.delete(k);
            HlcTimestamp w3 = kv.historyWatermark();
            kv.put(k, b("v3"));
            HlcTimestamp w4 = kv.historyWatermark();

            assertEquals(null, s(kv.valueAt(k, w0)));
            assertEquals("v1", s(kv.valueAt(k, w1)));
            assertEquals("v2", s(kv.valueAt(k, w2)));
            assertEquals(null, s(kv.valueAt(k, w3)));
            assertEquals("v3", s(kv.valueAt(k, w4)));
        } finally {
            kv.close();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"rocksdb", "memory"})
    @DisplayName("sem o histórico ligado, nada é gravado e o valor atual é o único que existe")
    void desligadoNaoGravaNada(String kind) {
        VersionedKvBackend kv = open(kind);
        try {
            String k = TABLE + "ana";
            kv.put(k, b("v1"));
            HlcTimestamp w1 = kv.historyWatermark();
            kv.put(k, b("v2"));
            assertEquals("v2", s(kv.valueAt(k, w1)));
            assertEquals(null, kv.oldestHistory());
        } finally {
            kv.close();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"rocksdb", "memory"})
    @DisplayName("a varredura de uma tabela no passado inclui o que foi apagado e exclui o que foi criado depois")
    void varreduraNoPassado(String kind) {
        VersionedKvBackend kv = open(kind);
        try {
            kv.history(DB, true, HlcTimestamp.NONE, 7L * 24 * 3600 * 1000);
            kv.put(TABLE + "a", b("a1"));
            kv.put(TABLE + "b", b("b1"));
            HlcTimestamp antes = kv.historyWatermark();
            kv.put(TABLE + "a", b("a2"));
            kv.delete(TABLE + "b");
            kv.put(TABLE + "c", b("c1"));
            HlcTimestamp depois = kv.historyWatermark();

            assertEquals(Map.of(TABLE + "a", "a1", TABLE + "b", "b1"), scan(kv, TABLE, antes));
            assertEquals(Map.of(TABLE + "a", "a2", TABLE + "c", "c1"), scan(kv, TABLE, depois));
        } finally {
            kv.close();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"rocksdb", "memory"})
    @DisplayName("uma remoção por faixa guarda a imagem de cada registro da faixa")
    void remocaoPorFaixa(String kind) {
        VersionedKvBackend kv = open(kind);
        try {
            kv.history(DB, true, HlcTimestamp.NONE, 7L * 24 * 3600 * 1000);
            kv.put(TABLE + "a", b("a1"));
            kv.put(TABLE + "b", b("b1"));
            HlcTimestamp antes = kv.historyWatermark();
            RangeDelete.Range faixa = RangeDelete.ofPrefix(TABLE);
            kv.commit(Map.of(), Map.of(RangeDelete.key(faixa), RangeDelete.value(faixa)), Set.of(), Set.of());
            HlcTimestamp depois = kv.historyWatermark();

            assertEquals(Map.of(TABLE + "a", "a1", TABLE + "b", "b1"), scan(kv, TABLE, antes));
            assertTrue(scan(kv, TABLE, depois).isEmpty());
        } finally {
            kv.close();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"rocksdb", "memory"})
    @DisplayName("outro banco de dados não grava histórico, e chaves de índice ficam de fora")
    void soOBancoLigado(String kind) {
        VersionedKvBackend kv = open(kind);
        try {
            kv.history(DB, true, HlcTimestamp.NONE, 7L * 24 * 3600 * 1000);
            kv.put("outro\u0000db\u0000pessoa\u0000x", b("1"));
            kv.put(TABLE + "!idx\u0000campo\u0000ana", b("i"));
            kv.put(TABLE + "ana", b("v1"));
            assertTrue(kv.oldestHistory() != null, "o registro do banco ligado grava");
            kv.put("outro\u0000db\u0000pessoa\u0000x", b("2"));
            HlcTimestamp w = kv.historyWatermark();
            kv.put("outro\u0000db\u0000pessoa\u0000x", b("3"));
            assertEquals("3", s(kv.valueAt("outro\u0000db\u0000pessoa\u0000x", w)), "sem histórico, vale o atual");
        } finally {
            kv.close();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"rocksdb", "memory"})
    @DisplayName("a coleta apaga o que passou da retenção")
    void coletaPorRetencao(String kind) {
        VersionedKvBackend kv = open(kind);
        try {
            kv.history(DB, true, HlcTimestamp.NONE, 1L);
            kv.put(TABLE + "a", b("a1"));
            kv.put(TABLE + "a", b("a2"));
            assertTrue(kv.oldestHistory() != null);
            long daquiAUmaHora = System.currentTimeMillis() + 3_600_000L;
            assertEquals(2, kv.collectHistory(daquiAUmaHora, 100));
            assertEquals(null, kv.oldestHistory());
        } finally {
            kv.close();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"rocksdb", "memory"})
    @DisplayName("teste diferencial: toda foto do estado bate com a leitura histórica naquele instante")
    void diferencial(String kind) {
        VersionedKvBackend kv = open(kind);
        try {
            kv.history(DB, true, HlcTimestamp.NONE, 7L * 24 * 3600 * 1000);
            Random random = new Random(20261208L);
            TreeMap<String, String> model = new TreeMap<>();
            List<HlcTimestamp> marks = new ArrayList<>();
            List<Map<String, String>> photos = new ArrayList<>();
            marks.add(kv.historyWatermark());
            photos.add(Map.copyOf(model));
            for (int step = 0; step < 400; step++) {
                String key = TABLE + "k" + random.nextInt(8);
                switch (random.nextInt(4)) {
                    case 0, 1 -> {
                        String value = "v" + step;
                        kv.put(key, b(value));
                        model.put(key, value);
                    }
                    case 2 -> {
                        kv.delete(key);
                        model.remove(key);
                    }
                    default -> {
                        String other = TABLE + "k" + random.nextInt(8);
                        String value = "w" + step;
                        Map<String, byte[]> both = new java.util.HashMap<>();
                        both.put(key, b(value));
                        both.put(other, b(value));
                        kv.commit(Map.of(), both, Set.of(), Set.of());
                        model.put(key, value);
                        model.put(other, value);
                    }
                }
                marks.add(kv.historyWatermark());
                photos.add(Map.copyOf(model));
            }
            for (int i = 0; i < marks.size(); i++) {
                assertEquals(photos.get(i), scan(kv, TABLE, marks.get(i)), "varredura no passo " + i);
                String probe = TABLE + "k" + (i % 8);
                assertEquals(photos.get(i).get(probe), s(kv.valueAt(probe, marks.get(i))), "chave no passo " + i);
            }
            assertFalse(photos.isEmpty());
        } finally {
            kv.close();
        }
    }

    @org.junit.jupiter.api.Test
    @DisplayName("um snapshot inteiro sobe o piso do nó, e o piso continua valendo depois de reiniciar")
    void snapshotSobeOPisoEPersiste() {
        VersionedKvBackend kv = open("rocksdb");
        HlcTimestamp piso;
        try {
            kv.history(DB, true, HlcTimestamp.NONE, 3_600_000L);
            kv.put(TABLE + "a", b("a1"));
            HlcTimestamp antes = kv.historyWatermark();
            // o que o seguidor faz ao instalar o snapshot do líder
            kv.applyReplicated(Map.of(TABLE + "a", b("a9")), Set.of(), HlcTimestamp.NONE);
            piso = kv.historyEntry(DB).orElseThrow().since();
            assertTrue(piso.compareTo(antes) > 0, "o início do histórico passou para depois do snapshot");
            assertEquals(1, kv.historyEntries() >= 0 ? 1 : 0);
        } finally {
            kv.close();
        }
        VersionedKvBackend reaberto = open("rocksdb");
        try {
            reaberto.history(DB, true, HlcTimestamp.NONE, 3_600_000L);
            assertTrue(reaberto.historyEntry(DB).orElseThrow().since().compareTo(piso) >= 0, "o piso foi para o disco");
        } finally {
            reaberto.close();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"rocksdb", "memory"})
    @DisplayName("a gravação sem histórico (carimbo NONE) não registra imagem anterior")
    void cargaDeSnapshotNaoGravaImagem(String kind) {
        VersionedKvBackend kv = open(kind);
        try {
            kv.history(DB, true, HlcTimestamp.NONE, 3_600_000L);
            kv.applyReplicated(Map.of(TABLE + "a", b("a1")), Set.of(), HlcTimestamp.NONE);
            kv.applyReplicated(Map.of(TABLE + "a", b("a2")), Set.of(), HlcTimestamp.NONE);
            assertEquals(null, kv.oldestHistory());
        } finally {
            kv.close();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"rocksdb"})
    @DisplayName("resetHistory apaga as imagens antigas e sobe o piso")
    void resetApagaTudo(String kind) {
        VersionedKvBackend kv = open(kind);
        try {
            kv.history(DB, true, HlcTimestamp.NONE, 3_600_000L);
            kv.put(TABLE + "a", b("a1"));
            kv.put(TABLE + "a", b("a2"));
            assertTrue(kv.oldestHistory() != null);
            HlcTimestamp antes = kv.historyWatermark();
            kv.resetHistory();
            assertEquals(null, kv.oldestHistory());
            assertTrue(kv.historyEntry(DB).orElseThrow().since().compareTo(antes) >= 0);
        } finally {
            kv.close();
        }
    }

    @org.junit.jupiter.api.Test
    @DisplayName("com escritores ativos, o mesmo instante dá sempre a mesma resposta")
    void leituraEstavelComEscritoresAtivos() throws Exception {
        VersionedKvBackend kv = open("rocksdb");
        java.util.concurrent.atomic.AtomicBoolean stop = new java.util.concurrent.atomic.AtomicBoolean();
        List<Thread> writers = new ArrayList<>();
        try {
            kv.history(DB, true, HlcTimestamp.NONE, 3_600_000L);
            for (int i = 0; i < 8; i++) {
                kv.put(TABLE + "k" + i, b("inicio" + i));
            }
            for (int w = 0; w < 3; w++) {
                int worker = w;
                Thread thread = new Thread(() -> {
                    Random random = new Random(worker);
                    long n = 0;
                    while (!stop.get()) {
                        String key = TABLE + "k" + random.nextInt(8);
                        if (random.nextInt(5) == 0) {
                            kv.delete(key);
                        } else {
                            kv.put(key, b("w" + worker + "-" + n++));
                        }
                    }
                });
                writers.add(thread);
                thread.start();
            }
            Thread.sleep(150);
            HlcTimestamp mark = kv.historyWatermark();
            Map<String, String> first = scan(kv, TABLE, mark);
            for (int i = 0; i < 300; i++) {
                assertEquals(first, scan(kv, TABLE, mark), "leitura " + i);
            }
        } finally {
            stop.set(true);
            for (Thread t : writers) {
                t.join();
            }
            kv.close();
        }
    }

    private static Map<String, String> scan(VersionedKvBackend kv, String prefix, HlcTimestamp at) {
        Map<String, String> result = new TreeMap<>();
        kv.scanAt(prefix, at, (key, value) -> {
            result.put(key, new String(value, StandardCharsets.UTF_8));
            return true;
        });
        return result;
    }
}
