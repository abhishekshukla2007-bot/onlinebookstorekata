package com.bookstore.auth.service;

import com.bookstore.auth.exception.DuplicateEmailException;
import com.bookstore.common.exception.InvalidRequestException;
import com.bookstore.auth.dto.RegisterRequest;
import com.bookstore.auth.dto.LoginRequest;
import com.bookstore.auth.dto.LoginResponse;
import com.bookstore.auth.exception.InvalidCredentialsException;
import com.bookstore.auth.dto.RegisterResponse;
import com.bookstore.auth.entity.User;
import com.bookstore.auth.repository.UserRepository;

import org.hibernate.exception.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * Implements account registration and credential-based authentication.
 */
@Service
public class AuthService {

	private static final int MAX_BCRYPT_PASSWORD_BYTES = 72;
	private static final String DUMMY_PASSWORD_HASH = "$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy";
	private static final String EMAIL_UNIQUE_CONSTRAINT = "UK_USERS_EMAIL";
	private static final String UNIQUE_VIOLATION_SQL_STATE = "23505";

	private final UserRepository userRepository;
	private final PasswordEncoder passwordEncoder;
	private final JwtService jwtService;
	private static final Logger log =
		LoggerFactory.getLogger(AuthService.class);

	/**
	 * Creates the service with account persistence, password hashing, and
	 * token-generation dependencies.
	 *
	 * @param userRepository account persistence operations
	 * @param passwordEncoder encoder used to hash and verify passwords
	 */
	public AuthService(
		UserRepository userRepository,
		PasswordEncoder passwordEncoder,
		JwtService jwtService
		) {

		this.userRepository = userRepository;
		this.passwordEncoder = passwordEncoder;
		this.jwtService = jwtService;
	}

	/**
	 * Validates and creates an account, storing only an encoded password.
	 *
	 * @param request requested account details
	 * @return the public details of the newly created account
	 * @throws DuplicateEmailException if the normalized email is already used
	 * @throws InvalidRequestException if the password exceeds the encoder's
	 *         supported UTF-8 length
	 */
	@Transactional
	public RegisterResponse register(RegisterRequest request) {

		String email = normalizeEmail(request.email());

		validatePasswordLength(request.password());

		if (userRepository.existsByEmail(email)) {
			throw new DuplicateEmailException();
		}

		User user = new User(
			request.name().trim(),
			email,
			passwordEncoder.encode(request.password())
		);

		User savedUser;

		try {
			savedUser = userRepository.saveAndFlush(user);
		} catch (DataIntegrityViolationException exception) {
			if (isDuplicateEmailViolation(exception)) {
				log.debug("Registration rejected: duplicate email");
				throw new DuplicateEmailException();
			}

			throw exception;
		}
		log.info("User registration persisted: userId={}",
			savedUser.getId());
		return new RegisterResponse(
			savedUser.getId(),
			savedUser.getName(),
			savedUser.getEmail()
		);
	}


	/**
	 * Trims surrounding whitespace and lowercases an email consistently
	 * regardless of the host machine's locale.
	 *
	 * @param email email address to normalize
	 * @return normalized email address
	 */
	private String normalizeEmail(String email) {
		return email.trim().toLowerCase(Locale.ROOT);
	}

	/**
	 * Enforces BCrypt's maximum supported password input size in UTF-8 bytes.
	 *
	 * @param password plaintext password to validate
	 * @throws InvalidRequestException if the encoded value exceeds 72 bytes
	 */
	private void validatePasswordLength(String password) {
		//Respect BCrypt's password input limit
		if (password.getBytes(StandardCharsets.UTF_8).length > MAX_BCRYPT_PASSWORD_BYTES) {
			throw new InvalidRequestException(
				"Password must not exceed 72 UTF-8 bytes");
		}
	}

	/**
	 * Protect against duplicate Email Violation
	 * @param exception
	 * @return
	 */
	private boolean isDuplicateEmailViolation(
		DataIntegrityViolationException exception) {

		Throwable cause = exception.getCause();

		while (cause != null) {
			if (cause instanceof ConstraintViolationException violation) {

				String constraintName = violation.getConstraintName();

				if (constraintName == null
					|| !UNIQUE_VIOLATION_SQL_STATE.equals(
					violation.getSQLState())) {
					return false;
				}

				String normalizedName = constraintName
					.toUpperCase(Locale.ROOT);

				String actualConstraint = normalizedName
					.split("\\s+", 2)[0];

				return actualConstraint.equals(EMAIL_UNIQUE_CONSTRAINT)
					|| actualConstraint.equals(
					"PUBLIC." + EMAIL_UNIQUE_CONSTRAINT);
			}

			cause = cause.getCause();
		}

		return false;
	}

	@Transactional(readOnly = true)
	public LoginResponse login(LoginRequest request) {

		String email = normalizeEmail(request.email());

		if (request.password()
			.getBytes(StandardCharsets.UTF_8).length > MAX_BCRYPT_PASSWORD_BYTES) {
			throw new InvalidCredentialsException();
		}

		User user = userRepository.findByEmail(email)
			.orElse(null);

		boolean passwordMatches = passwordEncoder.matches(request.password(),
			user == null ? DUMMY_PASSWORD_HASH : user.getPasswordHash());

		if (user == null || !passwordMatches) {
			throw new InvalidCredentialsException();
		}

		log.debug("User authenticated: userId={}", user.getId());
		return jwtService.generateToken(user.getId());
	}
}
