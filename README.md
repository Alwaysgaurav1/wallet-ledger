# ⚡ High-Concurrency Financial Wallet Ledger System

[![Kotlin](https://img.shields.io/badge/Kotlin-1.9%2B-purple.svg?style=flat-square&logo=kotlin)](https://kotlinlang.org/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.x-brightgreen.svg?style=flat-square&logo=springboot)](https://spring.io/projects/spring-boot)
[![Database](https://img.shields.io/badge/Database-H2%20%2F%20Postgres-blue.svg?style=flat-square&logo=postgresql)](https://www.postgresql.org/)
[![License](https://img.shields.io/badge/License-MIT-yellow.svg?style=flat-square)](https://opensource.org/licenses/MIT)

An enterprise-grade, highly concurrent wallet ledger backend system built with **Kotlin** and **Spring Boot**. The system demonstrates key software engineering patterns required for mission-critical financial software: strict **double-entry bookkeeping**, database-level **pessimistic locking**, **deadlock prevention**, and robust **API idempotency**.

---

## 🚀 Core Architectural Highlights

### 1. Double-Entry Bookkeeping (ACID Compliance)
* Account balances are never modified in isolation.
* Every money transfer creates **two matching ledger entries** (a `DEBIT` from the sender and a `CREDIT` to the receiver) wrapped in a single database transaction boundary.
* A wallet's current balance is mathematically verified to equal the sum of all its ledger records.

### 2. High Concurrency Row-Level Locking
* Utilizes `@Lock(LockModeType.PESSIMISTIC_WRITE)` for row-level writes on the database during balance updates.
* Prevents race conditions, double-spending, and negative balance anomalies during simultaneous concurrent requests.

### 3. Deadlock Prevention
* When transferring between Wallet A and Wallet B, the service locks the wallets sequentially by **ascending ID order** (e.g., locking the smaller ID first).
* This guarantees that concurrent reciprocal transactions (A ➔ B and B ➔ A) do not cause cyclic database locks (deadlocks).

### 4. API Idempotency (`X-Idempotency-Key`)
* Ensures that if the same request is submitted multiple times (e.g., due to network retries), the transaction is only executed **once**.
* Utilizes `@Transactional(propagation = Propagation.REQUIRES_NEW)` to immediately save a `PENDING` request state to the database, blocking duplicate requests while the original is still processing. 
* Stores and returns identical cached responses for all duplicate keys.

---

## 🗺️ Transaction Lifecyle Flow

```mermaid
sequenceDiagram
    autonumber
    Client->>TransactionController: POST /transfer (X-Idempotency-Key)
    TransactionController->>IdempotencyService: startRequest(Key)
    alt Key is COMPLETED
        IdempotencyService-->>TransactionController: Return Cached Response
        TransactionController-->>Client: 200 OK (Cached Body)
    else Key is PENDING
        IdempotencyService-->>TransactionController: Throw DuplicateRequestException
        TransactionController-->>Client: 409 Conflict
    else Key is NEW
        IdempotencyService-->>TransactionController: Proceed
        TransactionController->>WalletService: transfer(fromId, toId, amount)
        Note over WalletService: Lock Wallets in Ascending ID Order
        WalletService->>Database: SELECT ... FOR UPDATE (Lock Wallet Min ID)
        WalletService->>Database: SELECT ... FOR UPDATE (Lock Wallet Max ID)
        WalletService->>WalletService: Validate Balances & Currencies
        WalletService->>Database: Deduct / Add Balances
        WalletService->>Database: Insert Credit & Debit LedgerEntries
        WalletService-->>TransactionController: Return TransferResult
        TransactionController->>IdempotencyService: completeRequest(Key, JSON Response)
        TransactionController-->>Client: 200 OK (New Transfer Details)
    end
```

---

## 🛠️ Tech Stack & Dependencies

* **Language:** Kotlin
* **Framework:** Spring Boot 3.x (Web, Validation, JPA)
* **Database:** H2 In-Memory (Configured with PostgreSQL compatibility mode)
* **ORM:** Hibernate / Spring Data JPA
* **Build System:** Gradle (Groovy DSL)
* **Compiler Targets:** JDK 21+ bytecode compliance

---

## 📋 API Reference

| Endpoint | Method | Headers | Description |
| :--- | :---: | :---: | :--- |
| `/api/v1/wallets` | `POST` | None | Create a new wallet for a user. |
| `/api/v1/wallets/{id}` | `GET` | None | Get wallet balance and details. |
| `/api/v1/wallets/{id}/deposit` | `POST` | None | Deposit funds into a wallet. |
| `/api/v1/wallets/{id}/withdraw` | `POST` | None | Withdraw funds from a wallet. |
| `/api/v1/wallets/{id}/statement` | `GET` | None | Get historical credit/debit ledger logs. |
| `/api/v1/wallets/{id}/audit` | `GET` | None | Verify if wallet balance == sum of ledger entries. |
| `/api/v1/transactions/transfer` | `POST` | `X-Idempotency-Key` | Transfer money between wallets securely. |

### Transfer Payload Example (`POST /api/v1/transactions/transfer`)
```json
{
  "fromWalletId": 1,
  "toWalletId": 2,
  "amount": 30.00,
  "description": "Invoice payment"
}
```

---

## 🏃 Getting Started & Testing

### 1. Run Automated Tests
Execute the entire test suite, including the concurrent multi-threaded balance test:
```bash
./gradlew test -Dorg.gradle.java.home=/Library/Java/JavaVirtualMachines/jdk-26.jdk/Contents/Home
```

### 2. Start the Local Server
```bash
./gradlew bootRun -Dorg.gradle.java.home=/Library/Java/JavaVirtualMachines/jdk-26.jdk/Contents/Home
```
The application will listen on: **`http://localhost:8080`**

### 3. H2 Database Console
To inspect the database tables in real-time, navigate to `http://localhost:8080/h2-console` with the following configuration:
* **JDBC URL:** `jdbc:h2:mem:walletdb`
* **User Name:** `sa`
* **Password:** *(leave blank)*

---

## 🧪 Concurrency Test Verification
During test execution of the `WalletConcurrencyTest` class:
* A sender wallet is initialized with `$100.00` USD.
* **10 parallel threads** simultaneously trigger transfer requests of `$15.00` to a receiver wallet.
* **Result:** Exactly **6 transfers succeed** ($90.00 total) and **4 fail** with `InsufficientBalanceException`. 
* The final balances settle perfectly at `$10.00` (sender) and `$90.00` (receiver) with zero integrity drift, proving pessimistic lock safety.
