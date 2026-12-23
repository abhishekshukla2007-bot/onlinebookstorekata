# Online Bookstore

A Java 21 / Spring Boot REST API for browsing books, managing a cart and checking out. The backend uses Gradle, Spring Data JPA, Spring Security, Flyway and H2.

## Setup

Install JDK 21. From the repository root, start the backend with the local profile and a Base64-encoded JWT signing secret containing at least 32 random bytes. For example, in PowerShell:

```powershell
$bytes = New-Object byte[] 32
$rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
$rng.GetBytes($bytes)
$rng.Dispose()
$env:JWT_SECRET = [Convert]::ToBase64String($bytes)
$env:SPRING_PROFILES_ACTIVE = "local"
Set-Location backend
.\gradlew.bat bootRun
```

The API starts at `http://localhost:8080`. Keep the signing secret stable across restarts if existing tokens need to remain valid. `JWT_ISSUER` defaults to `onlinebookstore` and `JWT_EXPIRY_SECONDS` to `3600`.

The local profile uses an in-memory H2 database and seeds five books. Its data is lost when the application stops. The test profile uses a separate in-memory database and test-only JWT secret.

## API

All paths start with `/api/v1`. Send JSON request bodies with `Content-Type: application/json`. Cart and order endpoints require `Authorization: Bearer <accessToken>` from login.

| Method and path | Purpose | Body / parameters |
|---|---|---|
| `POST /auth/register` | Register | `{"name":"Alex","email":"alex@example.com","password":"password123"}` |
| `POST /auth/login` | Obtain a JWT | `{"email":"alex@example.com","password":"password123"}` |
| `GET /books` | Browse books | `page`, `size`, `sort` |
| `GET /books/{id}` | Get a book | |
| `GET /cart` | Get current user's cart | |
| `POST /cart/items` | Add to cart | `{"bookId":1,"quantity":2}` |
| `PUT /cart/items/{bookId}` | Set quantity | `{"quantity":1}` |
| `DELETE /cart/items/{bookId}` | Remove an item | |
| `POST /orders/checkout` | Checkout cart | `Idempotency-Key` header and `{"paymentMethod":"CARD"}` or `"UPI"` |
| `GET /orders` | List current user's orders | `page`, `size` |
| `GET /orders/{id}` | Get current user's order | |

`GET /actuator/health` is also public. Pages are zero-based, default to size 10, and accept sizes 1-100. Book sorting defaults to `id,asc` and accepts one of `id`, `isbn`, `title`, `author`, `price` or `availableStock`, optionally followed by `,asc` or `,desc`. Order history sorts by creation time and ID descending; the only accepted explicit sort is `createdAt,desc`.

Validation errors return HTTP 400, invalid credentials 401, missing resources 404, and business conflicts such as insufficient stock or an empty cart 409. Errors handled by the application use problem details.

## Architecture and decisions

The `backend` application is organized by feature: authentication, catalogue, cart, order and payment, with shared configuration and error handling. Controllers delegate to transactional services; JPA entities and repositories handle persistence. Flyway manages the schema, and Hibernate validates it at startup.

Passwords are stored as BCrypt hashes; stateless HS256 JWTs protect cart and order routes. Cart changes and checkout serialize per user. Checkout locks books in ID order, refreshes them before validating stock, and stores title and price snapshots in the order. The order, stock deduction and cart clearing occur in one database transaction.

Checkout requires a nonblank idempotency key of at most 100 characters, scoped to the user. Reusing a key with the same payment method returns the existing order; reusing it with a different method returns 409. Cart changes do not reserve stock.

## Testing

From `backend`, run `.\gradlew.bat check` on Windows or `./gradlew check` on Unix-like systems. This runs the unit and integration tests and verifies at least 90% overall line coverage with JaCoCo. The tests cover authentication, persistence, cart and order isolation, checkout concurrency and rollback.

## Known limitations

- CARD and UPI payments are simulations; no payment provider is contacted or money charged. A real external payment integration would need payment/transaction failure reconciliation.
- The local database is ephemeral; there is no production database configuration in the repository.
- Registration reveals whether an email is already registered through its duplicate-email response.
- The V6 migration adds required order columns without backfilling existing rows, so upgrading a database that already contains orders requires a migration strategy.
