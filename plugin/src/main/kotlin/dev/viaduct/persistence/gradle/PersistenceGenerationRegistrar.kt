package dev.viaduct.persistence.gradle

import org.gradle.api.Project
import org.gradle.api.file.FileCollection
import org.gradle.api.tasks.TaskProvider

/** Registers schema validation, dynamic Hibernate mapping generation, and resource wiring. */
internal class PersistenceGenerationRegistrar(
    private val project: Project,
    private val extension: ViaductPgPersistenceExtension,
    private val centralSchemaFiles: FileCollection,
    private val layout: PersistenceBuildLayout,
) {
    fun register() {
        val validate =
            project.tasks.register(
                "validateViaductPgPersistenceSchema",
                ValidatePgGraphqlDbsTask::class.java,
            ) {
                it.group = "verification"
                it.centralSchemaFiles.from(centralSchemaFiles)
                it.persistenceConfigFile.from(project.persistencePolicyFile())
            }
        val generate =
            project.tasks.register(
                "generateViaductPgPersistenceModel",
                GenerateHibernateSchemaModelTask::class.java,
            ) {
                it.group = "build"
                it.description =
                    "Generate dynamic Hibernate mappings from the assembled Viaduct schema."
                it.centralSchemaFiles.from(centralSchemaFiles)
                it.outputDirectory.set(layout.generatedRoot)
                it.replacementHbmXml.set(extension.replacementHbmXml)
                it.persistenceConfigFile.from(project.persistencePolicyFile())
            }
        wireGeneratedSources(validate, generate)
    }

    private fun wireGeneratedSources(
        validate: TaskProvider<ValidatePgGraphqlDbsTask>,
        generate: TaskProvider<GenerateHibernateSchemaModelTask>,
    ) {
        val generatedResources =
            project
                .files(
                    layout.generatedRoot.map { it.dir("resources") },
                ).builtBy(generate)
        layout.mainSourceSet.resources.srcDir(generatedResources)
        project.tasks.named("compileKotlin").configure {
            it.dependsOn(validate, generate)
        }
        project.tasks
            .matching {
                it.name == "kspKotlin" ||
                    (it.name.startsWith("kapt") && it.name.endsWith("Kotlin"))
            }.configureEach {
                it.dependsOn(generate)
            }
        project.tasks.named("processResources").configure {
            it.dependsOn(generate)
        }
    }
}
