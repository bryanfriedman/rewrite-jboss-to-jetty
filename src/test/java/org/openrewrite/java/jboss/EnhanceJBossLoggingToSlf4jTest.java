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
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class EnhanceJBossLoggingToSlf4jTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new EnhanceJBossLoggingToSlf4j())
            .parser(JavaParser.fromJavaVersion()
                .classpath("jboss-logging", "slf4j-api"));
    }


    @DocumentExample
    @Test
    void convertFormatStrings() {
        rewriteRun(
            //language=java
            java(
                """
                import org.slf4j.Logger;
                import org.slf4j.LoggerFactory;
                
                public class MyService {
                    private static final Logger logger = LoggerFactory.getLogger(MyService.class);
                    
                    public void logMessages(String name, int count, double ratio) {
                        logger.debug("Debug message for %s", name);
                        logger.info("Processing %d items for %s", count, name);
                        logger.warn("Ratio is %.2f%%", ratio);
                        logger.error("Error code: %x", 255);
                    }
                }
                """,
                """
                import org.slf4j.Logger;
                import org.slf4j.LoggerFactory;
                
                public class MyService {
                    private static final Logger logger = LoggerFactory.getLogger(MyService.class);
                    
                    public void logMessages(String name, int count, double ratio) {
                        logger.debug("Debug message for {}", name);
                        logger.info("Processing {} items for {}", count, name);
                        logger.warn("Ratio is {}%", ratio);
                        logger.error("Error code: {}", 255);
                    }
                }
                """
            )
        );
    }

    @Test
    void preserveNonFormatStrings() {
        rewriteRun(
            //language=java
            java(
                """
                import org.slf4j.Logger;
                import org.slf4j.LoggerFactory;
                
                public class MyService {
                    private static final Logger logger = LoggerFactory.getLogger(MyService.class);
                    
                    public void logMessages() {
                        logger.info("Simple message without parameters");
                        logger.debug("Already using {} placeholder", "value");
                    }
                }
                """
            )
        );
    }
}