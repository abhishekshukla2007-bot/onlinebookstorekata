package com.bookstore.auth.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bookstore.auth.dto.RegisterRequest;
import java.util.Optional;

import com.bookstore.auth.dto.LoginRequest;
import com.bookstore.auth.dto.LoginResponse;
import com.bookstore.auth.exception.InvalidCredentialsException;
import com.bookstore.auth.dto.RegisterResponse;
import com.bookstore.auth.entity.User;
import com.bookstore.auth.exception.DuplicateEmailException;
import com.bookstore.auth.repository.UserRepository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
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
}
