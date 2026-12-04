package com.axonbase.core;

import com.axonbase.core.engine.Datastore;
import com.axonbase.core.storage.FileBackend;
import com.axonbase.value.AxonJson;
import com.axonbase.value.AxonValue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("Ligação entre registros gravada como ligação")
class RecordLinkStorageTest {

    private final Datastore ds = Datastore.memory();
    private final Session session = Session.create();

    @BeforeEach
    void open() {
        prepare(ds);
        run("CREATE cliente:ana SET nome = 'Ana'");
        run("CREATE cliente:bia SET nome = 'Bia'");
    }

    private void prepare(Datastore target) {
        target.createDatabase("test", "dev");
        session.namespace("test");
        session.database("dev");
    }

    private AxonValue run(String sql) {
        return ds.execute(sql, session, null);
    }

    private List<AxonValue> rows(String sql) {
        AxonValue out = run(sql);
        return out.isArray() ? out.asArray() : List.of(out);
    }

    private AxonValue field(String sql, String name) {
        return rows(sql).get(0).asObject().get(name);
    }

    /** {@code pedido:novo} tem a ligação; {@code pedido:velho} tem o texto que a 1.0.3 deixava no disco. */
    private void mixed() {
        run("CREATE pedido:novo SET cliente = cliente:ana, n = 1");
        run("CREATE pedido:velho SET cliente = 'cliente:ana', n = 2");
        run("CREATE pedido:outro SET cliente = cliente:bia, n = 3");
    }

    @Test
    void campoGravadoContinuaSendoLigacao() {
        run("CREATE pedido:1 SET cliente = cliente:ana, lista = [cliente:ana], dentro = {de: cliente:bia}");

        assertEquals("Ana", field("SELECT cliente.nome AS nome FROM pedido", "nome").asString());
        assertTrue(field("SELECT type::is::record(cliente) AS r FROM pedido", "r").asBool());
        assertEquals("Ana", field("SELECT * FROM pedido FETCH cliente", "cliente").asObject().get("nome").asString());
        assertTrue(field("SELECT * FROM pedido", "lista").asArray().get(0).isRecordId());
        assertEquals("Bia", field("SELECT dentro.de.nome AS nome FROM pedido", "nome").asString());
        assertTrue(field("SELECT * FROM pedido", "id").isString());
    }

    @Test
    void jsonDoClienteNaoMuda() {
        run("CREATE pedido:1 SET cliente = cliente:ana");

        assertEquals("[{\"cliente\":\"cliente:ana\",\"id\":\"pedido:1\"}]",
            AxonJson.write(run("SELECT cliente, id FROM pedido")));
    }

    @Test
    void textoComumNaoViraLigacao() {
        run("CREATE pedido:1 SET cliente = 'cliente:ana'");

        assertTrue(field("SELECT * FROM pedido", "cliente").isString());
    }

    @Test
    void tipoDaChaveEPreservado() {
        run("CREATE item:1 SET nome = 'numero'");
        run("CREATE item:`1` SET nome = 'texto'");
        run("CREATE r:a SET alvo = item:1");
        run("CREATE r:b SET alvo = type::record('item', '1')");

        assertEquals("numero", field("SELECT alvo.nome AS n FROM r:a", "n").asString());
        assertEquals("texto", field("SELECT alvo.nome AS n FROM r:b", "n").asString());
        assertEquals(2, rows("SELECT count() FROM r GROUP BY alvo").size());
    }

    @Test
    void filtrosValemParaTextoAntigoELigacao() {
        mixed();

        assertEquals(2, rows("SELECT * FROM pedido WHERE cliente = cliente:ana").size());
        assertEquals(2, rows("SELECT * FROM pedido WHERE cliente = 'cliente:ana'").size());
        assertEquals(2, rows("SELECT * FROM pedido WHERE cliente == 'cliente:ana'").size());
        assertEquals(1, rows("SELECT * FROM pedido WHERE cliente != cliente:ana").size());
        assertEquals(2, rows("SELECT * FROM pedido WHERE cliente IN ['cliente:ana']").size());
        assertEquals(2, rows("SELECT * FROM pedido WHERE cliente IN [cliente:ana]").size());
        assertEquals(3, rows("SELECT * FROM pedido WHERE cliente CONTAINS 'cliente:'").size());
        assertEquals(1, rows("SELECT * FROM pedido WHERE cliente CONTAINS 'bia'").size());
        assertEquals(1, rows("SELECT * FROM pedido WHERE 'bia' INSIDE cliente").size());
        assertEquals(1, rows("SELECT * FROM pedido WHERE cliente @@ 'bia'").size());
    }

    @Test
    void ordemAgrupamentoEDistintosJuntamTextoELigacao() {
        mixed();

        List<AxonValue> ordered = rows("SELECT n FROM pedido ORDER BY cliente, n");
        assertEquals("[1, 2, 3]", ordered.stream().map(r -> r.asObject().get("n").toString()).toList().toString());
        assertEquals(2, rows("SELECT cliente, count() FROM pedido GROUP BY cliente").size());
        assertEquals(2, field("SELECT count(DISTINCT cliente) AS c FROM pedido", "c").asLong());
        assertEquals(1, run("RETURN array::distinct([cliente:ana, 'cliente:ana'])").asArray().size());
        assertEquals(1, run("RETURN array::union([cliente:ana], ['cliente:ana'])").asArray().size());
        assertEquals(0, run("RETURN array::difference([cliente:ana], ['cliente:ana'])").asArray().size());
    }

    @Test
    void indicesEncontramTextoELigacao() {
        run("DEFINE INDEX por_cliente ON TABLE pedido COLUMNS cliente COLUMNAR");
        mixed();

        assertEquals(2, rows("SELECT * FROM pedido WHERE cliente = cliente:ana").size());
        assertEquals(2, rows("SELECT * FROM pedido WHERE cliente = 'cliente:ana'").size());
        assertEquals(2, rows("SELECT cliente, count() FROM pedido GROUP BY cliente").size());
    }

    @Test
    void uniqueContinuaNaFormaTexto() {
        run("DEFINE INDEX um ON TABLE conta COLUMNS dono UNIQUE");
        run("CREATE conta:1 SET dono = cliente:ana");
        run("CREATE conta:2 SET dono = 'cliente:bia'");

        assertThrows(RuntimeException.class, () -> run("CREATE conta:3 SET dono = 'cliente:ana'"));
        assertThrows(RuntimeException.class, () -> run("CREATE conta:4 SET dono = cliente:bia"));
        assertEquals(1, rows("SELECT * FROM conta WHERE dono = cliente:ana").size());
        assertEquals(1, rows("SELECT * FROM conta WHERE dono = 'cliente:ana'").size());
        assertEquals(1, rows("SELECT * FROM conta WHERE dono = cliente:bia").size());

        run("UPDATE conta:1 SET dono = null");
        run("CREATE conta:5 SET dono = 'cliente:ana'");
    }

    @Test
    void colunaDeTextoAceitaMudancaDeTipoSobreLigacao() {
        run("CREATE TABLE doc (alvo any)");
        run("CREATE doc:1 SET alvo = cliente:ana");

        run("ALTER TABLE doc MODIFY COLUMN alvo string");
    }

    @Test
    void permissaoPodeNavegarPelaLigacao() {
        run("CREATE nota:1 SET dono = cliente:ana");

        assertEquals(1, rows("SELECT * FROM nota WHERE dono.nome = 'Ana'").size());
        assertEquals(1, rows("SELECT * FROM nota WHERE dono = 'cliente:ana'").size());
    }

    @Test
    void cancelarSagaRestauraALigacao() {
        run("CREATE pedido:1 SET cliente = cliente:ana");
        run("BEGIN SAGA z WITH CORRELATION 'l1'");
        run("LET $saga_corr = 'l1'");
        run("UPDATE pedido:1 SET cliente = cliente:bia");
        run("CANCEL SAGA z WITH CORRELATION 'l1'");

        assertEquals("Ana", field("SELECT cliente.nome AS nome FROM pedido", "nome").asString());
    }

    @Test
    void exportarEImportarMantemLigacaoETexto() {
        mixed();
        String dump = ds.exportDatabase("test", "dev");

        Datastore copy = Datastore.memory();
        prepare(copy);
        copy.execute(dump, session, null);

        AxonValue linked = copy.execute("SELECT * FROM pedido:novo", session, null);
        AxonValue text = copy.execute("SELECT * FROM pedido:velho", session, null);
        assertTrue(linked.asObject().get("cliente").isRecordId());
        assertTrue(text.asObject().get("cliente").isString());
    }

    @Test
    void reabrirOArquivoMantemLigacao(@TempDir Path dir) {
        String path = dir.resolve("base.json").toString();
        FileBackend one = new FileBackend(path);
        Datastore first = new Datastore(one);
        prepare(first);
        first.execute("CREATE item:`1` SET nome = 'texto'", session, null);
        first.execute("CREATE r:a SET alvo = type::record('item', '1'), velho = 'item:1'", session, null);
        one.flush();

        Datastore third = new Datastore(new FileBackend(path));
        session.namespace("test");
        session.database("dev");

        AxonValue row = third.execute("SELECT * FROM r:a", session, null);
        assertTrue(row.asObject().get("alvo").isRecordId());
        assertTrue(row.asObject().get("velho").isString());
        assertEquals("texto", third.execute("SELECT alvo.nome AS n FROM r:a", session, null)
            .asObject().get("n").asString());
    }
}
