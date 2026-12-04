package dev.viaduct.persistence.gradle

import dev.viaduct.persistence.io.ensureDirectory
import org.gradle.testkit.runner.GradleRunner
import org.gradle.testkit.runner.TaskOutcome
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ViaductPgPersistencePluginTest {
    @Test
    fun `persistence YAML changes invalidate generation and update mappings`() {
        val projectDirectory = Files.createTempDirectory("viaduct-persistence-policy-input").toFile()
        try {
            writeConsumerFiles(projectDirectory, "policy-input-consumer", effectiveBuildScript())
            writeSchema(
                projectDirectory,
                "interface Node { id: ID! } type Group implements Node { id: ID!, name: String }",
            )

            val first = runGradle(projectDirectory, "generateViaductPgPersistenceModel")
            assertEquals(TaskOutcome.SUCCESS, first.task(":generateViaductPgPersistenceModel")?.outcome)
            val second = runGradle(projectDirectory, "generateViaductPgPersistenceModel")
            assertEquals(TaskOutcome.UP_TO_DATE, second.task(":generateViaductPgPersistenceModel")?.outcome)

            val config = projectDirectory.resolve("src/main/viaduct/pg-persistence.yaml")
            config.parentFile.ensureDirectory()
            config.writeText("types:\n  Group:\n    fields:\n      name:\n        semanticNotNull: true\n")
            val third = runGradle(projectDirectory, "generateViaductPgPersistenceModel")

            assertEquals(TaskOutcome.SUCCESS, third.task(":generateViaductPgPersistenceModel")?.outcome)
            val mapping =
                projectDirectory
                    .resolve("build/generated/viaduct-persistence/resources/META-INF/viaduct-persistence.hbm.xml")
                    .readText()
            assertContains(mapping, "<column name=\"name\" not-null=\"true\" sql-type=\"text\"/>")
            assertFalse(projectDirectory.resolve("build/generated/viaduct-persistence/kotlin").exists())
        } finally {
            projectDirectory.deleteRecursively()
        }
    }

    @Test
    fun `generates effective metadata in a synthetic consumer`() {
        val projectDirectory =
            Files.createTempDirectory("viaduct-persistence-consumer").toFile()
        try {
            writeConsumerFiles(projectDirectory, "synthetic-consumer", effectiveBuildScript())
            writeSchema(projectDirectory, effectiveSchema())
            runGradle(
                projectDirectory,
                "buildViaductEffectiveModel",
                "hibernateSchemaSnapshot",
            )
            assertEffectiveModel(projectDirectory)
        } finally {
            projectDirectory.deleteRecursively()
        }
    }

    @Test
    fun `single-module application uses Viaduct validated central schema files`() {
        val projectDirectory =
            Files.createTempDirectory("viaduct-persistence-module-only-consumer").toFile()
        try {
            writeConsumerFiles(projectDirectory, "single-module-consumer", effectiveBuildScript())
            writeSchema(projectDirectory, effectiveSchema())
            runGradle(
                projectDirectory,
                "generateViaductPgPersistenceModel",
            )
            val mapping =
                projectDirectory
                    .resolve("build/generated/viaduct-persistence/resources/META-INF/viaduct-persistence.hbm.xml")
                    .readText()
            assertContains(mapping, "entity-name=\"Group\"")
            assertContains(mapping, "table=\"Group\"")
        } finally {
            projectDirectory.deleteRecursively()
        }
    }

    @Test
    fun `generates association-backed edge fields in the effective model`() {
        val projectDirectory =
            Files.createTempDirectory("viaduct-persistence-edge-consumer").toFile()
        try {
            writeConsumerFiles(projectDirectory, "edge-consumer", effectiveBuildScript())
            writeSchema(projectDirectory, edgeSchema())
            runGradle(projectDirectory, "buildViaductEffectiveModel")
            val output = projectDirectory.resolve("build/generated/viaduct-effective-model/META-INF")
            val pgGraphql = output.resolve("pg-graphql-overlay.sql").readText()
            val postgresql = output.resolve("postgresql-migration.sql").readText()
            assertContains(pgGraphql, "COMMENT ON TABLE \"public\".\"group_members_associations\"")
            assertContains(pgGraphql, "membersAssociations")
            assertContains(pgGraphql, "invitedBy")
            assertContains(postgresql, "ADD COLUMN \"role\" text NOT NULL")
            assertContains(postgresql, "FOREIGN KEY (\"invited_by_id\")")
            assertContains(postgresql, "REFERENCES \"public\".\"persons\" (\"_uuid_id\")")
            assertFalse(pgGraphql.contains("CREATE OR REPLACE VIEW"))
            assertFalse(pgGraphql.contains("CREATE OR REPLACE FUNCTION"))
            assertFalse(output.resolve("viaduct-effective-model.tsv").exists())
        } finally {
            projectDirectory.deleteRecursively()
        }
    }

    @Test
    fun `matching object and @idOf fields share a foreign key`() {
        val projectDirectory =
            Files.createTempDirectory("viaduct-persistence-idof-consumer").toFile()
        try {
            writeConsumerFiles(projectDirectory, "idof-consumer", effectiveBuildScript())
            writeSchema(projectDirectory, idOfSchema())
            runGradle(
                projectDirectory,
                "buildViaductEffectiveModel",
                "hibernateSchemaSnapshot",
            )
            val mapping =
                projectDirectory
                    .resolve("build/generated/viaduct-persistence/resources/META-INF/viaduct-persistence.hbm.xml")
                    .readText()
            assertContains(mapping, "<many-to-one entity-name=\"Group\"")
            assertContains(mapping, "name=\"group\"")
            assertContains(mapping, "<column name=\"groupId\"")
            assertFalse(mapping.contains("groupIdId"))
            val sql =
                projectDirectory
                    .resolve("build/generated/viaduct-effective-model/META-INF/pg-graphql.sql")
                    .readText()
            assertContains(sql, "FOREIGN KEY (\"group_id\")")
            assertContains(sql, "REFERENCES \"public\".\"groups\"")
            assertContains(sql, "\"foreign_name\": \"group\"")
        } finally {
            projectDirectory.deleteRecursively()
        }
    }

    @Test
    fun `generated resource source directories carry their task dependency`() {
        val projectDirectory =
            Files.createTempDirectory("viaduct-persistence-resources").toFile()
        try {
            writeConsumerFiles(projectDirectory, "resource-consumer", resourceBuildScript())
            writeSchema(projectDirectory, "interface Node { id: ID! }\ntype Group implements Node { id: ID! }")
            val result = runGradle(projectDirectory, "inspectGeneratedResources")
            assertTrue(result.output.contains("> Task :generateViaductPgPersistenceModel"))
        } finally {
            projectDirectory.deleteRecursively()
        }
    }

    private fun writeConsumerFiles(
        directory: java.io.File,
        projectName: String,
        buildScript: String,
    ) {
        directory.resolve("settings.gradle.kts").writeText(settingsScript(projectName))
        directory.resolve("build.gradle.kts").writeText(buildScript)
        directory.resolve("tenant").ensureDirectory()
        directory.resolve("tenant/build.gradle.kts").writeText(
            """
            plugins {
                id("org.jetbrains.kotlin.jvm")
                id("com.google.devtools.ksp")
                id("com.airbnb.viaduct.module-kotlin-gradle-plugin")
            }
            dependencies {
                implementation(files(
                    providers.gradleProperty("consumerRuntimeClasspath").get().split(File.pathSeparator)
                ))
            }
            """.trimIndent(),
        )
    }

    private fun writeSchema(
        directory: java.io.File,
        schema: String,
    ) {
        val lines = schema.lines()
        val directives = lines.filter { it.trimStart().startsWith("directive @") }
        if (directives.isNotEmpty()) {
            val appSchemaDirectory = directory.resolve("src/main/viaduct/schema")
            appSchemaDirectory.ensureDirectory()
            appSchemaDirectory.resolve("Directives.graphqls").writeText(directives.joinToString("\n"))
        }
        val schemaDirectory = directory.resolve("tenant/src/main/viaduct/schema")
        schemaDirectory.ensureDirectory()
        schemaDirectory.resolve("Model.graphqls").writeText(
            lines.filterNot { it.trimStart().startsWith("directive @") }.joinToString("\n"),
        )
    }

    private fun runGradle(
        directory: java.io.File,
        vararg arguments: String,
    ) = GradleRunner
        .create()
        .withProjectDir(directory)
        .withPluginClasspath(pluginClasspath())
        .withArguments(
            *arguments,
            "-PconsumerRuntimeClasspath=${System.getProperty("consumerRuntimeClasspath")}",
            "--stacktrace",
        )
        .build()

    private fun pluginClasspath(): List<java.io.File> {
        val metadata =
            java.util.Properties().apply {
                ViaductPgPersistencePluginTest::class.java
                    .getResource("/plugin-under-test-metadata.properties")!!
                    .readText()
                    .reader()
                    .use { load(it) }
            }
        return (
            metadata.getProperty("implementation-classpath") + java.io.File.pathSeparator +
                System.getProperty("consumerPluginClasspath")
        ).split(java.io.File.pathSeparator).map { java.io.File(it) }.distinct()
    }

    private fun assertEffectiveModel(directory: java.io.File) {
        val mapping =
            directory
                .resolve(
                    "build/generated/viaduct-persistence/" +
                        "resources/META-INF/viaduct-persistence.hbm.xml",
                ).readText()
        assertContains(mapping, "entity-name=\"Group\"")
        assertContains(mapping, "table=\"Group\"")
        assertContains(mapping, "column=\"groupId\"")
        val generatedMetaInf =
            directory.resolve("build/generated/viaduct-persistence/resources/META-INF")
        assertTrue(generatedMetaInf.listFiles().orEmpty().none { it.name.startsWith("pg-graphql-translation-schema") })
        assertTrue(generatedMetaInf.listFiles().orEmpty().none { it.name.endsWith(".tsv") })
        assertFalse(directory.walkTopDown().any { it.name.startsWith("hibernate-reference") })
        assertTrue(directory.resolve("build/schema-diff/hibernate-snapshot.json").isFile)
    }

    private fun settingsScript(projectName: String): String =
        """
        pluginManagement {
            repositories {
                maven("https://central.sonatype.com/repository/maven-snapshots/")
                mavenLocal()
                gradlePluginPortal()
            }
        }
        plugins {
            id("com.airbnb.viaduct.settings-gradle-plugin")
        }
        dependencyResolutionManagement {
            repositories {
                maven("https://central.sonatype.com/repository/maven-snapshots/")
                mavenLocal()
                mavenCentral()
            }
        }
        rootProject.name = "$projectName"
        include(":tenant")
        includeViaductApplication {
            usePlugin("com.airbnb.viaduct.kotlinapi")
            usePlugin("dev.viaduct.pg-persistence.application")
            project(":")
            modulePackagePrefix("com.example")
            includeModule {
                project(":tenant")
                modulePackageSuffix("tenant")
            }
        }
        """.trimIndent()

    private fun effectiveBuildScript(): String =
        """
        plugins {
            id("org.jetbrains.kotlin.jvm")
        }
        """.trimIndent()

    private fun resourceBuildScript(): String =
        """
        plugins {
            id("org.jetbrains.kotlin.jvm")
        }

        val mainResources = sourceSets.main.get().resources.sourceDirectories
        tasks.register("inspectGeneratedResources") {
            inputs.files(mainResources)
            doLast {
                check(mainResources.files.any {
                    it.resolve("META-INF/viaduct-persistence.hbm.xml").isFile
                })
            }
        }
        """.trimIndent()

    private fun effectiveSchema(): String =
        """
        directive @connection on OBJECT
        directive @edge on OBJECT

        interface Node {
          id: ID!
        }

        type Group implements Node @resolver(isSelective: true) {
          id: ID!
          name: String!
          labels: [String!]!
          members: PersonPage!
        }

        type Person implements Node @resolver(isSelective: true) {
          id: ID!
        }

        type PersonPage {
          edges: [PersonLink!]!
        }

        type PersonLink {
          node: Person!
        }

        type Query {
          nodes: [Group!]!
        }
        """.trimIndent()

    private fun idOfSchema(): String =
        """
        directive @idOf(type: String!) on FIELD_DEFINITION

        interface Node {
          id: ID!
        }

        type Group implements Node @resolver(isSelective: true) {
          id: ID!
        }

        type Person implements Node @resolver(isSelective: true) {
          id: ID!
          group: Group
          groupId: ID @idOf(type: "Group")
        }

        type Query {
          nodes: [Person!]!
        }
        """.trimIndent()

    private fun edgeSchema(): String =
        """
        directive @connection on OBJECT
        directive @edge on OBJECT

        interface Node {
          id: ID!
        }

        type Group implements Node @resolver(isSelective: true) {
          id: ID!
          members: PersonPage!
        }

        type Person implements Node @resolver(isSelective: true) {
          id: ID!
        }

        type PersonPage @connection {
          edges: [PersonLink!]!
          pageInfo: PageInfo!
        }

        type PersonLink @edge {
          node: Person!
          role: String!
          invitedBy: Person
        }

        type Query {
          nodes: [Group!]!
        }
        """.trimIndent()
}
