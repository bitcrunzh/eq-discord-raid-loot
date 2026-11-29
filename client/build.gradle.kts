plugins {
    application
}

dependencies {
    implementation(project(":shared"))

    testImplementation(platform(libs.junit.bom))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testImplementation(libs.assertj.core)
}

application {
    mainClass = "eqloot.client.ClientMain"
}
