package br.com.leaosomogyi.lkd.builddependencias.web;

/**
 * Lançada pelo {@link ApiKeyInterceptor} quando o header X-Api-Key está ausente ou errado.
 * Vira 401 ProblemDetail no {@link GlobalExceptionHandler}.
 */
public class InvalidApiKeyException extends RuntimeException {

    public InvalidApiKeyException(String message) {
        super(message);
    }
}
