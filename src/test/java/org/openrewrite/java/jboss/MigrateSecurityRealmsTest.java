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
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.xml.Assertions.xml;
import static org.openrewrite.test.SourceSpecs.text;

class MigrateSecurityRealmsTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new MigrateSecurityRealms())
            .cycles(1)
            .expectedCyclesThatMakeChanges(1);
    }

    @Test
    void migrateDatabaseSecurityDomain() {
        rewriteRun(
            xml(
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <server xmlns="urn:jboss:domain:1.7">
                    <profile>
                        <subsystem xmlns="urn:jboss:domain:security:1.2">
                            <security-domains>
                                <security-domain name="myapp-security">
                                    <authentication>
                                        <login-module code="Database" flag="required">
                                            <module-option name="dsJndiName" value="java:jboss/datasources/MyAppDS"/>
                                            <module-option name="principalsQuery" value="SELECT password FROM users WHERE username = ?"/>
                                            <module-option name="rolesQuery" value="SELECT role, 'Roles' FROM user_roles WHERE username = ?"/>
                                        </login-module>
                                    </authentication>
                                </security-domain>
                            </security-domains>
                        </subsystem>
                    </profile>
                </server>
                """,
                sourceSpecs -> sourceSpecs.path("standalone.xml")
            ),
            xml(
                null,
                """
                <?xml version="1.0"?>
                <!DOCTYPE Configure PUBLIC "-//Jetty//Configure//EN" "http://www.eclipse.org/jetty/configure.dtd">
                
                <!-- Generated from JBoss security configuration -->
                <Configure id="Server" class="org.eclipse.jetty.server.Server">
                
                  <!-- Security Realm: myapp-security -->
                  <Call name="addBean">
                    <Arg>
                      <New class="org.eclipse.jetty.security.JDBCLoginService">
                        <Set name="name">myapp-security</Set>
                        <Set name="config">jdbc-realm.properties</Set>
                        <!-- Migration note: Configure datasource java:jboss/datasources/MyAppDS -->
                        <!-- Authentication query: SELECT password FROM users WHERE username = ? -->
                        <!-- Authorization query: SELECT role, 'Roles' FROM user_roles WHERE username = ? -->
                      </New>
                    </Arg>
                  </Call>
                
                </Configure>
                """,
                sourceSpecs -> sourceSpecs.path("jetty-security.xml")
            )
        );
    }

    @Test
    void migratePropertiesSecurityDomain() {
        rewriteRun(
            xml(
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <server xmlns="urn:jboss:domain:1.7">
                    <profile>
                        <subsystem xmlns="urn:jboss:domain:security:1.2">
                            <security-domains>
                                <security-domain name="other">
                                    <authentication>
                                        <login-module code="UsersRoles" flag="required">
                                            <module-option name="usersProperties" value="users.properties"/>
                                            <module-option name="rolesProperties" value="roles.properties"/>
                                        </login-module>
                                    </authentication>
                                </security-domain>
                            </security-domains>
                        </subsystem>
                    </profile>
                </server>
                """,
                sourceSpecs -> sourceSpecs.path("standalone.xml")
            ),
            xml(
                null,
                """
                <?xml version="1.0"?>
                <!DOCTYPE Configure PUBLIC "-//Jetty//Configure//EN" "http://www.eclipse.org/jetty/configure.dtd">
                
                <!-- Generated from JBoss security configuration -->
                <Configure id="Server" class="org.eclipse.jetty.server.Server">
                
                  <!-- Security Realm: other -->
                  <Call name="addBean">
                    <Arg>
                      <New class="org.eclipse.jetty.security.HashLoginService">
                        <Set name="name">other</Set>
                        <Set name="config">realm.properties</Set>
                      </New>
                    </Arg>
                  </Call>
                
                </Configure>
                """,
                sourceSpecs -> sourceSpecs.path("jetty-security.xml")
            ),
            //language=properties
            text(
                null,
                """
                # Jetty Security Realm Configuration
                # Generated from JBoss security configuration
                
                # Migration note: Copy users from users.properties
                # Format: username=password,role1,role2
                # Example:
                # admin=admin123,admin,user
                # user=user123,user""",
                sourceSpecs -> sourceSpecs.path("realm.properties")
            )
        );
    }

    @Test
    void migrateLdapSecurityRealm() {
        rewriteRun(
            xml(
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <server xmlns="urn:jboss:domain:1.7">
                    <management>
                        <security-realms>
                            <security-realm name="ldap-realm">
                                <authentication>
                                    <ldap url="ldap://localhost:389" base-dn="ou=users,dc=example,dc=com">
                                        <username-filter attribute="uid"/>
                                    </ldap>
                                </authentication>
                            </security-realm>
                        </security-realms>
                    </management>
                </server>
                """,
                sourceSpecs -> sourceSpecs.path("standalone.xml")
            ),
            xml(
                null,
                """
                <?xml version="1.0"?>
                <!DOCTYPE Configure PUBLIC "-//Jetty//Configure//EN" "http://www.eclipse.org/jetty/configure.dtd">
                
                <!-- Generated from JBoss security configuration -->
                <Configure id="Server" class="org.eclipse.jetty.server.Server">
                
                  <!-- Security Realm: ldap-realm -->
                  <Call name="addBean">
                    <Arg>
                      <New class="org.eclipse.jetty.jaas.JAASLoginService">
                        <Set name="name">ldap-realm</Set>
                        <Set name="loginModuleName">ldap-ldap-realm</Set>
                        <!-- Migration note: Configure LDAP connection -->
                        <!-- LDAP URL: ldap://localhost:389 -->
                        <!-- Base DN: ou=users,dc=example,dc=com -->
                        <!-- User attribute: uid -->
                      </New>
                    </Arg>
                  </Call>
                
                </Configure>
                """,
                sourceSpecs -> sourceSpecs.path("jetty-security.xml")
            )
        );
    }
}