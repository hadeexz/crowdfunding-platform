**Live demo:** [Swagger UI](https://givelives.onrender.com/swagger-ui.html) (free hosting, so the first load can take a minute or more)

A crowdfunding backend where every campaign has a **goal** and a **deadline**. When the deadline passes, the system decides the result by itself: the creator is paid, or the donors are refunded.

Payments run through a **mock gateway**, so no real money moves.

## Features

- Register and log in with JWT; user and admin roles
- Creator verification (KYC) reviewed by an admin
- Create, browse, search, filter and edit campaigns
- Donations confirmed by signed webhooks, never by the browser alone
- Scheduled jobs that close campaigns, send refunds and create payouts
- 10% platform fee, kept on payouts and on refunds
- Admin review for payouts when the total raised is above ₹50,000
- Admin tools to suspend campaigns and ban users, with an audit log

## Tech stack

Java 17 (run on JDK 21), Spring Boot 4, Spring Security, Spring Data JPA (Hibernate), Microsoft SQL Server, JJWT, springdoc-openapi (Swagger), JUnit 5, Mockito, Maven.

## Architecture

```mermaid
flowchart LR
    Client["Client (Swagger / Postman)"] --> Filter[JWT filter]
    Filter --> Controller[Controllers]
    Controller --> Service[Services: business rules]
    Jobs[Scheduled jobs] --> Service
    Service --> Repo[Repositories]
    Repo --> DB[(SQL Server)]
    Service --> Gateway["Payment gateway (mock)"]
    Gateway -- signed webhook --> Service
```

## Campaign life cycle

```mermaid
stateDiagram-v2
    [*] --> ACTIVE: created
    ACTIVE --> GOAL_REACHED: goal met
    GOAL_REACHED --> ACTIVE: creator raises goal
    ACTIVE --> FAILED: deadline, goal missed
    GOAL_REACHED --> SUCCESSFUL: deadline
    FAILED --> REFUNDED: all donors refunded
    ACTIVE --> SUSPENDED: admin
    GOAL_REACHED --> SUSPENDED: admin
    SUSPENDED --> REFUNDED: admin approves refunds
```

## Design decisions

- **The webhook is the source of truth.** A browser can be closed or faked, so only a signed webhook changes money.
- **No double counting.** Each webhook event id is unique, and the payment status is checked before any change.
- **Simultaneous donations are safe.** Optimistic locking (`@Version`) stops one update silently overwriting another.
- **Jobs search by status.** After a crash or restart, unfinished work is found again.
- **Refunds are recorded before money moves**, and no database transaction stays open during the gateway call.
- **Money is `BigDecimal`**, never `double`.

## Run it locally

You need JDK 21, SQL Server (Express is enough) and Git.

**1. Get the code**

```bash
git clone https://github.com/hadeexz/crowdfunding-platform.git
cd crowdfunding-platform
```

**2. Create the database:** run `database/schema.sql` in SQL Server Management Studio.

**3. Set environment variables**

| Variable | Required | Meaning |
|---|---|---|
| `DB_URL` | yes | e.g. `jdbc:sqlserver://localhost\SQLEXPRESS;databaseName=GiveLivesDB;encrypt=true;trustServerCertificate=true` |
| `DB_USERNAME` | yes | database login |
| `DB_PASSWORD` | yes | database password |
| `JWT_SECRET` | yes | Base64 text of at least 32 random bytes |
| `MOCK_PAYMENT_SECRET` | on a server | signs mock payments |
| `PORT` | no | default `8080` |
| `SHOW_SQL` | no | `true` prints SQL queries |

To create a JWT secret in PowerShell:

```powershell
$b = New-Object byte[] 32
[Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($b)
[Convert]::ToBase64String($b)
```

**4. Start**

```bash
./mvnw spring-boot:run      # Windows: .\mvnw spring-boot:run
```

**5. Open** `http://localhost:8080/swagger-ui.html`

## Make the first admin

The API can never create an admin. Register a normal account, then run:

```sql
UPDATE dbo.users SET account_type = 'ADMIN', role = 'ADMIN'
WHERE email = 'your-email@example.com';
```

## Try the main flow

1. Register a `CREATOR` and a `DONOR`
2. Creator submits KYC; admin approves it
3. Creator creates a campaign
4. Donor starts a donation and copies the order id
5. Call `POST /api/mock-payments/pay` with that order id and outcome `SUCCESS`
6. View the campaign: the raised amount has increased

## Tests

```bash
./mvnw test
```

180 tests cover donation rules, webhooks, refunds, payouts, deadline handling and security rules. The application start-up test needs the database and environment variables above.

## Known limits

- Real Razorpay payments are not switched on; refunds and payouts were tested with the mock only.
- A crash after a refund is sent but before it is saved needs manual checking.
- The refund lock works for a single server only.
- No login rate limiting yet.
