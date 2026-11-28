package com.axonbase.core;

import com.axonbase.core.engine.Datastore;
import com.axonbase.core.storage.KvBackend;
import com.axonbase.core.storage.MemoryBackend;
import com.axonbase.value.AxonValue;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * A chave do índice COLUMNAR é texto montado a partir de bytes, e a conversão perde informação. A igualdade pelo
 * índice precisa devolver o mesmo que a varredura da tabela, para qualquer valor.
 */
@DisplayName("Índice columnar: igualdade devolve o mesmo que a varredura")
class ColumnarKeyEqualityTest {

    /** Os valores relatados na 1.0.0 e, para cada faixa deles, um valor cuja chave começa igual. */
    private static final List<String> REPORTED = List.of("32768", "98304", "163840",
        "57755", "59827", "61631", "62128", "124089", "188809");

    private static Session session() {
        Session s = Session.create();
        s.namespace("test");
        s.database("dev");
        return s;
    }

    private static Datastore ds() {
        Datastore ds = new Datastore(new MemoryBackend());
        ds.createDatabase("test", "dev");
        ds.execute("DEFINE TABLE n SCHEMALESS", session(), null);
        ds.execute("DEFINE INDEX v_col ON TABLE n COLUMNS v COLUMNAR", session(), null);
        return ds;
    }

    private static AxonValue run(Datastore ds, String query) {
        return ds.execute(query, session(), null);
    }

    /** O id sem as aspas: o CREATE o devolve como record id e o SELECT por índice, como texto. */
    private static String id(AxonValue row) {
        return row.asObject().get("id").toString().replace("\"", "");
    }

    private static TreeSet<String> ids(AxonValue rows) {
        TreeSet<String> out = new TreeSet<>();
        rows.asArray().forEach(row -> out.add(id(row)));
        return out;
    }

    /** Cria uma linha por literal e confere cada igualdade contra a lista de ids esperada. */
    private static void assertEveryValueFindsItsRows(List<String> literals) {
        Datastore ds = ds();
        Map<String, TreeSet<String>> expected = new LinkedHashMap<>();
        for (int i = 0; i < literals.size(); i++) {
            AxonValue created = run(ds, "CREATE n:" + i + " CONTENT {v: " + literals.get(i) + "}");
            AxonValue row = created.isArray() ? created.asArray().get(0) : created;
            expected.computeIfAbsent(literals.get(i), k -> new TreeSet<>()).add(id(row));
        }
        assertEquals("COLUMNAR", run(ds, "EXPLAIN SELECT id FROM n WHERE v = " + literals.get(0))
            .asObject().get("strategy").asString());

        List<String> wrong = new ArrayList<>();
        expected.forEach((literal, rows) -> {
            TreeSet<String> found = ids(run(ds, "SELECT id FROM n WHERE v = " + literal));
            if (!found.equals(rows)) {
                wrong.add(literal + " esperado " + rows + " veio " + found);
            }
        });
        assertEquals(List.of(), wrong.subList(0, Math.min(wrong.size(), 12)),
            wrong.size() + " de " + expected.size() + " valores errados");
    }

    @Test
    @DisplayName("os valores relatados na 1.0.0")
    void valoresRelatados() {
        assertEveryValueFindsItsRows(REPORTED);
    }

    @Test
    @DisplayName("faixas inteiras: pequenos, em torno de 2^15, instantes em milissegundos e extremos")
    void faixasDeInteiros() {
        List<String> literals = new ArrayList<>();
        for (long v = 0; v < 300; v++) {
            literals.add(Long.toString(v));
        }
        for (long v = 32_700; v < 33_000; v++) {
            literals.add(Long.toString(v));
        }
        for (long v = 57_600; v < 57_900; v++) {
            literals.add(Long.toString(v));
        }
        for (long v = 1_764_300_000_000L; v < 1_764_300_000_300L; v++) {
            literals.add(Long.toString(v));
        }
        literals.addAll(List.of("2147483648", "9223372036854775807", "-9223372036854775807"));
        assertEveryValueFindsItsRows(literals);
    }

    @Test
    @DisplayName("textos curtos, longos e acentuados, e números fracionários")
    void textosEFracionarios() {
        List<String> literals = new ArrayList<>(List.of("''", "'a'", "'ação'", "1.5", "2.25", "true", "false"));
        for (int length : new int[] {127, 128, 129, 195, 196, 255, 256, 450}) {
            literals.add("'" + "x".repeat(length) + "'");
            literals.add("'" + "y".repeat(length) + "'");
        }
        literals.add("'" + "é".repeat(100) + "'");
        assertEveryValueFindsItsRows(literals);
    }

    @Test
    @DisplayName("várias linhas com o mesmo valor, ids de texto e outra condição junto")
    void linhasRepetidasEConjuncao() {
        Datastore ds = ds();
        run(ds, "CREATE n:32768 CONTENT {v: 32768}");
        run(ds, "CREATE n:57755 CONTENT {v: 57755}");
        run(ds, "CREATE n:um CONTENT {v: 57755}");
        run(ds, "CREATE n:dois CONTENT {v: 57755}");

        assertEquals(3, run(ds, "SELECT id FROM n WHERE v = 57755").asArray().size());
        assertEquals(3, run(ds, "SELECT id FROM n WHERE v = 57755 AND v > 0").asArray().size());
        assertEquals(2, run(ds, "SELECT id FROM n WHERE v = 57755 LIMIT 2").asArray().size());
        assertEquals(1, run(ds, "SELECT id FROM n WHERE v = 32768").asArray().size());
        assertEquals(0, run(ds, "SELECT id FROM n WHERE v = 32769").asArray().size());
    }

    @Test
    @DisplayName("UPDATE, UPSERT e DELETE com WHERE alcançam as linhas")
    void escritasPeloIndice() {
        Datastore ds = ds();
        run(ds, "CREATE n:32768 CONTENT {v: 32768}");
        run(ds, "CREATE n:57755 CONTENT {v: 57755}");
        run(ds, "CREATE n:98304 CONTENT {v: 98304}");
        run(ds, "CREATE n:124089 CONTENT {v: 124089}");

        assertEquals(1, run(ds, "UPDATE n SET marca = true WHERE v = 57755").asArray().size());
        assertEquals(true, run(ds, "RETURN n:57755.marca").asBool());
        // sem achar a linha, o UPSERT criaria outra
        run(ds, "UPSERT n SET marca = false WHERE v = 57755");
        assertEquals(4, run(ds, "SELECT id FROM n").asArray().size());
        run(ds, "DELETE n WHERE v = 124089");
        assertEquals(3, run(ds, "SELECT id FROM n").asArray().size());
    }

    @Test
    @DisplayName("dentro de uma transação, com linha ainda não confirmada")
    void dentroDeTransacao() {
        Datastore ds = ds();
        run(ds, "CREATE n:32768 CONTENT {v: 32768}");
        run(ds, "CREATE n:1 CONTENT {v: 57755}");
        Session s = session();
        ds.execute("BEGIN", s, null);
        ds.execute("CREATE n:2 CONTENT {v: 57755}", s, null);

        assertEquals(2, ds.execute("SELECT id FROM n WHERE v = 57755", s, null).asArray().size());
        ds.execute("COMMIT", s, null);
        assertEquals(2, run(ds, "SELECT id FROM n WHERE v = 57755").asArray().size());
    }

    @Test
    @DisplayName("número e texto numérico se igualam pelo índice como na varredura")
    void numeroETextoNumerico() {
        Datastore ds = ds();
        List<String> literals = List.of("10", "'10'", "'10.0'", "'1e1'", "10.5", "'10.50'", "57755", "'57755'", "'dez'");
        for (int i = 0; i < literals.size(); i++) {
            run(ds, "CREATE n:" + i + " CONTENT {v: " + literals.get(i) + "}");
            run(ds, "CREATE semindice:" + i + " CONTENT {v: " + literals.get(i) + "}");
        }

        for (String literal : literals) {
            TreeSet<String> scanned = new TreeSet<>();
            ids(run(ds, "SELECT id FROM semindice WHERE v = " + literal))
                .forEach(id -> scanned.add(id.replace("semindice:", "n:")));
            assertEquals(scanned, ids(run(ds, "SELECT id FROM n WHERE v = " + literal)), "v = " + literal);
        }
        assertEquals(4, run(ds, "SELECT id FROM n WHERE v = 10").asArray().size());
        assertEquals(2, run(ds, "SELECT id FROM n WHERE v = 10 LIMIT 2").asArray().size());
    }

    @Test
    @DisplayName("entradas sem valor, de índice criado antes da 0.7.0, não escondem linhas")
    void entradasDoFormatoAntigo() {
        Datastore ds = ds();
        for (String v : REPORTED) {
            run(ds, "CREATE n:" + v + " CONTENT {v: " + v + "}");
        }
        KvBackend kv = ds.findDatabase("test", "dev").records();
        List<String> entries = kv.keysWithPrefix("CI|");
        entries.forEach(key -> kv.put(key, new byte[0]));
        assertEquals(REPORTED.size(), entries.size());

        for (String v : REPORTED) {
            assertEquals(1, run(ds, "SELECT id FROM n WHERE v = " + v).asArray().size(), "v = " + v);
        }
        // sem as entradas, o EXPLAIN ANALYZE conta a varredura que a consulta faz
        assertEquals(REPORTED.size(), run(ds, "EXPLAIN ANALYZE SELECT id FROM n WHERE v = 57755")
            .asObject().get("examinedRows").asLong());
    }
}
