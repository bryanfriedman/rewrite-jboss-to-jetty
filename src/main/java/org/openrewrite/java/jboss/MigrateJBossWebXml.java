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
import org.openrewrite.*;
import org.openrewrite.internal.lang.Nullable;
import org.openrewrite.xml.XmlIsoVisitor;
import org.openrewrite.xml.XmlParser;
import org.openrewrite.xml.tree.Xml;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

@Value
@EqualsAndHashCode(callSuper = false)
public class MigrateJBossWebXml extends Recipe {
    @Override
    public String getDisplayName() {
        return "Migrate jboss-web.xml to jetty-web.xml";
    }

    @Override
    public String getDescription() {
        return "Convert JBoss deployment descriptors (jboss-web.xml) to Jetty deployment descriptors (jetty-web.xml).";
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new XmlIsoVisitor<ExecutionContext>() {
            @Override
            public Xml.Document visitDocument(Xml.Document document, ExecutionContext ctx) {
                Path sourcePath = document.getSourcePath();
                if (sourcePath != null && sourcePath.toString().endsWith("jboss-web.xml")) {
                    // Check if this is actually a jboss-web document
                    Xml.Tag root = document.getRoot();
                    if (root != null && "jboss-web".equals(root.getName())) {
                        // Build new Jetty XML configuration
                        String jettyXml = buildJettyXml(document);
                        
                        // Parse the new XML
                        XmlParser parser = XmlParser.builder().build();
                        List<Xml.Document> parsed = parser.parse(jettyXml)
                                .map(Xml.Document.class::cast)
                                .collect(Collectors.toList());
                        
                        if (parsed.isEmpty()) {
                            throw new IllegalStateException("Failed to parse generated Jetty XML");
                        }
                        
                        Xml.Document jettyDoc = parsed.get(0);
                        
                        // Keep the same path and copy all metadata
                        return jettyDoc
                                .withSourcePath(sourcePath)
                                .withCharset(document.getCharset())
                                .withFileAttributes(document.getFileAttributes())
                                .withPrefix(document.getPrefix())
                                .withMarkers(document.getMarkers())
                                .withId(document.getId());
                    }
                }
                return document;
            }
            
            private String buildJettyXml(Xml.Document jbossDoc) {
                StringBuilder jetty = new StringBuilder();
                jetty.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
                jetty.append("<!DOCTYPE Configure PUBLIC \"-//Jetty//Configure//EN\" ");
                jetty.append("\"https://jetty.org/configure_10_0.dtd\">\n");
                jetty.append("<Configure class=\"org.eclipse.jetty.webapp.WebAppContext\">\n");
                
                // Extract values from jboss-web.xml
                Xml.Tag root = jbossDoc.getRoot();
                if (root != null) {
                    root.getChildren().forEach(content -> {
                        if (content instanceof Xml.Tag) {
                            Xml.Tag tag = (Xml.Tag) content;
                            String tagName = tag.getName();
                            
                            switch (tagName) {
                                case "context-root":
                                    String contextPath = extractTextContent(tag);
                                    if (contextPath != null) {
                                        jetty.append("    <Set name=\"contextPath\">")
                                             .append(contextPath)
                                             .append("</Set>\n");
                                    }
                                    break;
                                    
                                case "security-domain":
                                    // Transform to Jetty security realm reference
                                    String domain = extractTextContent(tag);
                                    if (domain != null) {
                                        jetty.append("    <!-- Security domain: ")
                                             .append(domain)
                                             .append(" - needs manual configuration -->\n");
                                        jetty.append("    <!-- Configure security realm in jetty.xml or jetty-security.xml -->\n");
                                    }
                                    break;
                                    
                                case "max-active-sessions":
                                    String maxSessions = extractTextContent(tag);
                                    if (maxSessions != null) {
                                        jetty.append("    <Get name=\"sessionHandler\">\n");
                                        jetty.append("        <Set name=\"maxInactiveInterval\">")
                                             .append(maxSessions)
                                             .append("</Set>\n");
                                        jetty.append("    </Get>\n");
                                    }
                                    break;
                                    
                                case "resource-ref":
                                case "resource-env-ref":
                                    // Extract resource reference details
                                    transformResourceRef(tag, jetty);
                                    break;
                                    
                                case "ejb-ref":
                                    jetty.append("    <!-- EJB reference: ")
                                         .append(tag.getName())
                                         .append(" - EJBs not supported in Jetty -->\n");
                                    jetty.append("    <!-- Consider migrating to REST endpoints or servlets -->\n");
                                    break;
                            }
                        }
                    });
                }
                
                jetty.append("</Configure>");
                return jetty.toString();
            }
            
            private void transformResourceRef(Xml.Tag resourceRef, StringBuilder jetty) {
                String resRefName = null;
                String jndiName = null;
                
                for (Object content : resourceRef.getChildren()) {
                    if (content instanceof Xml.Tag) {
                        Xml.Tag child = (Xml.Tag) content;
                        if ("res-ref-name".equals(child.getName())) {
                            resRefName = extractTextContent(child);
                        } else if ("jndi-name".equals(child.getName())) {
                            jndiName = extractTextContent(child);
                        }
                    }
                }
                
                if (resRefName != null && jndiName != null) {
                    jetty.append("    <!-- Resource reference: ")
                         .append(resRefName)
                         .append(" -> ")
                         .append(jndiName)
                         .append(" -->\n");
                    jetty.append("    <!-- Configure in jetty-env.xml or jetty.xml with JNDI bindings -->\n");
                }
            }
            
            private String extractTextContent(Xml.Tag tag) {
                if (tag.getContent() != null) {
                    return tag.getContent().stream()
                            .filter(c -> c instanceof Xml.CharData)
                            .map(c -> ((Xml.CharData) c).getText())
                            .collect(Collectors.joining())
                            .trim();
                }
                return null;
            }
        };
    }
}