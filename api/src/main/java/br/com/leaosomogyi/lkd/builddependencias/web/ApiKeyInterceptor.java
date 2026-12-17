package br.com.leaosomogyi.lkd.builddependencias.web;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * API Key ({@code X-Api-Key}) nas escritas de {@code /api/products/**} (POST/PUT/DELETE).
 * Registrado em {@link br.com.leaosomogyi.lkd.builddependencias.config.WebConfig}.
 * <p>
 * Lança {@link InvalidApiKeyException}, que cai no {@link GlobalExceptionHandler} (401 ProblemDetail).
 * Igual ao post #1: roda antes do binding/{@code @Valid}, então POST sem chave e com corpo inválido
 * dá 401 aqui e 400 no .NET (diferença conhecida e mantida).
 */
@Component
public class ApiKeyInterceptor implements HandlerInterceptor {

    public static final String HEADER = "X-Api-Key";

    private static final Set<String> WRITE_METHODS = Set.of("POST", "PUT", "DELETE");

    private final byte[] expectedKey;

    public ApiKeyInterceptor(@Value("${app.api-key:lkd-demo-key}") String apiKey) {
        this.expectedKey = apiKey.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!WRITE_METHODS.contains(request.getMethod())) {
            return true;
        }

        String provided = request.getHeader(HEADER);
        if (provided == null || provided.isBlank()) {
            throw new InvalidApiKeyException("Missing " + HEADER + " header.");
        }

        // Comparação em tempo constante (evita timing attack).
        if (!MessageDigest.isEqual(expectedKey, provided.getBytes(StandardCharsets.UTF_8))) {
            throw new InvalidApiKeyException("Invalid " + HEADER + " header.");
        }
        return true;
    }
}
