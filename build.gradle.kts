plugins {
    `java-library`
    id("com.gradleup.shadow") version "9.6.1"
    id("xyz.jpenilla.run-paper") version "3.0.2"
}

group = "io.github.subham1920.battlebox1920"
version = providers.gradleProperty("releaseVersion")
    .orElse(providers.gradleProperty("version"))
    .orElse("1.0.0")
    .get()
description = "Folia-safe Paper/Purpur minigame plugin recreating MCC Island Battle Box."

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(25))
}

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
    maven("https://repo.extendedclip.com/releases/")
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:26.1.1.build.+")
    compileOnly("me.clip:placeholderapi:2.11.6")
    compileOnly("com.zaxxer:HikariCP:7.1.0")
    compileOnly("org.xerial:sqlite-jdbc:3.54.1.0")
    compileOnly("com.mysql:mysql-connector-j:26.10.0") {
        exclude(group = "com.google.protobuf", module = "protobuf-java")
    }
    compileOnly("org.mariadb.jdbc:mariadb-java-client:4.0.0")
    compileOnly("org.postgresql:postgresql:42.7.15")

    implementation("org.bstats:bstats-bukkit:3.2.1")

    testImplementation("io.papermc.paper:paper-api:26.1.1.build.+")
    testImplementation("com.zaxxer:HikariCP:7.1.0")
    testImplementation("org.xerial:sqlite-jdbc:3.54.1.0")
    testImplementation(platform("org.junit:junit-bom:5.13.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(25)
}

tasks.processResources {
    val props = mapOf(
        "version" to project.version.toString(),
        "description" to (project.description ?: "")
    )
    inputs.properties(props)
    filesMatching("paper-plugin.yml") {
        expand(props)
    }
}

tasks.shadowJar {
    archiveClassifier.set("")
    relocate("org.bstats", "io.github.subham1920.battlebox1920.libs.bstats")
}

tasks.jar {
    enabled = false
}

tasks.assemble {
    dependsOn(tasks.shadowJar)
}

tasks.test {
    useJUnitPlatform()
    jvmArgs("--enable-native-access=ALL-UNNAMED")
}

tasks.runServer {
    minecraftVersion("26.1.1")
}
