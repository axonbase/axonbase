package com.axonbase.core;

import com.axonbase.common.Messages;
import com.axonbase.core.engine.Datastore;
import com.axonbase.core.storage.RocksDbBackend;
import com.axonbase.value.AxonJson;
import com.axonbase.value.AxonValue;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.TreeMap;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * Executa os comandos de demonstração das aulas e compara cada resposta com a esperada, em
 * {@code src/test/resources/aulas}, sobre o RocksDB, como no servidor (o armazenamento em memória não desfaz o comando
 * que falha no meio). Cada linha do arquivo {@code .axql} é uma requisição, com sessão própria, como no
 * HTTP. Para regravar depois de uma mudança intencional (e revisar o diff):
 * {@code mvn test -pl axonbase-core -am -Dtest=ComandosDasAulasTest -Dsurefire.failIfNoSpecifiedTests=false
 * -Daulas.gravar=true}
 */
@DisplayName("Comandos das aulas")
class ComandosDasAulasTest {

    private static final Pattern INSTANTE = Pattern.compile("\\d{4}-\\d\\d-\\d\\dT\\d\\d:\\d\\d(:\\d\\d(\\.\\d+)?)?Z");
    private static final Pattern ID_GERADO =
        Pattern.compile("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    private static final Pattern MEDIDA =
        Pattern.compile("(\"[A-Za-z_]*(?:[Mm]illis|[Mm]icros|[Nn]anos|_ms|Ms|[Ee]lapsed|[Dd]uration)[A-Za-z_]*\":)[0-9.]+");

    @TempDir
    Path dados;

    @BeforeAll
    static void portugues() {
        Messages.setLanguage("pt-BR");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "treinamento02-topico1", "treinamento02-topico2", "treinamento02-topico3", "treinamento02-topico4",
        "treinamento02-topico5", "treinamento03-topico1", "treinamento03-topico2", "treinamento03-topico3",
        "treinamento03-topico4", "treinamento03-topico5"})
    void respostasNaoMudaram(String topico) throws IOException {
        String obtido;
        try (RocksDbBackend backend = new RocksDbBackend(dados.toString(), RocksDbBackend.SyncMode.OFF)) {
            obtido = executar(new Datastore(backend), recurso(topico + ".axql"));
        }
        if (Boolean.getBoolean("aulas.gravar")) {
            Files.writeString(Path.of("src/test/resources/aulas", topico + ".esperado"), obtido);
            return;
        }
        assertEquals(recurso(topico + ".esperado"), obtido, topico);
    }

    private static String executar(Datastore ds, String roteiro) {
        ds.createDatabase("loja", "aulas");
        StringBuilder saida = new StringBuilder();
        for (String comando : roteiro.split("\n")) {
            if (comando.isBlank() || comando.startsWith("--")) {
                continue;
            }
            saida.append("> ").append(comando).append('\n').append(responder(ds, comando)).append('\n');
        }
        return saida.toString();
    }

    private static String responder(Datastore ds, String comando) {
        Session session = Session.create();
        session.namespace("loja");
        session.database("aulas");
        try {
            AxonValue resposta = ds.execute(comando, session, null);
            if (comando.startsWith("INFO ")) {
                resposta = chavesEmOrdem(resposta);
            }
            return normalizar(AxonJson.write(geradosNoFim(resposta)));
        } catch (RuntimeException e) {
            return "ERRO " + normalizar(String.valueOf(e.getMessage()));
        }
    }

    /** INFO monta objetos sem ordem fixa entre execuções. */
    private static AxonValue chavesEmOrdem(AxonValue valor) {
        if (valor.isArray()) {
            return AxonValue.array(valor.asArray().stream().map(ComandosDasAulasTest::chavesEmOrdem).toList());
        }
        if (!valor.isObject()) {
            return valor;
        }
        var ordenado = new TreeMap<String, AxonValue>();
        valor.asObject().forEach((chave, item) -> ordenado.put(chave, chavesEmOrdem(item)));
        return AxonValue.object(ordenado);
    }

    /** Um id gerado muda a posição da linha na ordem por id: essas linhas vão para o fim, as outras não mudam. */
    private static AxonValue geradosNoFim(AxonValue valor) {
        if (!valor.isArray()) {
            return valor;
        }
        var linhas = new ArrayList<>(valor.asArray());
        linhas.sort(Comparator.comparing(linha -> ID_GERADO.matcher(AxonJson.write(linha)).find()));
        return AxonValue.array(linhas);
    }

    /** Troca o que muda a cada execução: ids gerados, instantes de agora e tempos medidos. */
    private static String normalizar(String resposta) {
        String semIds = ID_GERADO.matcher(resposta).replaceAll("<id>");
        String semTempos = MEDIDA.matcher(semIds).replaceAll("$1<tempo>");
        return INSTANTE.matcher(semTempos).replaceAll(m -> deAgora(m.group()) ? "<agora>" : m.group());
    }

    private static boolean deAgora(String instante) {
        try {
            return Duration.between(Instant.parse(instante), Instant.now()).abs().toHours() < 1;
        } catch (java.time.format.DateTimeParseException e) {
            return false;
        }
    }

    private static String recurso(String nome) throws IOException {
        try (InputStream in = ComandosDasAulasTest.class.getResourceAsStream("/aulas/" + nome)) {
            assertNotNull(in, "recurso ausente: " + nome);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
