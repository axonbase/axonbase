package com.axonbase.core;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class JoinSemanticsTest extends Defect105 {

    @BeforeEach
    void dados() {
        run("CREATE cliente:ana SET nome = 'Ana', email = 'ana@loja.com'");
        run("CREATE cliente:bruno SET nome = 'Bruno', email = 'bruno@loja.com'");
        run("CREATE cliente:carla SET nome = 'Carla', email = 'carla@loja.com'");
        run("CREATE pedido:1 SET email = 'ana@loja.com', total = 48, status = 'aberto'");
        run("CREATE pedido:2 SET email = 'ana@loja.com', total = 12, status = 'pago'");
        run("CREATE pedido:3 SET email = 'bruno@loja.com', total = 30, status = 'pago'");
        run("CREATE envio:1 SET pedido = pedido:2, via = 'moto'");
    }

    private static final String BASE = " FROM cliente c JOIN pedido p ON c.email = p.email";

    @Test
    void whereSobreATabelaJuntada() {
        assertEquals("[{\"c.nome\":\"Ana\",\"p.total\":12},{\"c.nome\":\"Bruno\",\"p.total\":30}]",
            json("SELECT c.nome, p.total" + BASE + " WHERE p.status = 'pago'"));
    }

    @Test
    void orderByELimit() {
        assertEquals("[{\"nome\":\"Ana\",\"total\":12},{\"nome\":\"Bruno\",\"total\":30},{\"nome\":\"Ana\",\"total\":48}]",
            json("SELECT c.nome AS nome, p.total AS total" + BASE + " ORDER BY p.total"));
        assertEquals("[{\"total\":48}]", json("SELECT p.total AS total" + BASE + " ORDER BY total DESC LIMIT 1"));
    }

    @Test
    void tabelaComElaMesma() {
        run("CREATE amizade:1 SET de = 'ana', para = 'bruno'");
        run("CREATE amizade:2 SET de = 'bruno', para = 'carla'");
        assertEquals("[{\"a.de\":\"ana\",\"b.para\":\"carla\"}]",
            json("SELECT a.de, b.para FROM amizade a JOIN amizade b ON a.para = b.de"));
        refused("SELECT * FROM amizade JOIN amizade ON amizade.para = amizade.de", "apelido");
    }

    @Test
    void ligacaoCasaComId() {
        run("CREATE ref:1 SET alvo = cliente:ana");
        run("CREATE ref:2 SET alvo = 'cliente:ana'");
        assertEquals("[{\"r\":\"ref:1\"},{\"r\":\"ref:2\"}]",
            json("SELECT ref.id AS r FROM ref JOIN cliente ON ref.alvo = cliente.id"));
    }

    @Test
    void onEmQualquerOrdem() {
        assertEquals(3, run("SELECT * FROM cliente c JOIN pedido p ON p.email = c.email").asArray().size());
        refused("SELECT * FROM cliente JOIN pedido ON cliente.email = cliente.email", "ON");
        refused("SELECT * FROM cliente JOIN pedido ON email = pedido.email", "ON");
    }

    @Test
    void tresTabelas() {
        assertEquals("[{\"c.nome\":\"Ana\",\"e.via\":\"moto\"}]",
            json("SELECT c.nome, e.via" + BASE + " JOIN envio e ON e.pedido = p.id"));
    }

    @Test
    void leftJoin() {
        assertEquals("[{\"c.nome\":\"Carla\",\"p.total\":null}]",
            json("SELECT c.nome, p.total FROM cliente c LEFT JOIN pedido p ON c.email = p.email "
                + "WHERE c.nome = 'Carla'"));
        assertEquals(4, run("SELECT * FROM cliente LEFT OUTER JOIN pedido ON cliente.email = pedido.email")
            .asArray().size());
        assertEquals(3, run("SELECT * FROM cliente INNER JOIN pedido ON cliente.email = pedido.email")
            .asArray().size());
        refused("SELECT * FROM cliente RIGHT JOIN pedido ON cliente.email = pedido.email", "RIGHT");
        refused("SELECT * FROM cliente FULL OUTER JOIN pedido ON cliente.email = pedido.email", "FULL");
    }

    @Test
    void groupBy() {
        assertEquals("[{\"c.nome\":\"Ana\",\"gasto\":60},{\"c.nome\":\"Bruno\",\"gasto\":30}]",
            json("SELECT c.nome, math::sum(p.total) AS gasto" + BASE + " GROUP BY c.nome ORDER BY c.nome"));
        assertEquals("[{\"n\":3}]", json("SELECT count() AS n" + BASE + " GROUP ALL"));
    }

    @Test
    void colunaSemPrefixoOuDesconhecidaERecusada() {
        refused("SELECT c.nome, total" + BASE, "total");
        refused("SELECT *" + BASE + " WHERE status = 'pago'", "status");
        refused("SELECT *" + BASE + " ORDER BY total", "total");
        refused("SELECT x.nome" + BASE, "x");
        refused("SELECT *" + BASE + " FETCH email", "FETCH");
    }

    @Test
    void asteriscoMantemOFormato() {
        assertEquals("[{\"envio.pedido\":\"pedido:2\",\"envio.via\":\"moto\",\"envio.id\":\"envio:1\"}]",
            json("SELECT * FROM envio JOIN pedido ON envio.pedido = pedido.id").replaceAll(
                ",\"pedido\\.[a-z]+\":(\"[^\"]*\"|[0-9]+)", ""));
    }
}
