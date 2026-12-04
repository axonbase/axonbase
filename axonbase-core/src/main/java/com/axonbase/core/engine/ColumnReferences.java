package com.axonbase.core.engine;

import com.axonbase.core.catalog.Catalog;
import com.axonbase.parser.ast.Expr;
import com.axonbase.parser.ast.Statement;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;

/**
 * Onde uma coluna é citada em políticas, restrições e eventos. Removê-la apagaria os valores que essas definições
 * leem, e uma condição como {@code deletado != true} passaria a liberar tudo.
 *
 * <p>A procura é por nome e erra para o lado da recusa: nas definições da própria tabela vale qualquer citação; nas de
 * outra, um caminho ({@code dono.coluna}) ou o nome solto numa definição que também cita a tabela.</p>
 */
final class ColumnReferences {

    private ColumnReferences() {
    }

    /** O primeiro lugar que cita a coluna, ou {@code null}. */
    static String find(Catalog catalog, Catalog.TableDef table, String column) {
        for (Catalog.DataRuleDef rule : catalog.dataRules()) {
            // a regra vale para qualquer tabela
            if (mentions(rule.predicate(), column, true)) {
                return "DATA RULE " + rule.name();
            }
        }
        for (Catalog.TableDef other : catalog.tables()) {
            boolean own = other.name().equals(table.name());
            String where = findIn(other, table.name(), column, own);
            if (where != null) {
                return where;
            }
        }
        return null;
    }

    private static String findIn(Catalog.TableDef def, String table, String column, boolean own) {
        Statement.Permissions perms = def.permissions();
        if (perms != null) {
            Object[][] clauses = {{"select", perms.select()}, {"create", perms.create()},
                {"update", perms.update()}, {"delete", perms.delete()}};
            for (Object[] clause : clauses) {
                if (cites(clause[1], table, column, own)) {
                    return "PERMISSIONS FOR " + clause[0] + " ON " + def.name();
                }
            }
        }
        for (Expr check : def.checks()) {
            if (cites(check, table, column, own)) {
                return "CHECK ON " + def.name();
            }
        }
        for (Catalog.FieldDef field : def.fields().values()) {
            // as restrições da própria coluna saem junto com ela
            if (!(own && field.name().equals(column)) && cites(field.assertExpr(), table, column, own)) {
                return "ASSERT ON FIELD " + field.name() + " ON " + def.name();
            }
        }
        for (Catalog.EventDef event : def.events().values()) {
            if (cites(event.whenExpr(), table, column, own) || cites(event.then(), table, column, own)) {
                return "EVENT " + event.name() + " ON " + def.name();
            }
        }
        return null;
    }

    private static boolean cites(Object definition, String table, String column, boolean own) {
        return mentions(definition, column, own || mentions(definition, table, true));
    }

    /** Percorre a árvore da definição; com {@code bare}, o nome solto conta, além do passo de um caminho. */
    private static boolean mentions(Object node, String name, boolean bare) {
        if (node instanceof Expr.Ident id) {
            return bare && id.name().equals(name);
        }
        if (node instanceof Expr.Part.Field field) {
            return field.name().equals(name);
        }
        if (node instanceof Collection<?> items) {
            return items.stream().anyMatch(item -> mentions(item, name, bare));
        }
        if (node instanceof Map<?, ?> map) {
            return mentions(map.values(), name, bare);
        }
        if (node instanceof Optional<?> optional) {
            return optional.isPresent() && mentions(optional.get(), name, bare);
        }
        if (node == null || !node.getClass().isRecord()) {
            return false;
        }
        for (var component : node.getClass().getRecordComponents()) {
            try {
                if (mentions(component.getAccessor().invoke(node), name, bare)) {
                    return true;
                }
            } catch (ReflectiveOperationException unreadable) {
                throw new IllegalStateException(unreadable);
            }
        }
        return false;
    }
}
