package br.edu.ucsal.as.scea.orchestrator.saga;

import br.edu.ucsal.as.scea.shared.web.error.ApiError;
import br.edu.ucsal.as.scea.shared.web.error.GlobalExceptionHandler;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** A saga left half done (its compensation failed): 500 with the message for the administrator. */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
class SagaErrorHandler {

    @ExceptionHandler(SagaIncompleteException.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    ApiError incomplete(SagaIncompleteException error, HttpServletRequest request) {
        return GlobalExceptionHandler.error(HttpStatus.INTERNAL_SERVER_ERROR, error.getMessage(), request, List.of());
    }
}
