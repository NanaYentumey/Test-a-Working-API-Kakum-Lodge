# syntax=docker/dockerfile:1
# The test suite. It needs a running API, named by API_BASE_URL, and exits with a non-zero code when
# any test fails.
FROM maven:3-eclipse-temurin-27@sha256:d83a21e811015316979636601b39ad091a98b3dd544268e4ebb3521401daa6b4

RUN useradd --create-home --uid 10001 tester && install -d -o 10001 /suite
USER 10001
WORKDIR /suite

COPY --chown=10001 pom.xml ./
COPY --chown=10001 src src
# Downloads everything a test run needs, so the finished image can test an API without internet
# access. Maven only fetches some of it when a test really runs, so one does. No API is running yet,
# so that test is expected to fail, and only here is the failure ignored.
RUN mvn -B -ntp test -Dtest=BookingHistoryTest#unknownBookingHasNoHistory \
        -Dmaven.test.failure.ignore=true \
    && rm -rf target/allure-results target/surefire-reports

ENTRYPOINT ["mvn", "-B", "-ntp", "--offline", "test"]
