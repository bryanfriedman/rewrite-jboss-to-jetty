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
import org.openrewrite.marker.Markers;
import org.openrewrite.xml.XmlIsoVisitor;
import org.openrewrite.xml.XmlParser;
import org.openrewrite.xml.tree.Xml;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.stream.Collectors;

@Value
@EqualsAndHashCode(callSuper = false)
public class MigrateStandaloneDatasources extends ScanningRecipe<MigrateStandaloneDatasources.DatasourceAccumulator> {
    
    @Override
    public String getDisplayName() {
        return "Migrate JBoss datasources to Jetty format";
    }

    @Override
    public String getDescription() {
        return "Extracts datasource configurations from JBoss standalone.xml and creates appropriate Jetty configuration files.";
    }

    @Override
    public DatasourceAccumulator getInitialValue(ExecutionContext ctx) {
        return new DatasourceAccumulator();
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getScanner(DatasourceAccumulator acc) {
        return new XmlIsoVisitor<ExecutionContext>() {
            @Override
            public Xml.Document visitDocument(Xml.Document document, ExecutionContext ctx) {
                Path sourcePath = document.getSourcePath();
                if (sourcePath != null && sourcePath.toString().endsWith("standalone.xml")) {
                    // Extract datasources from the document
                    extractDatasources(document, acc, ctx);
                }
                return document;
            }
            
            private void extractDatasources(Xml.Document doc, DatasourceAccumulator acc, ExecutionContext ctx) {
                new XmlIsoVisitor<ExecutionContext>() {
                    @Override
                    public Xml.Tag visitTag(Xml.Tag tag, ExecutionContext ctx) {
                        if ("datasource".equals(tag.getName())) {
                            DatasourceInfo ds = new DatasourceInfo();
                            
                            // Extract datasource attributes
                            for (Xml.Attribute attr : tag.getAttributes()) {
                                switch (attr.getKeyAsString()) {
                                    case "jndi-name":
                                        ds.jndiName = attr.getValueAsString();
                                        break;
                                    case "pool-name":
                                        ds.poolName = attr.getValueAsString();
                                        break;
                                    case "enabled":
                                        ds.enabled = Boolean.parseBoolean(attr.getValueAsString());
                                        break;
                                }
                            }
                            
                            // Extract nested elements
                            for (Object content : tag.getContent()) {
                                if (content instanceof Xml.Tag) {
                                    Xml.Tag child = (Xml.Tag) content;
                                    String childName = child.getName();
                                    String childValue = extractTextContent(child);
                                    
                                    switch (childName) {
                                        case "connection-url":
                                            ds.connectionUrl = childValue;
                                            break;
                                        case "driver":
                                            ds.driver = childValue;
                                            break;
                                        case "driver-class":
                                            ds.driverClass = childValue;
                                            break;
                                        case "security":
                                            extractSecurityInfo(child, ds);
                                            break;
                                        case "pool":
                                            extractPoolInfo(child, ds);
                                            break;
                                    }
                                }
                            }
                            
                            if (ds.enabled && ds.jndiName != null) {
                                acc.datasources.add(ds);
                            }
                        }
                        return super.visitTag(tag, ctx);
                    }
                    
                    private void extractSecurityInfo(Xml.Tag securityTag, DatasourceInfo ds) {
                        for (Object content : securityTag.getContent()) {
                            if (content instanceof Xml.Tag) {
                                Xml.Tag child = (Xml.Tag) content;
                                String value = extractTextContent(child);
                                if ("user-name".equals(child.getName())) {
                                    ds.username = value;
                                } else if ("password".equals(child.getName())) {
                                    ds.password = value;
                                }
                            }
                        }
                    }
                    
                    private void extractPoolInfo(Xml.Tag poolTag, DatasourceInfo ds) {
                        for (Object content : poolTag.getContent()) {
                            if (content instanceof Xml.Tag) {
                                Xml.Tag child = (Xml.Tag) content;
                                String value = extractTextContent(child);
                                if ("min-pool-size".equals(child.getName())) {
                                    ds.minPoolSize = value;
                                } else if ("max-pool-size".equals(child.getName())) {
                                    ds.maxPoolSize = value;
                                }
                            }
                        }
                    }
                }.visitNonNull(doc, ctx);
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

    @Override
    public Collection<? extends SourceFile> generate(DatasourceAccumulator acc, ExecutionContext ctx) {
        if (acc.datasources.isEmpty()) {
            return Collections.emptyList();
        }
        
        // Build Jetty datasource configuration
        String jettyEnvXml = buildJettyEnvXml(acc.datasources);
        
        // Parse the new XML
        XmlParser parser = XmlParser.builder().build();
        List<Xml.Document> parsed = parser.parse(jettyEnvXml)
                .map(Xml.Document.class::cast)
                .collect(Collectors.toList());
        
        if (!parsed.isEmpty()) {
            Xml.Document jettyDoc = parsed.get(0);
            
            // Create path for jetty-env.xml
            Path jettyEnvPath = Paths.get("jetty-env.xml");
            
            // Set the new path and return
            return Collections.singletonList(
                jettyDoc
                    .withSourcePath(jettyEnvPath)
                    .withId(Tree.randomId())
            );
        }
        
        return Collections.emptyList();
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor(DatasourceAccumulator acc) {
        // No changes needed in the visitor phase
        return TreeVisitor.noop();
    }
    
    private String buildJettyEnvXml(List<DatasourceInfo> datasources) {
        StringBuilder xml = new StringBuilder();
        xml.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        xml.append("<!DOCTYPE Configure PUBLIC \"-//Jetty//Configure//EN\" ");
        xml.append("\"https://jetty.org/configure_10_0.dtd\">\n");
        xml.append("<Configure id=\"wac\" class=\"org.eclipse.jetty.webapp.WebAppContext\">\n");
        xml.append("\n");
        xml.append("    <!-- Datasource configurations migrated from JBoss standalone.xml -->\n");
        
        for (DatasourceInfo ds : datasources) {
            // Convert JNDI name from JBoss format to standard format
            String jettyJndiName = ds.jndiName;
            if (jettyJndiName.startsWith("java:jboss/")) {
                jettyJndiName = jettyJndiName.replace("java:jboss/", "java:comp/env/");
            } else if (jettyJndiName.startsWith("java:/") && !jettyJndiName.startsWith("java:/comp/env/")) {
                jettyJndiName = jettyJndiName.replace("java:/", "java:comp/env/");
            }
            
            xml.append("\n");
            xml.append("    <!-- Datasource: ").append(ds.poolName).append(" -->\n");
            xml.append("    <New id=\"").append(ds.poolName).append("\" class=\"org.eclipse.jetty.plus.jndi.Resource\">\n");
            xml.append("        <Arg><Ref refid=\"wac\"/></Arg>\n");
            xml.append("        <Arg>").append(jettyJndiName).append("</Arg>\n");
            xml.append("        <Arg>\n");
            xml.append("            <New class=\"com.zaxxer.hikari.HikariDataSource\">\n");
            xml.append("                <Arg>\n");
            xml.append("                    <New class=\"com.zaxxer.hikari.HikariConfig\">\n");
            
            if (ds.driverClass != null) {
                xml.append("                        <Set name=\"driverClassName\">").append(ds.driverClass).append("</Set>\n");
            }
            xml.append("                        <Set name=\"jdbcUrl\">").append(ds.connectionUrl).append("</Set>\n");
            if (ds.username != null) {
                xml.append("                        <Set name=\"username\">").append(ds.username).append("</Set>\n");
            }
            if (ds.password != null) {
                xml.append("                        <Set name=\"password\">").append(ds.password).append("</Set>\n");
            }
            if (ds.minPoolSize != null) {
                xml.append("                        <Set name=\"minimumIdle\">").append(ds.minPoolSize).append("</Set>\n");
            }
            if (ds.maxPoolSize != null) {
                xml.append("                        <Set name=\"maximumPoolSize\">").append(ds.maxPoolSize).append("</Set>\n");
            }
            
            xml.append("                    </New>\n");
            xml.append("                </Arg>\n");
            xml.append("            </New>\n");
            xml.append("        </Arg>\n");
            xml.append("    </New>\n");
        }
        
        xml.append("\n");
        xml.append("</Configure>");
        
        return xml.toString();
    }
    
    static class DatasourceAccumulator {
        List<DatasourceInfo> datasources = new ArrayList<>();
    }
    
    static class DatasourceInfo {
        String jndiName;
        String poolName;
        boolean enabled = true;
        String connectionUrl;
        String driver;
        String driverClass;
        String username;
        String password;
        String minPoolSize;
        String maxPoolSize;
    }
}