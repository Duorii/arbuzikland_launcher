plugins {
    java
}

group = "fun.arbuzikland"
version = "1.3.0"

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
    // AuthMe: codemc хранит только снимки, поэтому берём выпуск с Modrinth.
    exclusiveContent {
        forRepository { maven("https://api.modrinth.com/maven") }
        filter { includeGroup("maven.modrinth") }
    }
}

dependencies {
    // Версию API сверяйте с https://papermc.io/downloads/paper (сборка под 1.21.11).
    compileOnly("io.papermc.paper:paper-api:1.21.11-R0.1-SNAPSHOT")
    compileOnly("maven.modrinth:authmereloaded:KsbSNRYB") // AuthMe 6.1.0 Paper
    // Общий API наших плагинов: ArbuzikLand_Core/api из репозитория arbuzikland-plugins (на сервере его отдаёт само ядро).
    compileOnly(files("libs/arbuzikland-api-1.0.0.jar"))
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(21))
}

tasks.withType<JavaCompile> {
    options.encoding = "UTF-8"
    options.release.set(21)
}

tasks.processResources {
    filesMatching("plugin.yml") { expand("version" to project.version) }
}
