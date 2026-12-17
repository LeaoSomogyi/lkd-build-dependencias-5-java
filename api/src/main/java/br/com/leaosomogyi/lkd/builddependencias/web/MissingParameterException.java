package br.com.leaosomogyi.lkd.builddependencias.web;

/** Query parameter obrigatório ausente ou em branco. Vira 400 "Missing parameter" no {@link GlobalExceptionHandler}. */
public class MissingParameterException extends RuntimeException {

    public MissingParameterException(String parameter) {
        super("Query parameter '" + parameter + "' is required.");
    }
}
