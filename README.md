# Konsultimet: Professor Consultation Booking System

A client–server application in **Java** for booking consultation hours with professors.
Professors publish time slots, students book them, and every connected client sees changes in near real time.
Built as a team project for the *Distributed Programming* course (University of Prishtina, FSHMN).

## Features

**Students**
- Browse a calendar of upcoming free slots (green = free, red = booked)
- Book a slot (request starts as *pending* until the professor decides)
- Cancel or move a booking to another free slot, up to **2 hours** before it starts
- At most **3 active bookings** per student

**Professors**
- Publish slots (10–120 minutes, no overlaps with their own slots)
- Delete free slots
- Confirm or reject booking requests
- View a report: published, free, pending, confirmed, cancelled and rejected bookings

**Both**
- Notifications (e.g. "your booking was confirmed")
- Personal activity log (audit trail)

## Architecture

```
┌──────────────┐   TCP sockets    ┌──────────────────────────────┐
│ JavaFX client│ ───────────────► │ Server (port 5000)           │
│ (many)       │  Request/Response│  ExecutorService (50 threads)│
└──────────────┘  serialized objs │  Service (business logic)    │
                                  │  SQLite database             │
                                  └──────────────────────────────┘
```

- **Networking:** plain TCP sockets with Java Object Serialization. Clients send a `Request(action, args...)` and the server replies with a `Response(ok, message, data)`.
- **Concurrency:** each client connection is handled by a thread from a fixed thread pool. All methods that change slots or bookings are `synchronized`, so the check and the update happen as one step and two students can never book the same slot.
- **Extra safety at database level:** a partial unique index allows only one active (pending or confirmed) booking per slot.
- **Live updates:** the server keeps a version counter that increases on every change. Clients poll it every 3 seconds and refresh the calendar when it changes.
- **Security:** passwords are stored only as SHA-256 hashes. The server checks the user's role on every action, and unauthorized attempts are recorded in the audit log.
- **Persistence:** SQLite via JDBC (tables: users, slots, bookings, notifications, audit_log).

## Project structure

```
src/
├── client/   JavaFX UI: ClientApp, StudentView, ProfessorView, CalendarView, NetClient
├── common/   Shared types: Request, Response, Models (User, Slot, Booking)
├── server/   ServerMain, ClientHandler, Service, Database, BusinessException
└── tests/    LoadTest: concurrency and rule tests against a running server
lib/          sqlite-jdbc and JavaFX jars
```

## Running it (Windows)

Requirements: **JDK 21** with `JAVA_HOME` set. The JavaFX and SQLite JDBC jars are included in `lib/`.

| Script | What it does |
|---|---|
| `start.bat` | Compiles the project, starts the server and opens 3 clients |
| `client.bat` | Opens one more client (server must be running) |
| `test.bat` | Runs the automated tests (server must be running) |

Demo accounts:

| Role | Username | Password |
|---|---|---|
| Student | `stud1` | `stud123` |
| Professor | `prof1` | `prof123` |

## Tests

`LoadTest` runs against a live server and checks:
1. Three independent clients working at the same time
2. **10 parallel requests for the same slot**: exactly one succeeds
3. Disconnects, invalid requests and unauthorized actions
4. A normal end-to-end scenario, notifications and the business rules (limits and deadlines)

## Team

Developed by a team of three students as part of the Distributed Programming course.
