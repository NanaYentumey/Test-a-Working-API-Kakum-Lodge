# Kakum Lodge API tests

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

Format the code with `./mvnw spotless:apply`.

## Status

Every scenario in the test plan is covered. The pipeline and the report are still to come.
