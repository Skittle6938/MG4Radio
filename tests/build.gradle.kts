// Tests unitaires du module d'aide (helper/src), sur la JVM : gradle -p tests test
// Le module est compilé contre le framework Android 9 (API 28, celui de la voiture) publié
// par Robolectric sur Maven Central ; les classes de la radio SAIC sont simulées dans les tests.
plugins { java }

repositories { mavenCentral() }

java {
    sourceCompatibility = JavaVersion.VERSION_1_8
    targetCompatibility = JavaVersion.VERSION_1_8
}

sourceSets {
    // Le pont radio et le raccourci (bridge/) sont testés avec le module d'aide, dont ils partagent BridgeProtocol
    main { java.setSrcDirs(listOf("../helper/src", "../bridge/service/src", "../bridge/shortcut/src")) }
}

val androidAll = "org.robolectric:android-all:9-robolectric-4913185-2"

dependencies {
    compileOnly(androidAll)
    testImplementation(androidAll)
    testImplementation("junit:junit:4.13.2")
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.compilerArgs.add("-Xlint:-options")
}

tasks.test {
    // Parallélisation des tests : 2 workers max en CI (runner 7 Go), jusqu'à 4 en local (surcharge via -PtestForks=N)
    val explicitForks = providers.gradleProperty("testForks").orNull?.toIntOrNull()
    val isCi = System.getenv("CI") != null
    val defaultForks = if (isCi) {
        2
    } else {
        (Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, 4)
    }
    maxParallelForks = (explicitForks ?: defaultForks).coerceAtLeast(1)
    maxHeapSize = "512m"

    // Les tests de contrat lisent le smali et les ressources : les relancer quand ils changent
    inputs.dir("../dash").withPropertyName("dash")
    inputs.dir("../bridge/iface").withPropertyName("bridgeIface")
    inputs.file("../VERSION").withPropertyName("version")
    testLogging {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}
