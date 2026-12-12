package com.axonbase.core;

import com.axonbase.core.engine.Datastore;
import com.axonbase.core.storage.MemoryBackend;
import com.axonbase.core.storage.RocksDbBackend;
import com.axonbase.value.AxonValue;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@DisplayName("Comandos avulsos concorrentes em um único servidor não perdem gravações")
class ConcurrentAutocommitTest {

    @TempDir
    Path dir;

    @Test
    void incrementosSimultaneosEmMemoria() throws Exception {
        incrementos(new Datastore(new MemoryBackend()));
    }

    @Test
    void incrementosSimultaneosEmDisco() throws Exception {
        incrementos(new Datastore(new RocksDbBackend(dir.toString(), RocksDbBackend.SyncMode.OFF)));
    }

    @Test
    void baixaCondicionalNaoVendeAlemDoEstoque() throws Exception {
        Datastore ds = new Datastore(new MemoryBackend());
        run(ds, "CREATE estoque:a SET quantidade = 10");

        List<AxonValue> results = together(100,
            () -> run(ds, "UPDATE estoque:a SET quantidade = quantidade - 1 WHERE quantidade > 0"));

        assertEquals(10, results.stream().filter(r -> !r.asArray().isEmpty()).count());
        assertEquals(0, number(ds, "SELECT VALUE quantidade FROM estoque:a"));
    }

    @Test
    void chamadasSimultaneasDeProcedureNaoDevolvemConflito() throws Exception {
        Datastore ds = new Datastore(new MemoryBackend());
        run(ds, "CREATE estoque:a SET quantidade = 10");
        run(ds, "CREATE PROCEDURE comprar() AS $$\n"
            + "r = db.query(\"UPDATE estoque:a SET quantidade = quantidade - 1 WHERE quantidade > 0\")\n"
            + "return len(r) > 0\n$$");

        List<AxonValue> results = together(100, () -> run(ds, "CALL comprar()"));

        assertEquals(10, results.stream().filter(AxonValue::asBool).count());
    }

    @Test
    void comandoQueFalhaNoMeioNaoDeixaMetadeGravada() {
        Datastore ds = new Datastore(new MemoryBackend());
        run(ds, "DEFINE TABLE conta");
        run(ds, "DEFINE FIELD saldo ON TABLE conta TYPE number ASSERT $value >= 0");
        run(ds, "CREATE conta:a SET saldo = 10; CREATE conta:b SET saldo = 1");

        assertThrows(RuntimeException.class, () -> run(ds, "UPDATE conta SET saldo = saldo - 5"));

        assertEquals(10, number(ds, "SELECT VALUE saldo FROM conta:a"));
    }

    private void incrementos(Datastore ds) throws Exception {
        run(ds, "CREATE contador:a SET n = 0");

        together(300, () -> run(ds, "UPDATE contador:a SET n = n + 1"));

        assertEquals(300, number(ds, "SELECT VALUE n FROM contador:a"));
    }

    private static List<AxonValue> together(int times, Callable<AxonValue> task) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(50);
        try {
            List<Callable<AxonValue>> tasks = new ArrayList<>();
            for (int i = 0; i < times; i++) {
                tasks.add(task);
            }
            List<AxonValue> results = new ArrayList<>();
            for (Future<AxonValue> future : pool.invokeAll(tasks)) {
                results.add(future.get());
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    private static long number(Datastore ds, String query) {
        AxonValue value = run(ds, query);
        return value.isArray() ? value.asArray().get(0).asLong() : value.asLong();
    }

    private static AxonValue run(Datastore ds, String statement) {
        Session session = Session.create();
        session.namespace("t");
        session.database("d");
        return ds.execute(statement, session, null);
    }
}
