package com.axonbase.core.engine;

import com.axonbase.parser.ast.Statement;

import java.lang.reflect.RecordComponent;
import java.util.Map;
import java.util.function.Predicate;

/** Procura sentenças escondidas dentro de outra (subconsulta, bloco, ramo de IF) percorrendo a árvore. */
final class NestedStatements {

    private static final ClassValue<RecordComponent[]> COMPONENTS = new ClassValue<>() {
        @Override
        protected RecordComponent[] computeValue(Class<?> type) {
            return type.getRecordComponents();
        }
    };

    private NestedStatements() {
    }

    /** Alguma sentença abaixo de {@code root}, sem contar ela própria, satisfaz a condição? */
    static boolean any(Statement root, Predicate<Statement> wanted) {
        return below(root, wanted);
    }

    private static boolean matches(Object node, Predicate<Statement> wanted) {
        return node instanceof Statement statement && wanted.test(statement) || below(node, wanted);
    }

    private static boolean below(Object node, Predicate<Statement> wanted) {
        if (node instanceof Iterable<?> items) {
            for (Object item : items) {
                if (matches(item, wanted)) {
                    return true;
                }
            }
        } else if (node instanceof Map<?, ?> map) {
            return below(map.values(), wanted);
        } else if (node instanceof java.util.Optional<?> optional) {
            return optional.isPresent() && matches(optional.get(), wanted);
        } else if (node instanceof Record record) {
            for (RecordComponent component : COMPONENTS.get(record.getClass())) {
                try {
                    if (matches(component.getAccessor().invoke(record), wanted)) {
                        return true;
                    }
                } catch (ReflectiveOperationException unreadable) {
                    // árvore do parser: se um nó não puder ser lido, vale a trava mais forte
                    return true;
                }
            }
        }
        return false;
    }
}
