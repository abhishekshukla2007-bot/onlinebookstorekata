package com.bookstore.order.entity;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import com.bookstore.auth.entity.User;
import com.bookstore.order.enums.OrderStatus;
import com.bookstore.payment.enums.PaymentMethod;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

@Entity
@Table(
	name = "orders",
	uniqueConstraints = @UniqueConstraint(
		name = "UK_ORDERS_USER_IDEMPOTENCY_KEY",
		columnNames = {"user_id", "idempotency_key"}
	)
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Order {

	public static final int MAX_IDEMPOTENCY_KEY_LENGTH = 100;

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "user_id", nullable = false, updatable = false)
	private User user;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, updatable = false)
	private OrderStatus status;

	@Enumerated(EnumType.STRING)
	@Column(name = "payment_method", nullable = false, updatable = false)
	private PaymentMethod paymentMethod;

	@Column(name = "payment_reference",
		nullable = false, updatable = false, length = 100)
	private String paymentReference;

	@Column(name = "idempotency_key",
		nullable = false, updatable = false, length = MAX_IDEMPOTENCY_KEY_LENGTH)
	private String idempotencyKey;

	@Column(name = "total_amount",
		nullable = false, updatable = false,
		precision = 19, scale = 2)
	private BigDecimal totalAmount;

	@CreationTimestamp
	@Column(name = "created_at",
		nullable = false, updatable = false)
	private Instant createdAt;

	@OneToMany(mappedBy = "order", cascade = CascadeType.ALL)
	private List<OrderItem> items = new ArrayList<>();

	@Builder
	private Order(User user, PaymentMethod paymentMethod, String paymentReference, String idempotencyKey,
			List<OrderItem> items) {
		if (user == null || paymentMethod == null || paymentReference == null || paymentReference.isBlank()
				|| paymentReference.length() > 100 || idempotencyKey == null || idempotencyKey.isBlank()
				|| idempotencyKey.length() > MAX_IDEMPOTENCY_KEY_LENGTH || items == null || items.isEmpty()
				|| items.stream().anyMatch(item -> item == null || item.getOrder() != null)
				|| items.stream().distinct().count() != items.size()) {
			throw new IllegalArgumentException("Order requires a user, payment details, idempotency key and unattached items");
		}
		this.user = user;
		this.status = OrderStatus.CONFIRMED;
		this.paymentMethod = paymentMethod;
		this.paymentReference = paymentReference;
		this.idempotencyKey = idempotencyKey;
		items.forEach(this::addItem);
		this.totalAmount = calculateTotal();
	}

	private void addItem(OrderItem item) {
		if (item == null || item.getOrder() != null) {
			throw new IllegalArgumentException("Order item must be unattached");
		}
		item.attachTo(this);
		items.add(item);
	}

	public List<OrderItem> getItems() {
		return List.copyOf(items);
	}

	private BigDecimal calculateTotal() {
		return items.stream()
			.map(OrderItem::calculateSubtotal)
			.reduce(BigDecimal.ZERO, BigDecimal::add);
	}
}
