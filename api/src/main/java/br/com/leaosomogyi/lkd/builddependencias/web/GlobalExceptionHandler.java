package br.com.leaosomogyi.lkd.builddependencias.web;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import br.com.leaosomogyi.lkd.builddependencias.service.DependencyNotFoundException;
import br.com.leaosomogyi.lkd.builddependencias.service.ProductNotFoundException;
import jakarta.servlet.http.HttpServletRequest;

/**
 * Exceções -> ProblemDetail (RFC 9457), com a extensão {@code correlationId}.
 * <p>
 * Peça 3 ("por que este pacote está aqui?"): {@link DependencyNotFoundException} vira 404 e
 * {@link MissingParameterException} vira 400, com os mesmos textos do repo .NET.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private static final URI ABOUT_BLANK = URI.create("about:blank");

    /** Mesmos "type" que o ASP.NET Core usa por padrão (seções da RFC 9110). */
    private static final Map<Integer, String> TYPES = Map.of(
            400, "https://tools.ietf.org/html/rfc9110#section-15.5.1",
            401, "https://tools.ietf.org/html/rfc9110#section-15.5.2",
            403, "https://tools.ietf.org/html/rfc9110#section-15.5.4",
            404, "https://tools.ietf.org/html/rfc9110#section-15.5.5",
            405, "https://tools.ietf.org/html/rfc9110#section-15.5.6",
            406, "https://tools.ietf.org/html/rfc9110#section-15.5.7",
            409, "https://tools.ietf.org/html/rfc9110#section-15.5.10",
            415, "https://tools.ietf.org/html/rfc9110#section-15.5.16",
            500, "https://tools.ietf.org/html/rfc9110#section-15.6.1");

    // ---------------------------------------------------------------------------------------------
    // Exceções da aplicação
    // ---------------------------------------------------------------------------------------------

    @ExceptionHandler(ProductNotFoundException.class)
    public ResponseEntity<ProblemDetail> handleProductNotFound(ProductNotFoundException ex,
                                                               HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
        problem.setTitle("Product not found");
        return build(problem, request);
    }

    @ExceptionHandler(DependencyNotFoundException.class)
    public ResponseEntity<ProblemDetail> handleDependencyNotFound(DependencyNotFoundException ex,
                                                                  HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
        problem.setTitle("Dependency not found");
        return build(problem, request);
    }

    @ExceptionHandler(MissingParameterException.class)
    public ResponseEntity<ProblemDetail> handleMissingParameter(MissingParameterException ex,
                                                                HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
        problem.setTitle("Missing parameter");
        return build(problem, request);
    }

    @ExceptionHandler(InvalidApiKeyException.class)
    public ResponseEntity<ProblemDetail> handleInvalidApiKey(InvalidApiKeyException ex,
                                                             HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, ex.getMessage());
        problem.setTitle("Unauthorized");
        return build(problem, request);
    }

    /** "Pega-tudo": qualquer exceção não prevista vira 500 sem vazar detalhes internos. */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> handleUnexpected(Exception ex, HttpServletRequest request) {
        log.error("Unhandled exception on {} {}", request.getMethod(), request.getRequestURI(), ex);

        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR,
                "An unexpected error occurred.");
        problem.setTitle("Internal Server Error");
        return build(problem, request);
    }

    // ---------------------------------------------------------------------------------------------
    // Ganchos do ResponseEntityExceptionHandler (exceções do próprio Spring MVC)
    // ---------------------------------------------------------------------------------------------

    /** Bean Validation no @RequestBody (POST e PUT) -> 400 com o mapa {@code errors: { campo: [mensagens] }}. */
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
                                                                  HttpHeaders headers,
                                                                  HttpStatusCode status,
                                                                  WebRequest request) {
        Map<String, List<String>> errors = new TreeMap<>();
        for (FieldError fieldError : ex.getBindingResult().getFieldErrors()) {
            errors.computeIfAbsent(fieldError.getField(), key -> new ArrayList<>())
                    .add(fieldError.getDefaultMessage());
        }

        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, "See the 'errors' field for details.");
        problem.setTitle("One or more validation errors occurred.");
        problem.setProperty("errors", errors);

        return handleExceptionInternal(ex, problem, headers, status, request);
    }

    /** Ponto único por onde passam todas as respostas montadas pela classe base. */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex,
                                                             Object body,
                                                             HttpHeaders headers,
                                                             HttpStatusCode statusCode,
                                                             WebRequest request) {
        ResponseEntity<Object> response = super.handleExceptionInternal(ex, body, headers, statusCode, request);
        if (response != null && response.getBody() instanceof ProblemDetail problem) {
            HttpServletRequest servletRequest = (request instanceof ServletWebRequest swr) ? swr.getRequest() : null;
            enrich(problem, servletRequest);
        }
        return response;
    }

    // ---------------------------------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------------------------------

    private ResponseEntity<ProblemDetail> build(ProblemDetail problem, HttpServletRequest request) {
        enrich(problem, request);
        return ResponseEntity.status(problem.getStatus()).body(problem);
    }

    private void enrich(ProblemDetail problem, HttpServletRequest request) {
        if (problem.getType() == null || ABOUT_BLANK.equals(problem.getType())) {
            String type = TYPES.get(problem.getStatus());
            if (type != null) {
                problem.setType(URI.create(type));
            }
        }
        if (request != null && problem.getInstance() == null) {
            try {
                problem.setInstance(URI.create(request.getRequestURI()));
            } catch (IllegalArgumentException ignored) {
                // path com caracteres que não formam uma URI válida: segue sem "instance"
            }
        }
        String correlationId = CorrelationIdFilter.current(request);
        if (correlationId != null) {
            problem.setProperty("correlationId", correlationId);
        }
    }
}
