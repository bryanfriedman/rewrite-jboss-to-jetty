plugins {
    id("org.openrewrite.build.recipe-library") version "latest.release"
}

group = "org.openrewrite.recipe"
description = "OpenRewrite recipes for migrating from JBoss to Jetty"

val rewriteVersion = rewriteRecipe.rewriteVersion.get()

recipeDependencies {
    parserClasspath("jakarta.servlet:jakarta.servlet-api:6.0.0")
    parserClasspath("javax.servlet:javax.servlet-api:4.0.1")
    parserClasspath("org.jboss:jboss-vfs:3.2.17.Final")
}

dependencies {
    compileOnly("org.projectlombok:lombok:latest.release")
    annotationProcessor("org.projectlombok:lombok:latest.release")

    implementation(platform("org.openrewrite:rewrite-bom:${rewriteVersion}"))
    implementation("org.openrewrite:rewrite-java")
    implementation("org.openrewrite:rewrite-xml")
    implementation("org.openrewrite.recipe:rewrite-java-dependencies:${rewriteVersion}")
    implementation("org.openrewrite.recipe:rewrite-logging-frameworks:${rewriteVersion}")
    runtimeOnly("org.openrewrite:rewrite-java-17")

    testImplementation("org.junit.jupiter:junit-jupiter-api:5.+")
    testImplementation("org.junit.jupiter:junit-jupiter-params:5.+")
    testRuntimeOnly("org.junit.jupiter:junit-jupiter-engine:5.+")

    testImplementation("org.openrewrite:rewrite-maven")
    testImplementation("org.openrewrite:rewrite-test")
    testImplementation("org.assertj:assertj-core:latest.release")

    testRuntimeOnly("org.jboss.spec.javax.servlet:jboss-servlet-api_4.0_spec:1.0.0.Final")
    testRuntimeOnly("org.eclipse.jetty:jetty-server:11.0.19")
    testRuntimeOnly("org.eclipse.jetty:jetty-servlet:11.0.19")
    testRuntimeOnly("org.jboss.logging:jboss-logging:3.5.0.Final")
    testRuntimeOnly("org.slf4j:slf4j-api:2.0.9")
}