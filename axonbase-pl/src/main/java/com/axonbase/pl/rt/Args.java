package com.axonbase.pl.rt;

import com.axonbase.common.Messages;
import java.util.Map;

/** Utilitarios de validacao de argumentos das funcoes embutidas. */
public final class Args {
    private Args() {
    }

    public static void n(String fn, Object[] a, int min, int max) {
        if (a.length < min || a.length > max) {
            String esp = min == max ? String.valueOf(min) : min + Messages.pick(" a ", " to ") + max;
            throw Errors.type(fn + Messages.pick("() espera ", "() expects ") + esp + Messages.pick(" argumento(s), mas recebeu ", " argument(s), but got ") + a.length);
        }
    }

    public static String str(Object o, String fn) {
        if (Links.text(o) instanceof String s) {
            return s;
        }
        throw Errors.type(fn + Messages.pick("(): era esperado str, mas recebeu '", "(): expected str, but got '") + Types.nomeDe(o) + "'");
    }

    public static void noKw(String fn, Map<String, Object> kw) {
        if (kw != null && !kw.isEmpty()) {
            throw Errors.type(fn + Messages.pick("() nao aceita argumentos nomeados: ", "() takes no keyword arguments: ") + kw.keySet());
        }
    }

    /** Valor de argumento nomeado (ou null). Remove o nome do mapa de controle. */
    public static Object kw(Map<String, Object> kw, String name) {
        return kw == null ? null : kw.get(name);
    }

    /** Verifica que so ha argumentos nomeados conhecidos. */
    public static void onlyKw(String fn, Map<String, Object> kw, String... allowed) {
        if (kw == null) {
            return;
        }
        outer:
        for (String k : kw.keySet()) {
            for (String a : allowed) {
                if (a.equals(k)) {
                    continue outer;
                }
            }
            throw Errors.type(fn + Messages.pick("() recebeu um argumento nomeado inesperado '", "() got an unexpected keyword argument '") + k + "'");
        }
    }

    public static boolean isPyWs(char c) {
        return Character.isWhitespace(c) || c == 0xA0 || c == 0x85 || Character.isSpaceChar(c);
    }
}
