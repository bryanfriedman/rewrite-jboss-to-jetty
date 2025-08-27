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

class MigrateJNDIResourcesTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new MigrateJNDIResources())
            .parser(JavaParser.fromJavaVersion());
    }

    @Test
    @DocumentExample
    void migrateJBossJNDILookup() {
        rewriteRun(
            //language=java
            java(
                """
                import javax.naming.Context;
                import javax.naming.InitialContext;
                import javax.sql.DataSource;
                
                public class DatabaseService {
                    private DataSource dataSource;
                
                    public void init() throws Exception {
                        Context ctx = new InitialContext();
                        dataSource = (DataSource) ctx.lookup("java:jboss/datasources/MyDS");
                    }
                }
                """,
                """
                import javax.naming.Context;
                import javax.naming.InitialContext;
                import javax.sql.DataSource;
                
                public class DatabaseService {
                    private DataSource dataSource;
                    
                    public void init() throws Exception {
                        Context ctx = new InitialContext();
                        dataSource = (DataSource) ctx.lookup("java:comp/env/datasources/MyDS");
                    }
                }
                """
            )
        );
    }

    @Test
    void migrateJavaSlashJNDI() {
        rewriteRun(
            //language=java
            java(
                """
                import javax.naming.InitialContext;
                
                public class ServiceLocator {
                    public Object lookup(String name) throws Exception {
                        return new InitialContext().lookup("java:/comp/env/" + name);
                    }
                    
                    public Object getDataSource() throws Exception {
                        return new InitialContext().lookup("java:/MyDataSource");
                    }
                }
                """,
                """
                import javax.naming.InitialContext;
                
                public class ServiceLocator {
                    public Object lookup(String name) throws Exception {
                        return new InitialContext().lookup("java:/comp/env/" + name);
                    }
                    
                    public Object getDataSource() throws Exception {
                        return new InitialContext().lookup("java:comp/env/MyDataSource");
                    }
                }
                """
            )
        );
    }
}