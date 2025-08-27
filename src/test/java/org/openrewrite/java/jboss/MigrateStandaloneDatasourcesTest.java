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
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.xml.Assertions.xml;

class MigrateStandaloneDatasourcesTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new MigrateStandaloneDatasources())
            .cycles(1)
            .expectedCyclesThatMakeChanges(1);
    }

    @Test
    @DocumentExample
    void createJettyEnvFromStandaloneDatasources() {
        rewriteRun(
            // Original standalone.xml file (remains unchanged)
            //language=xml
            xml(
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <server xmlns="urn:jboss:domain:12.0">
                    <profile>
                        <subsystem xmlns="urn:jboss:domain:datasources:6.0">
                            <datasources>
                                <datasource jndi-name="java:jboss/datasources/ExampleDS" pool-name="ExampleDS" enabled="true">
                                    <connection-url>jdbc:h2:mem:test;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE</connection-url>
                                    <driver>h2</driver>
                                    <driver-class>org.h2.Driver</driver-class>
                                    <security>
                                        <user-name>sa</user-name>
                                        <password>sa</password>
                                    </security>
                                    <pool>
                                        <min-pool-size>10</min-pool-size>
                                        <max-pool-size>20</max-pool-size>
                                    </pool>
                                </datasource>
                            </datasources>
                        </subsystem>
                    </profile>
                </server>
                """,
                spec -> spec.path("standalone.xml")
            ),
            // Generated jetty-env.xml file (new file)
            //language=xml
            xml(
                null, // File doesn't exist before
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <!DOCTYPE Configure PUBLIC "-//Jetty//Configure//EN" "https://jetty.org/configure_10_0.dtd">
                <Configure id="wac" class="org.eclipse.jetty.webapp.WebAppContext">

                    <!-- Datasource configurations migrated from JBoss standalone.xml -->

                    <!-- Datasource: ExampleDS -->
                    <New id="ExampleDS" class="org.eclipse.jetty.plus.jndi.Resource">
                        <Arg><Ref refid="wac"/></Arg>
                        <Arg>java:comp/env/datasources/ExampleDS</Arg>
                        <Arg>
                            <New class="com.zaxxer.hikari.HikariDataSource">
                                <Arg>
                                    <New class="com.zaxxer.hikari.HikariConfig">
                                        <Set name="driverClassName">org.h2.Driver</Set>
                                        <Set name="jdbcUrl">jdbc:h2:mem:test;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE</Set>
                                        <Set name="username">sa</Set>
                                        <Set name="password">sa</Set>
                                        <Set name="minimumIdle">10</Set>
                                        <Set name="maximumPoolSize">20</Set>
                                    </New>
                                </Arg>
                            </New>
                        </Arg>
                    </New>

                </Configure>
                """,
                spec -> spec.path("jetty-env.xml")
            )
        );
    }
    
    @Test
    void handleMultipleDatasourcesWithDifferentFormats() {
        rewriteRun(
            // Original standalone.xml file (remains unchanged)
            //language=xml
            xml(
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <server xmlns="urn:jboss:domain:12.0">
                    <profile>
                        <subsystem xmlns="urn:jboss:domain:datasources:6.0">
                            <datasources>
                                <datasource jndi-name="java:/jdbc/MyAppDS" pool-name="MyAppDS" enabled="true">
                                    <connection-url>jdbc:postgresql://localhost:5432/myapp</connection-url>
                                    <driver>postgresql</driver>
                                    <driver-class>org.postgresql.Driver</driver-class>
                                    <security>
                                        <user-name>appuser</user-name>
                                        <password>apppass</password>
                                    </security>
                                    <pool>
                                        <min-pool-size>5</min-pool-size>
                                        <max-pool-size>50</max-pool-size>
                                    </pool>
                                </datasource>
                                <datasource jndi-name="java:jboss/datasources/CacheDS" pool-name="CacheDS" enabled="false">
                                    <connection-url>jdbc:h2:mem:cache</connection-url>
                                    <driver>h2</driver>
                                </datasource>
                                <datasource jndi-name="java:/TestDS" pool-name="TestDS" enabled="true">
                                    <connection-url>jdbc:mysql://localhost:3306/test</connection-url>
                                    <driver-class>com.mysql.cj.jdbc.Driver</driver-class>
                                </datasource>
                            </datasources>
                        </subsystem>
                    </profile>
                </server>
                """,
                spec -> spec.path("standalone.xml")
            ),
            // Generated jetty-env.xml file (new file)
            //language=xml
            xml(
                null, // File doesn't exist before
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <!DOCTYPE Configure PUBLIC "-//Jetty//Configure//EN" "https://jetty.org/configure_10_0.dtd">
                <Configure id="wac" class="org.eclipse.jetty.webapp.WebAppContext">

                    <!-- Datasource configurations migrated from JBoss standalone.xml -->

                    <!-- Datasource: MyAppDS -->
                    <New id="MyAppDS" class="org.eclipse.jetty.plus.jndi.Resource">
                        <Arg><Ref refid="wac"/></Arg>
                        <Arg>java:comp/env/jdbc/MyAppDS</Arg>
                        <Arg>
                            <New class="com.zaxxer.hikari.HikariDataSource">
                                <Arg>
                                    <New class="com.zaxxer.hikari.HikariConfig">
                                        <Set name="driverClassName">org.postgresql.Driver</Set>
                                        <Set name="jdbcUrl">jdbc:postgresql://localhost:5432/myapp</Set>
                                        <Set name="username">appuser</Set>
                                        <Set name="password">apppass</Set>
                                        <Set name="minimumIdle">5</Set>
                                        <Set name="maximumPoolSize">50</Set>
                                    </New>
                                </Arg>
                            </New>
                        </Arg>
                    </New>

                    <!-- Datasource: TestDS -->
                    <New id="TestDS" class="org.eclipse.jetty.plus.jndi.Resource">
                        <Arg><Ref refid="wac"/></Arg>
                        <Arg>java:comp/env/TestDS</Arg>
                        <Arg>
                            <New class="com.zaxxer.hikari.HikariDataSource">
                                <Arg>
                                    <New class="com.zaxxer.hikari.HikariConfig">
                                        <Set name="driverClassName">com.mysql.cj.jdbc.Driver</Set>
                                        <Set name="jdbcUrl">jdbc:mysql://localhost:3306/test</Set>
                                    </New>
                                </Arg>
                            </New>
                        </Arg>
                    </New>

                </Configure>
                """,
                spec -> spec.path("jetty-env.xml")
            )
        );
    }
}