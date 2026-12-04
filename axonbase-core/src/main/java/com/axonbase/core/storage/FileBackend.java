package com.axonbase.core.storage;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.TreeMap;

/**
 * Backend persistente en ficheiro, sinxelo: garda un snapshot JSON do mapa en
 * disco. Non inclúe WAL (Write-Ahead Logging) nin MVCC; é unha opción lixeira
 * para o MVP que demostra a interface {@link KvBackend}. A chave ordénase
 * lexicograficamente (orde do {@link TreeMap}).
 */
public final class FileBackend implements KvBackend {

    private final TreeMap<String, byte[]> data = new TreeMap<>();
    private final String persistedPath;
    private boolean dirty;

    public FileBackend(String path) {
        this.persistedPath = path;
        load();
    }

    /** Começo, no arquivo, de um valor que não é JSON e por isso vai em base64 dentro de um texto. */
    private static final String BINARY = "\"\\u0000b64:";

    private void load() {
        String json;
        try {
            json = java.nio.file.Files.readString(java.nio.file.Path.of(persistedPath), StandardCharsets.UTF_8);
        } catch (java.nio.file.NoSuchFileException ex) {
            return; // ficheiro aínda non existe; mapa baleiro
        } catch (IOException ex) {
            // arquivo ilegível não é base vazia: a próxima gravação o apagaria
            throw new UncheckedIOException(ex);
        }
        int at = expect(json, skip(json, 0), '{');
        at = skip(json, at);
        while (at < json.length() && json.charAt(at) != '}') {
            int keyStart = at;
            int keyEnd = endOfString(json, keyStart);
            String key = unescape(json.substring(keyStart + 1, keyEnd - 1));
            int valueStart = expect(json, skip(json, keyEnd), ':');
            int valueEnd = endOfValue(json, valueStart);
            data.put(key, decode(json.substring(valueStart, valueEnd)));
            at = valueEnd < json.length() && json.charAt(valueEnd) == ',' ? skip(json, valueEnd + 1) : valueEnd;
        }
        expect(json, at, '}');
    }

    /** Os bytes de um valor, a partir do texto dele no arquivo. */
    private static byte[] decode(String text) {
        if (text.startsWith(BINARY) && text.endsWith("\"")) {
            return java.util.Base64.getDecoder().decode(text.substring(BINARY.length(), text.length() - 1));
        }
        // até a 1.0.3 um valor vazio saía como nada, e o marcador de um byte, cru
        if (text.isEmpty() || text.equals("\u0001") || isJson(text)) {
            return text.getBytes(StandardCharsets.UTF_8);
        }
        throw corrupted();
    }

    /** O texto de um valor no arquivo: o próprio, se for JSON que volta igual, ou os bytes em base64. */
    private static String encode(byte[] value) {
        String text = new String(value, StandardCharsets.UTF_8);
        boolean inline = java.util.Arrays.equals(value, text.getBytes(StandardCharsets.UTF_8))
            && !text.startsWith(BINARY) && isJson(text) && endOfValue(text + "}", 0) == text.length();
        return inline ? text : BINARY + java.util.Base64.getEncoder().encodeToString(value) + "\"";
    }

    private static boolean isJson(String text) {
        if (text.isEmpty() || Character.isWhitespace(text.charAt(0))
            || Character.isWhitespace(text.charAt(text.length() - 1))) {
            return false;
        }
        try {
            com.axonbase.value.AxonJson.parseDocument(text);
            return true;
        } catch (RuntimeException notJson) {
            return false;
        }
    }

    /** Posição da vírgula ou da chave que encerra o valor começado em {@code from}. */
    private static int endOfValue(String json, int from) {
        int depth = 0;
        for (int at = from; at < json.length(); at++) {
            char c = json.charAt(at);
            if (c == '"') {
                at = endOfString(json, at) - 1;
            } else if (c == '{' || c == '[') {
                depth++;
            } else if (depth == 0 && (c == ',' || c == '}')) {
                return at;
            } else if (c == '}' || c == ']') {
                depth--;
            }
        }
        return json.length();
    }

    /** Posição seguinte às aspas que fecham o texto aberto em {@code from}. */
    private static int endOfString(String json, int from) {
        for (int at = expect(json, from, '"'); at < json.length(); at++) {
            if (json.charAt(at) == '\\') {
                at++;
            } else if (json.charAt(at) == '"') {
                return at + 1;
            }
        }
        throw corrupted();
    }

    private static String unescape(String s) {
        StringBuilder out = new StringBuilder(s.length());
        for (int at = 0; at < s.length(); at++) {
            if (s.charAt(at) == '\\' && at + 1 < s.length()) {
                at++;
            }
            out.append(s.charAt(at));
        }
        return out.toString();
    }

    private static int skip(String json, int at) {
        while (at < json.length() && " \t\r\n".indexOf(json.charAt(at)) >= 0) {
            at++;
        }
        return at;
    }

    private static int expect(String json, int at, char wanted) {
        if (at >= json.length() || json.charAt(at) != wanted) {
            throw corrupted();
        }
        return at + 1;
    }

    private static com.axonbase.common.AxonError corrupted() {
        return com.axonbase.common.AxonError.parse(
            com.axonbase.common.Messages.get("storage_file_corrupted"));
    }

    private void flushImpl() {
        if (!dirty) {
            return;
        }
        var sb = new StringBuilder("{");
        boolean first = true;
        for (var e : data.entrySet()) {
            if (!first) {
                sb.append(',');
            }
            first = false;
            sb.append('"').append(escape(e.getKey())).append('"').append(':')
                .append(encode(e.getValue()));
        }
        sb.append('}');
        try {
            java.nio.file.Files.createDirectories(java.nio.file.Path.of(persistedPath).getParent());
            java.nio.file.Files.writeString(java.nio.file.Path.of(persistedPath), sb.toString(), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
        dirty = false;
    }

    @Override
    public Optional<byte[]> get(String key) {
        byte[] v = data.get(key);
        return v == null ? Optional.empty() : Optional.of(v);
    }

    @Override
    public void put(String key, byte[] value) {
        data.put(key, value);
        dirty = true;
    }

    @Override
    public boolean putIfAbsent(String key, byte[] value) {
        if (data.putIfAbsent(key, value) == null) {
            dirty = true;
            return true;
        }
        return false;
    }

    @Override
    public boolean delete(String key) {
        if (data.remove(key) != null) {
            dirty = true;
            return true;
        }
        return false;
    }

    @Override
    public List<String> keysWithPrefix(String prefix) {
        var out = new java.util.ArrayList<String>();
        for (String k : data.tailMap(prefix).keySet()) {
            if (k.startsWith(prefix)) {
                out.add(k);
            } else {
                break;
            }
        }
        return out;
    }

    @Override
    public void flush() {
        flushImpl();
    }

    private static String escape(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}