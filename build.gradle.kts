plugins {
    alias(libs.plugins.kotlin)
    alias(libs.plugins.serialization)
    alias(libs.plugins.ksp)
    id("gg.essential.multi-version")
    id("gg.essential.defaults")
}

if (!project.hasProperty("full")) {
    project.gradle.startParameter.excludedTaskNames.add("kspKotlin")
}

group = "com.zephy.zjs"
version = property("mod_version").toString()

dependencies {
    implementation(project(":rhino"))
    include(project(":rhino"))

    modImplementation(libs.bundles.included) { include(this) }

    implementation(kotlin("stdlib-jdk8"))
    implementation(project(":typing-generator"))
    ksp(project(":typing-generator"))

    modCompileOnly("org.zephy.zkeys:${project.name}:1.0.1") { isTransitive = false }
    modCompileOnly("org.zephy.zrenderlib:${project.name}:1.0.1") { isTransitive = false }
    include("org.zephy.zrenderlib:${project.name}:1.0.1") { isTransitive = false }
    modCompileOnly("org.zephy.zcore:${project.name}:1.0.1") { isTransitive = false }
    include("org.zephy.zcore:${project.name}:1.0.1") { isTransitive = false }
    modCompileOnly("org.zephy.znbt:${project.name}:1.0.1") { isTransitive = false }
    include("org.zephy.znbt:${project.name}:1.0.1") { isTransitive = false }
    modCompileOnly("org.zephy.zlore:${project.name}:1.0.1") { isTransitive = false }
    include("org.zephy.zlore:${project.name}:1.0.1") { isTransitive = false }
}

loom {
    val local = file("src/main/resources/zjs.accesswidener")
    val global = file("../../src/main/resources/zjs.accesswidener")
    accessWidenerPath.set(if (local.exists()) local else global)

    runConfigs {
        named("client") {
            ideConfigGenerated(true)
            programArgs("--tweakClass", "gg.essential.loader.stage0.EssentialSetupTweaker")
        }
    }
}

base {
    archivesName.set(property("archives_base_name") as String)
}

tasks {
    processResources {
        val version = project.version
        val minecraftVersion = project.platform.mcVersionStr

        inputs.property("version", version)
        inputs.property("minecraft_version", minecraftVersion)

        filesMatching("fabric.mod.json") {
            expand(mapOf(
                "version" to version,
                "minecraft_version" to minecraftVersion,
            ))
        }

        val javaVersion = project.java.toolchain.languageVersion.get().asInt()
        inputs.property("compatibilityLevel", javaVersion)
        filesMatching("zjs.mixins.json") {
            filter { line -> line.replace("\$compatibilityLevel", "JAVA_${javaVersion}") }
        }
    }
}

afterEvaluate {
    val hasRemapJar = tasks.findByName("remapJar") != null
    val outputTaskName = if (hasRemapJar) "remapJar" else "jar"

    tasks.register<Copy>("collectJars") {
        group = "build"
        description = "Copies this version's non-shadowed JARs to main/jars"

        val outputDir = projectDir.resolve("../../jars").normalize()
        dependsOn(outputTaskName)

        from(tasks.named(outputTaskName)) {
            include("*.jar")
            exclude { it.name.contains(" 1.2") && it.name.contains("-all") }
            rename {
                "${rootProject.name}-${version}+${project.platform.mcVersionStr}.jar"
            }
        }
        into(outputDir)
        val modsDir = providers.gradleProperty("modsDir.${project.platform.mcVersion}").orNull
        if (modsDir != null) {
            val jars = source
            doLast {
                project.copy {
                    from(jars)
                    into(modsDir)
                }
            }
        }
    }

    tasks.named("build") {
        finalizedBy("collectJars")
    }

    configurations.named("default") {
        isCanBeConsumed = true
        isCanBeResolved = false
    }

    artifacts {
        add("default", tasks.named(outputTaskName))
    }
}
