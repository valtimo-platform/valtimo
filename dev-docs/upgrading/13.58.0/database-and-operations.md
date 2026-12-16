<!--
  Copyright 2015-2026 Ritense BV, the Netherlands.
  Licensed under EUPL, Version 1.2 (the "License");
  https://joinup.ec.europa.eu/collection/eupl/eupl-text-eupl-12
-->

# Database and operations

> **Audience:** operators and developers who run Valtimo against their own database server. On
> PostgreSQL 15 or later nothing on this page needs action; the work is for MySQL installations.

Valtimo 13.58.0 changes which database versions are supported and removes one deprecated Hibernate
dialect. The database schema itself upgrades in place: the only change is a new Operaton version row,
and no tables change.

## Supported databases

| Database | Supported | Notes |
|----------|-----------|-------|
| PostgreSQL | 15 or later | Tested on 15 and 17. Version 14 still works but is end of life and no longer tested. |
| MySQL | 8.4 or later | Tested on 8.4 LTS, the version Operaton 2.2 lists in its [supported environments](https://docs.operaton.org/docs/documentation/introduction/supported-environments). MySQL 8.0 and 8.3 are not supported. |
| MariaDB | Not supported | |

## Upgrade MySQL before Valtimo

Upgrade the MySQL server to 8.4 or later first. An existing database of Valtimo 13.57 or earlier runs on
MySQL 8.4 as well, so you can do this separately and verify it before you upgrade Valtimo.

MySQL 8.4 disables the `mysql_native_password` authentication plugin and removes two server options.
The data upgrades in place, but a database user that still authenticates with
`mysql_native_password` can no longer log in. This affects users created on MySQL 5.7, and users
created on MySQL 8.0 that was started with `--default-authentication-plugin=mysql_native_password`.

Before you upgrade the server:

1. Switch the Valtimo database user to `caching_sha2_password`:

   ```sql
   ALTER USER 'valtimo'@'%' IDENTIFIED WITH caching_sha2_password BY 'your-password';
   ```

2. Remove `--default-authentication-plugin` and `--ssl` from the server startup command. MySQL 8.4 no
   longer accepts them.
3. If the JDBC connection does not use TLS, add `allowPublicKeyRetrieval=true` to the JDBC URL.
   Without TLS, the driver needs it to log in with `caching_sha2_password`:

   ```text
   jdbc:mysql://localhost:3306/valtimo?allowPublicKeyRetrieval=true
   ```

{% hint style="warning" %}
As a stopgap you can start MySQL 8.4 with `mysql_native_password=ON`, which re-enables the old
plugin until you have migrated the users. Oracle has deprecated the plugin and it does not exist in
MySQL 9.
{% endhint %}

If you set `restrict_fk_on_non_standard_key=OFF` to create a new Valtimo 13.57 or earlier database on
MySQL 8.4, you can remove it after the upgrade. Valtimo 13.58.0 no longer creates the foreign keys
that MySQL 8.4 rejects. Existing databases already ran those changesets, so their schema does not
change.

## Replace the MySQL dialect

Hibernate 7 no longer has `org.hibernate.dialect.MySQL8Dialect`. On Spring Boot 3.5 the old name only
logged a warning; on Boot 4 the application does not start. If your configuration sets it, change it:

```yaml
spring:
  jpa:
    database-platform: org.hibernate.dialect.MySQLDialect
```

Search for `MySQL8Dialect` in `spring.jpa.database-platform` and in
`spring.jpa.properties.hibernate.dialect`. Configurations for PostgreSQL that use
`org.hibernate.dialect.PostgreSQLDialect` need no change.

## Operaton 2.2.2

Operaton moves from 1.0.3 to 2.2.2. The engine schema version becomes 7.25.0 and Valtimo only writes a
version row. No tables change.

The Operaton cockpit's first-run admin setup is stricter. It refuses to create the admin user when
any admin user or admin group member exists, when a user or a group with members has an `ALL` grant
on all authorizations, or when any user exists while authorization is disabled. On an existing installation you do not see this. It only matters when you
start a new, partly prepared database.

Script tasks and DMN JavaScript behave as before, including `autoStoreScriptVariables`.

## JSON columns on PostgreSQL

Valtimo now maps JSON columns with Hibernate's own JSON support instead of hypersistence-utils, and
Hibernate writes JSON values as `jsonb` on PostgreSQL. A few columns were created as plain `json`: the
display types of case list, task list, and search list columns, the form flow step columns, and the
case's relations and related files (`json_schema_document.document_relations` and `related_files`).
The column types do not change, but values written to them after the upgrade are in the normalized
`jsonb` form: object keys are re-sorted and duplicate keys are dropped. Existing rows are not rewritten.
The order of keys in a JSON object carries no meaning, and API output and exports are not affected. No
action is needed.

## Health probes

Spring Boot 4 enables the liveness and readiness health groups by default
(`management.endpoint.health.probes.enabled`). The default Valtimo images already set this
explicitly. If you build your own application and defined health groups that refer to
`readinessState` or `livenessState`, you no longer need to enable the probes yourself.

## Troubleshooting

| Symptom | Cause | Fix |
|---------|-------|-----|
| After upgrading MySQL, Valtimo fails to connect with an authentication error | The database user still uses `mysql_native_password` | Switch the user with `ALTER USER … IDENTIFIED WITH caching_sha2_password`, or temporarily start MySQL with `mysql_native_password=ON` |
| MySQL 8.4 does not start with an unknown option error | The startup command still has `--default-authentication-plugin` or `--ssl` | Remove both options |
| Login with `caching_sha2_password` fails with "Public Key Retrieval is not allowed" | The JDBC connection does not use TLS | Add `allowPublicKeyRetrieval=true` to the JDBC URL |
| Valtimo fails at startup with `Unable to resolve name [org.hibernate.dialect.MySQL8Dialect] as strategy [org.hibernate.dialect.Dialect]` | The dialect no longer exists in Hibernate 7 | Use `org.hibernate.dialect.MySQLDialect` |

## Related

- [Upgrade to Valtimo 13.58.0](./README.md)
- [Build and configuration](./build-and-configuration.md)
