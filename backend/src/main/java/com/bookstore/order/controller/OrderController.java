package com.bookstore.order.controller;

import static com.bookstore.common.constant.PaginationConstants.DEFAULT_PAGE_NUMBER;
import static com.bookstore.common.constant.PaginationConstants.DEFAULT_PAGE_SIZE;
import static com.bookstore.common.constant.PaginationConstants.MAX_PAGE_SIZE;
import static com.bookstore.common.constant.PaginationConstants.MIN_PAGE_NUMBER;
import static com.bookstore.common.constant.PaginationConstants.MIN_PAGE_SIZE;
import static com.bookstore.order.entity.Order.MAX_IDEMPOTENCY_KEY_LENGTH;

import com.bookstore.common.dto.PageResponse;
import com.bookstore.common.exception.InvalidRequestException;
import com.bookstore.order.dto.CheckoutRequest;
import com.bookstore.order.dto.OrderResponse;
import com.bookstore.order.service.CheckoutService;
import com.bookstore.order.service.OrderService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/orders")
@RequiredArgsConstructor
public class OrderController {

	private final CheckoutService checkoutService;
	private final OrderService orderService;

	@PostMapping("/checkout")
	public OrderResponse checkout(@AuthenticationPrincipal Jwt jwt,
			@RequestHeader("Idempotency-Key") @NotBlank @Size(max = MAX_IDEMPOTENCY_KEY_LENGTH) String idempotencyKey,
			@Valid @RequestBody CheckoutRequest request) {
		return checkoutService.checkout(Long.valueOf(jwt.getSubject()), idempotencyKey, request);
	}

	@GetMapping("/{id}")
	public OrderResponse getOrder(@AuthenticationPrincipal Jwt jwt, @PathVariable("id") @Positive Long id) {
		return orderService.getOrder(Long.valueOf(jwt.getSubject()), id);
	}

	@GetMapping
	public PageResponse<OrderResponse> getOrders(@AuthenticationPrincipal Jwt jwt,
			@RequestParam(name = "page", defaultValue = DEFAULT_PAGE_NUMBER) @Min(MIN_PAGE_NUMBER) int page,
			@RequestParam(name = "size", defaultValue = DEFAULT_PAGE_SIZE) @Min(MIN_PAGE_SIZE) @Max(MAX_PAGE_SIZE) int size,
			HttpServletRequest request) {
		String[] sort = request.getParameterValues("sort");
		if (sort != null && (sort.length != 1 || !"createdAt,desc".equalsIgnoreCase(sort[0]))) {
			throw new InvalidRequestException("Orders are sorted by creation time and ID descending");
		}
		return orderService.getOrders(Long.valueOf(jwt.getSubject()),
				PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt", "id")));
	}
}
