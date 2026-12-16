# Independent Makers Marketplace API

Spring Boot REST API for an independent makers marketplace supporting product discovery, cart management, stock-safe checkout, order tracking, seller fulfilment, in-app notifications, and product photo uploads.

## Key Features & Business Rules

- **Authentication & Authorization**: Stateless JWT authentication (`BCrypt` password hashing) with `SHOPPER` and `SELLER` roles and strict backend resource ownership checks.
- **Product Discovery**: Sellers manage `DRAFT`, `PUBLISHED`, and `ARCHIVED` listings with category, server-side price, nonnegative stock, and photo uploads (`/api/seller/products/{id}/photo`). Public catalog (`/api/products`) exposes only `PUBLISHED` listings with category, price range (`minPrice`/`maxPrice`), keyword (`q`), and pagination filters.
- **Cart Management**: Shoppers manage their own cart with positive quantities (`>= 1`). Adding an item to a cart **never reserves or decrements stock**.
- **Stock-Safe Checkout**:
  - One seller per checkout (automatic when cart holds one seller; pass `sellerId` when cart holds items from multiple sellers).
  - Server-side price calculation and simulated payment.
  - Acquires `PESSIMISTIC_WRITE` row locks (`SELECT ... FOR UPDATE`) in deterministic ascending product ID order to prevent overselling and deadlocks.
  - Validates availability and stock for **every line** before committing the order, stock decrements, and purchased cart-line removal together in a single transaction. Failed checkouts preserve the cart and leave every product's stock unchanged.
- **Fulfilment & History Preservation**:
  - Orders transition `PLACED -> SHIPPED` by the owning seller, generating an in-app `ORDER_SHIPPED` notification for the shopper.
  - `OrderItem` snapshots preserve `unitPrice` and `productTitleSnapshot` at checkout even if the product is later edited or `ARCHIVED`.

## Tech Stack

- Java 17 (Spring Boot 4.1.2)
- Spring WebMVC, Spring Data JPA, Spring Security, Bean Validation
- JJWT 0.13.0 (HS256)
- H2 (zero-setup local dev & integration tests) & PostgreSQL 16 (`postgres` profile)
- Springdoc OpenAPI / Swagger UI
- GitHub Actions CI

## Local Setup & Running

### Option 1: Zero-Setup Local Run (H2 + Seed Data)

```bash
./mvnw spring-boot:run
```

On Windows PowerShell:

```powershell
.\mvnw.cmd spring-boot:run
```

- API base URL: `http://localhost:8080`
- Swagger UI: `http://localhost:8080/swagger-ui.html`
- OpenAPI spec: `http://localhost:8080/v3/api-docs`
- H2 Console: `http://localhost:8080/h2-console` (JDBC URL: `jdbc:h2:mem:makersdb`, user: `sa`, blank password)

### Option 2: Local PostgreSQL 16

Create a PostgreSQL database named `makersdb`, then run the helper script:

```powershell
.\run-postgres.ps1
```

The script prompts for the PostgreSQL password and starts the API with the `postgres`
profile. You can also supply connection values explicitly:

```powershell
.\run-postgres.ps1 -Username postgres -Database makersdb -Port 5432 -Password 'YOUR_PASSWORD'
```

The database password is only stored in the current process environment; it is not written
to source files.

## Running Tests

```bash
./mvnw test
```

On Windows PowerShell:

```powershell
.\mvnw.cmd test
```

Integration tests cover:
1. `MarketplaceFlowIntegrationTest`: End-to-end ceramics filtering, photo upload/download, non-reserving cart add, simulated checkout, price change & listing archive preservation, seller shipment, in-app notification, and order history verification.
2. `SecurityAndValidationIntegrationTest`: JWT auth, `SHOPPER`/`SELLER` role boundaries, cross-user ownership checks (`403 Forbidden`), input validation (`400 Bad Request`), status transitions (`409 Conflict`), and single-seller-per-checkout rules.
3. `StockSafetyConcurrencyIntegrationTest`: Real concurrent HTTP checkout race for the last unit (`1` succeeds with `201`, `1` fails with `409`, stock reaches `0`), plus multi-item atomic rollback when one line lacks stock or is archived.

## Sample Seed Accounts (`app.seed.enabled=true`)

| Role    | Email                      | Password         | Store / Name              |
|---------|----------------------------|------------------|---------------------------|
| SELLER  | `elena@claystudio.local`   | `MakerPass123!`  | Earth & Kiln Ceramics     |
| SELLER  | `marco@timbercraft.local`  | `MakerPass123!`  | Timber & Grain Workshop   |
| SHOPPER | `aria@shopper.local`       | `ShopperPass123!`| Aria Patel                |
| SHOPPER | `liam@shopper.local`       | `ShopperPass123!`| Liam Chen                 |

## API Endpoints Summary

### Auth & Health
- `GET /api/health` — Service health status
- `POST /api/auth/register` — Register `SHOPPER` or `SELLER`
- `POST /api/auth/login` — Login and receive JWT bearer token
- `GET /api/auth/me` — Current authenticated user profile

### Public Discovery & Files
- `GET /api/products` — Filter published products (`category`, `minPrice`, `maxPrice`, `q`, pagination)
- `GET /api/products/{id}` — View published product details
- `GET /api/files/{filename}` — Serve uploaded product photo

### Seller Listings & Fulfilment (`ROLE_SELLER`)
- `GET /api/seller/products` — List seller's own listings (optional `status`)
- `GET /api/seller/products/{id}` — Get owned listing
- `POST /api/seller/products` — Create listing (`DRAFT` or `PUBLISHED`)
- `PUT /api/seller/products/{id}` — Update owned non-archived listing
- `PATCH /api/seller/products/{id}/status` — Transition status (`DRAFT`, `PUBLISHED`, `ARCHIVED`)
- `POST /api/seller/products/{id}/photo` — Upload product image (`multipart/form-data`, `file`)
- `GET /api/seller/orders` — List incoming orders for seller
- `GET /api/seller/orders/{id}` — View owned order details
- `POST /api/seller/orders/{id}/ship` — Mark `PLACED` order as `SHIPPED` and notify shopper

### Shopper Cart & Orders (`ROLE_SHOPPER`)
- `GET /api/cart` — View shopper's cart and server-calculated totals
- `POST /api/cart/items` — Add published product to cart
- `PUT /api/cart/items/{itemId}` — Update cart line quantity
- `DELETE /api/cart/items/{itemId}` — Remove cart line
- `DELETE /api/cart` — Clear cart
- `POST /api/orders/checkout` — Simulated payment & stock-safe atomic checkout
- `GET /api/orders` — View shopper's order history
- `GET /api/orders/{id}` — Track order and view original checkout prices

### Notifications (Authenticated)
- `GET /api/notifications` — List notifications (`?unreadOnly=true|false`)
- `PATCH /api/notifications/{id}/read` — Mark notification read
- `POST /api/notifications/read-all` — Mark all notifications read

