---
name: maven-install
description: Install Java 21 and Maven, then build, test and run this cart-service project. Use when Maven or Java is missing, when `mvn` is not found, or when asked to set up, build, test or run the project.
---

# Maven installation and build for cart-service

This project is Spring Boot 3.5 on Java 21, built with Maven (3.9 or later).

## 1. Check what is already installed

```bash
java -version   # needs 21 or later
mvn -version    # needs 3.9 or later, and must report Java 21+
```

If both pass, skip to step 3.

## 2. Install what is missing

### Linux (Debian/Ubuntu)

```bash
sudo apt-get update
sudo apt-get install -y openjdk-21-jdk maven
```

Ubuntu 24.04 ships Maven 3.8, which is older than 3.9. In that case install Maven from the Apache archive:

```bash
MVN_VERSION=3.9.9
curl -fsSL https://archive.apache.org/dist/maven/maven-3/${MVN_VERSION}/binaries/apache-maven-${MVN_VERSION}-bin.tar.gz -o /tmp/maven.tar.gz
sudo tar -xzf /tmp/maven.tar.gz -C /opt
sudo ln -sf /opt/apache-maven-${MVN_VERSION}/bin/mvn /usr/local/bin/mvn
```

### macOS (Homebrew)

```bash
brew install openjdk@21 maven
```

### Windows

```powershell
winget install EclipseAdoptium.Temurin.21.JDK
winget install Apache.Maven
```

Open a new terminal afterwards so PATH is refreshed.

### SDKMAN (any OS with bash)

```bash
sdk install java 21-tem
sdk install maven
```

### JAVA_HOME

If `mvn -version` shows the wrong Java, point JAVA_HOME at the JDK 21 folder, for example:

```bash
export JAVA_HOME=$(brew --prefix openjdk@21)        # macOS with Homebrew
export JAVA_HOME=$(/usr/libexec/java_home -v 21)     # macOS with another JDK installer
export JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64  # Ubuntu (java-21-openjdk-arm64 on ARM)
```

Run `mvn -version` again to confirm.

## 3. Build and test

From the project root (where `pom.xml` is):

```bash
mvn clean test      # runs all unit tests; no Docker or network needed
mvn clean package   # runs the tests, then builds target/cart-service-1.0.0.jar
```

The tests use an in-memory H2 database and a mocked Price API, so they pass offline.

## 4. Run the app

```bash
mvn spring-boot:run
# or, after mvn clean package:
java -jar target/cart-service-1.0.0.jar
```

It starts on http://localhost:8080. Try it with the Postman collection in `postman/cart-service.postman_collection.json`, or:

```bash
curl -X POST localhost:8080/cart/items -H 'Content-Type: application/json' -d '{"product":"cornflakes","quantity":1}'
curl localhost:8080/cart
```

Adding items calls the live Price API at https://equalexperts.github.io, so running the app needs internet access.

## Troubleshooting

- `mvn: command not found`: Maven isn't on PATH; reopen the terminal or redo the install step.
- `release version 21 not supported`: Maven is running on an older JDK; fix JAVA_HOME.
- Dependency download errors behind a proxy: set the proxy in `~/.m2/settings.xml`.
- Port 8080 in use: run with `mvn spring-boot:run -Dspring-boot.run.arguments=--server.port=8081`.
