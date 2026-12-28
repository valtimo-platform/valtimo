<!--
  Copyright 2015-2026 Ritense BV, the Netherlands.
  Licensed under EUPL, Version 1.2 (the "License");
  https://joinup.ec.europa.eu/collection/eupl/eupl-text-eupl-12
-->

# Code and tests

> **Audience:** developers who maintain custom Kotlin or Java code, plugins, and tests in a Valtimo
> implementation. If you run the default Docker images unchanged, nothing on this page applies.

This page covers steps 4, 5, and 7 of the [upgrade checklist](./README.md#upgrade-checklist). Do the
[build and configuration](./build-and-configuration.md) changes first: without them the code does not
compile against the new dependencies.

## Spring Boot 4 package moves

Spring Boot 4 split its auto-configuration into modules and moved many classes. Update your imports:

| Class | Spring Boot 3 package | Spring Boot 4 package |
|-------|-----------------------|-----------------------|
| `EntityScan` | `org.springframework.boot.autoconfigure.domain` | `org.springframework.boot.persistence.autoconfigure` |
| `LiquibaseProperties` | `org.springframework.boot.autoconfigure.liquibase` | `org.springframework.boot.liquibase.autoconfigure` |
| `DataSourceAutoConfiguration` | `org.springframework.boot.autoconfigure.jdbc` | `org.springframework.boot.jdbc.autoconfigure` |
| `HibernateJpaAutoConfiguration`, `HibernatePropertiesCustomizer` | `org.springframework.boot.autoconfigure.orm.jpa` | `org.springframework.boot.hibernate.autoconfigure` |
| `JacksonAutoConfiguration` | `org.springframework.boot.autoconfigure.jackson` | `org.springframework.boot.jackson.autoconfigure` |
| `Health`, `Status`, `HealthIndicator`, `AbstractHealthIndicator` | `org.springframework.boot.actuate.health` | `org.springframework.boot.health.contributor` |
| `StatusAggregator`, `HealthEndpointGroups`, `HealthEndpointGroup` | `org.springframework.boot.actuate.health` | `org.springframework.boot.health.actuate.endpoint` |
| `HealthEndpointProperties` | `org.springframework.boot.actuate.autoconfigure.health` | `org.springframework.boot.health.autoconfigure.actuate.endpoint` |
| `ConditionalOnEnabledHealthIndicator` | `org.springframework.boot.actuate.autoconfigure.health` | `org.springframework.boot.health.autoconfigure.contributor` |
| `RestTemplateBuilder`, `RestTemplateCustomizer`, `RestClientCustomizer` | `org.springframework.boot.web.client` | `org.springframework.boot.restclient` |
| `WebClientCustomizer` | `org.springframework.boot.web.reactive.function.client` | `org.springframework.boot.webclient` |
| `OAuth2ClientProperties` | `org.springframework.boot.autoconfigure.security.oauth2.client` | `org.springframework.boot.security.oauth2.client.autoconfigure` |
| `PathRequest` | `org.springframework.boot.autoconfigure.security.servlet` | `org.springframework.boot.security.autoconfigure.web.servlet` |
| `AutoConfigureMockMvc` (tests) | `org.springframework.boot.test.autoconfigure.web.servlet` | `org.springframework.boot.webmvc.test.autoconfigure` |
| `AutoConfigureWebTestClient` (tests) | `org.springframework.boot.test.autoconfigure.web.reactive` | `org.springframework.boot.webtestclient.autoconfigure` |

One change is not a plain move: `ClientsConfiguredCondition` is replaced by the annotation
`@ConditionalOnOAuth2ClientRegistrationProperties` in `org.springframework.boot.security.oauth2.client.autoconfigure`.

## Spring 7 nullability in Kotlin

Spring Framework 7 and Spring Data 4 annotate their APIs with JSpecify nullability. Kotlin reads those
annotations, so code that compiled against Spring 6 may not compile anymore. The errors you are most
likely to meet:

| Compile error | Fix |
|---------------|-----|
| Type argument is not within its bounds in `PageImpl<T>`, `Specification<T>`, or Spring Data APIs | Declare the type parameter as `T : Any` |
| `ResponseEntity<T?>` does not match a controller return type | Use `ResponseEntity<T>`. Return `ResponseEntity.noContent().build()` instead of `ResponseEntity.ok(null)` |
| `HttpHeaders` has no `contains`, `keys`, or other `Map` members | `HttpHeaders` no longer extends `Map`. Use `containsHeader(name)` and `headerNames()` |
| `GrantedAuthority.authority` is `String?` | Use `mapNotNull { it.authority }` |
| `Specification.toPredicate` parameters are non-null | Remove the `?` from the parameter types of your override |
| `JpaSpecificationExecutor.delete(Specification)` is gone | Use `delete(DeleteSpecification)` or `delete(PredicateSpecification)`, or `findAll(specification)` followed by `deleteAll(entities)` |
| `Array<Resource?>` does not match a Spring API | Use `Array<Resource>` |
| `MutableMap<String?, Any?>` does not match `HibernatePropertiesCustomizer.customize` | Use `MutableMap<String, Any>` |
| `entity.id` is nullable where `getId()` is annotated nullable | Handle the null, or use `requireNotNull` |
| Setting a property such as `threadNamePrefix` on `ThreadPoolTaskExecutor` does not compile | Call `setThreadNamePrefix(…)` |

Mockito matchers may need explicit type arguments, for example `any<Specification<T>>()`.

## Spring Security 7

Spring Security 7 removes `AntPathRequestMatcher`. Replace
`AntPathRequestMatcher.antMatcher(method, pattern)` with
`PathPatternRequestMatcher.pathPattern(method, pattern)` from
`org.springframework.security.web.servlet.util.matcher`. It takes the same arguments.
`PathPatternRequestMatcher` already exists in Spring Security 6.5, so you can make this change on 13.x,
before the upgrade.

```kotlin
package com.example.myapp.security

import com.ritense.valtimo.contract.authentication.AuthoritiesConstants.ADMIN
import com.ritense.valtimo.contract.security.config.HttpConfigurerConfigurationException
import com.ritense.valtimo.contract.security.config.HttpSecurityConfigurer
import org.springframework.core.annotation.Order
import org.springframework.http.HttpMethod.POST
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher.pathPattern
import org.springframework.stereotype.Component

@Order(0)
@Component
class MyHttpSecurityConfigurer : HttpSecurityConfigurer {

    override fun configure(http: HttpSecurity) {
        try {
            http.authorizeHttpRequests { requests ->
                requests
                    .requestMatchers(pathPattern(POST, "/api/my-module/notification")).hasAuthority(ADMIN)
            }
        } catch (e: Exception) {
            throw HttpConfigurerConfigurationException(e)
        }
    }
}
```

`PathPatternRequestMatcher` follows PathPattern rules, which are stricter than Ant rules:

- A pattern must start with `/`.
- `**` can only be used once, at the start or the end of a pattern, not in the middle.
- Each path variable name can be used once per pattern.

A pattern that breaks these rules stops the application at startup, so a mistake shows up right away.

If you subclass `AuthorizeRequestsHttpSecurityConfigurer`, its `antMatcher(method, pattern)` extension still
works and your code still compiles. It is now backed by `pathPattern`, so your patterns follow the same
PathPattern rules.

External plugin manifests keep their Ant-style grant patterns, including `**` in the middle of a path.
API URLs and access rules do not change.

Spring Security 7 also removes the deprecated non-lambda `HttpSecurity` methods. Use the lambda DSL,
for example `http.csrf { it.disable() }` instead of `http.csrf().disable()`, and the same for `headers`,
`sessionManagement`, and `exceptionHandling`. `DaoAuthenticationProvider` takes the `UserDetailsService`
in its constructor.

## HTTP clients

On Spring Framework 7, `RestClient.builder()`, `RestTemplate()`, `new RestTemplateBuilder()`, and
`WebClient.builder()` choose Jackson 3 and know nothing about Valtimo's mapper. Inject Boot's builders
instead. Boot configures them with Valtimo's mapper and the other converters of the application:

```kotlin
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClient

@Component
class MyApiClient(restClientBuilder: RestClient.Builder) {
    private val restClient = restClientBuilder.baseUrl("https://api.example.com").build()
}
```

The same applies to `RestTemplateBuilder` and `WebClient.Builder`. To add a message converter, keep the
defaults: on `RestClient.Builder` call `configureMessageConverters { … }` instead of `messageConverters(…)`,
on `RestTemplateBuilder` call `additionalMessageConverters(…)`, and on `WebClient.Builder` use
`codecs { … }`.

## Jackson 3

Valtimo's public signatures now use Jackson 3 (`tools.jackson.*`). This is the largest part of the
code changes.

### Imports and API changes

| Jackson 2 | Jackson 3 |
|-----------|-----------|
| `com.fasterxml.jackson.databind.*` | `tools.jackson.databind.*` |
| `com.fasterxml.jackson.core.*` | `tools.jackson.core.*` |
| `com.fasterxml.jackson.module.*` | `tools.jackson.module.*` |
| `com.fasterxml.jackson.annotation.*` | Unchanged |
| `JsonProcessingException` (checked) | `tools.jackson.core.JacksonException` (unchecked) |
| `node.fields()` | `node.properties()` |
| `node.fieldNames()` | `node.propertyNames()` |
| `node.elements()` | `node.values()` |
| `node.isTextual`, `textValue()`, `asText()` | `node.isString`, `stringValue()`, `asString()`. The old names still compile, deprecated, and are strict, see [Strict accessors](#strict-accessors) |
| `generator.writeStringField(…)` and the like | `generator.writeStringProperty(…)` and the like |
| `mapper.copy()`, `mapper.registerModule(…)` | `mapper.rebuild()`, then `addModule(…)` and `build()` |

Mappers are immutable after they are built. To derive a mapper with another configuration:

```kotlin
import tools.jackson.databind.json.JsonMapper
import tools.jackson.databind.module.SimpleModule

fun withModule(mapper: JsonMapper): JsonMapper =
    mapper.rebuild().addModule(SimpleModule("MyModule")).build()
```

Kotlin cannot call `rebuild()` on a mapper typed `ObjectMapper`, which is how Valtimo's mapper is usually
injected. Use `JsonMappers.rebuild(mapper)` from `com.ritense.valtimo.contract.json` instead.

In Kotlin, `arrayNode.map { }` does not map the elements: Jackson 3's `JsonNode.map` member maps the node
itself, and Kotlin picks the member over `Iterable.map`. Use `arrayNode.values().map { }`.
The `checkNoJsonNodeMap` task in [Build](./build-and-configuration.md#guard-your-build)
catches this.

### Strict accessors

`asText()`, `asInt()`, `intValue()`, `booleanValue()`, and similar accessors on `JsonNode` now throw when
the node has another type. Jackson 2 returned a default. This affects your code and expressions that work
on Jackson 3 nodes. JSON process variables that Valtimo stores stay Jackson 2 nodes, so expressions on
them behave as before.

`com.ritense.valtimo.contract.json` has extension functions that keep the Jackson 2 behavior (the file
is `JsonNodes.kt`; Java callers use the class `JsonNodes`):

| Jackson 2 call | Replacement |
|----------------|-------------|
| `textValue()` | `textOrNull()` |
| `asText()` | `asTextLenient()` |
| `asText(default)` | `asTextLenient(default)` (Java: `asTextLenientOrDefault`) |
| `asInt()`, `asInt(default)` | `asIntLenient()`, `asIntLenient(default)` |
| `asLong()`, `asLong(default)` | `asLongLenient()`, `asLongLenient(default)` |
| `asDouble()`, `asDouble(default)` | `asDoubleLenient()`, `asDoubleLenient(default)` |
| `asBoolean()`, `asBoolean(default)` | `asBooleanLenient()`, `asBooleanLenient(default)` |
| `intValue()` | `intValueLenient()` |
| `longValue()` | `longValueLenient()` |
| `doubleValue()` | `doubleValueLenient()` |
| `decimalValue()` | `decimalValueLenient()` |
| `numberValue()` | `numberOrNull()` |
| `booleanValue()` | `booleanValueLenient()` |

```kotlin
import com.ritense.valtimo.contract.json.asBooleanLenient
import com.ritense.valtimo.contract.json.asTextLenient
import com.ritense.valtimo.contract.json.textOrNull
import tools.jackson.databind.JsonNode

fun read(node: JsonNode) {
    val name: String? = node.path("name").textOrNull()
    val flag: Boolean = node.path("flag").asBooleanLenient(false)
    val items: List<String> = node.path("items").values().map { it.asTextLenient() }
}
```

You can also check the node type before you read it.

### Exceptions

`ObjectMapper.convertValue` throws `JacksonException` instead of `IllegalArgumentException`. Code that
catches `IllegalArgumentException` around a conversion must catch `JacksonException`.

### Subtypes and modules

A built mapper cannot change, so subtypes and modules are registered with `JacksonModule` beans. Every
`JacksonModule` bean is added to Valtimo's mapper. Code that calls `registerModule` or `registerSubtypes`
on Valtimo's mapper must move to a bean.

The `ObjectMapperConfigurer` classes in `search` and `form-flow` no longer exist. `NamedType` beans for
display type parameters and form flow step types still work, but they must be
`tools.jackson.databind.jsontype.NamedType`.

{% hint style="warning" %}
A Jackson 2 `com.fasterxml.jackson.databind.Module` or `NamedType` bean still compiles, because Jackson 2
stays on the classpath, but Valtimo ignores it without an error. Check for leftover beans of these types.
{% endhint %}

A custom `ProcessLinkMapper` can no longer register the subtypes of its DTOs on the mapper, for example in
`init`: Jackson 3's `ObjectMapper` has no `registerSubtypes`. Declare a `JacksonModule` bean with the
subtypes instead. Valtimo's own mappers have a `jacksonModule()` function to copy
(`FormProcessLinkMapper.jacksonModule()`, wired in `FormAutoConfiguration`). Register every DTO type of the
link type: the create, update, deploy, response, and export response DTOs. A missing one fails only when
that operation runs.

```kotlin
import tools.jackson.databind.JacksonModule
import tools.jackson.databind.module.SimpleModule
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

class MyProcessLinkMapper /* : ProcessLinkMapper */ {
    companion object {
        @JvmStatic
        fun jacksonModule(): JacksonModule = SimpleModule("MyProcessLinkMapper").registerSubtypes(
            MyProcessLinkCreateRequestDto::class.java,
            MyProcessLinkDeployDto::class.java,
            MyProcessLinkExportResponseDto::class.java,
            MyProcessLinkResponseDto::class.java,
            MyProcessLinkUpdateRequestDto::class.java,
        )
    }
}

@Configuration
class MyProcessLinkConfiguration {
    @Bean
    fun myProcessLinkJacksonModule(): JacksonModule = MyProcessLinkMapper.jacksonModule()
}
```

If a subtype is missing you get an `InvalidTypeIdException` when a request or JSON file is read.

#### Module beans with non-default settings

Valtimo's mapper customizer calls `addModules(JacksonModules.findModules())` after Boot has added your
`JacksonModule` beans. In Jackson 3, adding a module with the same registration id replaces the module that
was added before. So a bean such as your own `KotlinModule` or `Hibernate7Module` with non-default
settings is replaced by a default instance.

Until this is changed, configure such settings in a `JsonMapperBuilderCustomizer` that runs after Valtimo's
(`valtimoJsonMapperBuilderCustomizer` in `ValtimoJacksonAutoConfiguration`). Valtimo's customizer has the
lowest precedence, so declare yours in an auto-configuration that is ordered
`@AutoConfiguration(after = [ValtimoJacksonAutoConfiguration::class])`:

```kotlin
import com.ritense.valtimo.contract.json.ValtimoJacksonAutoConfiguration
import org.springframework.boot.autoconfigure.AutoConfiguration
import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer
import org.springframework.context.annotation.Bean
import tools.jackson.module.kotlin.KotlinModule

@AutoConfiguration(after = [ValtimoJacksonAutoConfiguration::class])
class MyJacksonAutoConfiguration {
    @Bean
    fun myKotlinModuleCustomizer() = JsonMapperBuilderCustomizer { builder ->
        builder.addModule(KotlinModule.Builder().build())
    }
}
```

Register the class in `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`.
Check the result with a test that reads JSON through the injected mapper.

### Mapper classes and injection

- `com.ritense.valtimo.contract.json.Mapper`, `com.ritense.form.domain.Mapper`, and
  `com.ritense.document.domain.impl.Mapper` no longer exist. Inject Valtimo's `ObjectMapper`, or use
  `MapperSingleton.get()`. The old `contract` `Mapper` left out `null` properties; Valtimo's mapper writes
  them.
- Jackson 3 code that builds a mapper with `findAndAddModules()` can read untyped JSON into Scala
  collections, because Operaton brings `jackson-module-scala`. Add the modules from
  `JacksonModules.findModules()` in `contract` instead, or inject Valtimo's mapper.
- A mapper that you declare yourself in a test application must be declared as `JsonMapper`. A bean
  declared as `ObjectMapper` does not stop Boot from adding its own primary `JsonMapper`, which is then the
  one that gets injected.

### Code that injects a Jackson 2 ObjectMapper

In 13.x, an injected `com.fasterxml.jackson.databind.ObjectMapper` was Valtimo's mapper, configured by
`spring.jackson.*`. Now it is Boot's plain Jackson 2 mapper (`jackson2ObjectMapper`), which exists because
Operaton depends on `spring-boot-jackson2`. Your code still compiles and starts, but its JSON can change:
`spring.jackson.*` does not reach this mapper, and it has neither Valtimo's settings nor the Kotlin module.

Port the code to Jackson 3 and inject Valtimo's mapper. Until then, configure the Jackson 2 mapper with
`spring.jackson2.*` and add `jackson-module-kotlin` 2.x yourself if you need it. Boot removes
`spring-boot-jackson2` in 4.3 at the earliest, and the bean goes with it.

### Nulls in non-null Kotlin collections

The Jackson 3 Kotlin module rejects a `null` element in a non-null collection. For a property
`List<String>`, `[]` still works, `[null]` fails with `InvalidNullException`, and the same applies to map
values. A REST request with such a body now gets a 400 response, and a JSON column that 13.x stored that
way fails to load. Declare the element type as nullable when `null` is allowed:

```kotlin
data class MyDto(val labels: List<String?>)
```

### Exact request beans

If you implement `ExactGetRequest`, `ExactPostRequest`, or `ExactPutRequest` and `handleResponse` stores
the response as a process variable, it is stored as a Jackson 3 node, which 13.57 cannot read after a
rollback. Store `LegacyJsonNodes.toJackson2(response)` as the Exact plugin does, see
[Where the Java class is stored](./build-and-configuration.md#where-the-java-class-is-stored).

## JSON columns

`contract` no longer provides `hypersistence-utils`. Entities with `@Type(JsonType::class)` stop compiling.
Use Hibernate's `@JdbcTypeCode(SqlTypes.JSON)`. Valtimo's `RuntimeTypeJsonFormatMapper` is set as Hibernate's
JSON format mapper by `HibernateJsonFormatMapperAutoConfiguration`, so you need no property and it
applies to your entities too.

```kotlin
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import org.hibernate.annotations.JdbcTypeCode
import org.hibernate.type.SqlTypes
import java.util.UUID

@Entity
@Table(name = "my_entity")
class MyEntity(
    @Id
    val id: UUID,

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "properties", nullable = false)
    val properties: Map<String, String>,
)
```

## Kotlin entities and lazy relations

If your project applies `kotlin-jpa` and moves to Kotlin 2.3, entity classes become open and their lazy
relations real proxies. See [Kotlin](./build-and-configuration.md#kotlin) for the build change that
keeps the old behavior.

Related: permission conditions on a lazily loaded relation, such as `internalStatus.id.key`, could read
`null` before. They now read the actual value, see [Check after the upgrade](#check-after-the-upgrade).

## Error handling

Valtimo no longer includes the Zalando problem library. This affects code that extends
`AbstractThrowableProblem`, throws `Problem` or `ThrowableProblem`, uses `org.zalando.problem.Status`, or
extends `ValtimoProblem`.

Extend `com.ritense.valtimo.contract.web.rest.error.ProblemException`:

Before:

```kotlin
import org.zalando.problem.AbstractThrowableProblem
import org.zalando.problem.Status
import java.util.UUID

class CaseNotFoundException(id: UUID) : AbstractThrowableProblem(
    null, "Case not found", Status.NOT_FOUND, "No case with id $id"
)
```

After:

```kotlin
import com.ritense.valtimo.contract.web.rest.error.ProblemException
import org.springframework.http.HttpStatus
import java.util.UUID

class CaseNotFoundException(id: UUID) : ProblemException(
    null, "Case not found", HttpStatus.NOT_FOUND, "No case with id $id"
)
```

| Zalando | Valtimo |
|---------|---------|
| `AbstractThrowableProblem(type, title, status, detail, instance, cause, parameters)` | `ProblemException(type, title, status, detail, instance, parameters, cause)`. The arguments keep Zalando's order, but the cause is last |
| `Status` | `org.springframework.http.HttpStatus`, also for `ValtimoProblem` and in subclasses of `BadRequestAlertException` that read the status |
| `Problem.valueOf(status, detail)` | `ProblemException(null, status.reasonPhrase, status, detail)` |
| `problem.status` | `problem.statusCode` |
| `getCause()` overrides | Remove them. The cause is never written to the response body |

Extension points use Spring types now:

- `HardeningService.harden(ProblemDetail problem, ProblemDetail response, Throwable throwable, HttpServletRequest request)`
  replaces the variant with a `ProblemBuilder`.
- An `ExceptionMapper` can return a `ResponseEntity` with a `ProblemDetail` body. Valtimo writes it like its own
  problems, with the content type the mapper sets.
- `ExceptionTranslator` no longer implements Zalando's `ProblemHandling`, so overrides of its methods, such
  as `process(ResponseEntity<Problem>, …)`, no longer compile. Its handlers return `ResponseEntity`s with a
  `ProblemResponse` body, and `log` takes a `ProblemDetail` and an `HttpStatusCode`.

The error responses themselves do not change.

## Operaton 2

- Operaton 2.2 internals under `engine.impl` can behave differently. For example,
  `Context.getProcessEngineConfiguration()` throws outside an engine context. Check code that uses them.
- If you set your own `scriptingEngines` on the process engine configuration, the application refuses to
  start with `Script bindings are not sandboxed`, because scripts would run without the sandbox. Do not replace `scriptingEngines`; Valtimo installs a sandboxed implementation.

## External plugins

Manifest schemas of external plugins can only use `$ref` to the same schema or to a JSON Schema
meta-schema (draft-04 to 2020-12). Other references, such as `classpath:` references, are refused. Put the
definitions in the schema itself, under `$defs`.

Upload only checks the input and output schemas of contract operations. A configuration schema with
such a reference is accepted at upload, and fails later, when a plugin configuration is validated.

## Tests

| Change | What to do |
|--------|------------|
| `@MockBean` and `@SpyBean` are removed | Use `@MockitoBean` and `@MockitoSpyBean` from `org.springframework.test.context.bean.override.mockito` |
| JUnit 6 | Spring Boot manages it. Check test extensions and libraries that depend on JUnit 5 internals |
| `@Mock` fields in a `@SpringBootTest` class are no longer initialized | Create the mock in the field initializer (`private val service: MyService = mock()`), or use `@MockitoBean` |
| A standalone MockMvc without Valtimo's exception translator, expecting a `ServletException` | The response is returned instead. Assert on the response status |
| `@AutoConfigureMockMvc` and `@AutoConfigureWebTestClient` moved | See [package moves](#spring-boot-4-package-moves). Add `spring-boot-webmvc-test` or `spring-boot-webtestclient` as a test dependency |
| Bare `RestClient.builder()` or `RestTemplate()` in tests | Use `JacksonHttp` from `test-utils-common` |
| `mock<PlatformTransactionManager>()` hands callbacks a null status | Use `NoOpTransactionManager` from `test-utils-common` |
| `MediaType.APPLICATION_JSON_UTF8_VALUE` is removed | Use `MediaType.APPLICATION_JSON_VALUE` |
| `mock<T?>()` | Returns a nullable mock on Kotlin 2.4. Use `mock<T>()` |
| `JacksonTester.initFields(this, objectMapper)` | Pass a Jackson 3 `JsonMapper`, for example `JsonMapper.builder().build()` |

`JacksonHttp` builds the converters that production gets from Boot, on Valtimo's mapper:

```kotlin
import com.ritense.testutilscommon.http.JacksonHttp
import com.ritense.testutilscommon.transaction.NoOpTransactionManager

val restClient = JacksonHttp.restClientBuilder().baseUrl("http://localhost:8080").build()
val transactionManager = NoOpTransactionManager()
```

For standalone MockMvc, `JacksonHttp.serverConverters()` returns the message converters to pass to
`setMessageConverters`.

## Check after the upgrade

These behaviors differ in edge cases. The REST API itself does not change.

- **Permissions with `not_equal_to` on related fields.** A field condition that walks into a lazily loaded
  relation, such as `internalStatus.id.key`, could read `null` and now reads the real value. Permissions
  with `not_equal_to` conditions on such fields may grant less access than before. That is the intended
  result, but review them.
- **The OpenAPI document.** The `/v3/api-docs` document changes in places: some request bodies have no
  schema, a few properties are added, and duplicate UTF-8 content types are merged. If you generate clients
  from it, regenerate them and check the affected operations.
- **Nulls in collections.** Request bodies and stored JSON with `null` inside a non-null Kotlin collection
  are rejected, see [Nulls in non-null Kotlin collections](#nulls-in-non-null-kotlin-collections).
- **JSON accessors.** Custom code on Jackson 3 nodes throws where it used to get a default, see
  [Strict accessors](#strict-accessors).

## Troubleshooting

| Symptom | Cause | Fix |
|---------|-------|-----|
| `InvalidNullException` when a request or stored JSON is read | A `null` element or map value in a non-null Kotlin collection | Declare the element as nullable, for example `List<String?>`, see [Nulls in non-null Kotlin collections](#nulls-in-non-null-kotlin-collections) |
| `LazyInitializationException` on a relation that used to load | `kotlin-jpa` on Kotlin 2.3 opens the entity, so the lazy relation is a real proxy | Use `kotlin-noarg`, see [Kotlin](./build-and-configuration.md#kotlin), or load the relation inside a transaction |
| `registerModule` or `copy` does not compile on a mapper | Jackson 3 mappers cannot change after they are built | Use `rebuild()`, or declare a `JacksonModule` bean, see [Subtypes and modules](#subtypes-and-modules) |
| `InvalidTypeIdException`, or JSON that misses subtypes | Subtypes are not registered in a `JacksonModule` bean | Register the subtypes in a bean |
| The application fails at startup with a `PatternParseException`, or an `IllegalArgumentException` "pattern must start with a /" | A security pattern breaks the PathPattern rules (no leading `/`, `**` in the middle, a repeated variable name) | Fix the pattern, see [Spring Security 7](#spring-security-7) |
| Compile errors on `org.zalando.problem` | The Zalando library is gone | Extend `ProblemException`, see [Error handling](#error-handling) |
| JSON written by your code differs from before, and the code injects `com.fasterxml.jackson.databind.ObjectMapper` | It gets Boot's plain Jackson 2 mapper now | Port the code to Jackson 3, see [Code that injects a Jackson 2 ObjectMapper](#code-that-injects-a-jackson-2-objectmapper) |
| `JacksonException` where `IllegalArgumentException` was caught | `convertValue` throws `JacksonException` | Catch `JacksonException` |
| `arrayNode.map { }` returns something that is not a list of elements | `JsonNode.map` maps the node itself | Use `values().map { }` |
| `Script bindings are not sandboxed` at startup | Your application replaces `scriptingEngines` on the process engine configuration | Do not replace it |

## Related

- [Upgrade to Valtimo 13.58.0](./README.md)
- [Build and configuration](./build-and-configuration.md)
