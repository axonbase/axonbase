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
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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

    @Test
    void criacoesSimultaneasDoMesmoIdentificadorDeixamUma() throws Exception {
        for (int round = 0; round < 20; round++) {
            Datastore ds = new Datastore(new MemoryBackend());
            run(ds, "CREATE pessoa:x SET nome = 'base'");

            long created = together(50, () -> attempt(ds, "CREATE pessoa:ana SET nome = 'Ana'"))
                .stream().filter(AxonValue::asBool).count();

            assertEquals(1, created, "rodada " + round);
        }
    }

    @Test
    void criacoesSimultaneasRespeitamOIndiceUnico() throws Exception {
        for (int round = 0; round < 20; round++) {
            Datastore ds = new Datastore(new MemoryBackend());
            run(ds, "DEFINE TABLE conta");
            run(ds, "DEFINE INDEX email ON TABLE conta COLUMNS email UNIQUE");

            together(50, () -> attempt(ds, "CREATE conta SET email = 'a@b.com'"));

            assertEquals(1, run(ds, "SELECT * FROM conta").asArray().size(), "rodada " + round);
        }
    }

    @Test
    void upsertsSimultaneosNaoPerdemGravacoes() throws Exception {
        Datastore ds = new Datastore(new MemoryBackend());
        run(ds, "CREATE contador:a SET n = 0");

        together(200, () -> run(ds, "UPSERT contador:a SET n = n + 1"));

        assertEquals(200, number(ds, "SELECT VALUE n FROM contador:a"));
    }

    @Test
    void repeticoesDentroDeUmaSagaCompensamAteOValorInicial() throws Exception {
        Datastore ds = new Datastore(new MemoryBackend());
        run(ds, "CREATE contador:a SET n = 0");
        run(ds, "BEGIN SAGA lote WITH CORRELATION 'c1'");

        together(100, () -> run(ds, "JOIN SAGA lote WITH CORRELATION 'c1'; UPDATE contador:a SET n = n + 1"));
        assertEquals(100, number(ds, "SELECT VALUE n FROM contador:a"));
        run(ds, "CANCEL SAGA lote WITH CORRELATION 'c1'");

        assertEquals(0, number(ds, "SELECT VALUE n FROM contador:a"));
    }

    @Test
    void erroGraveNumComandoNaoDeixaTransacaoAbertaNaSessao() {
        Datastore ds = new Datastore(new MemoryBackend());
        run(ds, "CREATE item:a SET n = 0");
        run(ds, "DEFINE EVENT laco ON TABLE item WHEN true THEN (UPDATE item:a SET n = n + 1)");
        Session session = session();

        assertThrows(Throwable.class, () -> ds.execute("UPDATE item:a SET n = 1", session, null));

        assertFalse(session.inTransaction());
    }

    @Test
    void expurgoEmMassaConcluiComInclusoesContinuas() throws Exception {
        Datastore ds = new Datastore(new MemoryBackend());
        for (int i = 0; i < 300; i++) {
            run(ds, "CREATE registro SET velho = true");
        }
        AtomicBoolean stop = new AtomicBoolean();
        Thread writer = new Thread(() -> {
            while (!stop.get()) {
                run(ds, "CREATE registro SET velho = false");
            }
        });
        writer.start();
        try {
            run(ds, "DELETE registro WHERE velho = true");
        } finally {
            stop.set(true);
            writer.join();
        }

        assertEquals(0, run(ds, "SELECT * FROM registro WHERE velho = true").asArray().size());
    }

    @Test
    void eventoDeInclusaoQueSomaNaoPerdeContagem() throws Exception {
        Datastore ds = new Datastore(new MemoryBackend());
        run(ds, "CREATE contador:a SET n = 0");
        run(ds, "DEFINE TABLE pedido");
        run(ds, "DEFINE EVENT soma ON TABLE pedido WHEN true THEN (UPDATE contador:a SET n = n + 1)");

        together(200, () -> run(ds, "CREATE pedido SET v = 1"));

        assertEquals(200, number(ds, "SELECT VALUE n FROM contador:a"));
    }

    @Test
    void atualizacoesSimultaneasRespeitamOIndiceUnico() throws Exception {
        for (int round = 0; round < 20; round++) {
            Datastore ds = new Datastore(new MemoryBackend());
            run(ds, "DEFINE TABLE conta");
            run(ds, "DEFINE INDEX email ON TABLE conta COLUMNS email UNIQUE");
            for (int i = 0; i < 20; i++) {
                run(ds, "CREATE conta:" + i + " SET email = 'c" + i + "@b.com'");
            }
            AtomicInteger next = new AtomicInteger();

            together(20, () -> attempt(ds, "UPDATE conta:" + next.getAndIncrement() + " SET email = 'x@b.com'"));

            assertEquals(1, run(ds, "SELECT * FROM conta WHERE email = 'x@b.com'").asArray().size(),
                "rodada " + round);
        }
    }

    @Test
    void numeracaoGeradaDentroDeUmaInclusaoNaoRepete() throws Exception {
        Datastore ds = new Datastore(new MemoryBackend());
        run(ds, "CREATE contador:a SET n = 0");
        run(ds, "DEFINE TABLE pedido");
        run(ds, "DEFINE FIELD numero ON TABLE pedido TYPE any");

        together(100, () -> run(ds, "CREATE pedido SET numero = { UPDATE contador:a SET n = n + 1 }"));

        assertEquals(100, number(ds, "SELECT VALUE n FROM contador:a"));
    }

    @Test
    void tabelaComNamespaceNaFrenteEntraNaMesmaFila() throws Exception {
        Datastore ds = new Datastore(new MemoryBackend());
        run(ds, "CREATE contador:a SET n = 0");
        AtomicInteger next = new AtomicInteger();

        together(300, () -> run(ds, next.getAndIncrement() % 2 == 0
            ? "UPDATE contador:a SET n = n + 1" : "UPDATE t.contador:a SET n = n + 1"));

        assertEquals(300, number(ds, "SELECT VALUE n FROM contador:a"));
    }

    private static Session session() {
        Session session = Session.create();
        session.namespace("t");
        session.database("d");
        return session;
    }

    private static AxonValue attempt(Datastore ds, String statement) {
        try {
            run(ds, statement);
            return AxonValue.bool(true);
        } catch (RuntimeException refused) {
            return AxonValue.bool(false);
        }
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
        return ds.execute(statement, session(), null);
    }
}
