package com.axonbase.core.engine;

import com.axonbase.core.Session;
import com.axonbase.value.AxonValue;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Ler um registro ligado avalia as PERMISSIONS da tabela dele. Uma condição com subconsulta não pode rodar em várias
 * threads, então a consulta que segue ligações dessa tabela é feita numa só.
 */
class LinkedPermissionParallelScanTest {

    private static final int ROWS = ParallelScan.SEQUENTIAL_HEAD + 3_000;

    private final Datastore ds = Datastore.memory();
    private final Session session = Session.create();

    LinkedPermissionParallelScanTest() {
        ds.createDatabase("test", "dev");
        session.namespace("test");
        session.database("dev");
    }

    private AxonValue run(String sql) {
        return ds.execute(sql, session, null);
    }

    private void fill() {
        for (int i = 0; i < ROWS; i++) {
            run("CREATE p:" + i + " CONTENT {v: " + (i % 100) + "}");
        }
    }

    @Test
    @DisplayName("subconsulta de uma permissão lê o registro ligado como ele é, também em tabela grande")
    void policySubqueryOverLargeTableReadsLinksRaw() {
        fill();
        run("CREATE lim:1 CONTENT {valor: 10}");
        run("CREATE alvo:1 CONTENT {nome: 'um'}");
        run("DEFINE TABLE lim SCHEMALESS PERMISSIONS FOR select WHERE false");
        // a permissão é de escrita e todas as de leitura são simples: nada além da política segura a varredura.
        // Sem GROUP, o agregado com VALUE é o próprio número
        run("DEFINE TABLE alvo SCHEMALESS PERMISSIONS FOR update WHERE "
            + "(SELECT VALUE count() FROM p WHERE v >= $lim.valor) = " + (ROWS / 100 * 90));

        AxonValue updated = run("LET $lim = lim:1; UPDATE alvo:1 SET nome = 'dois'");

        assertEquals(1, updated.asArray().size());
    }

    @Test
    @DisplayName("caminho que lê tabela com permissão por subconsulta não usa o pool")
    void linkedSubqueryPermissionStaysSequential() {
        fill();
        run("CREATE acl:1 CONTENT {v: 10}");
        run("CREATE lim:1 CONTENT {valor: 10}");
        run("DEFINE TABLE lim SCHEMALESS PERMISSIONS FOR select WHERE valor INSIDE (SELECT VALUE v FROM acl)");
        long before = ParallelScan.BATCHES.get();

        AxonValue rows = run("LET $lim = lim:1; SELECT count() AS n FROM p WHERE v >= $lim.valor GROUP ALL");

        assertEquals(ROWS / 100 * 90, rows.asArray().get(0).asObject().get("n").asLong());
        assertEquals(before, ParallelScan.BATCHES.get());
    }
}
