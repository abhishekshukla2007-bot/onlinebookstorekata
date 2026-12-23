package com.bookstore.auth.exception;

/**
 * Indicates that registration was attempted with an email already in use.
 */
public class DuplicateEmailException
	extends RuntimeException {

	public DuplicateEmailException() {
		super("An account with this email already exists");
	}
}
