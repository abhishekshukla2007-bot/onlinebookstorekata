package com.bookstore.auth.repository;

import com.bookstore.auth.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;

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
}
