# Test plan: Kakum Lodge booking API

This plan says what we test, how, and what result to expect. A QA engineer should be able to run it without asking questions. It was written before the first test and is updated as the suite grows.

## 1. What matters most

Kakum Lodge's front desk depends on this API. An untested change once double-booked a cabin. The API makes two promises that prevent that, and this plan starts from them.

| Promise | Proved by |
| --- | --- |
| **Repeating a create request never makes a second booking** | `RetrySafetyTest.repeatedCreateWithSameKeyCreatesOnlyOneBooking` (case R1) |
| **A booking that overlaps an existing one is refused** | `BookingConflictTest.overlappingDatesAreRefusedAndNothingIsStored` (case C1) |

### R1: a repeated create is safe

- **Given** a new cabin, and a guest booking for it created with idempotency key K
- **When** the identical request is sent again with key K
- **Then** the response is `201` with `Idempotent-Replayed: true`, and has the same `Location` and the same body as the first response
- **And** `GET /api/bookings?cabinId={cabin}` returns exactly one booking, with the original id

**It fails if** the retry is stored as a second booking, is refused, or gets a different answer.

### C1: an overlapping booking is refused

- **Given** a new cabin, booked from day 30 to day 33
- **When** another guest, using a different key, asks for day 31 to day 34
- **Then** the response is `409` in the API's error shape. The message gives both dates of the existing booking and does not name its guest
- **And** `GET /api/bookings?cabinId={cabin}` still returns only the original booking

**It fails if** the overlap is accepted, gets another status, or is stored anyway.

## 2. Scope

**API under test:** [Extend-a-Working-API-Kakum-Lodge](https://github.com/NanaYentumey/Extend-a-Working-API-Kakum-Lodge) at commit `d26da17`. We never change its source. **Contract:** its `docs/openapi.json`.

| Method | Path | Used by | Cases |
| --- | --- | --- | --- |
| POST | `/api/cabins/{cabinId}/bookings` | Guests | R, C, G |
| GET | `/api/bookings`, `/api/bookings/{id}` | Front desk | B |
| POST | `/api/bookings` | Front desk | B |
| PUT | `/api/bookings/{id}` | Front desk | B |
| DELETE | `/api/bookings/{id}` | Front desk | B |
| PUT, GET | `/api/bookings/{bookingId}/cancellation` | Guests | X |
| GET | `/api/bookings/{bookingId}/history` | Both | H |
| GET, POST, PUT, DELETE | `/api/cabins`, `/api/cabins/{id}` | Front desk | K |

**Not covered:** load, security (the API has no login), data surviving a restart (it is held in memory), several API instances at once, and the Swagger UI page.

> **Known risk: the front desk can still double-book.** `POST` and `PUT /api/bookings` accept overlapping dates, and `POST` accepts repeats. The API's design document says this is deliberate. Both promises above therefore apply to the **guest** endpoint only. Cases B7 and B13 record the front desk behaviour, so that any change to it is noticed.

## 3. Tools

| Tool | Used for |
| --- | --- |
| Postman | Exploring the endpoints and sanity-checking them by hand, before the suite is written |
| REST Assured with JUnit, on Java 21 and Maven | The automated suite, and the only thing that decides pass or fail |
| OpenAPI request validator | Checking each response against the contract |
| Allure | A readable report of every run |
| Docker and GitHub Actions | Running the suite on every push, and blocking on failure |

Exact versions are pinned in the Maven project.

## 4. Rules for every test

1. **Own data.** Each test creates its own cabin through the API. It never relies on the API's sample data, on fixed ids, or on another test.
2. **Repeatable.** Idempotency keys are new UUIDs. Dates are counted from today in `Africa/Accra`; "day 30" means today plus 30 days. The suite must pass twice in a row without restarting the API.
3. **Readable.** Given / when / then, one behaviour per test, named after that behaviour.
4. **Three checks on each response:**
   - the status code, `Content-Type`, and any promised header such as `Location`;
   - the body against the OpenAPI schema;
   - the value of every promised field. The schema marks no response field as required, so on its own it would accept an empty `{}`.
5. **Open to new fields.** Seasonal pricing will add fields. An extra field never fails a test; a missing, renamed or wrong one does.
6. **Check the state too.** After a refused create, the test confirms that nothing was stored.

### Standard test data

| Item | Value |
| --- | --- |
| Cabin | Unique name, sleeps 2, nightly rate 120.50 |
| Guest booking | Day 30 to day 33 (3 nights), 2 guests, a name and a phone number |
| Unknown id | `999999999` |

### Error shapes

| Shape | When | Fields |
| --- | --- | --- |
| **API error** | Every error, except those below | `timestamp`, `status`, `error`, `message`, `fields` |
| **Default error** | `400` for malformed JSON, an impossible date or a non-numeric id on `/api/bookings`, `/api/bookings/{id}` and `/api/cabins` | `timestamp`, `status`, `error`, `path` |

In every error, `status` must equal the HTTP status. Where a field is at fault, `fields` must name it. We don't check the exact wording of messages, because the contract doesn't promise it.

## 5. Test cases

"API error" and "default error" refer to the shapes above.

### R: retry safety (`RetrySafetyTest`)

| Id | Scenario | Expected |
| --- | --- | --- |
| **R1** | **The same request is sent twice with the same key** | **See section 1** |
| R2 | 8 identical requests with one key arrive at the same moment (10 bursts) | All `201` with the same id; exactly one without `Idempotent-Replayed`; one booking stored |
| R3 | A used key is sent with different dates | `422`, API error; one booking stored |
| R4 | A used key is sent for another cabin | `422`, API error; nothing stored for the other cabin |
| R5 | A request fails with `400`, is corrected, and is sent with the same key | `201`, without `Idempotent-Replayed` |
| R6 | A booking is cancelled, then its original create is retried | `201`, replayed; the booking stays cancelled |

### C: conflicts (`BookingConflictTest`)

The cabin is already booked from day 30 to day 33.

| Id | Scenario | Expected |
| --- | --- | --- |
| **C1** | **Day 31 to day 34, by another guest** | **See section 1** |
| C2 | Other overlaps: same dates; day 31 to 32 (inside); day 29 to 34 (around); day 28 to 31 (over the start) | `409` for each; one booking stored |
| C3 | Day 33 to day 35: arrives the day the other guest leaves | `201` |
| C4 | Day 28 to day 30: leaves the day the other guest arrives | `201` |
| C5 | The same dates in a different cabin | `201` |
| C6 | 8 requests for the same nights, with different keys, arrive at the same moment (10 bursts) | One `201`, seven `409`; one booking stored |

### G: guest booking (`GuestBookingTest`)

| Id | Scenario | Expected |
| --- | --- | --- |
| G1 | Valid booking | `201`; every field matches the request; `nights` is 3; no `Idempotent-Replayed` header |
| G2 | Follow the `Location` of a new booking | It ends in `/api/bookings/{id}` and returns that booking |
| G3 | Price breakdown | One charge per night, in date order; `total` equals their sum |
| G4 | Price at today's flat rate | Each night costs 120.50; total 361.50. *The only case expected to change with seasonal pricing* |
| G5 | Key is missing, blank, or 256 characters long | `400`, API error naming `Idempotency-Key` |
| G6 | `checkIn`, `checkOut`, `guestName` or `phone` missing; name or phone blank; name over 100 or phone over 30 characters; 0 guests | `400`, API error naming the field |
| G7 | Check-out the same day as check-in, or before it | `400`, API error naming `checkOut` |
| G8 | Check-in yesterday | `400`, API error naming `checkIn` |
| G9 | 30 nights, the longest stay allowed | `201`, `nights` is 30 |
| G10 | 31 nights | `400`, API error naming `checkOut` |
| G11 | 3 guests in a cabin that sleeps 2 | `400`, API error naming `guests` |
| G12 | Impossible date (30 February) | `400`, API error naming `checkIn` |
| G13 | Malformed JSON | `400`, API error naming `body` |
| G14 | Unknown cabin | `404`, API error |
| G15 | Non-numeric cabin id | `400`, API error naming `cabinId` |

G5 to G8 and G10 to G13 also confirm that the cabin still has no booking.

### B: front desk bookings (`FrontDeskBookingTest`)

| Id | Scenario | Expected |
| --- | --- | --- |
| B1 | List all bookings | `200`; includes the test's own booking |
| B2 | List by `cabinId` | `200`; only that cabin's bookings |
| B3 | Get one booking | `200`; every field matches |
| B4 | Get an unknown booking | `404`, API error |
| B5 | Get, change, delete or filter with a non-numeric id | `400`, default error |
| B6 | Create | `201`; every field matches; `Location` returns the booking |
| B7 | Create with overlapping dates | `201` *(known risk)* |
| B8 | Create with missing fields, 0 guests, or check-out not after check-in | `400`, API error; nothing stored |
| B9 | Create or change with malformed JSON; create with an impossible date | `400`, default error; nothing stored or changed |
| B10 | Create for an unknown cabin | `404`, API error |
| B11 | Change a booking | `200`; the new values are returned by a later `GET` |
| B12 | Change with 0 guests; check-out on the check-in day; an unknown cabin; an unknown booking | `400`, `400`, `404`, `404`, API error; booking unchanged |
| B13 | Change to overlapping dates | `200` *(known risk)* |
| B14 | Delete a booking | `204` with no body; a later `GET` gives `404` |
| B15 | Delete an unknown booking | `404`, API error |
| B16 | Delete a booking, then a guest books the same nights | `201` |

### X: cancellation (`CancellationTest`)

| Id | Scenario | Expected |
| --- | --- | --- |
| X1 | Cancel with a reason | `201`; `Location` ends in `/cancellation`; the booking then gives `404` |
| X2 | Repeat the same cancellation | `200`, same body |
| X3 | Cancel again with a different reason | `409`, API error; the original reason is kept |
| X4 | Cancel a stay that started yesterday (made at the front desk) | `409`, API error; the booking is still there |
| X5 | Missing, blank, or 501-character reason; malformed JSON | `400`, API error naming `reason` or `body` |
| X6 | Cancel an unknown booking | `404`, API error |
| X7 | Read a cancellation | `200`; every field matches |
| X8 | Read the cancellation of an active booking | `404`, API error |
| X9 | Non-numeric booking id | `400`, API error naming `bookingId` |
| X10 | Cancel, then another guest books the same nights | `201` |

### H: history (`BookingHistoryTest`)

| Id | Scenario | Expected |
| --- | --- | --- |
| H1 | Guest booking | `200`; one `CREATED` event with the booking, price and key |
| H2 | Front desk creates, changes, then deletes a booking | `CREATED`, `CHANGED`, `DELETED`, in that order, after the booking is gone |
| H3 | Guest cancels | The last event is `CANCELLED`, with the reason |
| H4 | Unknown booking | `404`, API error |
| H5 | Non-numeric booking id | `400`, API error naming `bookingId` |

### K: cabins (`CabinTest`)

| Id | Scenario | Expected |
| --- | --- | --- |
| K1 | Create | `201`; every field matches; `Location` returns the cabin |
| K2 | List | `200`; includes the test's own cabin |
| K3 | Change | `200`; the new values are returned by a later `GET` |
| K4 | Delete | `204` with no body; a later `GET` gives `404` |
| K5 | Create or change with a blank name, 0 beds, or a missing or negative rate | `400`, API error naming the field |
| K6 | Get, change or delete an unknown cabin | `404`, API error |
| K7 | Get, change or delete with a non-numeric id | `400`, default error |
| K8 | Create or change with malformed JSON | `400`, default error |

## 6. Mistakes found in the contract

These are differences between `openapi.json` and the running API. They are for the API's owner to fix. The tests check the behaviour that the contract's text describes.

| Request | The contract says | The API returns |
| --- | --- | --- |
| `GET /api/bookings?cabinId=abc` | The `400` body is a list of bookings | The default error |
| `DELETE /api/bookings/abc`, `DELETE /api/cabins/abc` | The `400` has no body | The default error |

For these requests only, the schema check is switched off and the default error is checked field by field.

## 7. How to run it

**You need** Java 21, and a running copy of the API:

```bash
git clone https://github.com/NanaYentumey/Extend-a-Working-API-Kakum-Lodge.git
cd Extend-a-Working-API-Kakum-Lodge
./mvnw spring-boot:run
```

Then, from this repository:

```bash
./mvnw test
```

The suite calls `http://localhost:8080`. Set `API_BASE_URL` to test a copy running elsewhere.

**Passing** means every case passes. There are no expected failures, and no test may be skipped to get a green run. If the API can't be reached, or no tests run, the result is a failure.

## 8. Proving that the tests and the pipeline can fail

- **The tests.** We break copies of the API one fault at a time, for example by ignoring the idempotency key or skipping the overlap check. The matching tests must go red. Adding a new response field must leave everything green.
- **The pipeline.** We push a deliberately broken test on a branch. The run must be red, must still attach the report, and is linked from the README. ([Done](https://github.com/NanaYentumey/Test-a-Working-API-Kakum-Lodge/actions/runs/51333262064).)
