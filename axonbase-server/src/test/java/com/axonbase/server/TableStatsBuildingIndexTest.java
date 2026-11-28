package com.axonbase.server;

import com.axonbase.core.Session;
import com.axonbase.core.catalog.Database;
import com.axonbase.core.engine.Datastore;
import com.axonbase.core.engine.IndexBuilder;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A contagem de linhas das estatísticas não pode vir de um índice COLUMNAR que ainda está sendo construído. */
class TableStatsBuildingIndexTest {

    private static Session session() {
        Session s = Session.create();
        s.namespace("app");
        s.database("main");
        return s;
    }

    @Test
    void contagemDuranteAConstrucaoDoIndice() throws InterruptedException {
        Datastore ds = Datastore.memory();
        ds.createDatabase("app", "main");
        Database db = ds.findDatabase("app", "main");
        db.indexInlineRows(0);
        ds.execute("DEFINE TABLE t SCHEMALESS", session(), null);
        for (int i = 0; i < 1200; i++) {
            ds.execute("CREATE t:" + i + " CONTENT {g: " + i + "}", session(), null);
        }
        CountDownLatch firstChunkDone = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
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
        try {
            ds.execute("DEFINE INDEX g_col ON TABLE t COLUMNS g COLUMNAR", session(), null);
            assertTrue(firstChunkDone.await(60, TimeUnit.SECONDS));

            assertEquals(1200, TableStats.count(db, db.catalog().table("t")));
        } finally {
            release.countDown();
            assertTrue(IndexBuilder.awaitAll(60_000));
            IndexBuilder.chunkHook(null);
        }
        assertEquals(1200, TableStats.count(db, db.catalog().table("t")));
    }
}
