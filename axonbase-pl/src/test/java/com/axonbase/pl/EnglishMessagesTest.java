package com.axonbase.pl;

import com.axonbase.common.Messages;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.parallel.Isolated;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Com o idioma em inglês, os erros do AxonPL saem em inglês. */
@Isolated
class EnglishMessagesTest {

    private String previous;

    @BeforeEach
    void english() {
        previous = Messages.language();
        Messages.setLanguage("en");
    }

    @AfterEach
    void restore() {
        Messages.setLanguage(previous);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "return 1.0 / 0           | float division by zero",
        "return 1 // 0            | integer division or modulo by zero",
        "return nada              | name 'nada' is not defined",
        "return [1][5]            | list index out of range",
        "return 1 + 'a'           | unsupported operand types for",
        "return len(1)            | object of type 'int' has no len()",
        "return int('x')          | invalid literal for int()",
        "return {}.nada           | has no attribute 'nada'",
        "return '{'.format(1)     | unmatched '{' in the format string",
        "return round(1, 2, 3)    | round() expects 1 to 2 argument(s), but got 3",
    })
    void runtimeErrorsAreEnglish(String body, String expected) {
        String message = Pl.erro("def main():\n    " + body + "\n").getMessage();

        assertTrue(message.contains(expected), message);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "return (          | not closed",
        "class A: pass     | is not supported in AxonPL 1.0",
        "return 1 +        | invalid syntax",
        "@dec              | decorator syntax (@) is not supported",
    })
    void syntaxErrorsAreEnglish(String body, String expected) {
        String message = syntaxMessage("def main():\n    " + body + "\n");

        assertTrue(message.startsWith("SyntaxError: Syntax error on line "), message);
        assertTrue(message.contains(expected), message);
    }

    private static String syntaxMessage(String source) {
        try {
            PlCompiler.compile(source, "teste.py");
        } catch (PlSyntaxError e) {
            return e.getMessage();
        }
        throw new AssertionError("era esperado um erro de sintaxe");
    }
}
