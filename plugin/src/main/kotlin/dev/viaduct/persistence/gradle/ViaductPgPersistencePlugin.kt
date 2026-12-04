package dev.viaduct.persistence.gradle

import org.gradle.api.Plugin
import org.gradle.api.Project
import viaduct.gradle.ViaductApplicationConventions
import viaduct.gradle.ViaductApplicationConventionsPlugin
import viaduct.gradle.ViaductModuleConventions
import viaduct.gradle.ViaductModuleConventionsPlugin

/** Module extension, applied to a tenant project that owns persistence output. */
class ViaductPgPersistencePlugin : Plugin<Project> {
    override fun apply(project: Project) {
        project.pluginManager.apply(ViaductPgPersistenceModuleStubPlugin::class.java)
        val extension = project.extensions.getByType(ViaductPgPersistenceExtension::class.java)
        project.plugins.withId("org.jetbrains.kotlin.jvm") {
            val module = project.extensions.getByType(ViaductModuleConventions::class.java)
            KotlinPersistenceProjectConfigurator(project, extension, module.centralSchemaFiles).configure()
        }
    }
}

/** App-level extension registered through Viaduct Settings. */
class ViaductPgPersistenceApplicationPlugin : Plugin<Project> {
    override fun apply(project: Project) {
        project.pluginManager.apply(ViaductApplicationConventionsPlugin::class.java)
        val extension = ViaductPgPersistenceExtensionDefaults.register(project)
        val application = project.extensions.getByType(ViaductApplicationConventions::class.java)
        PersistencePlacementRegistrar.registerApplication(project, application)
        project.plugins.withId("org.jetbrains.kotlin.jvm") {
            KotlinPersistenceProjectConfigurator(project, extension, application.centralSchemaFiles).configure()
        }
    }
}

/** Module metadata/schema-contribution stub installed on every module using the app extension. */
class ViaductPgPersistenceModuleStubPlugin : Plugin<Project> {
    override fun apply(project: Project) {
        project.pluginManager.apply(ViaductModuleConventionsPlugin::class.java)
        val extension = ViaductPgPersistenceExtensionDefaults.register(project)
        val module = project.extensions.getByType(ViaductModuleConventions::class.java)
        PersistencePlacementRegistrar.registerModule(project, module)
        SelectiveNodeSchemaRegistrar.register(project, module)
    }
}
