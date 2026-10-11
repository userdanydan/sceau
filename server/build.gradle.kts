// Site web de vérification : la page derrière le QR armorial (/V/<ID>) et une page « vérifier un PDF signé ».
// Les sceaux publiés sont stockés chiffrés (voir vault/SealVault) ; les PDF déposés ne sont vérifiés qu'en mémoire.
plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.kotlinSpring)
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.springBoot)
    alias(libs.plugins.kover)
}

kotlin {
    jvmToolchain(21)
    compilerOptions { freeCompilerArgs.add("-Xjsr305=strict") }
}

dependencies {
    implementation(platform(libs.spring.boot.bom))
    implementation(project(":core"))
    implementation(project(":signing"))
    implementation(project(":stamp"))
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-jdbc")
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation(libs.kotlinx.html)
    // Spring lie les data classes Kotlin (AppProperties) par leur constructeur via kotlin-reflect.
    implementation(kotlin("reflect"))
    runtimeOnly("org.flywaydb:flyway-database-postgresql")
    runtimeOnly("org.postgresql:postgresql")

    testImplementation(platform(libs.spring.boot.bom))
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("org.springframework.boot:spring-boot-testcontainers")
    testImplementation(libs.testcontainers.postgresql)
    testImplementation(kotlin("test"))
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.bootJar { archiveFileName = "server.jar" } // nom stable, copié tel quel par server/Dockerfile
tasks.test { useJUnitPlatform() }

kover {
    reports {
        // SceauServerKt ne contient que main() (démarrage Spring), couvert par le lancement réel, pas par les tests.
        filters { excludes { classes("be.sceau.server.SceauServerKt") } }
        verify { rule { minBound(80) } }
    }
}
