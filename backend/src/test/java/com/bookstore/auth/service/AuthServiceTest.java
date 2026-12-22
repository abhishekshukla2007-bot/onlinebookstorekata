package com.bookstore.auth.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bookstore.auth.dto.RegisterRequest;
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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

	@Mock
	private UserRepository repository;

	@Mock
	private PasswordEncoder passwordEncoder;

	@InjectMocks
	private AuthService service;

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
