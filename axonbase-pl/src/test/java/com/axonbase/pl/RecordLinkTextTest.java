package com.axonbase.pl;

import com.axonbase.value.AxonValue;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Um campo com ligação vale o mesmo que o texto {@code tabela:chave}, como quando era gravado como texto. */
class RecordLinkTextTest {

    private static String eval(String expression) {
        Map<String, AxonValue> row = new LinkedHashMap<>();
        row.put("dono", AxonValue.record("u", "ana"));
        row.put("lista", AxonValue.array(List.of(AxonValue.record("u", "ana"))));
        return Pl.run("import json\ndef f(row):\n    return " + expression + "\n", "f", Pl.limites(), null,
            new PlHostMemoria(), List.of(AxonValue.object(row))).toString();
    }

    private static void verdade(String expression) {
        assertEquals("true", eval(expression), expression);
    }

    @Test
    void igualdadeEPertencimento() {
        verdade("row['dono'] == 'u:ana'");
        verdade("'u:ana' == row['dono']");
        verdade("not (row['dono'] != 'u:ana')");
        verdade("row['dono'] != 'u:bia'");
        verdade("row['dono'] in ['u:ana']");
        verdade("'u:ana' in row['lista']");
        verdade("row['dono'] in ('u:bia', 'u:ana')");
        verdade("row['dono'] not in ['u:bia']");
        verdade("row['dono'] == rid('u', 'ana')");
        verdade("row['lista'] == ['u:ana']");
        verdade("row['lista'].index('u:ana') == 0 and row['lista'].count('u:ana') == 1");
    }

    @Test
    void chaveDeDicionarioEConjunto() {
        verdade("{'u:ana': 1}[row['dono']] == 1");
        verdade("{row['dono']: 1}['u:ana'] == 1");
        verdade("{'u:ana': 1}.get(row['dono']) == 1");
        verdade("row['dono'] in {'u:ana': 1}");
        verdade("row['dono'] in {'u:ana'}");
        verdade("'u:ana' in set(row['lista'])");
        verdade("len({row['dono'], 'u:ana'}) == 1");
    }

    @Test
    void operacoesDeTexto() {
        verdade("row['dono'].startswith('u:') and row['dono'].split(':')[1] == 'ana'");
        verdade("row['dono'].upper() == 'U:ANA'");
        verdade("'ana' in row['dono']");
        verdade("row['dono'] + '!' == 'u:ana!' and '<' + row['dono'] == '<u:ana'");
        verdade("len(row['dono']) == 5 and row['dono'][0] == 'u'");
        verdade("row['dono'] < 'v' and sorted(['v', row['dono']])[0] == 'u:ana'");
        verdade("','.join(row['lista']) == 'u:ana'");
        verdade("row['dono'].table == 'u' and row['dono'].key == 'ana'");
    }

    @Test
    void jsonDumps() {
        verdade("json.loads(json.dumps(row))['dono'] == 'u:ana'");
        verdade("json.loads(json.dumps({row['dono']: 1})) == {'u:ana': 1}");
    }
}
