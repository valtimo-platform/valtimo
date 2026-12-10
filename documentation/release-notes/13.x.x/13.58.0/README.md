# 13.58.0

Release date: DD-MM-YYYY

{% hint style="warning" %}
This release contains security fixes. See [Security](#security) for details.
{% endhint %}

---

## Security

### Dependency updates

Spring Boot, Operaton, Tomcat, Hibernate, the PostgreSQL driver, Apache Tika, Bouncy Castle and
several other libraries were updated to versions that carry the latest security fixes.

---

## Migration

{% hint style="warning" %}
The changes in this section are technical in nature and are intended for developers and operators
who deploy and maintain Valtimo.
{% endhint %}

Valtimo now runs on new versions of its underlying frameworks and libraries, including Spring Boot 4
and Operaton 2. Functionality, configuration and stored data stay the same. Implementations with
their own code or plugins, or with a MySQL database, need to make changes before upgrading.

* [Upgrade to Valtimo 13.58.0](https://ritense-1.gitbook.io/valtimo-dev-docs/upgrading/13.58.0) —
  what developers and operators need to change.
