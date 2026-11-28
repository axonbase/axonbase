package com.axonbase.core;

import com.axonbase.core.engine.Datastore;
import com.axonbase.core.engine.IndexBuilder;
import com.axonbase.core.storage.MemoryBackend;
import com.axonbase.value.AxonValue;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Um índice COLUMNAR em construção só tem parte das linhas: nenhuma consulta nem escrita pode usá-lo. */
@DisplayName("Índice columnar em construção não atende consulta")
class ColumnarBuildingIndexTest {

    private static final int ROWS = 3000;

    private final CountDownLatch firstChunkDone = new CountDownLatch(1);
    private final CountDownLatch release = new CountDownLatch(1);
    private Datastore ds;

    private static Session session() {
        Session s = Session.create();
        s.namespace("test");
        s.database("dev");
        return s;
    }

    private AxonValue run(String query) {
        return ds.execute(query, session(), null);
    }

    /** Deixa o índice parado depois do primeiro bloco, com 500 das 3.000 linhas. */
    @BeforeEach
    void stopTheBuildHalfway() throws InterruptedException {
        ds = new Datastore(new MemoryBackend());
        ds.createDatabase("test", "dev");
        ds.findDatabase("test", "dev").indexInlineRows(0);
        run("DEFINE TABLE t SCHEMALESS");
        for (int i = 0; i < ROWS; i++) {
            run("CREATE t:" + i + " CONTENT {g: " + (i % 10) + ", h: " + i + "}");
        }
        AtomicInteger chunks = new AtomicInteger();
        IndexBuilder.chunkHook(() -> {
            if (chunks.incrementAndGet() == 2) {
                firstChunkDone.countDown();
                try {
                    release.await(60, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        });
        run("DEFINE INDEX g_col ON TABLE t COLUMNS g COLUMNAR");
        assertTrue(firstChunkDone.await(60, TimeUnit.SECONDS), "a construção não chegou ao segundo bloco");
    }

    @AfterEach
    void finishTheBuild() throws InterruptedException {
        release.countDown();
        assertTrue(IndexBuilder.awaitAll(60_000));
        IndexBuilder.chunkHook(null);
    }

    private long count(String where) {
        return run("SELECT count() AS c FROM t WHERE " + where + " GROUP ALL").asArray().get(0)
            .asObject().get("c").asLong();
    }

    @Test
    @DisplayName("contagem, linhas, conjunção e LIMIT veem a tabela inteira")
    void consultas() {
        assertEquals(300, count("g = 3"));
        assertEquals(300, run("SELECT id FROM t WHERE g = 3").asArray().size());
        assertEquals(150, run("SELECT id FROM t WHERE g = 3 AND h >= 1500").asArray().size());
        assertEquals(200, run("SELECT id FROM t WHERE g = 3 LIMIT 200").asArray().size());
        assertNotEquals("COLUMNAR", run("EXPLAIN SELECT id FROM t WHERE g = 3").asObject().get("strategy").asString());
    }

    @Test
    @DisplayName("UPDATE e DELETE com WHERE alcançam a tabela inteira")
    void escritas() {
        assertEquals(300, run("UPDATE t SET marca = true WHERE g = 3").asArray().size());
        run("DELETE t WHERE g = 4");
        assertEquals(ROWS - 300, run("SELECT id FROM t").asArray().size());
    }

    @Test
    @DisplayName("pronto, o índice volta a atender com o mesmo resultado")
    void depoisDePronto() throws InterruptedException {
        release.countDown();
        assertTrue(IndexBuilder.awaitAll(60_000));

        assertEquals("COLUMNAR", run("EXPLAIN SELECT id FROM t WHERE g = 3").asObject().get("strategy").asString());
        assertEquals(300, count("g = 3"));
        assertEquals(300, run("SELECT id FROM t WHERE g = 3").asArray().size());
    }
}
