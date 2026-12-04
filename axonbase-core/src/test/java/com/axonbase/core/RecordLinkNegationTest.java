package com.axonbase.core;

import com.axonbase.core.engine.Datastore;
import com.axonbase.value.AxonValue;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DisplayName("NOT CONTAINS e NOT IN com ligação contra texto ou objeto")
class RecordLinkNegationTest {

    private final Datastore ds = Datastore.memory();
    private final Session session = Session.create();

    private int count(String where) {
        AxonValue out = ds.execute("SELECT * FROM doc WHERE " + where, session, null);
        return out.isArray() ? out.asArray().size() : 1;
    }

    @Test
    void bloqueioEmTextoOuObjetoContinuaValendo() {
        ds.createDatabase("test", "dev");
        session.namespace("test");
        session.database("dev");
        ds.execute("CREATE doc:1 SET dono = u:ana, texto = 'u:ana,u:bia', mapa = {`u:ana`: true}", session, null);

        for (String lista : new String[] {"texto", "mapa"}) {
            assertEquals(1, count(lista + " CONTAINS dono"), lista);
            assertEquals(0, count(lista + " NOT CONTAINS dono"), lista);
            assertEquals(1, count("dono IN " + lista), lista);
            assertEquals(0, count("dono NOT IN " + lista), lista);
        }
    }

    @Test
    void trechoDeTravessiaContinuaSemCasar() {
        ds.createDatabase("test", "dev");
        session.namespace("test");
        session.database("dev");
        ds.execute("CREATE u:ana SET n = 1", session, null);
        ds.execute("CREATE doc:1 SET n = 1", session, null);
        ds.execute("RELATE doc:1->de->u:ana", session, null);

        assertEquals(0, count("->de->u CONTAINS 'u:an'"));
        assertEquals(1, count("->de->u CONTAINS 'u:ana'"));
    }
}
