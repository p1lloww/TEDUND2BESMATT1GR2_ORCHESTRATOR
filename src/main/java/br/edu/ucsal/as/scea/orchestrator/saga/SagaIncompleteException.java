package br.edu.ucsal.as.scea.orchestrator.saga;

/**
 * A step of a saga failed and so did its compensation: the services were left half done and someone must fix
 * them by hand (the known limit of every saga). Answered with 500 and the message for the administrator.
 */
public class SagaIncompleteException extends RuntimeException {

    public SagaIncompleteException(String message, Throwable stepFailure) {
        super(message, stepFailure);
    }
}
