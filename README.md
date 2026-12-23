# Kakum Lodge API tests

[![API tests](https://github.com/NanaYentumey/Test-a-Working-API-Kakum-Lodge/actions/workflows/api-tests.yml/badge.svg?branch=main)](https://github.com/NanaYentumey/Test-a-Working-API-Kakum-Lodge/actions/workflows/api-tests.yml?query=branch%3Amain)

Automated tests for the [Kakum Lodge booking API](https://github.com/NanaYentumey/Extend-a-Working-API-Kakum-Lodge). They call a running copy of the API over HTTP and never touch its source code.

Two promises matter most to the lodge, and each has its own test:

- **Repeating a booking request never makes a second booking:** `RetrySafetyTest`
- **A booking that overlaps an existing one is refused:** `BookingConflictTest`

[TESTPLAN.md](TESTPLAN.md) lists every scenario and its expected result. [TEST-NOTE.md](TEST-NOTE.md) explains the choices, the proof that the tests can fail, and the known risks.

## Running the tests

You need JDK 21 or newer. The Maven Wrapper downloads Maven on first use (use `mvnw.cmd` in PowerShell).

1. Start the API in its own terminal:

   ```bash
   git clone https://github.com/NanaYentumey/Extend-a-Working-API-Kakum-Lodge.git
   cd Extend-a-Working-API-Kakum-Lodge
   ./mvnw spring-boot:run
   ```

2. Run the tests from this repository:

   ```bash
   ./mvnw test
   ```

The tests call `http://localhost:8080`. Set the `API_BASE_URL` environment variable to test a copy running elsewhere. They create their own data, so they can be run again without restarting the API.

To see the report for your own run, you also need Node.js:

```bash
npx allure@3.34.1 generate target/allure-results
```

Then open `allure-report/index.html`. Delete `target` before a run if you want only that run in the report.

### With Docker

This builds the API and the suite and runs them together. You need only Docker.

```bash
docker compose run --build tests
docker compose down
```

Set `API_REF` to a branch or commit to test another version of the API.

## Running the Postman collection

The [collection](postman/kakum-lodge.postman_collection.json) is for exploring the API by hand. Start the API, then either import the file into Postman and run it, or use Newman, Postman's command-line runner:

```bash
npx newman@6.2.3 run postman/kakum-lodge.postman_collection.json
```

Run it twice without restarting the API. [TEST-NOTE.md](TEST-NOTE.md#what-running-the-postman-collection-twice-showed) explains what changes, and why.

## The pipeline

[GitHub Actions](https://github.com/NanaYentumey/Test-a-Working-API-Kakum-Lodge/actions/workflows/api-tests.yml) runs the suite on every push, and every night against the latest version of the API. The run turns red if any test fails. A separate job checks the code style.

**To read the report,** open a run and choose `api-test-report.html` under Artifacts. It is published whether the tests pass or fail.

**Proof that it blocks:** [this run](https://github.com/NanaYentumey/Test-a-Working-API-Kakum-Lodge/actions/runs/51333262064) has the overlap test broken on purpose. It is red, and its report is still attached.

## How the code is organised

Everything is under `src/test/java/com/amalitech/kakumlodge`:

- `bookings` and `cabins` hold the tests. Each test is laid out as given, when and then.
- `support` holds what the tests share. `LodgeApi` sends the requests, `Contract` checks every response against `openapi.json`, and `ApiErrors` describes the two error shapes.

The code follows the AmaliTech Coding Standards (Java Edition) and the Google Java Style Guide, with the four-space indent that the API's own code uses. Run `./mvnw spotless:apply` to format it.

## What is where

| Deliverable | Where |
| --- | --- |
| Test plan | [TESTPLAN.md](TESTPLAN.md) |
| Test note and rationale | [TEST-NOTE.md](TEST-NOTE.md) |
| REST Assured tests | [src/test/java](src/test/java/com/amalitech/kakumlodge) |
| Postman collection | [postman](postman/kakum-lodge.postman_collection.json) |
| Containers | [Dockerfile](Dockerfile) for the suite, [docker/api.Dockerfile](docker/api.Dockerfile) for the API, [compose.yaml](compose.yaml) for both |
| Pipeline | [.github/workflows/api-tests.yml](.github/workflows/api-tests.yml) |
| Sample Allure report | [docs/sample-allure-report.html](docs/sample-allure-report.html) (download it and open it in a browser) |
