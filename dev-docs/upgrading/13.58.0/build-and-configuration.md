<!--
  Copyright 2015-2026 Ritense BV, the Netherlands.
  Licensed under EUPL, Version 1.2 (the "License");
  https://joinup.ec.europa.eu/collection/eupl/eupl-text-eupl-12
-->

# Build and configuration

> **Audience:** developers who maintain a Valtimo implementation with its own Gradle or Maven build,
> `application.yml`, and Logback configuration. If you run the default Docker images unchanged,
> nothing on this page applies.

This page covers steps 2 and 3 of the [upgrade checklist](./README.md#upgrade-checklist). Code changes are on
[Code and tests](./code-and-tests.md).

## Build

### Bump Valtimo and keep the platform

Keep importing the `valtimo-dependency-versions` platform and change the version to 13.58.0.

Gradle:

```groovy
dependencies {
    implementation platform("com.ritense.valtimo:valtimo-dependency-versions:13.58.0")
    implementation "com.ritense.valtimo:valtimo-dependencies"
}
```

Maven:

```xml
<dependencyManagement>
  <dependencies>
    <dependency>
      <groupId>com.ritense.valtimo</groupId>
      <artifactId>valtimo-dependency-versions</artifactId>
      <version>13.58.0</version>
      <type>pom</type>
      <scope>import</scope>
    </dependency>
  </dependencies>
</dependencyManagement>
```

The platform imports Spring Boot's dependency management, so you get Spring Boot 4.1.3 versions for
everything Boot manages. On top of that it sets newer versions for known CVEs:

- Tomcat 11.0.29 (every artifact that Boot manages with `tomcat.version`)
- Hibernate 7.4.17 (every artifact that Boot manages with `hibernate.version`)
- RESTEasy 6.2.20 (the client, core, and provider modules that Valtimo uses)
- PostgreSQL driver 42.7.15
- Bouncy Castle 1.87
- mime4j 0.8.15
- zstd-jni 1.5.7-28
- org.json 20260814
- Liquibase 4.33.0, pinned with `strictly`

{% hint style="warning" %}
Do not set lower versions of these libraries yourself. A project that overrides one of them with an
older version gets the vulnerable version back.
{% endhint %}

{% hint style="warning" %}
The platform's versions only win in a plain Gradle platform import. Spring Boot's BOM overrides them
when your build applies the `io.spring.dependency-management` plugin, or in Maven when your project
uses `spring-boot-starter-parent` or imports `spring-boot-dependencies` before this BOM. You then get
Boot 4.1.3's versions: Tomcat 11.0.27, Hibernate 7.4.15, PostgreSQL driver 42.7.14, and Liquibase
5.0.4. Set Boot's version properties yourself, as Valtimo's own build does (`backend/build.gradle`):

```groovy
ext["tomcat.version"] = "11.0.29"
ext["hibernate.version"] = "7.4.17.Final"
ext["postgresql.version"] = "42.7.15"
ext["liquibase.version"] = "4.33.0"
```

In Maven, set the same properties in `<properties>`.
{% endhint %}

`jackson-bom` and `junit-bom` are gone from the platform: Spring Boot manages Jackson, JUnit, and
Kotlin (2.3.21). Remove your own overrides unless you have a reason for them.

### Drop versions that Boot manages

The Valtimo applications no longer set versions for the PostgreSQL and MySQL drivers and for
`amqp-client`, and the platform no longer overrides `amqp-client`. Boot manages all three. Remove
explicit versions and let the platform decide:

```groovy
dependencies {
    implementation "org.postgresql:postgresql"
    implementation "com.mysql:mysql-connector-j"
    implementation "com.rabbitmq:amqp-client"
}
```

### Boot starters and modules

| Spring Boot 3 | Spring Boot 4 |
|---------------|---------------|
| `spring-boot-starter-web` | `spring-boot-starter-webmvc` |
| `spring-boot-starter-aop` | `spring-boot-starter-aspectj` |
| `spring-boot-starter-oauth2-client` | `spring-boot-starter-security-oauth2-client` |
| `spring-boot-starter-oauth2-resource-server` | `spring-boot-starter-security-oauth2-resource-server` |

`spring-boot-starter-aop` no longer exists in Boot 4. The other three old names still work but are
deprecated.

Boot 4 also split its auto-configuration into modules. Features that used to work because they were
in the big `spring-boot-autoconfigure` jar now need their own dependency. These are the ones Valtimo
modules needed:

| Feature | Dependency |
|---------|------------|
| Spring cache | `spring-boot-cache` (or `spring-boot-starter-cache`) |
| Jersey (the Operaton REST API needs a `JerseyApplicationPath` bean) | `spring-boot-starter-jersey`. Valtimo's `core` brings it through Operaton's REST starter |
| `RestClient` and `RestTemplate` builders | `spring-boot-restclient` (or `spring-boot-starter-restclient`) |
| `WebClient` builder | `spring-boot-webclient` |
| Liquibase auto-configuration | `spring-boot-liquibase` |
| OAuth2 client properties | `spring-boot-security-oauth2-client` |

If the application starts without a feature you rely on, a missing Boot module is the usual cause.

### Declare what no longer arrives transitively

| What | Notes |
|------|-------|
| `io.hypersistence:hypersistence-utils-*` | `contract` no longer exports it. Valtimo maps JSON columns with Hibernate's own `@JdbcTypeCode(SqlTypes.JSON)`, see [JSON columns](./code-and-tests.md#json-columns). Do not add hypersistence back: the only line for Hibernate 7.4 needs Jackson 3. |
| Zalando problem libraries (`org.zalando:problem*`) | Replaced by `ProblemException`, see [Error handling](./code-and-tests.md#error-handling). |
| `com.google.code.findbugs:jsr305` (`javax.annotation.Nullable` and friends) | Declare it, or use the Jakarta or JSpecify annotations. |
| faux-pas and `org.apiguardian:apiguardian-api` | Declare them if your code uses them. |
| `spring-webmvc`, `jakarta.validation-api`, `jakarta.annotation-api` | `contract` alone no longer brings these. The aggregate `valtimo-dependencies` and `valtimo-gzac-dependencies` still do. |

If your project depends on `contract` or another single Valtimo module, and not on one of the two
aggregates, declare for example `spring-boot-starter-webmvc` and
`jakarta.validation:jakarta.validation-api` yourself.

### Changed coordinates and versions

| Library | Change |
|---------|--------|
| zjsonpatch | Now `io.github.vishwakarma:zjsonpatch:0.6.4`. The package names stay the same. Remove `com.flipkart.zjsonpatch`, or two copies of the same package end up on the classpath. A root `replace` applied in place now throws. |
| Spring Cloud Stream | Use the 5.0 line (`5.0.5`). 5.1 belongs to Spring Boot 4.2. |
| spring-retry | Not managed anymore. Use Spring Framework 7's `@Retryable` from `org.springframework.resilience.annotation` and add `@EnableResilientMethods` to a configuration class. |
| Liquibase | Pinned strictly to 4.33.0, see below. |
| OpenSearch client | spring-data-opensearch 3.1 uses Apache HttpClient 5, see below. |
| springdoc | Version 3, which reads models with Jackson 3. |

#### Liquibase

Boot 4.1.3 asks for Liquibase 5.0.4, which is licensed under the Functional Source License and not
under an open-source license. Valtimo stays on Liquibase 4.33.0, the last Apache 2.0 release, and
pins it strictly in the platform. Every request for Liquibase in your project resolves to 4.33.0.

Two consequences:

- A Gradle project that asks for Liquibase 5 itself fails to resolve with a strict-version conflict.
- Projects that use `liquibase-hibernate`, usually for `diffChangeLog`, need a version of their own:
  `liquibase-hibernate7` only exists for Liquibase 5, and `liquibase-hibernate6` does not work with
  Hibernate 7. Keep it in a separate configuration that does not use the platform, such as the
  `liquibaseRuntime` configuration of the Liquibase Gradle plugin. The platform no longer manages
  `liquibase-hibernate6`.

#### OpenSearch client

If you customize the OpenSearch REST client, for example to set TLS or credentials through a
`RestClientBuilderCustomizer`, the HTTP client is now Apache HttpClient 5. The dev application's
`InsecureSslOpenSearchClientConfig` (under `backend/apps/dev`) shows the move:

| HttpClient 4 | HttpClient 5 |
|--------------|--------------|
| `org.apache.http.auth.*` | `org.apache.hc.client5.http.auth.*` |
| `org.apache.http.conn.ssl.NoopHostnameVerifier`, `TrustAllStrategy` | `org.apache.hc.client5.http.ssl.NoopHostnameVerifier`, `TrustAllStrategy` |
| `org.apache.http.ssl.SSLContextBuilder` | `org.apache.hc.core5.ssl.SSLContextBuilder` |
| `loadTrustMaterial(TrustAllStrategy.INSTANCE)` | `loadTrustMaterial(null, TrustAllStrategy.INSTANCE)` |
| `httpClientBuilder.setSSLContext(...)` and `setSSLHostnameVerifier(...)` | `setConnectionManager(PoolingAsyncClientConnectionManagerBuilder.create().setTlsStrategy(ClientTlsStrategyBuilder.create().setSslContext(...).setHostnameVerifier(...).build()).build())` |
| `AuthScope.ANY` | `AuthScope(null, -1)` |
| `UsernamePasswordCredentials(user, password)` | `UsernamePasswordCredentials(user, password.toCharArray())` |
| `org.apache.http.impl.client.BasicCredentialsProvider` | `org.apache.hc.client5.http.impl.auth.BasicCredentialsProvider` |

### Kotlin

Valtimo is compiled for Kotlin API and language version 2.3, so projects and plugins that are written in
Kotlin need Kotlin 2.2 or later (Kotlin reads metadata one version ahead). Nothing else is required.

If you can, use Kotlin 2.4.20 or later in your own build: earlier versions are affected by
CVE-2026-53914 (unsafe deserialization of Kotlin build cache metadata) in the compiler. Spring Boot
manages 2.3.21, so choose the version yourself.

Two Kotlin details you may hit:

**JPA entities and `kotlin-jpa`.** Since Kotlin 2.3 the `kotlin-jpa` plugin also opens entity classes,
which turns their lazy relations into real Hibernate proxies. Code that reads such a relation outside
a transaction, or that serializes the entity, can then fail with a `LazyInitializationException`. To
keep the old behavior, replace `kotlin-jpa` with `kotlin-noarg` and name the Jakarta annotations,
as Valtimo does (see `backend/build.gradle`):

```groovy
plugins {
    id "org.jetbrains.kotlin.plugin.noarg" version "<your Kotlin version>"
}

noArg {
    annotation("jakarta.persistence.Entity")
    annotation("jakarta.persistence.Embeddable")
    annotation("jakarta.persistence.MappedSuperclass")
}
```

**Annotation targets.** Valtimo compiles with `-Xannotation-default-target=first-only`. Your project
chooses its own setting on Kotlin 2.3. If you use `param-property`, annotate constructor-injected
mocks with `@param:Mock`, or the test holds a different mock than the class under test when it runs
with `MockitoExtension`.

### Plugins

- Upgrade every Valtimo plugin to the version that is compatible with Valtimo 13.58.0.
- Rebuild your own plugins against 13.58.0.

Plugins built against Valtimo on Boot 3 fail at startup.

### Check whether you still need Jackson 2

Jackson 2 stays on the classpath because Operaton, the Keycloak admin client, and jjwt use it. Code that
imports `com.fasterxml.jackson` therefore still compiles, without a warning. That does not mean it still
works as before: an injected Jackson 2 `ObjectMapper` is no longer Valtimo's mapper, see
[Code that injects a Jackson 2 ObjectMapper](./code-and-tests.md#code-that-injects-a-jackson-2-objectmapper).
Go through every place where your code uses Jackson 2, and port it to Jackson 3 unless one of the reasons
below applies.

#### Where Jackson 3 is enough

When JSON only passes through your code as text, the Jackson version does not matter. The JSON is the
same; only the Java types in your code change. Port this code to Jackson 3:

- REST requests and responses, in your controllers and in HTTP clients built from Boot's builders, see
  [HTTP clients](./code-and-tests.md#http-clients).
- JSON columns in the database, see [JSON columns](./code-and-tests.md#json-columns).
- JSON files and messages that your code reads or writes.

#### Where the Java class is stored

Operaton stores a JSON node process variable with Java serialization, so the stored variable names the
node's Java class. Valtimo 13.57 and earlier stored Jackson 2 nodes (`com.fasterxml.jackson.databind.JsonNode`),
and Valtimo 13.58.0 keeps storing Jackson 2 nodes:

- Process instances that started before the upgrade and after it have variables of the same type, so BPMN
  expressions and code that read them behave the same. Expressions keep Jackson 2's lenient accessors.
- After a rollback to 13.57, which has no Jackson 3, the variables still load. A variable stored as a
  Jackson 3 node does not: 13.57 cannot deserialize it, so every read of that variable fails.

Do the same in your own code. Convert a Jackson 3 node to Jackson 2 before you store it as a process
variable, and expect a Jackson 2 node when you read one. `LegacyJsonNodes` in
`com.ritense.valtimo.contract.json` has the helpers:

| Function | Use |
|----------|-----|
| `toJackson2(node)` | Convert a Jackson 3 node before you store it as a process variable |
| `toJackson3(value)` | Convert a process variable that you read to a Jackson 3 node. Returns any other value unchanged |
| `isJackson2Node(value)` | Check whether a value is a Jackson 2 node |

The helpers take and return Jackson 3 types or `Any`, so code that uses them needs no Jackson 2 import:

```kotlin
import com.ritense.valtimo.contract.json.LegacyJsonNodes
import org.operaton.bpm.engine.delegate.DelegateExecution
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

class MyResultVariables(private val objectMapper: ObjectMapper) {

    fun store(execution: DelegateExecution, result: MyResult) {
        val node: JsonNode = objectMapper.valueToTree(result)
        execution.setVariable("myResult", LegacyJsonNodes.toJackson2(node))
    }

    fun read(execution: DelegateExecution): JsonNode? =
        LegacyJsonNodes.toJackson3(execution.getVariable("myResult")) as JsonNode?
}
```

The Exact and Besluiten API plugins store their results this way. Valtimo's mapper writes Jackson 2 nodes
as the JSON they hold, so a REST response or `valueToTree` call that contains such a variable needs no
conversion.

The other reason to keep Jackson 2 is a library that is built on it, such as the Keycloak admin client.
Keep that code in as few files as possible.

#### Guard your build

Valtimo's build fails when main code uses Jackson 2 databind, core, or modules, and when code calls
`JsonNode.map` (see [Jackson 3](./code-and-tests.md#jackson-3)). Its exceptions are one Keycloak service
and `LegacyJsonNodes` itself. To keep Jackson 2 from coming back into your code, copy
`backend/gradle/jackson3-checks.gradle` into your build. It registers the tasks `checkNoJackson2` and
`checkNoJsonNodeMap` and runs them with `check` and `assemble`. Adapt two things: `backendDir`, which
points at Valtimo's `backend` folder, and the `jackson2Allowed` list of files, relative to that folder,
that may keep using Jackson 2.

## Configuration

### Auto-configuration excludes

Boot 4 moved its auto-configuration classes. Boot silently ignores an exclude for a class that does not
exist anymore, so the auto-configuration you meant to switch off runs again, without an error. Check
`spring.autoconfigure.exclude` and `@SpringBootApplication(exclude = …)`:

| Boot 3 | Boot 4 |
|--------|--------|
| `org.springframework.boot.actuate.autoconfigure.metrics.web.tomcat.TomcatMetricsAutoConfiguration` | `org.springframework.boot.tomcat.autoconfigure.metrics.TomcatMetricsAutoConfiguration` |
| `org.springframework.boot.autoconfigure.amqp.RabbitAutoConfiguration` | `org.springframework.boot.amqp.autoconfigure.RabbitAutoConfiguration` |
| `org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration` | `org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration` |
| `org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration` | `org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration` |

For other classes, look up the new name in the
[Spring Boot 4.0 migration guide](https://github.com/spring-projects/spring-boot/wiki/Spring-Boot-4.0-Migration-Guide).

Add a test that fails when an excluded class is not on the classpath. This is the test that the
Valtimo applications use (`backend/apps/*/src/test/kotlin/com/ritense/valtimo/AutoConfigureExcludeTest.kt`).
It reads `config/application.yml` from your application's classpath. An exclude for a Boot module that is
not on the classpath fails the test, so remove such an exclude instead of renaming it. The Valtimo
application, which has no RabbitMQ, removed its `RabbitAutoConfiguration` exclude for this reason:

```kotlin
package com.example.myapp

import org.junit.jupiter.api.Test
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean
import org.springframework.core.io.ClassPathResource
import org.springframework.util.ClassUtils
import kotlin.test.assertTrue

class AutoConfigureExcludeTest {

    @Test
    fun `excluded auto-configurations exist on the classpath`() {
        val yaml = YamlPropertiesFactoryBean().apply {
            setResources(ClassPathResource("config/application.yml"))
        }.`object` ?: error("config/application.yml not found")
        val excluded = yaml.stringPropertyNames()
            .filter { it.startsWith("spring.autoconfigure.exclude") }
            .map { yaml.getProperty(it) }

        assertTrue(excluded.isNotEmpty())
        val missing = excluded.filterNot { ClassUtils.isPresent(it, javaClass.classLoader) }
        assertTrue(missing.isEmpty(), "spring.autoconfigure.exclude entries not on the classpath: $missing")
    }
}
```

### Hibernate and logging leftovers

Remove these dead settings from `application.yml` and `logback-spring.xml`. The default Valtimo
applications dropped them:

| Setting | Why |
|---------|-----|
| `spring.jpa.properties.hibernate.naming-strategy: org.springframework.boot.orm.jpa.hibernate.SpringNamingStrategy` | The class does not exist anymore. Boot's naming strategies are configured with `spring.jpa.hibernate.naming.*`. |
| `spring.jpa.properties.hibernate.cache.region.factory_class: org.hibernate.cache.ehcache.SingletonEhCacheRegionFactory` | Hibernate 7 has no Ehcache 2 region factory. |
| `<logger name="net.sf.ehcache" …/>` | Ehcache 2 is not used anymore. |
| `<logger name="io.hypersistence.utils.hibernate" …/>` | Valtimo no longer brings hypersistence. |

### Jackson

Valtimo's Jackson 3 mapper is the one Boot builds from the `spring.jackson.*` properties. It also is
the mapper you get when you inject `tools.jackson.databind.ObjectMapper` or `JsonMapper`.

- **`spring.jackson.*` configures Valtimo's mapper.** Keys that Boot 3 accepted may not exist in Boot 4,
  or may silently do nothing, see below. A few settings are applied by Valtimo after Boot's, so the
  matching keys have no effect: `spring.jackson.date-format`, `spring.jackson.mapper.default-view-inclusion`,
  and parameter name and constructor detection.
- **Leave `use-jackson2-defaults` and `find-and-add-modules` as they are.** Valtimo sets
  `spring.jackson.use-jackson2-defaults=true`, `spring.jackson.find-and-add-modules=false`, and a maximum
  nesting depth of 1000, through `JacksonDefaultsEnvironmentPostProcessor` with the lowest precedence.
  Changing them changes Valtimo's JSON.
- **Keep the time zone on UTC.** Valtimo sets the JVM default time zone to UTC when the application is
  ready, or to the value of the `timezone` property. Valtimo's date format ends in a literal `Z`, so
  any other zone writes wrong timestamps.
- **Remove `spring.http.converters.preferred-json-mapper`** if you set it. Valtimo does not use it, and
  setting it to `jackson2` adds a second, Jackson 2 HTTP message converter.
- **`spring.jackson2.*` only configures Boot's plain Jackson 2 mapper.** That mapper exists because
  Operaton depends on `spring-boot-jackson2`. Use these keys only for code that still injects a
  `com.fasterxml.jackson.databind.ObjectMapper`, see
  [Code that injects a Jackson 2 ObjectMapper](./code-and-tests.md#code-that-injects-a-jackson-2-objectmapper).

Boot 4 changed the Jackson property groups. These Boot 3 keys need to move:

| Boot 3 key | Boot 4 key | Effect when not moved |
|------------|------------|-----------------------|
| `spring.jackson.parser.*` | `spring.jackson.read.*` for stream features, `spring.jackson.json.read.*` for JSON features | Silently ignored |
| `spring.jackson.generator.*` | `spring.jackson.write.*` for stream features, `spring.jackson.json.write.*` for JSON features | Silently ignored |
| `spring.jackson.serialization.write-dates-as-timestamps` | `spring.jackson.datatype.datetime.write-dates-as-timestamps` | Fails at startup |
| Other `serialization.*`, `deserialization.*`, and `mapper.*` keys for features that Jackson 3 removed or renamed | The feature's new name or group | Fails at startup |

Some features were renamed on the way: `parser.allow-comments` becomes
`spring.jackson.json.read.allow-java-comments`, and `generator.write-bigdecimal-as-plain` becomes
`spring.jackson.write.write-bigdecimal-as-plain`. Because the `parser` and `generator` keys are
ignored without an error, the application starts but behaves differently: without
`write-bigdecimal-as-plain`, a `BigDecimal` such as `1E+3` is no longer written as `1000`. Search your
configuration for both groups.

Add `org.springframework.boot:spring-boot-properties-migrator` as a runtime dependency temporarily to
get a startup report of renamed and removed keys, and remove it again afterwards.

### Logback

Boot 4 no longer has `org.springframework.boot.logging.logback.ApplicationNameConverter`. A custom
`logback-spring.xml` with a `conversionRule` for it, or with `%applicationName` in a pattern, fails to
initialize logging. Remove the conversion rule and replace `%applicationName` with `%esb(){APPLICATION_NAME}`.
Valtimo's own `valtimo-defaults.xml` (module `logging`) uses this console pattern part:

```xml
%clr(%esb(){APPLICATION_NAME}%esb{APPLICATION_GROUP}[%15.15t]){faint}
```

## Troubleshooting

| Symptom | Cause | Fix |
|---------|-------|-----|
| An auto-configuration you excluded runs again | The excluded class name is the Boot 3 name, so Boot ignores it | Update the class name, see [Auto-configuration excludes](#auto-configuration-excludes), and add `AutoConfigureExcludeTest` |
| The application stops at startup while initializing logging | `logback-spring.xml` still declares `ApplicationNameConverter` or uses `%applicationName` | Use `%esb(){APPLICATION_NAME}` |
| Gradle fails with a strict-version conflict on `liquibase-core` | Boot's BOM, applied by the `io.spring.dependency-management` plugin, or another dependency asks for Liquibase 5 | Set `ext["liquibase.version"] = "4.33.0"`, see [Bump Valtimo and keep the platform](#bump-valtimo-and-keep-the-platform). Keep other Liquibase 5 dependencies out of the platform's configurations, see [Liquibase](#liquibase) |
| A plugin fails to load at startup | The plugin was built against Valtimo on Spring Boot 3 | Upgrade it to the version that is compatible with 13.58.0, or rebuild it |
| A `spring.jackson.*` setting has no effect | The key group moved in Boot 4 (`parser`, `generator`) | Move it, see [Jackson](#jackson) |
| The application fails at startup on a `spring.jackson.*` key | The feature no longer exists in that group | Move it to the group the error names |
| A Spring or Boot feature stopped working without an error | The Boot module is no longer on the classpath | Add the module, see [Boot starters and modules](#boot-starters-and-modules) |

## Related

- [Upgrade to Valtimo 13.58.0](./README.md)
- [Code and tests](./code-and-tests.md)
