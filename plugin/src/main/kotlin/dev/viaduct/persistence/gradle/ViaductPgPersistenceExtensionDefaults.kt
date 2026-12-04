package dev.viaduct.persistence.gradle

import dev.viaduct.persistence.hibernate.ViaductImplicitNamingStrategy
import dev.viaduct.persistence.hibernate.ViaductPhysicalNamingStrategy
import org.gradle.api.Project

/** Registers the extension and its defaults independently from Kotlin task wiring. */
internal object ViaductPgPersistenceExtensionDefaults {
    fun register(project: Project): ViaductPgPersistenceExtension =
        project.extensions
            .create(
                "viaductPgPersistence",
                ViaductPgPersistenceExtension::class.java,
            ).apply {
                implicitNamingStrategyClassName.convention(
                    ViaductImplicitNamingStrategy::class.java.name,
                )
                physicalNamingStrategyClassName.convention(
                    ViaductPhysicalNamingStrategy::class.java.name,
                )
            }
}
