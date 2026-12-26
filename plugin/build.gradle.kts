plugins {
    java
}

group = "io.github.dbstjr3377"
version = "0.1.0-SNAPSHOT"

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:26.3.build.278-stable")
    // Paper 26.3이 쓰는 버전. 서버에 이미 있으므로 jar에 넣지 않는다.
    compileOnly("io.netty:netty-transport:4.2.16.Final")
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
}

// 플러그인이 플레이어에게 직접 보내는 리소스팩. 내용이 같으면 sha1도 같아야 다시 내려받지 않는다.
val resourcePack by tasks.registering(Zip::class) {
    from("../resourcepack")
    exclude("**/.*")
    archiveFileName = "resourcepack.zip"
    destinationDirectory = layout.buildDirectory.dir("resourcepack")
    includeEmptyDirs = false
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true
    filePermissions { unix("644") }
    dirPermissions { unix("755") }
}

tasks.processResources {
    from(resourcePack)
    val props = mapOf("version" to version)
    inputs.properties(props)
    filesMatching("plugin.yml") {
        expand(props)
    }
}
