import com.github.gradle.node.npm.task.NpmTask
import org.gradle.api.tasks.testing.logging.TestExceptionFormat

buildscript {
  dependencies {
    constraints {
      // Security floor for a library that a build plugin brings in transitively
      classpath("com.fasterxml.jackson.core:jackson-databind:2.21.7") // node-gradle 7.1.0 ships 2.14.2
    }
  }
}

plugins {
  groovy
  kotlin("jvm") version libs.versions.kotlin
  kotlin("plugin.allopen") version libs.versions.kotlin
  kotlin("plugin.serialization") version libs.versions.kotlin
  id("com.google.devtools.ksp") version libs.versions.ksp
  id("com.gradleup.shadow") version "9.6.1"
  id("io.micronaut.minimal.application") version "4.6.2"
  id("org.jlleitschuh.gradle.ktlint") version "14.2.0"
  id("pl.allegro.tech.build.axion-release") version "1.21.5"
  id("com.github.node-gradle.node") version "7.1.0"
}

repositories {
  mavenCentral()
  maven { url = uri("https://jitpack.io") }
}

dependencies {
  // Micronaut
  ksp("io.micronaut:micronaut-http-validation")
  ksp("io.micronaut.serde:micronaut-serde-processor")
  implementation("io.micronaut.kotlin:micronaut-kotlin-runtime")
  implementation("io.micronaut.serde:micronaut-serde-jackson")
  annotationProcessor("io.micronaut.validation:micronaut-validation-processor")
  implementation("io.micronaut.validation:micronaut-validation")
  implementation("io.micronaut:micronaut-websocket")
  implementation("io.micronaut:micronaut-http-client")
  implementation("io.micronaut:micronaut-management")
  implementation("io.micronaut.micrometer:micronaut-micrometer-core")
  implementation("io.micronaut.micrometer:micronaut-micrometer-registry-prometheus")
  implementation("io.micronaut.cache:micronaut-cache-caffeine")

  // Kotlin
  implementation("org.jetbrains.kotlin:kotlin-stdlib-jdk8")
  implementation("org.jetbrains.kotlin:kotlin-reflect")
  implementation("org.jetbrains.kotlinx:kotlinx-serialization-cbor:1.8.1")

  // YAML parsing
  implementation("com.networknt:json-schema-validator")
  implementation("com.fasterxml.jackson.dataformat:jackson-dataformat-yaml")
  implementation("com.fasterxml.jackson.module:jackson-module-kotlin")

  // Logging
  implementation("io.github.oshai:kotlin-logging-jvm:7.0.14")
  implementation("ch.qos.logback:logback-classic")
  implementation("net.logstash.logback:logstash-logback-encoder:8.1")

  // DioZero
  implementation("com.diozero:diozero-core:1.4.1")

  // Oshi - Library for SystemInfoProvider
  implementation("com.github.oshi:oshi-core-java11:6.8.2")

  // Serial library for my sensors
  implementation("com.fazecast:jSerialComm:[2.0.0,3.0.0)")

  // MQTT
  implementation("com.hivemq:hivemq-mqtt-client:1.3.17")
  compileOnly("org.eclipse.paho:org.eclipse.paho.client.mqttv3:1.2.5")

  // Avahi / ZeroConf / Multicast DNS
  implementation("org.jmdns:jmdns:3.6.1")

  // Tests
  testImplementation("org.apache.groovy:groovy-json")
  testImplementation("org.apache.groovy:groovy-yaml")
  testImplementation("org.objenesis:objenesis:3.4")
  testImplementation("net.bytebuddy:byte-buddy")
  testImplementation(platform("org.testcontainers:testcontainers-bom:1.21.4"))
  testImplementation("org.testcontainers:spock")
  constraints {
    // The platform manages commons-compress 1.26.0, which leaves out commons-codec that Testcontainers needs
    testImplementation("org.apache.commons:commons-compress:1.28.0")
  }
  testImplementation("io.micronaut:micronaut-http-client")
}

ktlint {
  version = "1.8.0"
}

application {
  mainClass = "com.mqgateway.ApplicationKt"
}

tasks.withType<Test> {
  useJUnitPlatform()
  testLogging {
    showStandardStreams = true
    exceptionFormat = TestExceptionFormat.FULL
  }
  jvmArgs("--add-opens", "java.base/java.util=ALL-UNNAMED")
}

java {
  toolchain {
    languageVersion = JavaLanguageVersion.of(21)
  }
}

micronaut {
  version(libs.versions.micronaut.get())
  runtime("netty")
  testRuntime("spock2")
  processing {
    incremental(true)
    annotations("com.mqgateway.*")
  }
}

tasks.shadowJar {
  dependsOn("copyWebApp")
  // Shadow 9 applies the duplicates strategy before its transformers see the files, and the Micronaut plugin
  // sets the task default to WARN, which writes every duplicate into the JAR. So set the strategy per file:
  // the files that Shadow's transformers handle all get through, and of any other file only the first copy is kept.
  val handledByTransformers = listOf("META-INF/services/**", "**/*.kotlin_module")
  filesMatching(handledByTransformers) {
    duplicatesStrategy = DuplicatesStrategy.INCLUDE
  }
  filesNotMatching(handledByTransformers) {
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
  }
  mergeServiceFiles()
  failOnDuplicateEntries = true
}

scmVersion {
  versionIncrementer("incrementMinor")
  versionCreator { version, position ->
    "$version-${position.shortRevision}"
  }
}

group = "com.mqgateway"
version = scmVersion.version

tasks.processResources {
  duplicatesStrategy = DuplicatesStrategy.INCLUDE
  val props = mapOf("version" to version)
  from("src/main/resources") {
    include("application.yml")
    expand(props)
  }
  outputs.upToDateWhen { false }
}

node {
  download = true
  version = "22.16.0"
  workDir =
    project.layout.buildDirectory
      .dir("nodejs")
      .get()
      .asFile
  npmWorkDir =
    project.layout.buildDirectory
      .dir("npm")
      .get()
      .asFile
  nodeProjectDir =
    project.layout.projectDirectory
      .dir("ui")
      .asFile
  npmInstallCommand = "ci"
}

tasks.register<NpmTask>("npmBuild") {
  dependsOn("npmInstall")
  args.set(listOf("run", "build"))
  environment.put("NODE_OPTIONS", "--openssl-legacy-provider")
}

tasks.register<Copy>("copyWebApp") {
  dependsOn("npmBuild")
  from(
    project.layout.projectDirectory
      .dir("ui")
      .dir("dist"),
  )
  into(
    project.layout.buildDirectory
      .get()
      .dir("resources")
      .dir("main")
      .dir("webapp"),
  )
}

tasks.jar {
  dependsOn("copyWebApp")
}

tasks.compileTestGroovy {
  dependsOn("copyWebApp")
}
