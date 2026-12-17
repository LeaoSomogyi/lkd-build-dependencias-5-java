package br.com.leaosomogyi.lkd.builddependencias.web;

import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;

import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Correlation id (o mesmo dos posts anteriores).
 * <ul>
 *   <li>Lê {@code X-Correlation-Id}; se ausente ou fora de {@code ^[A-Za-z0-9._-]{1,64}$}, gera um UUID.</li>
 *   <li>Devolve o valor no header da resposta (setado ANTES do chain: vale para 2xx, 4xx e 5xx).</li>
 *   <li>Guarda num atributo da requisição e no MDC (todo log sai com {@code [correlationId]}).</li>
 * </ul>
 * O {@link GlobalExceptionHandler} lê o atributo (com fallback para o MDC) para pôr o {@code correlationId}
 * em todo ProblemDetail.
 * <p>
 * Equivalente .NET: middleware convencional + {@code logger.BeginScope(...)}.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class CorrelationIdFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-Correlation-Id";
    public static final String MDC_KEY = "correlationId";
    public static final String ATTRIBUTE = CorrelationIdFilter.class.getName() + ".correlationId";

    /** Aceita só valores "bem comportados" para não abrir brecha de log injection. */
    private static final Pattern SAFE_VALUE = Pattern.compile("^[A-Za-z0-9._-]{1,64}$");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {

        String correlationId = resolve(request.getHeader(HEADER));

        request.setAttribute(ATTRIBUTE, correlationId);
        response.setHeader(HEADER, correlationId);
        MDC.put(MDC_KEY, correlationId);
        try {
            chain.doFilter(request, response);
        } finally {
            // A thread volta para o pool do Tomcat: sem isso o próximo request herdaria o id.
            MDC.remove(MDC_KEY);
        }
    }

    static String resolve(String incoming) {
        if (incoming != null && SAFE_VALUE.matcher(incoming).matches()) {
            return incoming;
        }
        return UUID.randomUUID().toString();
    }

    /** Correlation id da requisição (atributo), com fallback para o MDC. */
    public static String current(HttpServletRequest request) {
        Object value = request != null ? request.getAttribute(ATTRIBUTE) : null;
        return value != null ? value.toString() : MDC.get(MDC_KEY);
    }
}
