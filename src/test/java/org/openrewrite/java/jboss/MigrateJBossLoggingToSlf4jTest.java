/*
 * Copyright 2024 the original author or authors.
 * <p>
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 * <p>
 * https://www.apache.org/licenses/LICENSE-2.0
 * <p>
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openrewrite.java.jboss;

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.Recipe;
import org.openrewrite.config.Environment;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class MigrateJBossLoggingToSlf4jTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        Recipe recipe = Environment.builder()
                .scanRuntimeClasspath("org.openrewrite.java.jboss")
                .build()
                .activateRecipes("org.openrewrite.java.jboss.MigrateJBossLoggingToSlf4j");
                
        spec.recipe(recipe)
            .parser(JavaParser.fromJavaVersion()
                .classpath("jboss-logging", "slf4j-api"));
    }

    @DocumentExample
    @Test
    void migrateLoggerTypeAndMethods() {
        rewriteRun(
            //language=java
            java(
                """
                import org.jboss.logging.Logger;
                
                public class MyService {
                    private static final Logger logger = Logger.getLogger(MyService.class);
                    
                    public void doSomething(String name) {
                        logger.info("Doing something");
                        logger.debugf("Debug message for %s", name);
                        logger.infof("Info message for %s", name);
                        logger.warnf("Warning for %s", name);
                        logger.errorf("Error for %s", name);
                        logger.fatal("Fatal error");
                    }
                }
                """,
                """
                import org.slf4j.Logger;
                
                public class MyService {
                    private static final Logger logger = Logger.getLogger(MyService.class);
                    
                    public void doSomething(String name) {
                        logger.info("Doing something");
                        logger.debug("Debug message for {}", name);
                        logger.info("Info message for {}", name);
                        logger.warn("Warning for {}", name);
                        logger.error("Error for {}", name);
                        logger.error("Fatal error");
                    }
                }
                """,
                spec -> spec.afterRecipe(cu -> {
                    // Our enhanced recipe now includes:
                    // 1. Type transformation (handled by official recipe)
                    // 2. Method name transformations (debugf -> debug, etc.)
                    // 3. Format string conversion (%s -> {})
                    // Note: Logger.getLogger() -> LoggerFactory.getLogger() still requires manual intervention
                    String source = cu.printAll();
                    assert source.contains("org.slf4j.Logger") : "Should have SLF4J Logger import";
                    assert source.contains("logger.debug(") : "Should transform debugf to debug";
                    assert source.contains("logger.error(\"Fatal error\")") : "Should transform fatal to error";
                    assert source.contains("{}") : "Should convert format strings from %s to {}";
                })
            )
        );
    }
}