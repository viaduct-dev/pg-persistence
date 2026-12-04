plugins {
    kotlin("jvm")
    `java-gradle-plugin`
    `maven-publish`
}

val viaductVersion: String by project

dependencies {
    implementation(project(":runtime"))
    implementation("com.airbnb.viaduct.gradle:conventions:$viaductVersion")
    implementation("com.airbnb.viaduct:buildtime:$viaductVersion")
    implementation("com.airbnb.viaduct.gradle:common:$viaductVersion") {
        isTransitive = false
    }
    compileOnly("org.jetbrains.kotlin:kotlin-compiler-embeddable:2.3.21")
    testImplementation("org.jetbrains.kotlin:kotlin-compiler-embeddable:2.3.21")
    implementation("org.hibernate.orm:hibernate-core:7.3.4.Final")
    implementation("org.liquibase:liquibase-core:5.0.3")
    implementation("org.liquibase.ext:liquibase-hibernate7:5.0.3")
    implementation("org.jetbrains.kotlin:kotlin-gradle-plugin:2.3.21")
    implementation("org.antlr:ST4:4.3.1")
    implementation("org.yaml:snakeyaml:2.6")
    runtimeOnly("org.postgresql:postgresql:42.7.5")
    testImplementation(gradleTestKit())
    testImplementation(kotlin("test"))
    testRuntimeOnly(kotlin("reflect"))
    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testImplementation("com.airbnb.viaduct:test-fixtures:$viaductVersion")
    testImplementation("io.ktor:ktor-client-mock:3.2.0")
    testRuntimeOnly("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
    testImplementation("com.h2database:h2:2.3.232")
    testImplementation("org.javassist:javassist:3.28.0-GA")
    testImplementation("com.willowtreeapps.assertk:assertk-jvm:0.28.1")
}

gradlePlugin {
    plugins {
        create("viaductPgPersistenceApplication") {
            id = "dev.viaduct.pg-persistence.application"
            implementationClass =
                "dev.viaduct.persistence.gradle.ViaductPgPersistenceSettingsPlugin"
            displayName = "PG Persistence :: Application Extension"
            description =
                "Builds persistence artifacts from a Viaduct application's validated central schema"
        }
        create("viaductPgPersistence") {
            id = "dev.viaduct.pg-persistence"
            implementationClass =
                "dev.viaduct.persistence.gradle.ViaductPgPersistencePlugin"
            displayName = "PG Persistence :: Module Extension"
            description = "Generates persistence artifacts from a Viaduct module's central schema"
        }
    }
}

val consumerPlugins by configurations.creating {
    extendsFrom(configurations.runtimeClasspath.get())
}
val consumerRuntime by configurations.creating

dependencies {
    consumerRuntime(project(":runtime"))
    consumerRuntime(project(":jdbc"))
    consumerRuntime("org.postgresql:postgresql:42.7.5")
    consumerPlugins("com.airbnb.viaduct.gradle:settings:$viaductVersion")
    consumerPlugins("com.airbnb.viaduct.gradle:application:$viaductVersion")
    consumerPlugins("com.airbnb.viaduct.gradle:module:$viaductVersion")
    consumerPlugins("com.google.devtools.ksp:symbol-processing-gradle-plugin:2.3.7")
}

fun Test.configureConsumerClasspath() {
    inputs.files(consumerRuntime, consumerPlugins)
    inputs.property("consumerViaductVersion", viaductVersion)
    doFirst {
        systemProperty("consumerRuntimeClasspath", consumerRuntime.asPath)
        systemProperty("consumerViaductVersion", viaductVersion)
        systemProperty("consumerPluginClasspath", consumerPlugins.asPath)
    }
}

tasks.test {
    inputs.property("generatedPlacementDatabase", providers.environmentVariable("PG_KAN37_GENERATED_URL").orElse(""))
    exclude("**/SelectiveNodePluginTest.class")
    configureConsumerClasspath()
}

val selectiveNodePluginExecutionTest =
    tasks.register<Test>("selectiveNodePluginExecutionTest") {
        description = "Runs the selective-node execution integration test in an isolated JVM"
        group = LifecycleBasePlugin.VERIFICATION_GROUP
        testClassesDirs = sourceSets["test"].output.classesDirs
        classpath = sourceSets["test"].runtimeClasspath
        useJUnitPlatform()
        filter {
            includeTestsMatching(
                "dev.viaduct.persistence.gradle.SelectiveNodePluginTest." +
                    "single project compiles and executes explicitly declared selective resolvers",
            )
            includeTestsMatching(
                "dev.viaduct.persistence.gradle.SelectiveNodePluginTest." +
                    "node implementation compiles and executes selectively without schema annotations",
            )
        }
        configureConsumerClasspath()
        shouldRunAfter(tasks.test)
    }

val selectiveNodePluginValidationTest =
    tasks.register<Test>("selectiveNodePluginValidationTest") {
        description = "Runs selective-node validation integration tests in an isolated JVM"
        group = LifecycleBasePlugin.VERIFICATION_GROUP
        testClassesDirs = sourceSets["test"].output.classesDirs
        classpath = sourceSets["test"].runtimeClasspath
        useJUnitPlatform()
        filter {
            includeTestsMatching("dev.viaduct.persistence.gradle.SelectiveNodePluginTest.*")
            excludeTestsMatching(
                "dev.viaduct.persistence.gradle.SelectiveNodePluginTest." +
                    "single project compiles and executes explicitly declared selective resolvers",
            )
            excludeTestsMatching(
                "dev.viaduct.persistence.gradle.SelectiveNodePluginTest." +
                    "node implementation compiles and executes selectively without schema annotations",
            )
        }
        inputs.property("generatedPlacementDatabase", providers.environmentVariable("PG_KAN37_GENERATED_URL").orElse(""))
        configureConsumerClasspath()
        shouldRunAfter(selectiveNodePluginExecutionTest)
    }

tasks.check {
    dependsOn(selectiveNodePluginExecutionTest, selectiveNodePluginValidationTest)
}

tasks.withType<Test>().configureEach {
    // gradleApi() adds Gradle 8's Kotlin 2.0 jars as files, outside version
    // conflict resolution. Kotlin 2.3 coroutine debug metadata needs its own
    // runtime first, including when assertions enable stacktrace recovery.
    val kotlinRuntime =
        configurations.testRuntimeClasspath
            .get()
            .incoming
            .artifactView {
                componentFilter { component ->
                    component is org.gradle.api.artifacts.component.ModuleComponentIdentifier &&
                        component.group == "org.jetbrains.kotlin" &&
                        (component.module.startsWith("kotlin-stdlib") || component.module == "kotlin-reflect")
                }
            }.files
    classpath = files(kotlinRuntime, classpath)
}
