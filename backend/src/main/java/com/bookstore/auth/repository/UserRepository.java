package com.bookstore.auth.repository;

import java.util.Optional;

import com.bookstore.auth.entity.User;

import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, Long> {

	Optional<User> findByEmail(String email);
}
