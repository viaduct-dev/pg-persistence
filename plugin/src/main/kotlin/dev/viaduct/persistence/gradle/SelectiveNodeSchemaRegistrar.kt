package dev.viaduct.persistence.gradle

import org.gradle.api.Project
import org.gradle.api.tasks.TaskProvider
import org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension
import viaduct.gradle.ViaductModuleConventions
import viaduct.gradle.viaductSchemaContributions

internal object SelectiveNodeSchemaRegistrar {
    fun register(
        project: Project,
        module: ViaductModuleConventions,
    ) {
        val parser =
            project.configurations.create("viaductPgPersistenceResolverParser") {
                it.isCanBeConsumed = false
                it.isCanBeResolved = true
            }
        project.dependencies.add(parser.name, "org.jetbrains.kotlin:kotlin-compiler-embeddable:2.3.21")
        val generate =
            project.tasks.register(
                "generateViaductPgPersistenceSchemaContributions",
                GenerateSelectiveNodeSchemaContributionsTask::class.java,
            ) {
                it.group = "viaduct"
                it.parserClasspath.from(parser)
                it.description = "Infer selective node resolver metadata from Kotlin resolver declarations."
                it.schemaFiles.from(module.schemaSources)
                it.outputDirectory.set(
                    project.layout.buildDirectory.dir(
                        "generated/viaduct-persistence-schema-contributions",
                    ),
                )
            }
        wireResolverSources(project, generate)
        project.viaductSchemaContributions
            .create(PLUGIN_ID, "selective-node-resolvers")
            .from(project.files(generate.flatMap { it.outputDirectory }))
    }

    private fun wireResolverSources(
        project: Project,
        generate: TaskProvider<GenerateSelectiveNodeSchemaContributionsTask>,
    ) {
        project.plugins.withId("org.jetbrains.kotlin.jvm") {
            val kotlin = project.extensions.getByType(KotlinJvmProjectExtension::class.java)
            generate.configure { task ->
                // Use directories, not the source-set FileCollection: generated resolver bases
                // depend on central assembly, which consumes this task's output.
                task.resolverSources.from(
                    project.provider {
                        val buildDirectory =
                            project.layout.buildDirectory
                                .get()
                                .asFile
                                .toPath()
                        kotlin.sourceSets
                            .getByName("main")
                            .kotlin.srcDirs
                            .filterNot { it.toPath().startsWith(buildDirectory) }
                            .map { directory ->
                                project.fileTree(directory) { it.include("**/*.kt") }
                            }
                    },
                )
            }
        }
    }

}
