package com.axonbase.core;

import com.axonbase.core.engine.Datastore;
import com.axonbase.core.storage.MemoryBackend;
import com.axonbase.value.AxonValue;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** A chave do índice COLUMNAR leva os nomes do banco, da tabela, do índice e da coluna: todos podem ter acento. */
@DisplayName("Índice columnar com nomes acentuados")
class ColumnarAccentedNameTest {

    private static Session session(String namespace, String database) {
        Session s = Session.create();
        s.namespace(namespace);
        s.database(database);
        return s;
    }

    private static Datastore ds(String namespace, String database) {
        Datastore ds = new Datastore(new MemoryBackend());
        ds.createDatabase(namespace, database);
        return ds;
    }

    private static void usaOIndice(String namespace, String database, String table, String column, String index) {
        Datastore ds = ds(namespace, database);
        Session s = session(namespace, database);
        ds.execute("DEFINE TABLE " + table + " SCHEMALESS", s, null);
        ds.execute("DEFINE INDEX " + index + " ON TABLE " + table + " COLUMNS " + column + " COLUMNAR", s, null);

        ds.execute("CREATE " + table + ":1 CONTENT {" + column + ": 5}", s, null);
        ds.execute("CREATE " + table + ":2 CONTENT {" + column + ": 'ação'}", s, null);
        ds.execute("CREATE " + table + ":3 CONTENT {" + column + ": 5}", s, null);

        String where = " WHERE " + column + " = ";
        assertEquals("COLUMNAR", ds.execute("EXPLAIN SELECT * FROM " + table + where + "5", s, null)
            .asObject().get("strategy").asString());
        assertEquals(2, ds.execute("SELECT * FROM " + table + where + "5", s, null).asArray().size());
        assertEquals(1, ds.execute("SELECT * FROM " + table + where + "'ação'", s, null).asArray().size());
        AxonValue count = ds.execute("SELECT count() AS c FROM " + table + " GROUP ALL", s, null);
        assertEquals(3, count.asArray().get(0).asObject().get("c").asLong());

        ds.execute("UPDATE " + table + ":1 SET " + column + " = 7", s, null);
        ds.execute("DELETE " + table + ":3", s, null);
        assertEquals(0, ds.execute("SELECT * FROM " + table + where + "5", s, null).asArray().size());
        assertEquals(1, ds.execute("SELECT * FROM " + table + where + "7", s, null).asArray().size());
    }

    @Test
    @DisplayName("tabela e coluna acentuadas")
    void tabelaEColuna() {
        usaOIndice("test", "dev", "`preço`", "`número`", "p_col");
    }

    @Test
    @DisplayName("nome do índice acentuado")
    void nomeDoIndice() {
        usaOIndice("test", "dev", "preco", "numero", "`índice_ú`");
    }

    @Test
    @DisplayName("namespace e banco acentuados")
    void namespaceEBanco() {
        usaOIndice("ação", "produção", "preco", "numero", "p_col");
    }

    @Test
    @DisplayName("índice criado sobre registros que já existem")
    void indiceSobreDadosExistentes() {
        Datastore ds = ds("test", "dev");
        Session s = session("test", "dev");
        ds.execute("CREATE `preço`:1 CONTENT {`número`: 5}", s, null);
        ds.execute("DEFINE INDEX p_col ON TABLE `preço` COLUMNS `número` COLUMNAR", s, null);

        assertEquals(1, ds.execute("SELECT * FROM `preço` WHERE `número` = 5", s, null).asArray().size());
    }
}
