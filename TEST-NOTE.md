# Test note

What the suite proves, how we know the tests work, and what it doesn't cover. [TESTPLAN.md](TESTPLAN.md) lists every scenario.

## Result

The suite covers all 66 scenarios in the plan, as 125 test runs. All of them pass against the API at commit `d26da17`, and pass again without restarting it.

## The two promises

- **A repeated create never makes a second booking.** `RetrySafetyTest.repeatedCreateWithSameKeyCreatesOnlyOneBooking` sends the same request twice, compares both answers, and then counts the bookings stored for the cabin. Checking the answers alone could miss a duplicate that the API stored without saying so.
- **An overlapping booking is refused.** `BookingConflictTest.overlappingDatesAreRefusedAndNothingIsStored` expects `409`, then checks that the cabin still has only the first booking.

## Why the tests are built this way

- **Every test makes its own cabin.** It never relies on sample data, fixed ids or another test, so it works on a fresh copy of the API and on one that has been running all day.
- **Dates are counted from today.** The API refuses stays in the past, so fixed dates would stop working.
- **Each response is checked against the contract and by value.** The OpenAPI description marks no response field as required, so an empty `{}` would satisfy it.
- **New fields are allowed.** Seasonal pricing will add some. Only G4, which checks today's flat rate, should need to change with it.
- **Simultaneous requests are sent in 10 bursts.** With the API's lock removed, a single burst missed the fault in one run out of three. Ten bursts caught it every time.

## Proof that the tests can fail

We ran the suite against copies of the API, each with one deliberate change.

| Change to the API | Tests that fail |
| --- | --- |
| Ignores the idempotency key | R1, R2, R3, R4, R6 |
| Doesn't check for overlaps | C1, C2, C6 |
| Both of the above | R1, R2, R3, R4, R6, C1, C2, C6 |
| Has no lock around booking changes | R2, C6 |
| Treats the check-out day as occupied | C3, C4 |
| Refuses an overlap with `400` instead of `409` | C1, C2, C6 |
| Replays a retry with `200` instead of `201` | R1, R2, R6 |
| Leaves out `Location` on a guest booking | R1, G2 |
| Adds 1 to every total price | G3, G4 |
| Allows 31 nights | G10 |
| Allows check-in in the past | G8 |
| Ignores how many people the cabin sleeps | G11, R5 |
| `DELETE` answers `204` but deletes nothing | B14, B16 |
| A front desk change is answered but not saved | B11, H2 |
| The front desk refuses overlaps when creating | B7 |
| A cancelled booking stays active | X1, X10, R6 |
| A deletion is missing from the history | H2 |
| Renames `guestName` in booking responses | B3, B6, B9, B11, B12, B13, G2, H1, H2 |
| Sends errors without `fields` | Every test that expects an API error |
| **Adds a new field to booking responses** | **None, as intended** |

**Every promised field and header is checked.** We also put a proxy in front of the API that removed one thing at a time from its answers: each of the 30 top-level fields of its booking, history, cancellation and cabin responses, `fields` and `path` from its errors, and the `Location` and `Idempotent-Replayed` headers. Tests failed every time. They also fail if the API answers with the wrong content type, or doesn't answer within 10 seconds.

**The pipeline blocks a failure too.** With the overlap test [broken on purpose](https://github.com/NanaYentumey/Test-a-Working-API-Kakum-Lodge/actions/runs/51333262064), the run turned red and still published its report. The test container's exit code decides the result, so nothing in the workflow may ignore it.

## What running the Postman collection twice showed

The collection was run twice with Newman, Postman's command-line runner, without restarting the API. All 105 checks passed both times, and one request out of 46 got a different answer.

- **"Book fixed dates" got `201`, then `409`.** It always asks for the same cabin and dates. The API keeps its data until it restarts, so the first run's booking was in the way of the second.
- **Everything else got the same answers,** because each run creates a new cabin and new keys. The ids kept rising, which is why no test should expect a particular id.

A test that expected `201` for fixed dates would pass on a fresh server and fail on every run after that. The suite avoids this by making its own data.

## Risks and limits

- **The front desk can still double-book.** `POST` and `PUT /api/bookings` accept overlapping dates, and `POST` accepts repeats. The API's design says this is deliberate, but it is the problem the manager described. We recommend closing the gap. B7 and B13 record today's behaviour, so they will fail, and need changing, when it is fixed.
- **The contract has mistakes.** They are listed in TESTPLAN.md, section 6.
- **Simultaneous-request tests are strong evidence, not proof,** that no race exists.
- **Not tested:** load, security, restarts, and several copies of the API running at once.
