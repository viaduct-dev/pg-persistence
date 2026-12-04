# Gradle Plugin

PG Persistence has two extension scopes. The settings-registered application extension builds one
Hibernate and PostgreSQL persistence model from the full validated schema. The
`dev.viaduct.pg-persistence` module extension builds that model in a selected tenant module. Both
consume Viaduct's central schema provider; see the repository [Install guide](../README.md#install).

The plugin is the build-time half of the persistence integration. Pair it with
`dev.viaduct.persistence:runtime` to read and write application data through pg_graphql.

```kotlin
// Module extension in the selected persistence tenant's build.gradle.kts
plugins {
    id("org.jetbrains.kotlin.jvm")
    id("com.google.devtools.ksp")
    id("com.airbnb.viaduct.module-kotlin-gradle-plugin")
    id("dev.viaduct.pg-persistence") version "<persistence-version>"
}

```

The plugin generates Hibernate XML mapping files and PostgreSQL SQL files that define tables,
constraints, and pg_graphql configuration. It does not generate entity source code.

Run:

```bash
./gradlew buildViaductEffectiveModel
./gradlew hibernateSchemaDiff
```

The generated PostgreSQL migration input and repeatable pg_graphql metadata are written to:

```text
build/generated/viaduct-effective-model/META-INF/postgresql-migration.sql
build/generated/viaduct-effective-model/META-INF/pg-graphql-metadata.sql
```

See the repository [README](../README.md) for repository configuration, GraphQL conventions,
custom naming strategies, generated artifacts, and migration workflow.
