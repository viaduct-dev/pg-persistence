package dev.viaduct.persistence.gradle

import org.gradle.api.Plugin
import org.gradle.api.initialization.Settings
import viaduct.gradle.registerViaductPlugin

/** Registers the app extension and module metadata stub with Viaduct's Settings plugin system. */
class ViaductPgPersistenceSettingsPlugin : Plugin<Settings> {
    override fun apply(settings: Settings) {
        settings.registerViaductPlugin(
            id = APPLICATION_PLUGIN_ID,
            applicationPlugin = ViaductPgPersistenceApplicationPlugin::class.java,
            moduleStubPlugin = ViaductPgPersistenceModuleStubPlugin::class.java,
        )
    }
}

internal const val APPLICATION_PLUGIN_ID = "dev.viaduct.pg-persistence.application"
internal const val PLUGIN_ID = "dev.viaduct.pg-persistence"
