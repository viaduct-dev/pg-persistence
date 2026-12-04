package dev.viaduct.persistence.gradle

import org.gradle.api.Project
import org.gradle.api.file.FileCollection

/** Coordinates the independent build registrations applied to a Kotlin JVM project. */
internal class KotlinPersistenceProjectConfigurator(
    private val project: Project,
    private val extension: ViaductPgPersistenceExtension,
    private val centralSchemaFiles: FileCollection,
) {
    fun configure() {
        val layout = PersistenceBuildLayout(project)
        PersistenceGenerationRegistrar(project, extension, centralSchemaFiles, layout).register()
        val effective = EffectiveModelRegistrar(project, extension, centralSchemaFiles, layout).register()
        HibernateSnapshotTaskRegistrar(project, extension, centralSchemaFiles, layout).register(effective)
        HibernateDiffTaskRegistrar(project, extension, centralSchemaFiles, layout).register(effective)
    }
}
