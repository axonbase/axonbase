package com.axonbase.core;

import org.junit.jupiter.api.Test;

class HistoricalQueryTest extends Defect105 {

    @Test
    void consultaHistoricaComTimeTravelDesligadoEnsinaALigar() {
        run("CREATE produto:cafe SET preco = 18");

        refused("SELECT * FROM produto AT (TIMESTAMP => '2000-01-01T00:00:00Z')", "ALTER DATABASE");
        refused("SELECT * FROM produto:cafe AT (TIMESTAMP => '2000-01-01T00:00:00Z')", "ALTER DATABASE");
        refused("SELECT * FROM produto BEFORE (STATEMENT => 'abc')", "ALTER DATABASE");
        refused("RETURN (SELECT * FROM produto AT (TIMESTAMP => 1))", "ALTER DATABASE");
    }

    @Test
    void explainEConsultaAoVivoNaoAceitamInstantePassado() {
        run("CREATE produto:cafe SET preco = 18");

        refused("EXPLAIN SELECT * FROM produto AT (TIMESTAMP => 1)", "EXPLAIN");
    }
}
