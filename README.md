# OpenRewrite Recipes for JBoss → Jetty Migration (EXPERIMENTAL)

_**EXPERIMENTAL**: This code was written as an experiment using Claude Code to explore AI-assisted OpenRewrite recipe authoring. **It is not production-ready** and may have gaps or inaccuracies. That said, it provides a solid starting point for anyone looking to build a more complete JBoss-to-Jetty migration recipe. Contributions and improvements welcome!_

## Features

This module provides automated migration recipes to help migrate applications from JBoss/WildFly to Jetty, including:

- **Configuration Migration**: Convert JBoss configuration files (standalone.xml, jboss-web.xml) to Jetty equivalents
- **Deployment Descriptor Updates**: Update web.xml and other deployment descriptors
- **Dependency Updates**: Replace JBoss-specific dependencies with Jetty equivalents
- **API Migration**: Update JBoss-specific APIs to standard or Jetty APIs
- **Logging Configuration**: Migrate from JBoss logging to Jetty/SLF4J logging
- **JNDI Resource Migration**: Convert JBoss JNDI resources to Jetty format
- **Security Configuration**: Migrate security realms and authentication mechanisms

## Usage

Add this recipe module to your OpenRewrite build configuration and run the migration recipes.

### Gradle

```kotlin
rewrite {
    activeRecipe("org.openrewrite.java.jboss.MigrateJBossToJetty")
}
```

### Maven

```xml
<plugin>
    <groupId>org.openrewrite.maven</groupId>
    <artifactId>rewrite-maven-plugin</artifactId>
    <configuration>
        <activeRecipes>
            <recipe>org.openrewrite.java.jboss.MigrateJBossToJetty</recipe>
        </activeRecipes>
    </configuration>
</plugin>
```

## Recipe List

- `MigrateJBossToJetty`: Main recipe that orchestrates the entire migration
- `UpdateJBossDependencies`: Replace JBoss dependencies with Jetty equivalents
- `MigrateJBossWebXml`: Convert jboss-web.xml to jetty-web.xml
- `UpdateJBossAPIs`: Migrate JBoss-specific API usage
- `MigrateJBossLogging`: Convert JBoss logging to SLF4J/Logback
- `MigrateJNDIResources`: Convert JNDI resource definitions
- `MigrateSecurityConfiguration`: Update security realm configurations

## Development

To build this module:

```bash
./gradlew build
```

To run tests:

```bash
./gradlew test
```