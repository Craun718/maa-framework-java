plugins {
    application
}

repositories {
    mavenCentral()
}

dependencies {
    implementation(project(":lib"))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

application {
    mainClass.set("top.natsuu.maafw.examples.QuickStart")
}

extensions.configure<com.diffplug.gradle.spotless.SpotlessExtension> {
    java {
        target("*/src/main/java/**/*.java", "src/test/java/**/*.java")
    }
}

tasks.test {
    useJUnitPlatform()

    val libDir = providers.gradleProperty("maafw.libDir").orElse(providers.environmentVariable("MAA_FRAMEWORK_LIB_DIR"))
    inputs.property("maafw.libDir", libDir.orElse(""))
    if (libDir.isPresent) {
        systemProperty("maafw.libDir", libDir.get())
    }
}

val exampleSources = sourceSets.main.get()

fun exampleBundle(directory: String) {
    tasks.processResources {
        from("$directory/resource") {
            into(directory)
        }
    }
}

fun registerExample(directory: String, name: String, className: String) {
    exampleSources.java.srcDir("$directory/src/main/java")
    tasks.register<JavaExec>("run$name") {
        group = "examples"
        description = "Runs the $name example"
        classpath = exampleSources.runtimeClasspath
        mainClass.set(className)
    }
}

registerExample("quick-start", "QuickStart", "top.natsuu.maafw.examples.QuickStart")
registerExample("custom-action", "CustomAction", "top.natsuu.maafw.examples.CustomActionExample")
registerExample("custom-recognition", "CustomRecognition", "top.natsuu.maafw.examples.CustomRecognitionExample")
registerExample("agent-client", "AgentClient", "top.natsuu.maafw.examples.AgentClientExample")
registerExample("agent-server", "AgentServer", "top.natsuu.maafw.examples.AgentServerExample")

exampleBundle("quick-start")
exampleBundle("custom-action")
exampleBundle("custom-recognition")
