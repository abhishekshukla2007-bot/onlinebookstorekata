package com.bookstore.common.exception;

import java.util.ArrayList;
import java.util.List;

import com.bookstore.catalogue.exception.BookNotFoundException;
import com.bookstore.auth.exception.DuplicateEmailException;
import com.bookstore.auth.exception.InvalidCredentialsException;
import com.bookstore.cart.exception.CartItemNotFoundException;
import com.bookstore.catalogue.exception.InsufficientStockException;
import com.bookstore.order.exception.EmptyCartException;
import com.bookstore.order.exception.IdempotencyConflictException;
import com.bookstore.order.exception.OrderNotFoundException;
import com.bookstore.order.exception.PaymentFailedException;

import jakarta.validation.ConstraintViolationException;

import org.springframework.beans.TypeMismatchException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.validation.method.ParameterErrors;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

	@ExceptionHandler(InvalidCredentialsException.class)
	public ProblemDetail invalidCredentials() {
		return problem(HttpStatus.UNAUTHORIZED, "Invalid credentials", "Invalid credentials.");
	}

	@ExceptionHandler(DuplicateEmailException.class)
	public ProblemDetail duplicateEmail() {
		return problem(HttpStatus.CONFLICT, "Duplicate email", "An account with this email already exists.");
	}

	@ExceptionHandler(BookNotFoundException.class)
	public ProblemDetail bookNotFound() {
		return problem(HttpStatus.NOT_FOUND, "Book not found", "The requested book was not found.");
	}

	@ExceptionHandler(InsufficientStockException.class)
	public ProblemDetail insufficientStock() {
		return problem(HttpStatus.CONFLICT, "Insufficient stock", "The requested quantity is not available.");
	}

	@ExceptionHandler(CartItemNotFoundException.class)
	public ProblemDetail cartItemNotFound() {
		return problem(HttpStatus.NOT_FOUND, "Cart item not found", "The requested cart item was not found.");
	}

	@ExceptionHandler(OrderNotFoundException.class)
	public ProblemDetail orderNotFound() {
		return problem(HttpStatus.NOT_FOUND, "Order not found", "The requested order was not found.");
	}

	@ExceptionHandler(EmptyCartException.class)
	public ProblemDetail emptyCart() {
		return problem(HttpStatus.CONFLICT, "Empty cart", "The cart is empty.");
	}

	@ExceptionHandler(PaymentFailedException.class)
	public ProblemDetail paymentFailed() {
		return problem(HttpStatus.CONFLICT, "Payment failed", "The payment could not be completed.");
	}

	@ExceptionHandler(IdempotencyConflictException.class)
	public ProblemDetail idempotencyConflict() {
		return problem(HttpStatus.CONFLICT, "Idempotency conflict",
				"The idempotency key conflicts with an existing request.");
	}

	@ExceptionHandler(ConstraintViolationException.class)
	public ProblemDetail constraintViolation() {
		return invalidRequest();
	}

	@ExceptionHandler(InvalidRequestException.class)
	public ProblemDetail invalidRequestException() {
		return invalidRequest();
	}

	@Override
	protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
			HttpStatusCode status, WebRequest request) {
		if (status.value() == HttpStatus.BAD_REQUEST.value()
				&& (ex instanceof MethodArgumentNotValidException
				|| ex instanceof HandlerMethodValidationException
				|| ex instanceof TypeMismatchException
				|| ex instanceof MissingServletRequestParameterException
				|| ex instanceof HttpMessageNotReadableException
				|| ex instanceof ErrorResponseException)) {
			ProblemDetail response = invalidRequest();
			List<FieldValidationError> errors = new ArrayList<>();
			if (ex instanceof MethodArgumentNotValidException validation) {
				addFieldErrors(errors, validation.getBindingResult().getFieldErrors());
			}
			else if (ex instanceof HandlerMethodValidationException validation) {
				validation.getParameterValidationResults().stream()
						.filter(result -> result.getMethodParameter().hasParameterAnnotation(RequestBody.class))
						.filter(ParameterErrors.class::isInstance)
						.map(ParameterErrors.class::cast)
						.forEach(result -> addFieldErrors(errors, result.getFieldErrors()));
			}
			if (!errors.isEmpty()) {
				response.setProperty("errors", errors);
			}
			body = response;
		}
		else if (ex instanceof ErrorResponseException) {
			body = problem(status, "Request failed", "The request could not be completed.");
		}
		return super.handleExceptionInternal(ex, body, headers, status, request);
	}

	private static void addFieldErrors(List<FieldValidationError> errors, List<FieldError> fieldErrors) {
		for (FieldError error : fieldErrors) {
			String message = error.isBindingFailure() || error.getDefaultMessage() == null
					? "Invalid value" : error.getDefaultMessage();
			errors.add(new FieldValidationError(error.getField(), message));
		}
	}

	private static ProblemDetail invalidRequest() {
		return problem(HttpStatus.BAD_REQUEST, "Invalid request", "One or more request values are invalid.");
	}

	private static ProblemDetail problem(HttpStatusCode status, String title, String detail) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
		problem.setTitle(title);
		return problem;
	}

	private record FieldValidationError(String field, String message) {
	}
}
