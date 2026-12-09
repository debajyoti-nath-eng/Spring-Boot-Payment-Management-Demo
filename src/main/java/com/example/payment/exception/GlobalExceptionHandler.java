/*
 * Copyright 2026 Debajyoti Nath
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.example.payment.exception;

import com.example.payment.config.CorrelationIdFilter;
import jakarta.validation.ConstraintViolationException;
import java.net.URI;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.lang.NonNull;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Central error handling: turns every exception into an <b>RFC 9457 {@link ProblemDetail}</b> body with
 * {@code Content-Type: application/problem+json}.
 *
 * <p><b>Spring feature: {@code @ControllerAdvice}.</b> {@link RestControllerAdvice} is
 * {@code @ControllerAdvice} + {@code @ResponseBody}: its {@code @ExceptionHandler} methods apply to every
 * controller, so controllers contain no try/catch blocks.</p>
 *
 * <p><b>Spring feature: {@link ResponseEntityExceptionHandler}.</b> The base class already maps Spring MVC's
 * own exceptions (malformed JSON, unsupported media type, missing header or parameter, 405 ...) to
 * ProblemDetail. Two of its methods are overridden to list the invalid fields.</p>
 *
 * <table>
 *   <caption>Status codes produced</caption>
 *   <tr><th>Exception</th><th>Status</th><th>type</th></tr>
 *   <tr><td>{@link ResourceNotFoundException}</td><td>404</td><td>not-found</td></tr>
 *   <tr><td>{@link ConflictException}, optimistic/pessimistic lock failure, constraint violation</td><td>409</td><td>conflict ...</td></tr>
 *   <tr><td>{@link InvalidPaymentStateException}</td><td>409</td><td>invalid-payment-state</td></tr>
 *   <tr><td>{@link InvalidReferenceException}, {@link IdempotencyConflictException}</td><td>422</td><td>...</td></tr>
 *   <tr><td>{@link PaymentDeclinedException}</td><td>402</td><td>payment-declined</td></tr>
 *   <tr><td>{@link PreconditionFailedException}</td><td>412</td><td>precondition-failed</td></tr>
 *   <tr><td>{@link PreconditionRequiredException}</td><td>428</td><td>precondition-required</td></tr>
 *   <tr><td>validation errors, {@link InvalidRequestException}</td><td>400</td><td>validation-error, invalid-request</td></tr>
 *   <tr><td>anything else</td><td>500</td><td>internal-error</td></tr>
 * </table>
 *
 * <p><b>Security:</b> clients never see stack traces, SQL, class names or library messages, only messages
 * written for clients by this project's own exceptions. Unexpected errors are logged in full on the server
 * with the correlation id, and the client gets a generic 500 carrying the same id.</p>
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    /** Creates the handler; instantiated by Spring. */
    public GlobalExceptionHandler() {
        // no state to initialise
    }

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);
    private static final String TYPE_PREFIX = "urn:problem-type:";

    /**
     * One invalid field or parameter in a 400 response.
     *
     * @param field   field or parameter name, e.g. {@code amount}
     * @param message what is wrong with it
     */
    public record FieldViolation(String field, String message) {
    }

    /**
     * 404 for unknown ids.
     *
     * @param ex the exception
     * @return ProblemDetail with status 404
     */
    @ExceptionHandler(ResourceNotFoundException.class)
    public ProblemDetail handleNotFound(ResourceNotFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, "not-found", "Resource not found", ex.getMessage());
    }

    /**
     * 409 for business conflicts.
     *
     * @param ex the exception
     * @return ProblemDetail with status 409
     */
    @ExceptionHandler(ConflictException.class)
    public ProblemDetail handleConflict(ConflictException ex) {
        return problem(HttpStatus.CONFLICT, "conflict", "Conflict", ex.getMessage());
    }

    /**
     * 409 for a payment action that is not allowed in the current status.
     *
     * @param ex the exception
     * @return ProblemDetail with status 409
     */
    @ExceptionHandler(InvalidPaymentStateException.class)
    public ProblemDetail handleInvalidState(InvalidPaymentStateException ex) {
        return problem(HttpStatus.CONFLICT, "invalid-payment-state", "Invalid payment state", ex.getMessage());
    }

    /**
     * 422 for references to missing or unusable resources inside a request body.
     *
     * @param ex the exception
     * @return ProblemDetail with status 422
     */
    @ExceptionHandler(InvalidReferenceException.class)
    public ProblemDetail handleInvalidReference(InvalidReferenceException ex) {
        return problem(HttpStatus.UNPROCESSABLE_ENTITY, "invalid-reference", "Invalid reference", ex.getMessage());
    }

    /**
     * 422 when an Idempotency-Key is reused with a different body.
     *
     * @param ex the exception
     * @return ProblemDetail with status 422
     */
    @ExceptionHandler(IdempotencyConflictException.class)
    public ProblemDetail handleIdempotencyConflict(IdempotencyConflictException ex) {
        return problem(HttpStatus.UNPROCESSABLE_ENTITY, "idempotency-key-reused", "Idempotency key reused",
                ex.getMessage());
    }

    /**
     * 402 when the card network declines.
     *
     * @param ex the exception
     * @return ProblemDetail with status 402
     */
    @ExceptionHandler(PaymentDeclinedException.class)
    public ProblemDetail handleDeclined(PaymentDeclinedException ex) {
        return problem(HttpStatus.PAYMENT_REQUIRED, "payment-declined", "Payment declined", ex.getMessage());
    }

    /**
     * 412 when {@code If-Match} does not match the current ETag.
     *
     * @param ex the exception
     * @return ProblemDetail with status 412
     */
    @ExceptionHandler(PreconditionFailedException.class)
    public ProblemDetail handlePreconditionFailed(PreconditionFailedException ex) {
        return problem(HttpStatus.PRECONDITION_FAILED, "precondition-failed", "Precondition failed", ex.getMessage());
    }

    /**
     * 428 when a conditional update is sent without {@code If-Match}.
     *
     * @param ex the exception
     * @return ProblemDetail with status 428
     */
    @ExceptionHandler(PreconditionRequiredException.class)
    public ProblemDetail handlePreconditionRequired(PreconditionRequiredException ex) {
        return problem(HttpStatus.PRECONDITION_REQUIRED, "precondition-required", "Precondition required",
                ex.getMessage());
    }

    /**
     * 400 for semantically invalid requests.
     *
     * @param ex the exception
     * @return ProblemDetail with status 400
     */
    @ExceptionHandler(InvalidRequestException.class)
    public ProblemDetail handleInvalidRequest(InvalidRequestException ex) {
        return problem(HttpStatus.BAD_REQUEST, "invalid-request", "Invalid request", ex.getMessage());
    }

    /**
     * 409 when a pessimistic lock could not be obtained within the lock timeout. The client may retry.
     *
     * @param ex the exception
     * @return ProblemDetail with status 409
     */
    @ExceptionHandler(PessimisticLockingFailureException.class)
    public ProblemDetail handlePessimisticLock(PessimisticLockingFailureException ex) {
        log.info("Pessimistic lock not acquired: {}", ex.getClass().getSimpleName());
        return problem(HttpStatus.CONFLICT, "lock-timeout", "Resource busy",
                "The payment is being changed by another request. Retry shortly.");
    }

    /**
     * 409 when {@code @Version} optimistic locking detects a concurrent update.
     *
     * @param ex the exception (its message names internal classes, so it is not returned)
     * @return ProblemDetail with status 409
     */
    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    public ProblemDetail handleOptimisticLock(ObjectOptimisticLockingFailureException ex) {
        log.info("Optimistic locking conflict on {}", ex.getPersistentClassName());
        return problem(HttpStatus.CONFLICT, "concurrent-modification", "Concurrent modification",
                "The resource was changed by another request. Fetch it again and retry.");
    }

    /**
     * 409 when a database constraint (unique key, foreign key, check) rejects the change, e.g. two requests
     * racing with the same Idempotency-Key. The SQL error is logged, never returned.
     *
     * @param ex the exception
     * @return ProblemDetail with status 409
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail handleDataIntegrity(DataIntegrityViolationException ex) {
        log.warn("Data integrity violation: {}", ex.getMostSpecificCause().getClass().getSimpleName());
        return problem(HttpStatus.CONFLICT, "data-integrity", "Data integrity violation",
                "The change conflicts with existing data. If you retried a request, repeat it with the same "
                        + "Idempotency-Key to get the original result.");
    }

    /**
     * 400 for constraint violations raised outside Spring MVC's own argument validation.
     *
     * @param ex the exception
     * @return ProblemDetail with status 400 and an {@code errors} list
     */
    @ExceptionHandler(ConstraintViolationException.class)
    public ProblemDetail handleConstraintViolation(ConstraintViolationException ex) {
        List<FieldViolation> errors = ex.getConstraintViolations().stream()
                .map(v -> new FieldViolation(lastNode(v.getPropertyPath().toString()), v.getMessage()))
                .sorted(Comparator.comparing(FieldViolation::field))
                .toList();
        return validationProblem(errors);
    }

    /**
     * 400 when Spring Data cannot parse the {@code sort} / {@code page} / {@code size} parameters.
     *
     * <p>Spring Data's sort resolver URL-decodes the {@code sort} value a second time, so a value with a stray
     * {@code %} (for example {@code sort=%SYSTEMROOT%}) throws {@link IllegalArgumentException} before the
     * controller runs. That is the client's mistake, not a server error. Any other
     * {@code IllegalArgumentException} is still a bug and falls through to the generic 500 handler.</p>
     *
     * @param ex the exception
     * @return ProblemDetail with status 400, or the generic 500 for exceptions not raised by Spring Data web
     */
    @ExceptionHandler(IllegalArgumentException.class)
    public ProblemDetail handleIllegalArgument(IllegalArgumentException ex) {
        for (StackTraceElement frame : ex.getStackTrace()) {
            if (frame.getClassName().startsWith("org.springframework.data.web.")) {
                return problem(HttpStatus.BAD_REQUEST, "invalid-request", "Invalid request",
                        "The sort or paging parameters are malformed, e.g. sort=amount,desc");
            }
        }
        return handleUnexpected(ex);
    }

    /**
     * 500 for anything unexpected. Full details go to the server log only.
     *
     * @param ex the exception
     * @return generic ProblemDetail with status 500
     */
    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpected(Exception ex) {
        log.error("Unexpected error", ex);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "internal-error", "Internal server error",
                "An unexpected error occurred. Quote the correlationId when reporting it.");
    }

    /**
     * 400 for {@code @Valid}/{@code @Validated @RequestBody} failures, with one entry per invalid field.
     */
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(@NonNull MethodArgumentNotValidException ex,
                                                                  @NonNull HttpHeaders headers,
                                                                  @NonNull HttpStatusCode status,
                                                                  @NonNull WebRequest request) {
        List<FieldViolation> errors = new ArrayList<>();
        for (FieldError fe : ex.getBindingResult().getFieldErrors()) {
            errors.add(new FieldViolation(fe.getField(), fe.getDefaultMessage()));
        }
        ex.getBindingResult().getGlobalErrors()
                .forEach(ge -> errors.add(new FieldViolation(ge.getObjectName(), ge.getDefaultMessage())));
        errors.sort(Comparator.comparing(FieldViolation::field).thenComparing(FieldViolation::message));
        return ResponseEntity.badRequest().body(validationProblem(errors));
    }

    /**
     * 400 for constraint annotations on {@code @RequestParam}/{@code @PathVariable}/{@code @RequestHeader}
     * (Spring MVC's built-in method validation).
     */
    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(@NonNull HandlerMethodValidationException ex,
                                                                            @NonNull HttpHeaders headers,
                                                                            @NonNull HttpStatusCode status,
                                                                            @NonNull WebRequest request) {
        List<FieldViolation> errors = new ArrayList<>();
        ex.getParameterValidationResults().forEach(result -> {
            String name = result.getMethodParameter().getParameterName();
            for (MessageSourceResolvable error : result.getResolvableErrors()) {
                // Errors inside a @RequestBody object are FieldErrors: report the field, not the parameter.
                String field = error instanceof FieldError fe ? fe.getField() : name;
                errors.add(new FieldViolation(field, error.getDefaultMessage()));
            }
        });
        errors.sort(Comparator.comparing(FieldViolation::field));
        return ResponseEntity.badRequest().body(validationProblem(errors));
    }

    /**
     * Adds the timestamp and correlation id to ProblemDetails created by the base class as well.
     */
    @Override
    protected ResponseEntity<Object> createResponseEntity(Object body, @NonNull HttpHeaders headers,
                                                          @NonNull HttpStatusCode statusCode,
                                                          @NonNull WebRequest request) {
        if (body instanceof ProblemDetail pd) {
            decorate(pd);
        }
        return super.createResponseEntity(body, headers, statusCode, request);
    }

    private ProblemDetail validationProblem(List<FieldViolation> errors) {
        ProblemDetail pd = problem(HttpStatus.BAD_REQUEST, "validation-error", "Validation failed",
                "The request contains " + errors.size() + " invalid value(s).");
        pd.setProperty("errors", errors);
        return pd;
    }

    private static ProblemDetail problem(HttpStatus status, String type, String title, String detail) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, detail);
        pd.setType(URI.create(TYPE_PREFIX + type));
        pd.setTitle(title);
        decorate(pd);
        return pd;
    }

    private static void decorate(ProblemDetail pd) {
        pd.setProperty("timestamp", Instant.now().toString());
        String correlationId = MDC.get(CorrelationIdFilter.MDC_KEY);
        if (correlationId != null) {
            pd.setProperty("correlationId", correlationId);
        }
    }

    private static String lastNode(String path) {
        int dot = path.lastIndexOf('.');
        return dot >= 0 ? path.substring(dot + 1) : path;
    }
}
