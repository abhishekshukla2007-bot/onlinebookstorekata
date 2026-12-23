package com.bookstore.auth.repository;

import com.bookstore.auth.entity.User;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

/**
 * Persistence operations for bookstore customer accounts.
 */
public interface UserRepository extends JpaRepository<User, Long> {

	/**
	 * Looks up an account using its normalized email address.
	 *
	 * @param email normalized email address to find
	 * @return the matching account, or an empty result if none exists
	 */
	Optional<User> findByEmail(String email);

	/**
	 * Checks whether an account already uses the given normalized email.
	 *
	 * @param email normalized email address to check
	 * @return {@code true} if an account uses the email
	 */
	boolean existsByEmail(String email);

	/**
	 * Locks the account until the caller's transaction completes, serializing cart modifications
	 * even when the account does not yet have a cart.
	 *
	 * @param id account ID to lock
	 * @return the matching account, or an empty result if none exists
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("SELECT u FROM User u WHERE u.id = :id")
	Optional<User> findByIdForUpdate(@Param("id") Long id);
}
