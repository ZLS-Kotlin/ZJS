pluginManagement {
    repositories {
        mavenCentral()
        maven("https://maven.fabricmc.net")
        maven("https://maven.architectury.dev")
        maven("https://maven.minecraftforge.net")
        maven("https://repo.essential.gg/repository/maven-public")
    }
}

includeBuild("../essential-gradle-toolkit")
include(":typing-generator")
include("rhino")
project(":rhino").projectDir = file("../rhino")

rootProject.name = "ZJS"
rootProject.buildFileName = "root.gradle.kts"

val versionList = listOf(
    "26.4.1-fabric",
    "26.3-fabric",
    "26.2-fabric",
)
versionList.forEach { version ->
    file("versions/$version").mkdirs()
}

versionList.forEach { version ->
    include(":$version")
    project(":$version").apply {
        projectDir = file("versions/$version")
        buildFileName = "../../build.gradle.kts"
    }
}

includeBuild("../ZRenderLib") {
    dependencySubstitution {
        versionList.forEach { version ->
            substitute(module("org.zephy.zrenderlib:$version")).using(project(":$version"))
        }
    }
}

includeBuild("../ZCore") {
    dependencySubstitution {
        versionList.forEach { version ->
            substitute(module("org.zephy.zcore:$version")).using(project(":$version"))
        }
    }
}

includeBuild("../ZNBT") {
    dependencySubstitution {
        versionList.forEach { version ->
            substitute(module("org.zephy.znbt:$version")).using(project(":$version"))
        }
    }
}

includeBuild("../ZLore") {
    dependencySubstitution {
        versionList.forEach { version ->
            substitute(module("org.zephy.zlore:$version")).using(project(":$version"))
        }
    }
}
