package com.axonbase.core.engine;

import com.axonbase.common.AxonError;
import com.axonbase.common.Messages;
import com.axonbase.core.hlc.HlcTimestamp;
import com.axonbase.value.AxonValue;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Regras do Time Travel que não dependem do armazenamento: duração de retenção e instante inicial do histórico. */
public final class TimeTravelRules {

    /** Nome do comando de controle: há um por banco de dados. */
    public static final String CONTROL_NAME = "timetravel";
    /**
     * Folga entre ligar e o histórico valer. Num cluster o seguidor só registra o histórico depois de reaplicar a
     * definição, e algumas escritas logo depois do comando podem passar antes disso; a folga as deixa fora da janela
     * consultável em vez de dar uma resposta incompleta.
     */
    public static final long GRACE_MS = 5_000L;
    public static final long DEFAULT_RETENTION_MS = 7L * 24 * 3600 * 1000;

    private static final Pattern DURATION = Pattern.compile("(\\d+)\\s*(ms|s|m|h|d|w)?");

    private TimeTravelRules() {
    }

    /** A retenção padrão: {@code AXON_TIME_TRAVEL_RETENTION} (por exemplo {@code 3d}) ou 7 dias. */
    public static long defaultRetention() {
        String env = System.getenv("AXON_TIME_TRAVEL_RETENTION");
        if (env == null || env.isBlank()) {
            return DEFAULT_RETENTION_MS;
        }
        try {
            return parseDuration(env);
        } catch (AxonError invalid) {
            return DEFAULT_RETENTION_MS;
        }
    }

    /** "7d", "12h", "30m", "45s", "500ms", "1w" ou só milissegundos. */
    public static long parseDuration(String text) {
        Matcher match = DURATION.matcher(text.trim().toLowerCase(Locale.ROOT));
        if (!match.matches()) {
            throw new AxonError(-32000, Messages.get("stmt_tt_retention"));
        }
        long amount = Long.parseLong(match.group(1));
        long millis = switch (match.group(2) == null ? "ms" : match.group(2)) {
            case "s" -> amount * 1000L;
            case "m" -> amount * 60_000L;
            case "h" -> amount * 3_600_000L;
            case "d" -> amount * 86_400_000L;
            case "w" -> amount * 604_800_000L;
            default -> amount;
        };
        if (millis <= 0) {
            throw new AxonError(-32000, Messages.get("stmt_tt_retention"));
        }
        return millis;
    }

    /** A retenção dada na instrução: uma duração ou um texto como "7d". */
    public static long retentionOf(AxonValue value) {
        if (value.isDuration()) {
            long millis = value.asDuration().millis();
            if (millis <= 0) {
                throw new AxonError(-32000, Messages.get("stmt_tt_retention"));
            }
            return millis;
        }
        if (value.isString()) {
            return parseDuration(value.asString());
        }
        throw new AxonError(-32000, Messages.get("stmt_tt_retention"));
    }

    /** O primeiro instante em que o histórico recém-ligado vale: a marca d'água mais a folga. */
    public static HlcTimestamp startOf(HlcTimestamp watermark) {
        return new HlcTimestamp(watermark.physical() + GRACE_MS, 0);
    }
}
