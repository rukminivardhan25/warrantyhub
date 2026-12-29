# WarrantyHub – Digital Product Registration & Warranty Management System

## Project Overview

WarrantyHub is a centralized platform that connects manufacturers and customers to manage product registration, ownership, warranties, and after-sales services. Manufacturers can register products, manage manufacturing batches, and generate unique QR codes for individual product units. Customers can scan these QR codes to register product ownership, access warranty information, and request services when needed. Manufacturers can review and manage customer service requests, making the entire product lifecycle easier to track and manage.

## User Roles

### 1. Company / Manufacturer

The Company role manages product registration, manufacturing batches, product information, and after-sales services.

**Product Management**
- Register and manage products with their specifications, categories, and warranty details.
- Create manufacturing batches with specified quantities.
- Generate individual product units with unique QR codes.
- View and manage company-registered products and batches.

**Service Management**
- Receive service requests submitted by customers.
- Review customer complaints and product warranty details.
- Accept or reject service requests based on eligibility.
- Update service request statuses, such as Accepted, In Progress, Completed, or Rejected.
- Maintain product repair and service history.

**Future Enhancements**
- AI-powered company analytics and automated reports.
- Product demand prediction and sales trend analysis.
- Warranty claim analysis and product performance insights.

### 2. Customer / Product Owner

The Customer role allows customers to register purchased products, track warranties, and access after-sales services.

**Account Management**
- Register using email OTP verification.
- Create an account with a secure password.
- Log in using registered email and password.

**Product Ownership Management**
- Scan the unique QR code available on a purchased product or manually enter its QR identifier.
- Retrieve product details, including manufacturer, model, and warranty information.
- Register products under their customer account.
- View all owned products in a personal dashboard.

**Warranty Management**
- View product purchase and registration details.
- Check warranty start date, expiry date, and current warranty status.
- Access warranty information for registered products.

**Service Request Management**
- Raise service requests for registered products.
- Describe product issues and submit service complaints.
- Track service request status.
- Receive updates when manufacturers accept, reject, or complete service requests.
- View previous service and repair history.

## Technology Stack

| Category | Technologies |
|---|---|
| Frontend | Angular |
| Backend | Java 27, Spring Boot 4.2.0 |
| Database | MariaDB 13.1.2 |
| ORM & Persistence | Hibernate, JPA, Spring Data JPA |
| Security | Spring Security, JWT, BCrypt |
| Database Migration | Flyway |
| Email Verification | SMTP, OTP |
| Build Tool | Apache Maven |
| Server | Apache Tomcat 11 |
| Development & Testing | IntelliJ IDEA, Postman |

## Development Completed

### Company Module
- Company registration with email OTP verification.
- OTP verification and resend functionality.
- Password creation and validation.
- Company login with JWT authentication.
- Company code generation.
- Product category retrieval.
- Product registration and company-specific product retrieval.
- Product batch registration.
- Individual product unit generation.

### Customer Module
- Customer registration with email OTP verification.
- OTP verification and resend functionality.
- Password creation and confirmation.
- Customer login using email and password.
- Password setup OTP workflow.

## Main API Endpoints

### Company APIs

| Method | Endpoint | Purpose |
|---|---|---|
| POST | `/api/companies/register/verify-otp` | Verify registration OTP |
| POST | `/api/companies/register/complete` | Complete company registration |
| POST | `/api/companies/login` | Company login |
| GET | `/api/product-categories` | Retrieve active categories |
| POST | `/api/company/products` | Register a product |
| GET | `/api/company/products` | Retrieve company products |
| POST | `/api/company/product-batches` | Register product batches |

### Customer APIs

| Method | Endpoint | Purpose |
|---|---|---|
| POST | `/api/customer/register/request-otp` | Request registration OTP |
| POST | `/api/customer/register/verify-otp` | Verify registration OTP |
| POST | `/api/customer/register/resend-otp` | Resend registration OTP |
| POST | `/api/customer/register/complete` | Complete customer registration |
| POST | `/api/customer/login` | Customer login |

## Future Enhancements

- QR code generation and QR-based customer product registration.
- Customer dashboard for managing owned products.
- Warranty tracking and expiry notifications.
- Customer service requests and manufacturer-side request management.
- Repair history and service notifications.
- Separate Service Manager and Warranty Manager roles.
- AI-powered company analytics, demand prediction, and automated reporting.

## Project Goal

To provide a unified digital platform that simplifies product registration, establishes product ownership, improves warranty tracking, and connects customers with manufacturers for efficient after-sales service management.