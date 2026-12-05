package com.ahtracker.api;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Turns exceptions into clean HTTP error responses, in one place, so controllers
 * stay focused on the happy path.
 *
 * ProblemDetail is the standard JSON error format (RFC 9457):
 *   {"status": 404, "title": "Not Found", "detail": "No price data for item 123", ...}
 * Bad input (e.g. days=500) is turned into a 400 ProblemDetail by Spring itself,
 * because spring.mvc.problemdetails.enabled=true in application.yml.
 */
@RestControllerAdvice
public class ApiExceptionHandler {

    @ExceptionHandler(ItemNotFoundException.class)
    public ProblemDetail handleNotFound(ItemNotFoundException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
    }
}
