package com.axonbase.core;

import com.axonbase.core.engine.Datastore;
import com.axonbase.core.storage.MemoryBackend;
import com.axonbase.value.AxonValue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DisplayName("busca vetorial com WHERE devolve os k que passam no filtro")
class VectorFilterTest {

    private final Datastore ds = new Datastore(new MemoryBackend());

    private AxonValue run(String sql) {
        Session s = Session.create();
        s.namespace("t");
        s.database("d");
        return ds.execute(sql, s, null);
    }

    @BeforeEach
    void data() {
        run("DEFINE TABLE doc SCHEMALESS");
        run("CREATE INDEX v ON TABLE doc COLUMNS e HNSW DIMENSION 2 DIST cosine");
        for (int i = 0; i < 150; i++) {
            run("CREATE doc:" + i + " SET raro = false, e = [1.0, " + (i / 10000.0) + "]");
        }
        run("CREATE doc:900 SET raro = true, e = [0.1, 1.0]");
        run("CREATE doc:901 SET raro = true, e = [0.2, 1.0]");
    }

    private int rows(String sql) {
        return run(sql).asArray().size();
    }

    @Test
    void filtroSeletivoAindaEncontraOsRegistros() {
        assertEquals(2, rows("SELECT id FROM doc WHERE raro = true "
            + "ORDER BY vector::distance::cosine(e, [1.0, 0.0]) LIMIT 2"));
    }

    @Test
    void filtroSeletivoComStartPagina() {
        assertEquals(1, rows("SELECT id FROM doc WHERE raro = true "
            + "ORDER BY vector::distance::cosine(e, [1.0, 0.0]) LIMIT 5 START 1"));
    }

    @Test
    void semFiltroContinuaDevolvendoOsMaisProximos() {
        assertEquals("doc:0", run("SELECT id FROM doc ORDER BY vector::distance::cosine(e, [1.0, 0.0]) LIMIT 1")
            .asArray().get(0).asObject().get("id").toString().replace("\"", ""));
    }
}
