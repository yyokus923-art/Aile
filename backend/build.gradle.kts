plugins { id("io.ktor.plugin"); kotlin("jvm") }
kotlin { jvmToolchain(17) }
application { mainClass.set("com.familyguardian.ApplicationKt") }
dependencies {
    implementation("io.ktor:ktor-server-core-jvm:3.0.1")
    implementation("io.ktor:ktor-server-netty-jvm:3.0.1")
    implementation("io.ktor:ktor-server-content-negotiation-jvm:3.0.1")
    implementation("io.ktor:ktor-serialization-kotlinx-json-jvm:3.0.1")
    implementation("org.postgresql:postgresql:42.7.4")
    testImplementation(kotlin("test"))
}
