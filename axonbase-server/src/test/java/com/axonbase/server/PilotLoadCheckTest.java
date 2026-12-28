package com.axonbase.server;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** O veredito da carga não pode aprovar o que não foi medido. Arquivos fabricados de uma rodada de 1 hora. */
class PilotLoadCheckTest {

    private static final long START = 1_000_000_000_000L;
    private static final long KILL_S0 = START + 1_200_000;
    private static final long KILL_S1 = START + 2_400_000;

    @TempDir
    Path out;

    @BeforeEach
    void rodadaBoa() throws IOException {
        List<String> clients = new ArrayList<>();
        List<String> writes = new ArrayList<>();
        List<String> windows = new ArrayList<>();
        for (int c = 0; c < 100; c++) {
            String shard = c % 2 == 0 ? "s0" : "s1";
            clients.add(c + "," + shard);
            long kill = shard.equals("s0") ? KILL_S0 : KILL_S1;
            windows.add(c + "," + (kill + 1000) + "," + (kill + 3000));
        }
        // 1 escrita por segundo para cada efeito, o bastante para --rate 1
        for (int i = 0; i < 3600; i++) {
            long sent = START + i * 1000L;
            writes.add(i + ",0," + i % 100 + "," + sent + "," + (sent + 5) + "," + (sent + 8));
        }
        write("clientes.csv", clients);
        write("escritas.csv", writes);
        write("janelas.csv", windows);
        write("quedas.csv", List.of("s0," + KILL_S0, "s1," + KILL_S1));
        List<String> samples = new ArrayList<>();
        for (int i = 0; i < 119; i++) {
            samples.add("vencidos," + (START + i * 30_000L) + ",0");
        }
        for (int i = 1; i <= 8; i++) {
            samples.add("perdidos," + (START + i * 450_000L) + ",0");
            samples.add("sem_par," + (START + i * 450_000L) + ",0");
        }
        write("amostras.csv", samples);
        List<String> disk = new ArrayList<>();
        for (int minute = 1; minute <= 60; minute++) {
            for (String node : List.of("n1", "n2", "n3")) {
                disk.add(node + "," + (START + minute * 60_000L) + ",1000");
            }
        }
        write("disco.csv", disk);
        write("fim.txt", List.of("3600"));
    }

    private void write(String name, List<String> lines) throws IOException {
        Files.write(out.resolve(name), lines);
    }

    private boolean check() throws Exception {
        return PilotLoad.verify(Map.of("out", out.toString(), "rate", "1", "seconds", "3600"));
    }

    @Test
    void rodadaBoaAprova() throws Exception {
        assertTrue(check());
    }

    @Test
    void semDiscoReprova() throws Exception {
        Files.delete(out.resolve("disco.csv"));
        assertFalse(check());
    }

    @Test
    void discoSoDaPrimeiraMetadeReprova() throws Exception {
        write("disco.csv", List.of("n1," + START + ",1", "n1," + (START + 2_100_000) + ",1000",
            "n2," + (START + 2_100_000) + ",1000", "n3," + (START + 2_100_000) + ",1000"));
        assertFalse(check());
    }

    @Test
    void semQuedasReprova() throws Exception {
        write("quedas.csv", List.of());
        write("janelas.csv", List.of());
        assertFalse(check());
    }

    @Test
    void assinaturaQueVoltaTardeReprova() throws Exception {
        List<String> windows = new ArrayList<>(Files.readAllLines(out.resolve("janelas.csv")));
        // fechou tarde e voltou depressa: o que conta é o tempo desde a queda
        windows.set(0, "0," + (KILL_S0 + 40_000) + "," + (KILL_S0 + 40_300));
        write("janelas.csv", windows);
        assertFalse(check());
    }

    @Test
    void poucasEscritasReprovam() throws Exception {
        write("escritas.csv", Files.readAllLines(out.resolve("escritas.csv")).subList(0, 100));
        assertFalse(check());
    }

    @Test
    void semAmostrasDeVencidosReprova() throws Exception {
        write("amostras.csv", List.of("perdidos," + START + ",0", "sem_par," + START + ",0"));
        assertFalse(check());
    }

    @Test
    void rodadaInterrompidaReprova() throws Exception {
        Files.delete(out.resolve("fim.txt"));
        assertFalse(check());
    }

    @Test
    void assinanteQueNuncaRecebeuReprova() throws Exception {
        write("escritas.csv", Files.readAllLines(out.resolve("escritas.csv")).stream()
            .filter(l -> !l.split(",")[2].equals("5")).toList());
        assertFalse(check());
    }

    @Test
    void todoAssinanteRecebePosicoes() {
        boolean[] seen = new boolean[200];
        for (long id = 0; id < 4000; id++) {
            if (id % 5 != 0) {
                seen[PilotLoad.positionClient(id)] = true;
            }
        }
        for (int client = 0; client < 200; client++) {
            assertTrue(seen[client], "cliente " + client);
        }
    }
}
