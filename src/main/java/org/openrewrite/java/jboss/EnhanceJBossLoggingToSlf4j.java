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

import org.openrewrite.*;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.TypeUtils;

import java.util.List;
import java.util.stream.Collectors;

public class EnhanceJBossLoggingToSlf4j extends Recipe {

    @Override
    public String getDisplayName() {
        return "Enhance JBoss logging to SLF4J migration";
    }

    @Override
    public String getDescription() {
        return "Converts printf-style format strings (%s, %d, etc.) to SLF4J placeholders ({}) in logging statements. " +
               "This recipe complements the official JBossLoggingToSlf4j recipe. " +
               "Note: Logger.getLogger() calls need to be manually changed to LoggerFactory.getLogger().";
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaIsoVisitor<ExecutionContext>() {
            private final MethodMatcher loggingMethods = new MethodMatcher("org.slf4j.Logger *(java.lang.String, ..)");

            @Override
            public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                J.MethodInvocation mi = super.visitMethodInvocation(method, ctx);
                
                // Handle format string conversion in logging methods
                if (loggingMethods.matches(mi) && isSlf4jLoggerMethod(mi)) {
                    List<Expression> args = mi.getArguments();
                    if (!args.isEmpty() && args.get(0) instanceof J.Literal) {
                        J.Literal formatLiteral = (J.Literal) args.get(0);
                        if (formatLiteral.getValue() instanceof String) {
                            String format = (String) formatLiteral.getValue();
                            
                            // Convert %s, %d, %f etc. to {} for SLF4J
                            String newFormat = convertPrintfToSlf4j(format);
                            
                            if (!format.equals(newFormat)) {
                                // Create new literal with converted format
                                J.Literal newFormatLiteral = formatLiteral
                                        .withValue(newFormat)
                                        .withValueSource("\"" + newFormat + "\"");
                                
                                // Update arguments list
                                List<Expression> newArgs = args.stream()
                                        .map(arg -> arg == formatLiteral ? newFormatLiteral : arg)
                                        .collect(Collectors.toList());
                                
                                return mi.withArguments(newArgs);
                            }
                        }
                    }
                }
                
                return mi;
            }

            private boolean isSlf4jLoggerMethod(J.MethodInvocation mi) {
                String methodName = mi.getSimpleName();
                if (mi.getSelect() != null && 
                    (methodName.equals("trace") || methodName.equals("debug") || 
                     methodName.equals("info") || methodName.equals("warn") || 
                     methodName.equals("error"))) {
                    JavaType selectType = mi.getSelect().getType();
                    return TypeUtils.isOfClassType(selectType, "org.slf4j.Logger");
                }
                return false;
            }

            private String convertPrintfToSlf4j(String format) {
                // Replace printf-style format specifiers with SLF4J placeholders
                // This is a simplified version - a production version would need more sophisticated parsing
                return format
                        .replaceAll("%s", "{}")
                        .replaceAll("%d", "{}")
                        .replaceAll("%[0-9]*d", "{}")  // Handle width specifiers like %10d
                        .replaceAll("%f", "{}")
                        .replaceAll("%\\.[0-9]+f", "{}")  // Handle precision like %.2f
                        .replaceAll("%[0-9]*\\.[0-9]+f", "{}")  // Handle width and precision
                        .replaceAll("%x", "{}")
                        .replaceAll("%X", "{}")
                        .replaceAll("%o", "{}")
                        .replaceAll("%e", "{}")
                        .replaceAll("%g", "{}")
                        .replaceAll("%%", "%");  // Handle escaped percent signs
            }
        };
    }
}