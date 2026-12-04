package com.axonbase.pl.rt;

import com.axonbase.value.AxonValue;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;

/**
 * Uma ligação a registro vale o mesmo que o texto {@code tabela:chave}: é como os campos eram gravados, e um programa
 * que compara {@code row["dono"]} com um texto não pode passar a dar falso.
 */
public final class Links {
    private Links() {
    }

    /** O texto de uma ligação; qualquer outro valor volta como veio. */
    public static Object text(Object o) {
        return o instanceof AxonValue.RecordId r ? r.toString() : o;
    }

    /**
     * A forma de um valor como chave de dicionário ou item de conjunto. A ligação de chave textual com cara de número
     * fica como é, para {@code t:'1'} não se confundir com {@code t:1}.
     */
    static Object key(Object o) {
        if (o instanceof AxonValue.RecordId r) {
            AxonValue text = AxonValue.record(r.table(), r.key()).linksAsText();
            return text.isString() ? text.asString() : o;
        }
        if (o instanceof PyTuple t) {
            Object[] items = new Object[t.a.length];
            boolean changed = false;
            for (int i = 0; i < items.length; i++) {
                items[i] = key(t.a[i]);
                changed |= items[i] != t.a[i];
            }
            return changed ? new PyTuple(items) : o;
        }
        return o;
    }

    static final class KeyMap extends LinkedHashMap<Object, Object> {
        @Override
        public Object put(Object k, Object v) {
            return super.put(key(k), v);
        }

        @Override
        public void putAll(Map<?, ?> other) {
            other.forEach(this::put);
        }

        @Override
        public Object putIfAbsent(Object k, Object v) {
            return super.putIfAbsent(key(k), v);
        }

        @Override
        public Object get(Object k) {
            return super.get(key(k));
        }

        @Override
        public Object getOrDefault(Object k, Object other) {
            return super.getOrDefault(key(k), other);
        }

        @Override
        public boolean containsKey(Object k) {
            return super.containsKey(key(k));
        }

        @Override
        public Object remove(Object k) {
            return super.remove(key(k));
        }
    }

    static final class KeySet extends LinkedHashSet<Object> {
        @Override
        public boolean add(Object o) {
            return super.add(key(o));
        }

        @Override
        public boolean contains(Object o) {
            return super.contains(key(o));
        }

        @Override
        public boolean remove(Object o) {
            return super.remove(key(o));
        }

        @Override
        public boolean addAll(Collection<?> other) {
            boolean changed = false;
            for (Object o : other) {
                changed |= add(o);
            }
            return changed;
        }
    }
}
