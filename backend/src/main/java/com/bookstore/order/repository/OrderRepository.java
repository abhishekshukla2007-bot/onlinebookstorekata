package com.bookstore.order.repository;

import com.bookstore.order.entity.Order;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface OrderRepository
	extends JpaRepository<Order, Long> {

	Optional<Order> findByUserIdAndIdempotencyKey(
		Long userId, String idempotencyKey);

	Optional<Order> findByIdAndUserId(
		Long orderId, Long userId);

	Page<Order> findByUserId(
		Long userId, Pageable pageable);
}
