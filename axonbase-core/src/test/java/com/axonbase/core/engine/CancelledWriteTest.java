package com.axonbase.core.engine;

import com.axonbase.common.AxonError;
import com.axonbase.core.Session;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

@DisplayName("Cancelamento no meio de uma escrita: o comando que responde erro não deixa efeito")
class CancelledWriteTest {

    private final Datastore ds = Datastore.memory();
    private final Session session = session();

    private Session session() {
        ds.createDatabase("n", "d");
        Session s = Session.create();
        s.namespace("n");
        s.database("d");
        return s;
    }

    private void run(String sql) {
        ds.execute(sql, session, null);
    }

    private int size(String sql) {
        return ds.execute(sql, session, null).asArray().size();
    }

    /** Cancela a consulta no n-ésimo acesso ao armazenamento, como o prazo faria no meio dela. */
    private void cancelledAt(int access, String sql) {
        QueryContext.Handle handle = new QueryContext.Handle("t");
        AtomicInteger accesses = new AtomicInteger();
        handle.pacer(() -> {
            if (accesses.incrementAndGet() == access) {
                handle.cancel("timeout");
            }
        });
        QueryContext.Handle previous = QueryContext.attach(handle);
        try {
            run(sql);
        } finally {
            QueryContext.detach(previous);
        }
    }

    private static String rows(int count) {
        StringBuilder sql = new StringBuilder("INSERT INTO t (id, n) VALUES ");
        for (int i = 0; i < count; i++) {
            sql.append(i > 0 ? "," : "").append('(').append(i).append(", ").append(i % 7).append(')');
        }
        return sql.toString();
    }

    @Test
    void insertCanceladoNoMeioNaoGravaNenhumaLinha() {
        run("DEFINE TABLE t");

        assertThrows(AxonError.class, () -> cancelledAt(40, rows(100)));

        assertEquals(0, size("SELECT * FROM t"));
    }

    @Test
    void dropIndexJaIniciadoTerminaEmVezDeFicarPelaMetade() {
        run("DEFINE TABLE t");
        run(rows(200));
        run("CREATE INDEX i ON TABLE t COLUMNS n COLUMNAR");

        cancelledAt(20, "DROP INDEX i ON TABLE t");

        assertFalse(ds.findDatabase("n", "d").catalog().table("t").indexes().containsKey("i"));
        run("CREATE INDEX i ON TABLE t COLUMNS n COLUMNAR");
        assertEquals(29, size("SELECT * FROM t WHERE n = 1"));
    }

    @Test
    void transacaoInutilizadaPeloPrazoNaoConfirma() {
        run("DEFINE TABLE t");
        run("BEGIN");
        run(rows(3));

        ds.doomTransaction(session);

        assertThrows(AxonError.class, () -> run("COMMIT"));
        assertEquals(0, size("SELECT * FROM t"));
    }
}
