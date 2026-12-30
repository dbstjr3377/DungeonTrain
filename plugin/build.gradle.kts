import java.io.IOException
import java.security.MessageDigest
import java.util.HexFormat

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

// ---- 모델에서 나오는 그림(HUD 아이콘, 툴팁, 몸에 붙는 장신구). 모델이나 아이템 코드가 바뀌었을 때만 tools/gen_all.py가 다시 만든다 ----
// 만든 결과와 지문(tools/assets.sha1)을 함께 커밋하므로, 바뀐 것이 없는 컴퓨터에는 파이썬이 없어도 된다.
val assets by tasks.registering {
    val stamp = file("tools/assets.sha1")
    val sources = files(
        fileTree("models"), fileTree("tools") { include("*.py", "hud/vanilla_hidden.txt") },
        fileTree("src/main/java") { include("**/items/*.java", "**/augments/*.java") },
        fileTree("../resourcepack/assets/dungeontrain") { include("models/item/*.json", "textures/item/*.png"); exclude("**/*_worn.json") })
    val root = projectDir.parentFile
    fun print(): String {
        val sha = MessageDigest.getInstance("SHA-1")
        sources.files.sortedBy { it.relativeTo(root).invariantSeparatorsPath }.forEach { f ->
            sha.update(f.relativeTo(root).invariantSeparatorsPath.toByteArray())
            sha.update(f.readBytes().filter { it != 13.toByte() }.toByteArray()) // 윈도우 줄바꿈은 무시한다
        }
        return HexFormat.of().formatHex(sha.digest())
    }
    doLast {
        if (stamp.exists() && stamp.readText().trim() == print()) return@doLast
        val python = if (System.getProperty("os.name").startsWith("Windows")) "python" else "python3"
        val process = try {
            ProcessBuilder(python, "tools/gen_all.py").directory(projectDir).redirectErrorStream(true).start()
        } catch (e: IOException) {
            throw GradleException("모델이 바뀌어서 그림을 다시 만들어야 하는데 파이썬이 없다. 파이썬 3과 pip install pillow numpy fonttools가 필요하다")
        }
        val out = process.inputStream.readBytes().toString(Charsets.UTF_8)
        if (process.waitFor() != 0) throw GradleException("tools/gen_all.py 실패(파이썬에 pillow, numpy, fonttools가 필요하다)\n$out")
        logger.lifecycle(out.trim())
        stamp.writeText(print() + "\n")
    }
}

// 플러그인이 플레이어에게 직접 보내는 리소스팩. 내용이 같으면 sha1도 같아야 다시 내려받지 않는다.
val resourcePack by tasks.registering(Zip::class) {
    dependsOn(assets)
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
    dependsOn(assets)
    from(resourcePack)
    // 판 기록에 어느 커밋으로 만든 것인지 남긴다
    val commit = providers.exec { commandLine("git", "describe", "--always", "--dirty", "--exclude=*"); isIgnoreExitValue = true }.standardOutput.asText.map { it.trim().ifEmpty { "?" } }
    val props = mapOf("version" to version, "build" to commit.get())
    inputs.properties(props)
    filesMatching(listOf("plugin.yml", "build.txt")) {
        expand(props)
    }
}

// ---- 아이템 도감: 서버 없이 볼 수 있는 catalog/items.html. 아이템이나 증강 코드가 바뀌면 build가 다시 만든다 ----
val catalogSources = sourceSets.create("catalog") {
    compileClasspath += sourceSets.main.get().output.classesDirs
    runtimeClasspath += sourceSets.main.get().output.classesDirs
}
configurations["catalogImplementation"].extendsFrom(configurations.compileOnly.get())

val catalog = tasks.register<JavaExec>("catalog") {
    group = "build"
    description = "아이템 도감 catalog/items.html을 만든다."
    classpath = catalogSources.runtimeClasspath
    mainClass = "io.github.dbstjr3377.dungeontrain.catalog.CatalogExport"
    args(projectDir)
    inputs.files("catalog/template.html", "catalog/shapes.json", "catalog/icons.txt", fileTree("models") { include("*.txt") }, "src/main/resources/worn.properties")
        .withPathSensitivity(PathSensitivity.RELATIVE)
    outputs.file("catalog/items.html")
}

// ---- 밸런스 시뮬레이션: 서버 없이 전투 코드를 그대로 돌린다. 설명은 docs/balance/README.md ----
val simSources = sourceSets.create("sim") {
    compileClasspath += sourceSets.main.get().output.classesDirs
    runtimeClasspath += sourceSets.main.get().output.classesDirs
}
configurations["simImplementation"].extendsFrom(configurations.compileOnly.get())

tasks.register("simDummy") {
    group = "verification"
    description = "더미를 때려 빌드별 3초, 12초 피해와 아이템 값어치를 잰다."
}
listOf("check", "info", "pure", "mixed", "damage", "value", "duel", "armor", "defense", "rounds").zipWithNext { a, b -> b to a }.toMap().let { before ->
    (listOf("check") + before.keys).forEach { phase ->
        tasks.register<JavaExec>("sim-$phase") {
            classpath = simSources.runtimeClasspath
            mainClass = "io.github.dbstjr3377.dungeontrain.sim.Launcher"
            jvmArgs("-Dsim.ban=" + (findProperty("ban") ?: "giant_fork"), "-Dsim.only=" + (findProperty("only") ?: ""))
            args(phase, layout.buildDirectory.dir("sim").get().asFile, 4)
            before[phase]?.let { mustRunAfter("sim-$it") }
        }
    }
}
tasks.named("simDummy") { dependsOn("sim-info", "sim-pure", "sim-mixed", "sim-damage", "sim-value") }

tasks.build {
    dependsOn(catalog)
}
