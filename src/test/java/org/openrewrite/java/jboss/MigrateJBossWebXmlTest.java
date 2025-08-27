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

class MigrateJBossWebXmlTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new MigrateJBossWebXml());
    }

    @Test
    @DocumentExample
    void transformJBossWebXmlToJettyWebXml() {
        rewriteRun(
            //language=xml
            xml(
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <!DOCTYPE jboss-web PUBLIC
                    "-//JBoss//DTD Web Application 5.0//EN"
                    "http://www.jboss.org/j2ee/dtd/jboss-web_5_0.dtd">
                <jboss-web>
                    <context-root>/myapp</context-root>
                    <resource-ref>
                        <res-ref-name>jdbc/MyDataSource</res-ref-name>
                        <jndi-name>java:/MyDS</jndi-name>
                    </resource-ref>
                </jboss-web>
                """,
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <!DOCTYPE Configure PUBLIC "-//Jetty//Configure//EN" "https://jetty.org/configure_10_0.dtd">
                <Configure class="org.eclipse.jetty.webapp.WebAppContext">
                    <Set name="contextPath">/myapp</Set>
                    <!-- Resource reference: jdbc/MyDataSource -> java:/MyDS -->
                    <!-- Configure in jetty-env.xml or jetty.xml with JNDI bindings -->
                </Configure>
                """,
                spec -> spec.path("WEB-INF/jboss-web.xml")
            )
        );
    }
    
    @Test
    void transformSecurityDomain() {
        rewriteRun(
            //language=xml
            xml(
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <jboss-web>
                    <context-root>/secure-app</context-root>
                    <security-domain>java:/jaas/mySecurityDomain</security-domain>
                </jboss-web>
                """,
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <!DOCTYPE Configure PUBLIC "-//Jetty//Configure//EN" "https://jetty.org/configure_10_0.dtd">
                <Configure class="org.eclipse.jetty.webapp.WebAppContext">
                    <Set name="contextPath">/secure-app</Set>
                    <!-- Security domain: java:/jaas/mySecurityDomain - needs manual configuration -->
                    <!-- Configure security realm in jetty.xml or jetty-security.xml -->
                </Configure>
                """,
                spec -> spec.path("WEB-INF/jboss-web.xml")
            )
        );
    }
    
    @Test 
    void transformSessionConfiguration() {
        rewriteRun(
            //language=xml
            xml(
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <jboss-web>
                    <context-root>/webapp</context-root>
                    <max-active-sessions>100</max-active-sessions>
                </jboss-web>
                """,
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <!DOCTYPE Configure PUBLIC "-//Jetty//Configure//EN" "https://jetty.org/configure_10_0.dtd">
                <Configure class="org.eclipse.jetty.webapp.WebAppContext">
                    <Set name="contextPath">/webapp</Set>
                    <Get name="sessionHandler">
                        <Set name="maxInactiveInterval">100</Set>
                    </Get>
                </Configure>
                """,
                spec -> spec.path("WEB-INF/jboss-web.xml")
            )
        );
    }
    
    @Test
    void handleEjbReferences() {
        rewriteRun(
            //language=xml
            xml(
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <jboss-web>
                    <ejb-ref>
                        <ejb-ref-name>ejb/MyBean</ejb-ref-name>
                        <jndi-name>java:app/myejb/MyBean</jndi-name>
                    </ejb-ref>
                </jboss-web>
                """,
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <!DOCTYPE Configure PUBLIC "-//Jetty//Configure//EN" "https://jetty.org/configure_10_0.dtd">
                <Configure class="org.eclipse.jetty.webapp.WebAppContext">
                    <!-- EJB reference: ejb-ref - EJBs not supported in Jetty -->
                    <!-- Consider migrating to REST endpoints or servlets -->
                </Configure>
                """,
                spec -> spec.path("WEB-INF/jboss-web.xml")
            )
        );
    }
}