package com.bookstore.order.service;

import com.bookstore.common.dto.PageResponse;
import com.bookstore.order.dto.OrderResponse;
import com.bookstore.order.exception.OrderNotFoundException;
import com.bookstore.order.mapper.OrderMapper;
import com.bookstore.order.repository.OrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class OrderService {

	private final OrderRepository orderRepository;

	public OrderResponse getOrder(Long userId, Long orderId) {

		return orderRepository
			.findByIdAndUserId(orderId, userId)
			.map(OrderMapper::toResponse)
			.orElseThrow(() ->
				new OrderNotFoundException(orderId));
	}

	public PageResponse<OrderResponse> getOrders(
		Long userId, Pageable pageable) {

		Page<OrderResponse> orders = orderRepository
			.findByUserId(userId, pageable)
			.map(OrderMapper::toResponse);

		return new PageResponse<>(
			orders.getContent(),
			orders.getNumber(),
			orders.getSize(),
			orders.getTotalElements(),
			orders.getTotalPages());
	}
}
