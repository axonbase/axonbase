package com.axonbase.core;

import com.axonbase.core.engine.Datastore;
import com.axonbase.value.AxonValue;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Banco de dados em memória para os testes dos defeitos da 1.0.5. */
abstract class Defect105 {

    final Datastore ds = Datastore.memory();
    final Session session = Session.create();

    Defect105() {
        ds.createDatabase("test", "dev");
        session.namespace("test");
        session.database("dev");
    }

    AxonValue run(String sql) {
        return ds.execute(sql, session, null);
    }

    String json(String sql) {
        return com.axonbase.value.AxonJson.write(run(sql));
    }

    void refused(String sql, String... parts) {
        String message = assertThrows(RuntimeException.class, () -> run(sql), sql).getMessage();
        for (String part : parts) {
            assertTrue(message.toLowerCase().contains(part.toLowerCase()), sql + " -> " + message);
        }
    }
}
