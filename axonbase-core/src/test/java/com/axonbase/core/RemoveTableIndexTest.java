package com.axonbase.core;

import com.axonbase.core.engine.Datastore;
import com.axonbase.core.storage.MemoryBackend;
import com.axonbase.value.AxonValue;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DisplayName("REMOVE TABLE leva junto o que os índices guardavam")
class RemoveTableIndexTest {

    private final Datastore ds = new Datastore(new MemoryBackend());

    private AxonValue run(String sql) {
        Session s = Session.create();
        s.namespace("t");
        s.database("d");
        return ds.execute(sql, s, null);
    }

    private int rows(String sql) {
        return run(sql).asArray().size();
    }

    private void create(String index) {
        run("DEFINE TABLE doc SCHEMALESS");
        run("CREATE INDEX i ON TABLE doc " + index);
    }

    private void recreate(String index) {
        run("REMOVE TABLE doc");
        create(index);
    }

    @Test
    void indiceVetorialRecriadoEncontraOsNovosRegistros() {
        String index = "COLUMNS e HNSW DIMENSION 2 DIST cosine";
        create(index);
        run("CREATE doc:a SET e = [1.0, 0.0]");
        run("CREATE doc:b SET e = [0.0, 1.0]");

        recreate(index);
        run("CREATE doc:c SET e = [1.0, 0.0]");

        assertEquals(1, rows("SELECT id FROM doc ORDER BY vector::distance::cosine(e, [1.0, 0.0]) LIMIT 5"));
    }

    @Test
    void indiceUnicoRecriadoNaoRecusaOValorAntigo() {
        String index = "COLUMNS email UNIQUE";
        create(index);
        run("CREATE doc:a SET email = 'a@x'");

        recreate(index);
        run("CREATE doc:b SET email = 'a@x'");

        assertEquals(1, rows("SELECT * FROM doc"));
    }

    @Test
    void indiceColunarRecriadoNaoSomaOQueSaiu() {
        String index = "COLUMNS total COLUMNAR";
        create(index);
        run("CREATE doc:a SET total = 100");

        recreate(index);
        run("CREATE doc:b SET total = 7");

        assertEquals(7, run("SELECT sum(total) AS s FROM doc GROUP ALL")
            .asArray().get(0).asObject().get("s").asLong());
    }
}
