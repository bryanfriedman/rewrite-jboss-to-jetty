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

import lombok.EqualsAndHashCode;
import lombok.Value;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;

@Value
@EqualsAndHashCode(callSuper = false)
public class MigrateJNDIResources extends Recipe {
    @Override
    public String getDisplayName() {
        return "Migrate JNDI resource configurations";
    }

    @Override
    public String getDescription() {
        return "Convert JBoss JNDI resource references to Jetty format. " +
               "This includes updating datasource references, EJB lookups, and other JNDI resources.";
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaIsoVisitor<ExecutionContext>() {
            @Override
            public J.Literal visitLiteral(J.Literal literal, ExecutionContext ctx) {
                J.Literal l = super.visitLiteral(literal, ctx);
                
                // Check if this is a JNDI string literal
                if (l.getType() == JavaType.Primitive.String && l.getValue() instanceof String) {
                    String value = (String) l.getValue();
                    
                    // Transform JBoss JNDI names to Jetty format
                    if (value.startsWith("java:jboss/")) {
                        String newValue = value.replace("java:jboss/", "java:comp/env/");
                        return l.withValue(newValue).withValueSource("\"" + newValue + "\"");
                    } else if (value.startsWith("java:/") && !value.startsWith("java:/comp/env/")) {
                        // Transform java:/ to java:comp/env/ (but not if it already has comp/env)
                        String newValue = value.replace("java:/", "java:comp/env/");
                        return l.withValue(newValue).withValueSource("\"" + newValue + "\"");
                    }
                }
                
                return l;
            }
        };
    }
}