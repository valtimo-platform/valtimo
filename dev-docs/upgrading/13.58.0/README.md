<!--
  Copyright 2015-2026 Ritense BV, the Netherlands.
  Licensed under EUPL, Version 1.2 (the "License");
  https://joinup.ec.europa.eu/collection/eupl/eupl-text-eupl-12
-->

# Upgrade to Valtimo 13.58.0

> **Audience:** teams that build their own Valtimo application (own build, custom code, own
> configuration), plugin authors, and operators.
>
> No code changes are needed when you run the default Docker images (`gzac-backend`,
> `valtimo-backend`) without your own plugins or code. For you only
> [Database and operations](./database-and-operations.md) applies, and only when you run MySQL.

Valtimo 13.58.0 moves the backend platform from Spring Boot 3.5, Operaton 1.0.3, and Jackson 2 to
Spring Boot 4.1.3, Operaton 2.2.2, and Jackson 3. This guide lists what that means for an
implementation project and for the servers it runs on.

## What stays the same

- REST API URLs, access rules, responses, and error bodies.
- JSON configuration files (case definitions, process links, roles, dashboards) and exports.
- Outbox events on RabbitMQ.
- Stored data. A database of 13.57 or earlier upgrades in place: the only schema change is a version
  row for Operaton. After a rollback to 13.57 the data can still be read, including JSON process
  variables.
- The frontend.

What changes is everything your project compiles against or configures: dependencies, auto-configuration
class names, Jackson types, Spring Security matchers, error-handling classes, test annotations, and
the supported database versions.

## Versions

| Component | Version |
|-----------|---------|
| Java | 21 |
| Spring Boot | 4.1.3 |
| Spring Framework | 7.0 |
| Spring Security | 7.1 |
| Hibernate ORM | 7.4.17 |
| Operaton | 2.2.2 |
| Jackson | 3.1 (Jackson 2 stays on the classpath for Operaton, the Keycloak admin client, and jjwt) |
| JUnit | 6 |
| Kotlin | 2.2 or later (Boot manages 2.3.21) |
| Tomcat | 11.0.29 |
| Liquibase | 4.33.0 (pinned strictly) |
| springdoc | 3.2 |
| Spring Cloud Stream | 5.0.x |
| spring-data-opensearch | 3.1 |
| ShedLock | 7.12 |
| MyBatis Spring Boot starter | 4.1 |
| zjsonpatch | 0.6.4 (`io.github.vishwakarma:zjsonpatch`) |
| PostgreSQL | 15 or later |
| MySQL | 8.4 or later |

## Upgrade checklist

Work through these in order. Each step links to the page that explains it.

1. **Upgrade the database server first.** Upgrade MySQL to 8.4 or later before you upgrade Valtimo.
   PostgreSQL 15 or later is the tested range. Valtimo 13.x runs on MySQL 8.4 and PostgreSQL 15 too, so
   you can do this ahead of the Valtimo upgrade. See [Database and operations](./database-and-operations.md).
2. **Update the build.** Bump Valtimo, keep the `valtimo-dependency-versions` platform, rename the
   Boot starters, and add what no longer arrives transitively. See
   [Build](./build-and-configuration.md#build).
3. **Update the configuration.** Fix auto-configuration excludes, Jackson properties, and Logback
   configuration. See [Configuration](./build-and-configuration.md#configuration). On MySQL, also
   [replace the Hibernate dialect](./database-and-operations.md#replace-the-mysql-dialect).
4. **Update the code.** Boot 4 package moves, Spring Security 7, Jackson 3, error handling, and
   Kotlin nullability. See [Code and tests](./code-and-tests.md).
5. **Update the tests.** `@MockitoBean`, JUnit 6, MockMvc and HTTP client helpers. See
   [Tests](./code-and-tests.md#tests).
6. **Update the plugins.** Upgrade every Valtimo plugin to the version that is compatible with
   Valtimo 13.58.0, and rebuild your own plugins against 13.58.0. Plugins built against Boot 3 fail
   at startup.
7. **Check the behavior after the upgrade.** A few behaviors differ in edge cases. See
   [Check after the upgrade](./code-and-tests.md#check-after-the-upgrade).

## Official migration guides

- [Spring Boot 4.0 migration guide](https://github.com/spring-projects/spring-boot/wiki/Spring-Boot-4.0-Migration-Guide)
- [Spring Security 7 migration guide](https://docs.spring.io/spring-security/reference/migration/index.html)
- [Hibernate ORM 7 migration guide](https://docs.jboss.org/hibernate/orm/7.0/migration-guide/migration-guide.html)
- [Jackson 3 migration guide](https://github.com/FasterXML/jackson/blob/main/jackson3/MIGRATING_TO_JACKSON_3.md)
- [Operaton 2 release notes](https://github.com/operaton/operaton/releases)
