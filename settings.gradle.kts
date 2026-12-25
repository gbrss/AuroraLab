pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositories { google(); mavenCentral() }
}
rootProject.name = "AuroraLab"
include(":app")
include(":controlador")
project(":controlador").projectDir = file("herramientas/controlador")
