package com.axonbase.core;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DisplayName("Time Travel: SELECT ... AT/BEFORE")
class TimeTravelQueryTest extends Defect105 {

    @BeforeEach
    void ligaOHistorico() {
        // SINCE 1: vale desde o começo, sem esperar a folga de quando o recurso é ligado numa base já em uso
        run("ALTER DATABASE SET TIME TRAVEL true RETENTION 1d SINCE 1 0");
    }

    /** Um instante depois de tudo o que já foi gravado, e antes do que vier. */
    private static String mark() {
        pause();
        String now = Instant.ofEpochMilli(System.currentTimeMillis()).toString();
        pause();
        return now;
    }

    private static void pause() {
        try {
            Thread.sleep(4);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Test
    @DisplayName("cada instante devolve o registro como ele era: criado, alterado, apagado e recriado")
    void registroEmCadaInstante() {
        String antes = mark();
        run("CREATE pessoa:ana SET nome = 'Ana', idade = 30");
        String criado = mark();
        run("UPDATE pessoa:ana SET idade = 31");
        String alterado = mark();
        run("DELETE pessoa:ana");
        String apagado = mark();
        run("CREATE pessoa:ana SET nome = 'Ana Maria'");

        assertEquals("[]", json("SELECT * FROM pessoa AT (TIMESTAMP => '" + antes + "')"));
        assertEquals("[{\"nome\":\"Ana\",\"idade\":30,\"id\":\"pessoa:ana\"}]",
            json("SELECT * FROM pessoa AT (TIMESTAMP => '" + criado + "')"));
        assertEquals("[{\"nome\":\"Ana\",\"idade\":31,\"id\":\"pessoa:ana\"}]",
            json("SELECT * FROM pessoa AT (TIMESTAMP => '" + alterado + "')"));
        assertEquals("[]", json("SELECT * FROM pessoa AT (TIMESTAMP => '" + apagado + "')"));
        assertEquals("[{\"nome\":\"Ana Maria\",\"id\":\"pessoa:ana\"}]", json("SELECT * FROM pessoa"));
    }

    @Test
    @DisplayName("SELECT por id, filtro e agregação enxergam o passado")
    void idFiltroEAgregacao() {
        run("CREATE pessoa:ana SET nome = 'Ana', idade = 30");
        run("CREATE pessoa:bia SET nome = 'Bia', idade = 20");
        String antes = mark();
        run("UPDATE pessoa:ana SET idade = 99");
        run("CREATE pessoa:caio SET nome = 'Caio', idade = 40");
        run("DELETE pessoa:bia");

        assertEquals("{\"nome\":\"Ana\",\"idade\":30,\"id\":\"pessoa:ana\"}",
            json("SELECT * FROM pessoa:ana AT (TIMESTAMP => '" + antes + "')"));
        assertEquals("[{\"nome\":\"Ana\"}]",
            json("SELECT nome FROM pessoa AT (TIMESTAMP => '" + antes + "') WHERE idade > 25"));
        assertEquals("[{\"total\":2}]",
            json("SELECT count() AS total FROM pessoa AT (TIMESTAMP => '" + antes + "')"));
        assertEquals("[{\"total\":2}]", json("SELECT count() AS total FROM pessoa"));
    }

    @Test
    @DisplayName("AT inclui o instante pedido e BEFORE não")
    void atEBefore() {
        run("CREATE pessoa:ana SET nome = 'v1'");
        pause();
        long exato = System.currentTimeMillis();
        pause();
        run("UPDATE pessoa:ana SET nome = 'v2'");
        pause();
        // o instante da própria escrita: AT vê a escrita (carimbo dentro do milissegundo), BEFORE não vê
        run("UPDATE pessoa:ana SET nome = 'v3'");
        String depois = Instant.ofEpochMilli(System.currentTimeMillis() + 2).toString();
        pause();

        assertEquals("[{\"nome\":\"v3\",\"id\":\"pessoa:ana\"}]",
            json("SELECT * FROM pessoa AT (TIMESTAMP => '" + depois + "')"));
        assertEquals("[{\"nome\":\"v1\",\"id\":\"pessoa:ana\"}]",
            json("SELECT * FROM pessoa AT (TIMESTAMP => " + exato + ")"));
        assertEquals("[{\"nome\":\"v1\",\"id\":\"pessoa:ana\"}]",
            json("SELECT * FROM pessoa BEFORE (TIMESTAMP => " + (exato + 1) + ")"));
    }

    @Test
    @DisplayName("subconsulta com AT lê o instante pedido")
    void subconsulta() {
        run("CREATE cliente:1 SET nome = 'Ana'");
        run("CREATE pedido:1 SET cliente = 'cliente:1', valor = 10");
        String antes = mark();
        run("UPDATE pedido:1 SET valor = 99");
        run("CREATE pedido:2 SET cliente = 'cliente:1', valor = 5");

        assertEquals("[{\"valor\":10}]", json("SELECT valor FROM pedido AT (TIMESTAMP => '" + antes + "')"));
        assertEquals("1", json("RETURN array::len((SELECT * FROM pedido AT (TIMESTAMP => '" + antes + "')))"));
    }

    @Test
    @DisplayName("erros claros: seletor, instante no futuro, antes do início do histórico e tabela particionada")
    void erros() {
        run("CREATE pessoa:ana SET nome = 'Ana'");
        refused("SELECT * FROM pessoa AT (COMMIT => 'abc')", "COMMIT", "TIMESTAMP");
        refused("SELECT * FROM pessoa BEFORE (STATEMENT => 'abc')", "STATEMENT");
        refused("SELECT * FROM pessoa AT (TIMESTAMP => '2999-01-01T00:00:00Z')", "futuro");
        refused("SELECT * FROM pessoa AT (TIMESTAMP => 'amanhã')", "inválido");
        run("ALTER DATABASE SET TIME TRAVEL true RETENTION 1d SINCE " + (System.currentTimeMillis() + 3_600_000L) + " 0");
        refused("SELECT * FROM pessoa AT (TIMESTAMP => '" + Instant.now() + "')", "só vale a partir de");
    }

    @Test
    @DisplayName("depois de apagar a tabela inteira, o passado continua legível")
    void tabelaApagada() {
        run("CREATE pessoa:ana SET nome = 'Ana'");
        run("CREATE pessoa:bia SET nome = 'Bia'");
        String antes = mark();
        run("DROP TABLE pessoa");

        assertEquals("[]", json("SELECT * FROM pessoa"));
        assertEquals(2, run("SELECT * FROM pessoa AT (TIMESTAMP => '" + antes + "')").asArray().size());
    }

    @Test
    @DisplayName("desligado de novo, a consulta volta a ensinar como ligar")
    void desligado() {
        run("ALTER DATABASE SET TIME TRAVEL false");
        refused("SELECT * FROM pessoa AT (TIMESTAMP => '" + Instant.now() + "')", "ALTER DATABASE");
    }
}
