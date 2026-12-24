package com.bookstore.auth.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.sql.SQLException;
import java.util.Optional;
import java.util.stream.Stream;

import com.bookstore.auth.dto.LoginRequest;
import com.bookstore.auth.dto.LoginResponse;
import com.bookstore.auth.dto.RegisterRequest;
import com.bookstore.auth.exception.InvalidCredentialsException;
import com.bookstore.auth.dto.RegisterResponse;
import com.bookstore.auth.entity.User;
import com.bookstore.auth.exception.DuplicateEmailException;
import com.bookstore.auth.repository.UserRepository;

import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

	@Mock
	private UserRepository repository;

	@Mock
	private PasswordEncoder passwordEncoder;

	@Mock
	private JwtService jwtService;

	@InjectMocks
	private AuthService service;

	@Test
	void logsInWithNormalizedEmail() {
		User user = new User("Alex", "alex@example.com", "hash");
		ReflectionTestUtils.setField(user, "id", 42L);
		when(repository.findByEmail("alex@example.com")).thenReturn(Optional.of(user));
		when(passwordEncoder.matches("password123", "hash")).thenReturn(true);
		LoginResponse expected = new LoginResponse("token", "Bearer", 3600);
		when(jwtService.generateToken(42L)).thenReturn(expected);

		assertEquals(expected, service.login(new LoginRequest("  Alex@Example.COM  ", "password123")));
		verify(repository).findByEmail("alex@example.com");
		verify(jwtService).generateToken(42L);
	}

	@Test
	void rejectsUnknownEmailWithoutGeneratingToken() {
		when(repository.findByEmail("unknown@example.com")).thenReturn(Optional.empty());
		assertThrows(InvalidCredentialsException.class,
				() -> service.login(new LoginRequest("unknown@example.com", "password123")));
		ArgumentCaptor<String> hash = ArgumentCaptor.forClass(String.class);
		verify(passwordEncoder).matches(eq("password123"), hash.capture());
		assertTrue(hash.getValue().matches("\\$2[aby]\\$10\\$[./A-Za-z0-9]{53}"));
		assertFalse(new BCryptPasswordEncoder().matches("password123", hash.getValue()));
		verifyNoInteractions(jwtService);
	}

	@Test
	void rejectsUnknownEmailEvenIfDummyHashMatches() {
		when(repository.findByEmail("unknown@example.com")).thenReturn(Optional.empty());
		when(passwordEncoder.matches(eq("password123"), anyString())).thenReturn(true);

		assertThrows(InvalidCredentialsException.class,
				() -> service.login(new LoginRequest("unknown@example.com", "password123")));

		verify(passwordEncoder).matches(eq("password123"), anyString());
		verifyNoInteractions(jwtService);
	}

	@Test
	void rejectsIncorrectPasswordWithoutGeneratingToken() {
		when(repository.findByEmail("alex@example.com"))
				.thenReturn(Optional.of(new User("Alex", "alex@example.com", "hash")));
		when(passwordEncoder.matches("wrong-password", "hash")).thenReturn(false);
		assertThrows(InvalidCredentialsException.class,
				() -> service.login(new LoginRequest("alex@example.com", "wrong-password")));
		verifyNoInteractions(jwtService);
	}

	@Test
	void registersUserWithEncodedPasswordAndNormalizedEmail() {
		RegisterRequest request = new RegisterRequest("Alex Reader", "  Alex@Example.COM  ", "password123");
		when(repository.existsByEmail("alex@example.com")).thenReturn(false);
		when(passwordEncoder.encode("password123")).thenReturn("encoded-password-hash");
		when(repository.saveAndFlush(any(User.class))).thenAnswer(invocation -> {
			User user = invocation.getArgument(0);
			ReflectionTestUtils.setField(user, "id", 42L);
			return user;
		});

		RegisterResponse response = service.register(request);

		assertEquals(new RegisterResponse(42L, "Alex Reader", "alex@example.com"), response);
		ArgumentCaptor<User> savedUser = ArgumentCaptor.forClass(User.class);
		verify(repository).saveAndFlush(savedUser.capture());
		assertEquals("Alex Reader", savedUser.getValue().getName());
		assertEquals("alex@example.com", savedUser.getValue().getEmail());
		assertEquals("encoded-password-hash", savedUser.getValue().getPasswordHash());
		assertNotEquals(request.password(), savedUser.getValue().getPasswordHash());
		verify(repository).existsByEmail("alex@example.com");
		verify(passwordEncoder).encode(request.password());
	}

	@Test
	void rejectsDuplicateNormalizedEmailWithoutEncodingOrSaving() {
		RegisterRequest request = new RegisterRequest("Alex Reader", "  Alex@Example.COM  ", "password123");
		when(repository.existsByEmail("alex@example.com")).thenReturn(true);

		assertThrows(DuplicateEmailException.class, () -> service.register(request));

		verify(repository).existsByEmail("alex@example.com");
		verify(repository, never()).saveAndFlush(any(User.class));
		verifyNoInteractions(passwordEncoder);
	}

	@ParameterizedTest
	@MethodSource("emailConstraintNames")
	void translatesEmailUniqueViolationsAfterPrecheck(String constraint) {
		when(repository.saveAndFlush(any(User.class))).thenThrow(new DataIntegrityViolationException("save failed",
				new IllegalStateException(new ConstraintViolationException("duplicate",
						new SQLException("duplicate", "23505"), constraint))));

		assertThrows(DuplicateEmailException.class,
				() -> service.register(new RegisterRequest("Alex", "alex@example.com", "password123")));

		verify(repository).existsByEmail("alex@example.com");
		verify(repository).saveAndFlush(any(User.class));
	}

	private static Stream<String> emailConstraintNames() {
		return Stream.of("UK_USERS_EMAIL", "public.uk_users_email",
				"PUBLIC.UK_USERS_EMAIL INDEX PUBLIC.UK_USERS_EMAIL_INDEX_4 ON PUBLIC.USERS(EMAIL)");
	}

	@ParameterizedTest
	@MethodSource("otherIntegrityViolations")
	void preservesOtherIntegrityFailures(String constraint, String sqlState) {
		var failure = new DataIntegrityViolationException("save failed",
				new ConstraintViolationException("constraint", new SQLException("failure", sqlState), constraint));
		when(repository.saveAndFlush(any(User.class))).thenThrow(failure);

		assertSame(failure, assertThrows(DataIntegrityViolationException.class,
				() -> service.register(new RegisterRequest("Alex", "alex@example.com", "password123"))));
	}

	private static Stream<Arguments> otherIntegrityViolations() {
		return Stream.of(
				Arguments.of("UK_USERS_EMAIL", "23502"),
				Arguments.of(null, "23505"),
				Arguments.of("UK_USERS_EMAIL_OTHER", "23505"),
				Arguments.of("PUBLIC.UK_USERS_EMAIL_OTHER INDEX UK_USERS_EMAIL", "23505"),
				Arguments.of("OTHER.UK_USERS_EMAIL", "23505"),
				Arguments.of("OTHER_CONSTRAINT", "23505"));
	}
}
