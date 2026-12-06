# BMSCE FINDIT

**Tagline:** *Lost something? Find it. Found something? Return it.*

A full-stack, production-quality **BMSCE FINDIT** Lost & Found web application exclusively for verified BMSCE students, faculty, and campus staff, built with **Java 21**, **Spring Boot 3.5.3**, **Spring Security**, **Spring Data MongoDB**, **Thymeleaf**, **Brevo/Resend Email**, **MSG91/Twilio SMS**, and **ZXing QR Code Generation**.

---

## Table of Contents
1. [Project Introduction](#1-project-introduction)
2. [Problem Statement](#2-problem-statement)
3. [Project Objectives](#3-project-objectives)
4. [Existing System Limitations](#4-existing-system-limitations)
5. [Proposed System](#5-proposed-system)
6. [Functional & Non-Functional Requirements](#6-functional--non-functional-requirements)
7. [Technology Stack](#7-technology-stack)
8. [System Architecture & Diagrams](#8-system-architecture--diagrams)
9. [MongoDB Collection Design & Indexes](#9-mongodb-collection-design--indexes)
10. [Module Descriptions](#10-module-descriptions)
11. [Smart Item Matching Algorithm](#11-smart-item-matching-algorithm)
12. [QR Code Verification Workflow](#12-qr-code-verification-workflow)
13. [REST API Documentation](#13-rest-api-documentation)
14. [Installation & Setup Guide (macOS & Windows)](#14-installation--setup-guide)
15. [Running, Testing & Packaging](#15-running-testing--packaging)
16. [Core Java & Spring Boot Concepts Explained](#16-core-java--spring-boot-concepts-explained)
17. [Application Screenshots Checklist](#17-application-screenshots-checklist)
18. [Future Enhancements](#18-future-enhancements)

---

## 1. Project Introduction
**BMSCE FINDIT** is an exclusive institutional Lost & Found recovery platform for verified BMSCE students, faculty members, and campus security administrators. Access is restricted to institutional credentials (`@bmsce.ac.in`, Department & Academic Year for students, Employee ID for faculty, Email OTP, and authorized directory / admin verification), featuring bidirectional weighted matching, automatic transactional Email & SMS alerts, cryptographic QR item tags, and one-time Handover OTP verification.

## 2. Problem Statement
On large university campuses, misplaced items such as laptops, ID cards, bags, keys, and textbooks are often reported across disconnected notice boards, messaging groups, or department desks. Owners struggle to know where to look, finders have no structured way to verify ownership safely, and security offices lack digital tracking and analytics.

## 3. Project Objectives
- Provide a unified portal for **STUDENT**, **FACULTY**, and **ADMIN** roles.
- Minimize recovery time through weighted, automated **Smart Item Matching**.
- Protect user privacy by separating public item descriptions from confidential ownership verification details.
- Prevent fraudulent claims via multi-stage administrator verification and **SHA-256 hashed QR item tags**.
- Maintain accurate campus recovery analytics directly from MongoDB.

## 4. Existing System Limitations
- **Manual logbooks** at security desks cannot be searched remotely.
- **Social media / chat groups** bury older posts and expose personal contact details.
- **No ownership verification trail** increases risk of false claims.
- **Zero automated matching** forces users to read hundreds of unrelated posts.

## 5. Proposed System
A layered Spring Boot + MongoDB web application offering:
- Role-secured dashboards for Students, Faculty, and Campus Administrators.
- Full-text keyword and multi-facet search with pagination and sorting.
- Configurable weighted rule-based matching engine (`category`, `location/campus zones`, `date proximity`, `description keywords`).
- Cryptographic QR verification tags generated via ZXing (`SecureRandom` raw token in URL; only SHA-256 hash stored in MongoDB).
- End-to-end claim lifecycle (`PENDING` -> `UNDER_REVIEW` -> `APPROVED` -> `COMPLETED` / `REJECTED`).
- Real-time in-app notification center persisted in MongoDB.

## 6. Functional & Non-Functional Requirements

### Functional Requirements
- User registration (`STUDENT` / `FACULTY`), login, logout, and profile management.
- Lost and found item reporting with secure image upload (`JPG`, `JPEG`, `PNG`, `WEBP`).
- Advanced browsing, filtering, sorting, and pagination.
- Automated smart match generation and in-app notifications.
- Ownership claim submission with private details and optional supporting evidence.
- Admin dashboard, user suspension/activation, report moderation, claim review, and QR generation/revocation.

### Non-Functional Requirements
- **Security:** BCrypt password hashing (strength 12), CSRF protection, HTTP-only session cookies, strict path-traversal and magic-byte upload validation, role-based access control (`@PreAuthorize` + `SecurityFilterChain`).
- **Maintainability:** Clean Controller -> Service -> Repository -> Model/DTO architecture with constructor injection.
- **Reliability:** MongoDB unique/compound indexes and global exception handling across both web views and JSON APIs.
- **Responsiveness:** Responsive desktop, tablet, and mobile layout with collapsible sidebar navigation.

## 7. Technology Stack
- **Language:** Java 21 (LTS)
- **Framework:** Spring Boot 3.5.3 (Web, Security, Data MongoDB, Validation, Thymeleaf, DevTools)
- **Database:** MongoDB Community Edition / MongoDB Atlas
- **QR Generation:** Google ZXing (`core` & `javase` 3.5.3)
- **Password Hashing:** BCrypt (`BCryptPasswordEncoder`)
- **Frontend:** Thymeleaf, HTML5, CSS3, Vanilla JavaScript
- **Build & Testing:** Maven Wrapper (`mvnw`), JUnit 5, Mockito, Spring Boot Test, MockMvc

---

## 8. System Architecture & Diagrams

### System Architecture Diagram
```mermaid
flowchart TB
    Browser["Web Browser / Postman Client"] --> Security["Spring Security Filter Chain (Session + CSRF + RBAC)"]
    Security --> WebCtrl["Thymeleaf MVC Controllers"]
    Security --> RestCtrl["REST API Controller (/api/**)"]
    WebCtrl --> Services["Service Layer (User, Item, Matching, Claim, QR, Notification, FileStorage, Admin)"]
    RestCtrl --> Services
    Services --> Repos["Spring Data MongoDB Repositories & MongoTemplate"]
    Services --> Storage["Local File Storage (uploads/items, uploads/evidence)"]
    Repos --> MongoDB[("MongoDB: campus_lost_found")]
```

### Use-Case Diagram
```mermaid
flowchart LR
    Student(["Student / Faculty"])
    Admin(["Campus Administrator"])

    Student --> UC1["Register & Sign In"]
    Student --> UC2["Report Lost / Found Item"]
    Student --> UC3["Browse & Filter Items"]
    Student --> UC4["View Smart Matches"]
    Student --> UC5["Submit Ownership Claim"]
    Student --> UC6["View Notifications"]

    Admin --> UC7["Review & Approve/Reject Claims"]
    Admin --> UC8["Confirm Item Return (RECOVERED)"]
    Admin --> UC9["Generate & Revoke QR Tags"]
    Admin --> UC10["Scan & Verify QR Token"]
    Admin --> UC11["Manage Users & Reports"]
```

### Class Diagram (Core Domain)
```mermaid
classDiagram
    class User {
        +String id
        +String name
        +String email
        +String password
        +Role role
        +boolean enabled
    }
    class Item {
        +String id
        +String reportCode
        +String title
        +ItemCategory category
        +ReportType reportType
        +String location
        +LocalDate reportDate
        +ItemStatus status
        +String qrTokenHash
        +Instant qrTokenExpiresAt
    }
    class Claim {
        +String id
        +String itemId
        +String claimantId
        +String proofDescription
        +ClaimStatus status
        +String adminRemarks
    }
    class Match {
        +String id
        +String lostItemId
        +String foundItemId
        +int matchScore
        +List~String~ matchingFactors
        +MatchStatus status
    }
    class Notification {
        +String id
        +String userId
        +String message
        +NotificationType notificationType
        +boolean read
    }
    User "1" --> "*" Item : reports
    User "1" --> "*" Claim : submits
    Item "1" --> "*" Claim : receives
    Item "1" --> "*" Match : matchedWith
    User "1" --> "*" Notification : receives
```

### Database Relationship Diagram
```mermaid
erDiagram
    USERS ||--o{ ITEMS : "reportedBy"
    USERS ||--o{ CLAIMS : "claimantId"
    USERS ||--o{ NOTIFICATIONS : "userId"
    ITEMS ||--o{ CLAIMS : "itemId"
    ITEMS ||--o{ MATCHES : "lostItemId / foundItemId"
```

### Data Flow Diagram (Claim & Return)
```mermaid
flowchart LR
    U["Claimant"] -->|1. Submit Proof + Evidence| CS["ClaimService"]
    CS -->|2. Save Claim PENDING + Item CLAIMED| DB[("MongoDB")]
    CS -->|3. Notify Claimant & Finder| NS["NotificationService"]
    A["Administrator"] -->|4. Review Proof & Approve| CS
    CS -->|5. Claim APPROVED + Notify Pickup| DB
    A -->|6. Scan QR Tag /verify/token| QR["QRCodeService"]
    A -->|7. Confirm Physical Return| CS
    CS -->|8. Claim COMPLETED + Item RECOVERED| DB
```

---

## 9. MongoDB Collection Design & Indexes

| Collection | Key Fields | Indexes |
|---|---|---|
| `users` | `_id`, `name`, `email`, `password` (BCrypt), `role`, `enabled`, `department`, `phone`, `createdAt` | Unique index on `email` |
| `items` | `_id`, `reportCode`, `title`, `description`, `category`, `reportType`, `location`, `reportDate`, `approximateTime`, `imagePath`, `privateIdentifyingInfo`, `custodyType`, `reportedBy`, `status`, `qrEligible`, `qrTokenHash`, `qrTokenExpiresAt`, `qrRevoked` | Unique `reportCode`; Compound `{reportType, status}`; Compound `{category, status}`; `location`; Sparse `qrTokenHash` |
| `claims` | `_id`, `itemId`, `claimantId`, `proofDescription`, `privateIdentifyingDetails`, `evidencePath`, `status`, `adminRemarks`, `reviewedBy`, `createdAt` | `itemId`, `claimantId`, `status` |
| `notifications` | `_id`, `userId`, `message`, `notificationType`, `relatedItemId`, `read`, `createdAt` | Compound `{userId, read}` |
| `matches` | `_id`, `lostItemId`, `foundItemId`, `matchScore`, `matchingFactors`, `status`, `createdAt` | Unique compound `{lostItemId, foundItemId}` |

---

## 10. Module Descriptions
1. **Authentication & Authorization (`AuthController`, `UserService`, `SecurityConfig`):** BCrypt registration/login, role checks (`STUDENT`, `FACULTY`, `ADMIN`), CSRF protection, session management, and environment-driven initial admin setup (`AdminInitializer`).
2. **Item Reporting & Media (`ItemController`, `ItemService`, `FileStorageService`):** Lost/found forms, unique report code generation (`LST-XXXXXX` / `FND-XXXXXX`), magic-byte + extension + MIME validation, UUID file naming, and controlled file download headers (`X-Content-Type-Options: nosniff`, `Content-Security-Policy: default-src 'none'`).
3. **Browse & Search (`ItemController`, `ItemService`):** `MongoTemplate` dynamic filtering across keyword, category, type, location, date range, status, sorting, and pagination.
4. **Smart Matching Engine (`MatchingService`):** Configurable rule-based scoring and notification generation.
5. **QR Code Verification (`QRCodeController`, `QRCodeService`):** Secure token issuance, SHA-256 hashing, ZXing PNG rendering, staff-only verification, expiry, and revocation.
6. **Claim Management (`ClaimController`, `ClaimService`):** Duplicate-safe claim submission, private evidence handling, admin review actions, and confirmed return (`RECOVERED`).
7. **Notifications (`NotificationController`, `NotificationService`):** Persistent unread badges and activity alerts.
8. **Admin Dashboard (`AdminController`, `AdminService`):** Live MongoDB metrics, recovery percentage calculation, user suspension, report moderation, and QR management.

---

## 11. Smart Item Matching Algorithm & Notifications
The bidirectional engine compares new `LOST` reports against active `FOUND` reports (and vice versa), excluding same-type pairs, self-matches, and closed/recovered/removed items.

| Factor | Default Weight | Scoring Rules |
|---|---|---|
| **Item Name & Keywords** | `30` | Normalized Jaccard/Dice token similarity across item title & keywords. |
| **Category** | `20` | Exact category match awards full 20 points. |
| **Description Similarity** | `20` | Normalized stop-word-filtered Jaccard/Dice similarity on description text. |
| **Location & Campus Zones** | `15` | Exact, partial, token, or campus zone overlap (Library, Academic, Dining, Hostel, Sports, Admin, Auditorium, Transit). |
| **Date Proximity** | `15` | Same day (15 pts), scaled proximity within 14 days. |

**Confidence Thresholds:**
- **75–100 (HIGH):** Automatically notifies the lost-item reporter via In-App (`My Notifications`), Email (Brevo/Resend), and transactional SMS (MSG91/Twilio, when mobile OTP verified + SMS consent granted & ON).
- **50–74 (MEDIUM):** Stored for administrator review in `/admin/matches` (does not auto-email/SMS students).
- **Below 50 (LOW):** Ignored.

Upon claim approval by Admin or Campus Security, a one-time **6-digit Handover OTP** is issued to the claimant and must be verified at physical pickup before marking the item `RECOVERED`.

---

## 12. QR Code Verification Workflow
1. An administrator opens **Admin -> QR Verification** (or a Found item's details page) and generates a QR code for a `FOUND` item.
2. `QRCodeService` generates a 32-byte `SecureRandom` Base64URL token.
3. Only the **SHA-256 hex digest** (`qrTokenHash`) and expiration timestamp (`qrTokenExpiresAt`) are persisted in MongoDB; raw tokens are never stored in the database.
4. ZXing renders a 320x320 PNG QR code encoding `${APP_BASE_URL}/verify/{rawToken}`.
5. When campus staff scan the QR tag, `GET /verify/{token}` (protected by `hasRole('ADMIN')`) hashes the presented token, looks up the item, checks revocation and expiration, and displays limited item custody details.
6. Staff must still verify the claimant's ownership proof in the Claim Review Queue before confirming return.

---

## 13. REST API Documentation

| Method | Endpoint | Access | Description |
|---|---|---|---|
| `POST` | `/api/auth/register` | Public | Register a new `STUDENT` or `FACULTY` user (`ADMIN` blocked) |
| `GET` | `/api/auth/me` | Authenticated | Fetch current user profile |
| `POST` | `/api/items` | Authenticated | Create lost/found report (JSON or `multipart/form-data` with `image`) |
| `GET` | `/api/items` | Public | Search/filter reports with `keyword`, `category`, `location`, `reportType`, `dateFrom`, `dateTo`, `status`, `sort`, `page`, `size` |
| `GET` | `/api/items/{id}` | Public / Owner | Get item details (private info returned only to owner or `ADMIN`) |
| `PUT` | `/api/items/{id}` | Owner / Admin | Update existing open report |
| `DELETE` | `/api/items/{id}` | Owner / Admin | Close (owner) or remove (admin) report |
| `GET` | `/api/items/{id}/matches` | Authenticated | Get ranked smart match suggestions |
| `POST` | `/api/claims` | Authenticated | Submit ownership claim on a `FOUND` item |
| `GET` | `/api/claims/my` | Authenticated | List claims submitted by current user |
| `GET` | `/api/notifications` | Authenticated | List current user's notifications |
| `PATCH` | `/api/notifications/{id}/read` | Owner | Mark notification as read |
| `GET` | `/api/items/{id}/qr` | Admin | Generate & download QR code PNG (`image/png`) |
| `GET` | `/verify/{token}` | Admin | Staff QR verification page |
| `GET` | `/api/admin/dashboard` | Admin | Retrieve live MongoDB dashboard statistics |
| `GET` | `/api/admin/users` | Admin | List all registered users |
| `GET` | `/api/admin/reports` | Admin | List all item reports |
| `GET` | `/api/admin/claims` | Admin | List all claims (optional `?status=`) |
| `POST` | `/api/admin/claims/{id}/approve` | Admin | Approve claim |
| `POST` | `/api/admin/claims/{id}/reject` | Admin | Reject claim with `adminRemarks` |
| `POST` | `/api/admin/claims/{id}/complete` | Admin | Confirm physical return (`COMPLETED` / `RECOVERED`) |
| `POST` | `/api/admin/items/{id}/qr/revoke` | Admin | Revoke active QR verification token |

---

## 14. Installation & Setup Guide

### Prerequisites on macOS
```bash
# 1. Install Homebrew (if not installed)
/bin/bash -c "$(curl -fsSL https://raw.githubusercontent.com/Homebrew/install/HEAD/install.sh)"

# 2. Install Java 21 (Temurin) and Maven
brew install --cask temurin@21
brew install maven

# 3. Install & start MongoDB Community Edition
brew tap mongodb/brew
brew install mongodb-community@8.0
brew services start mongodb-community@8.0

# Verify installations
java -version
mvn -version
mongosh --eval "db.runCommand({ ping: 1 })"
```

### MongoDB Atlas Alternative
1. Create a free M0 cluster on [MongoDB Atlas](https://www.mongodb.com/atlas).
2. Create a database user and allow your IP in **Network Access**.
3. Copy the connection string and set `MONGODB_URI`:
   ```bash
   export MONGODB_URI="mongodb+srv://<username>:<password>@<cluster>.mongodb.net/campus_lost_found?retryWrites=true&w=majority"
   ```

### Initial Admin Account Setup
Copy `.env.example` to `.env` (or export variables in your shell) before launching:
```bash
export APP_ADMIN_NAME="Campus Administrator"
export APP_ADMIN_EMAIL="admin@campus.edu"
export APP_ADMIN_PASSWORD="YourStrongAdminPassword!2026"
export MONGODB_URI="mongodb://localhost:27017/campus_lost_found"
```
`AdminInitializer` creates the initial `ADMIN` account in MongoDB automatically only if no admin exists yet.

### IntelliJ IDEA Setup
1. Open IntelliJ IDEA -> **Open** -> select the project folder (`pom.xml`).
2. Set **Project SDK** to **Java 21**.
3. Open **Run/Debug Configurations** -> `CampusLostFoundApplication` -> add environment variables `APP_ADMIN_EMAIL` and `APP_ADMIN_PASSWORD`.
4. Run `CampusLostFoundApplication` and visit `http://localhost:8080`.

---

## 15. Running, Testing & Packaging

### Run Locally (Maven Wrapper)
```bash
# macOS / Linux
./mvnw spring-boot:run

# Windows PowerShell
.\mvnw.cmd spring-boot:run
```

### Execute All Automated Tests
```bash
./mvnw test
```

### Test Case Matrix
| Test Suite | Coverage |
|---|---|
| `MatchingServiceTest` | Exact match scoring, partial/zone locations, date windows, same-type exclusion, self-match exclusion, closed/recovered exclusion, threshold filtering & ranking |
| `QRCodeServiceTest` | Secure token generation, SHA-256 hash storage (no raw token saved), valid/invalid/expired/revoked validation, ZXing PNG bytes |
| `FileStorageServiceTest` | Valid PNG storage with UUID filename, extension rejection, 5 MB limit enforcement, path traversal blocking |
| `AuthAndSecurityIntegrationTest` | BCrypt registration, duplicate email `409`, admin self-registration `403`, valid/invalid/suspended login, RBAC route protection |
| `ItemClaimWorkflowIntegrationTest` | Lost/found creation, unauthorized edit `403`, search & pagination, smart match notification, claim submission, duplicate claim `409`, admin approve/reject/complete lifecycle, `RECOVERED` state, QR PNG download, live admin dashboard stats |
| `WebPagesIntegrationTest` | Full Thymeleaf rendering verification for public, student, faculty, admin, and QR verification routes |

### Build & Run Production JAR
```bash
./mvnw clean package -DskipTests
java -jar target/campus-lost-found-1.0.0.jar
```

### Docker & Docker Compose Deployment
Run the full stack (Spring Boot + MongoDB 8.0) locally or on any VPS:
```bash
docker compose up --build -d
```
Visit `http://localhost:8080` and inspect health at `http://localhost:8080/actuator/health`.

### Cloud Deployment (Render / Railway / Cloud Run)
1. Provision a MongoDB Atlas cluster and copy its `MONGODB_URI`.
2. Push this repository to GitHub (`git remote add origin <your-repo-url> && git push -u origin main`).
3. **Render:** Connect the GitHub repo as a Blueprint (`render.yaml`) or Docker Web Service and configure:
   - `MONGODB_URI` — MongoDB Atlas connection string
   - `APP_BASE_URL` — Deployed HTTPS URL (used in QR verification links)
   - `APP_ADMIN_EMAIL` & `APP_ADMIN_PASSWORD` — Initial admin credentials
   - `SESSION_COOKIE_SECURE=true`, `THYMELEAF_CACHE=true`
4. **GitHub Actions CI:** `.github/workflows/ci.yml` runs `./mvnw clean package` against MongoDB 8.0 automatically on every push and pull request.

---

## 16. Core Java & Spring Boot Concepts Explained
- **Dependency Injection (Constructor Injection):** Spring injects service and repository beans through constructors (`private final`), ensuring immutability and easy unit testing with Mockito.
- **Spring Data MongoDB:** Interfaces extending `MongoRepository` auto-implement CRUD and derived queries, while `MongoTemplate` handles dynamic multi-criteria searches.
- **DTO Pattern (`ItemRequest`, `ItemResponse`, `UserResponse`):** Decouples internal MongoDB documents from external payloads so fields like `password` and `privateIdentifyingInfo` are never accidentally serialized.
- **Spring Security & BCrypt:** `SecurityFilterChain` enforces URL/role rules, CSRF tokens protect session-based forms, and `BCryptPasswordEncoder(12)` salts and hashes passwords before persistence.
- **Cryptographic Hashing vs Encryption:** QR tokens use one-way SHA-256 hashing (`MessageDigest`) so even a database read leak cannot reconstruct valid verification URLs.

---

## 17. Application Screenshots Checklist
When presenting or documenting your deployment, capture screenshots of:
1. Public Landing Page (`/`) & Browse Catalog (`/browse`)
2. Student Dashboard (`/dashboard`) & Faculty Dashboard (`/dashboard`)
3. Report Lost / Found Forms (`/report-lost`, `/report-found`)
4. Smart Match Suggestions (`/matches`) & Item Details (`/items/{id}`)
5. Admin Dashboard (`/admin/dashboard`), Claim Review (`/admin/claims/{id}`), and QR Verification (`/admin/qr` & `/verify/{token}`)

---

## 18. Future Enhancements
- Optional SMTP / campus SSO (SAML/OAuth2) login integration.
- Cloud object storage adapter (AWS S3 / GCS) implementing the same `FileStorageService` contract.
- Real-time WebSocket push notifications for instant desk alerts.
