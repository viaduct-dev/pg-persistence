package dev.viaduct.persistence.gradle

import org.gradle.api.Project
import org.gradle.api.attributes.Attribute
import org.gradle.api.attributes.Usage
import org.gradle.api.tasks.TaskProvider
import viaduct.gradle.ViaductApplicationConventions
import viaduct.gradle.ViaductModuleConventions

/** Connects persistence ownership metadata to Viaduct's typed module-manifest contributions. */
internal object PersistencePlacementRegistrar {
    const val FILE_NAME = "pg-persistence-placement.json"
    private const val OUTGOING_CONFIGURATION = "viaductPgPersistencePlacements"
    private const val INCOMING_CONFIGURATION = "viaductPgPersistencePlacementsIn"
    private const val PLACEMENT_USAGE = "viaduct-pg-persistence-placement"
    private val PLACEMENT_ATTRIBUTE = Attribute.of("dev.viaduct.pg-persistence.placement", String::class.java)

    fun registerModule(
        project: Project,
        extension: ViaductPgPersistenceExtension,
        module: ViaductModuleConventions,
    ) {
        extension.centralSchemaFiles.from(module.centralSchemaFiles)
        val placement = modulePlacementTask(project, module)
        val outgoing =
            if (project.configurations.names.contains(OUTGOING_CONFIGURATION)) {
                project.configurations.named(OUTGOING_CONFIGURATION)
            } else {
                project.configurations.consumable(OUTGOING_CONFIGURATION) {
                    it.attributes.attribute(PLACEMENT_ATTRIBUTE, "json")
                    it.attributes.attribute(
                        Usage.USAGE_ATTRIBUTE,
                        project.objects.named(Usage::class.java, PLACEMENT_USAGE),
                    )
                    it.outgoing.artifact(placement.flatMap { task -> task.outputFile })
                }
            }
        project.tasks.withType(PersistenceSchemaTask::class.java).configureEach { task ->
            task.modulePlacementArtifacts.from(placement.flatMap { it.outputFile })
            task.localModuleIdentity.set(module.layout.fullTenantPackage)
        }
        outgoing.get()
    }

    fun registerApplication(
        project: Project,
        extension: ViaductPgPersistenceExtension,
        application: ViaductApplicationConventions,
    ) {
        extension.centralSchemaFiles.from(application.centralSchemaFiles)
        val moduleManifests =
            if (project.configurations.names.contains(INCOMING_CONFIGURATION)) {
                project.configurations.named(INCOMING_CONFIGURATION)
            } else {
                project.configurations.resolvable(INCOMING_CONFIGURATION) {
                    it.extendsFrom(application.modules.get())
                    it.isTransitive = false
                    it.attributes.attribute(PLACEMENT_ATTRIBUTE, "json")
                    it.attributes.attribute(
                        Usage.USAGE_ATTRIBUTE,
                        project.objects.named(Usage::class.java, PLACEMENT_USAGE),
                    )
                }
            }
        project.tasks.withType(PersistenceSchemaTask::class.java).configureEach { task ->
            task.modulePlacementArtifacts.from(moduleManifests)
        }
    }

    private fun modulePlacementTask(
        project: Project,
        module: ViaductModuleConventions,
    ): TaskProvider<GeneratePersistencePlacementTask> {
        if (project.tasks.names.contains("generateViaductPersistencePlacement")) {
            return project.tasks.named(
                "generateViaductPersistencePlacement",
                GeneratePersistencePlacementTask::class.java,
            )
        }
        val task =
            project.tasks.register(
                "generateViaductPersistencePlacement",
                GeneratePersistencePlacementTask::class.java,
            ) { placement ->
                placement.group = "viaduct"
                placement.moduleIdentity.set(module.layout.fullTenantPackage)
                placement.schemaFiles.from(module.schemaSources)
                placement.persistenceConfigFile.from(project.persistencePolicyFile())
                placement.outputFile.set(
                    project.layout.buildDirectory.file(
                        "generated/viaduct-persistence-placement/$FILE_NAME",
                    ),
                )
            }
        return task
    }
}
