package com.bookstore.common.constant;

/**
 * Constants for pagination parameters and defaults.
 */
public final class PaginationConstants {

	/** Lowest permitted zero-based page number. */
	public static final int MIN_PAGE_NUMBER = 0;
	/** Smallest permitted page size. */
	public static final int MIN_PAGE_SIZE = 1;
	/** Largest permitted page size. */
	public static final int MAX_PAGE_SIZE = 100;

	/** Default page number as a request-parameter value. */
	public static final String DEFAULT_PAGE_NUMBER = "0";
	/** Default page size as a request-parameter value. */
	public static final String DEFAULT_PAGE_SIZE = "10";

	//The private constructor prevents unnecessary instantiation of this utility class
	private PaginationConstants() {
	}
}
