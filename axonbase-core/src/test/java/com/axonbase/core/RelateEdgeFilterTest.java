package com.axonbase.core;

import com.axonbase.core.engine.Datastore;
import com.axonbase.core.storage.MemoryBackend;
import com.axonbase.value.AxonValue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DisplayName("->aresta[WHERE ...] filtra a travessia")
class RelateEdgeFilterTest {

    private final Datastore ds = new Datastore(new MemoryBackend());

    private AxonValue run(String sql) {
        Session s = Session.create();
        s.namespace("t");
        s.database("d");
        return ds.execute(sql, s, null);
    }

    private AxonValue value(String path) {
        AxonValue rows = run("SELECT " + path + " AS v FROM a:1");
        AxonValue row = rows.isArray() ? rows.asArray().get(0) : rows;
        return row.asObject().get("v");
    }

    private List<String> ids(String path) {
        AxonValue v = value(path);
        List<AxonValue> items = v.isArray() ? v.asArray() : List.of(v);
        return items.stream().map(AxonValue::toString).sorted().toList();
    }

    @BeforeEach
    void connect() {
        run("CREATE a:1");
        run("CREATE a:2 SET nome = 'bia'");
        run("CREATE a:3 SET nome = 'caio'");
        run("RELATE a:1->k->a:2 SET desde = 2020");
        run("RELATE a:1->k->a:3 SET desde = 2024");
    }

    @Test
    void filtroPelaPropriedadeDaArestaEscolheOsDestinos() {
        assertEquals(List.of("a:3"), ids("->k[WHERE desde > 2022]->a"));
    }

    @Test
    void semArestaQuePasseNaoSobraDestino() {
        assertEquals(List.of(), ids("->k[WHERE desde > 3000]->a"));
    }

    @Test
    void propriedadeLidaDepoisDoFiltroVemSoDasArestasFiltradas() {
        assertEquals(2024, value("->k[WHERE desde > 2022].desde").asLong());
    }

    @Test
    void filtroDepoisDoDestinoOlhaOsCamposDoRegistro() {
        assertEquals(List.of("a:2"), ids("->k->a[WHERE nome = 'bia']"));
    }

    @Test
    void filtroNaDirecaoDeChegada() {
        AxonValue rows = run("SELECT <-k[WHERE desde > 2022]<-a AS v FROM a:3");
        AxonValue row = rows.isArray() ? rows.asArray().get(0) : rows;
        assertEquals("a:1", row.asObject().get("v").toString());
    }
}
