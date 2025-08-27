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

import org.openrewrite.ExecutionContext;
import org.openrewrite.ScanningRecipe;
import org.openrewrite.SourceFile;
import org.openrewrite.Tree;
import org.openrewrite.TreeVisitor;
import org.openrewrite.xml.XmlIsoVisitor;
import org.openrewrite.marker.Markers;
import org.openrewrite.xml.XPathMatcher;
import org.openrewrite.xml.XmlParser;
import org.openrewrite.xml.tree.Xml;
import org.openrewrite.text.PlainText;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

public class MigrateSecurityRealms extends ScanningRecipe<MigrateSecurityRealms.SecurityRealmAccumulator> {

    @Override
    public String getDisplayName() {
        return "Migrate JBoss security realms to Jetty login services";
    }

    @Override
    public String getDescription() {
        return "Extracts security realm configurations from JBoss standalone.xml and generates Jetty security configuration files.";
    }

    public static class SecurityRealm {
        String name;
        String type; // ldap, database, properties, etc.
        String authenticationQuery;
        String authorizationQuery;
        String datasourceName;
        String baseDn;
        String userDn;
        String ldapUrl;
        String propertiesPath;
        String rolesPath;
    }

    public static class SecurityRealmAccumulator {
        List<SecurityRealm> realms = new ArrayList<>();
    }

    @Override
    public SecurityRealmAccumulator getInitialValue(ExecutionContext ctx) {
        return new SecurityRealmAccumulator();
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getScanner(SecurityRealmAccumulator acc) {
        return new XmlIsoVisitor<ExecutionContext>() {
            private final XPathMatcher securityRealmMatcher = new XPathMatcher("//security-realms/security-realm");
            private final XPathMatcher securityDomainMatcher = new XPathMatcher("//security-domains/security-domain");

            @Override
            public Xml.Document visitDocument(Xml.Document document, ExecutionContext ctx) {
                Path sourcePath = document.getSourcePath();
                if (sourcePath != null && sourcePath.toString().contains("standalone")) {
                    return super.visitDocument(document, ctx);
                }
                return document;
            }

            @Override
            public Xml.Tag visitTag(Xml.Tag tag, ExecutionContext ctx) {
                if (securityRealmMatcher.matches(getCursor())) {
                    SecurityRealm realm = extractSecurityRealm(tag);
                    if (realm != null) {
                        acc.realms.add(realm);
                    }
                } else if (securityDomainMatcher.matches(getCursor())) {
                    SecurityRealm domain = extractSecurityDomain(tag);
                    if (domain != null) {
                        acc.realms.add(domain);
                    }
                }
                return super.visitTag(tag, ctx);
            }

            private SecurityRealm extractSecurityRealm(Xml.Tag realmTag) {
                SecurityRealm realm = new SecurityRealm();
                for (Xml.Attribute attr : realmTag.getAttributes()) {
                    if ("name".equals(attr.getKeyAsString())) {
                        realm.name = attr.getValueAsString();
                        break;
                    }
                }
                if (realm.name == null) {
                    realm.name = "default";
                }

                realmTag.getChild("authentication").ifPresent(authTag -> {
                    authTag.getChildren().forEach(child -> {
                        if (child instanceof Xml.Tag) {
                            Xml.Tag authMethod = (Xml.Tag) child;
                            String methodName = authMethod.getName();
                            
                            if ("ldap".equals(methodName)) {
                                realm.type = "ldap";
                                for (Xml.Attribute attr : authMethod.getAttributes()) {
                                    switch (attr.getKeyAsString()) {
                                        case "url":
                                            realm.ldapUrl = attr.getValueAsString();
                                            break;
                                        case "base-dn":
                                            realm.baseDn = attr.getValueAsString();
                                            break;
                                    }
                                }
                                
                                authMethod.getChild("username-filter").ifPresent(filter -> {
                                    for (Xml.Attribute attr : filter.getAttributes()) {
                                        if ("attribute".equals(attr.getKeyAsString())) {
                                            realm.userDn = attr.getValueAsString();
                                            break;
                                        }
                                    }
                                    if (realm.userDn == null) {
                                        realm.userDn = "uid";
                                    }
                                });
                            } else if ("properties".equals(methodName)) {
                                realm.type = "properties";
                                for (Xml.Attribute attr : authMethod.getAttributes()) {
                                    if ("path".equals(attr.getKeyAsString())) {
                                        realm.propertiesPath = attr.getValueAsString();
                                        break;
                                    }
                                }
                            }
                        }
                    });
                });

                return realm;
            }

            private SecurityRealm extractSecurityDomain(Xml.Tag domainTag) {
                SecurityRealm domain = new SecurityRealm();
                for (Xml.Attribute attr : domainTag.getAttributes()) {
                    if ("name".equals(attr.getKeyAsString())) {
                        domain.name = attr.getValueAsString();
                        break;
                    }
                }
                if (domain.name == null) {
                    domain.name = "default";
                }

                domainTag.getChild("authentication").ifPresent(authTag -> {
                    for (Object content : authTag.getContent()) {
                        if (content instanceof Xml.Tag && "login-module".equals(((Xml.Tag) content).getName())) {
                            Xml.Tag loginModule = (Xml.Tag) content;
                        String code = "";
                        for (Xml.Attribute attr : loginModule.getAttributes()) {
                            if ("code".equals(attr.getKeyAsString())) {
                                code = attr.getValueAsString();
                                break;
                            }
                        }
                        
                        if (code.contains("Database")) {
                            domain.type = "database";
                            for (Object moduleContent : loginModule.getContent()) {
                                if (moduleContent instanceof Xml.Tag && "module-option".equals(((Xml.Tag) moduleContent).getName())) {
                                    Xml.Tag option = (Xml.Tag) moduleContent;
                                    String name = "";
                                    for (Xml.Attribute attr : option.getAttributes()) {
                                        if ("name".equals(attr.getKeyAsString())) {
                                            name = attr.getValueAsString();
                                            break;
                                        }
                                    }
                                    String value = "";
                                    for (Xml.Attribute valAttr : option.getAttributes()) {
                                        if ("value".equals(valAttr.getKeyAsString())) {
                                            value = valAttr.getValueAsString();
                                            break;
                                        }
                                    }
                                    
                                    switch (name) {
                                        case "dsJndiName":
                                            domain.datasourceName = value;
                                            break;
                                        case "principalsQuery":
                                            domain.authenticationQuery = value;
                                            break;
                                        case "rolesQuery":
                                            domain.authorizationQuery = value;
                                            break;
                                    }
                                }
                            }
                        } else if (code.contains("UsersRoles")) {
                            domain.type = "properties";
                            for (Object moduleContent : loginModule.getContent()) {
                                if (moduleContent instanceof Xml.Tag && "module-option".equals(((Xml.Tag) moduleContent).getName())) {
                                    Xml.Tag option = (Xml.Tag) moduleContent;
                                    String name = "";
                                    for (Xml.Attribute attr : option.getAttributes()) {
                                        if ("name".equals(attr.getKeyAsString())) {
                                            name = attr.getValueAsString();
                                            break;
                                        }
                                    }
                                    String value = "";
                                    for (Xml.Attribute valAttr : option.getAttributes()) {
                                        if ("value".equals(valAttr.getKeyAsString())) {
                                            value = valAttr.getValueAsString();
                                            break;
                                        }
                                    }
                                    
                                    if ("usersProperties".equals(name)) {
                                        domain.propertiesPath = value;
                                    } else if ("rolesProperties".equals(name)) {
                                        domain.rolesPath = value;
                                    }
                                }
                            }
                        }
                        }
                    }
                });

                return domain.type != null ? domain : null;
            }
            
            private String extractTextContent(Xml.Tag tag) {
                if (tag.getContent() != null) {
                    return tag.getContent().stream()
                            .filter(c -> c instanceof Xml.CharData)
                            .map(c -> ((Xml.CharData) c).getText())
                            .collect(Collectors.joining())
                            .trim();
                }
                return "";
            }
        };
    }

    @Override
    public Collection<? extends SourceFile> generate(SecurityRealmAccumulator acc, ExecutionContext ctx) {
        if (acc.realms.isEmpty()) {
            return Collections.emptyList();
        }

        List<SourceFile> generatedFiles = new ArrayList<>();
        
        // Generate realm.properties for property-based authentication
        String realmProperties = buildRealmProperties(acc.realms);
        if (!realmProperties.isEmpty()) {
            generatedFiles.add(createPlainTextFile("realm.properties", realmProperties));
        }
        
        // Generate jetty-security.xml for all security configurations
        String securityXml = buildJettySecurityXml(acc.realms);
        XmlParser parser = XmlParser.builder().build();
        List<Xml.Document> parsed = parser.parse(securityXml)
                .map(Xml.Document.class::cast)
                .collect(Collectors.toList());
        
        if (!parsed.isEmpty()) {
            Xml.Document securityDoc = parsed.get(0);
            Path securityPath = Paths.get("jetty-security.xml");
            generatedFiles.add(
                securityDoc
                    .withSourcePath(securityPath)
                    .withId(Tree.randomId())
            );
        }

        return generatedFiles;
    }

    private SourceFile createPlainTextFile(String filename, String content) {
        return PlainText.builder()
                .id(Tree.randomId())
                .sourcePath(Paths.get(filename))
                .text(content)
                .build();
    }

    private String buildRealmProperties(List<SecurityRealm> realms) {
        StringBuilder properties = new StringBuilder();
        properties.append("# Jetty Security Realm Configuration\n");
        properties.append("# Generated from JBoss security configuration\n\n");
        
        boolean hasPropertyRealm = false;
        for (SecurityRealm realm : realms) {
            if ("properties".equals(realm.type)) {
                hasPropertyRealm = true;
                properties.append("# Migration note: Copy users from ").append(realm.propertiesPath != null ? realm.propertiesPath : "users.properties").append("\n");
                properties.append("# Format: username=password,role1,role2\n");
                properties.append("# Example:\n");
                properties.append("# admin=admin123,admin,user\n");
                properties.append("# user=user123,user\n\n");
            }
        }
        
        return hasPropertyRealm ? properties.toString() : "";
    }

    private String buildJettySecurityXml(List<SecurityRealm> realms) {
        StringBuilder xml = new StringBuilder();
        xml.append("<?xml version=\"1.0\"?>\n");
        xml.append("<!DOCTYPE Configure PUBLIC \"-//Jetty//Configure//EN\" \"http://www.eclipse.org/jetty/configure.dtd\">\n\n");
        xml.append("<!-- Generated from JBoss security configuration -->\n");
        xml.append("<Configure id=\"Server\" class=\"org.eclipse.jetty.server.Server\">\n\n");

        for (SecurityRealm realm : realms) {
            xml.append("  <!-- Security Realm: ").append(realm.name).append(" -->\n");
            
            if ("database".equals(realm.type)) {
                xml.append("  <Call name=\"addBean\">\n");
                xml.append("    <Arg>\n");
                xml.append("      <New class=\"org.eclipse.jetty.security.JDBCLoginService\">\n");
                xml.append("        <Set name=\"name\">").append(realm.name).append("</Set>\n");
                xml.append("        <Set name=\"config\">jdbc-realm.properties</Set>\n");
                xml.append("        <!-- Migration note: Configure datasource ").append(realm.datasourceName != null ? realm.datasourceName : "").append(" -->\n");
                xml.append("        <!-- Authentication query: ").append(realm.authenticationQuery != null ? realm.authenticationQuery : "").append(" -->\n");
                xml.append("        <!-- Authorization query: ").append(realm.authorizationQuery != null ? realm.authorizationQuery : "").append(" -->\n");
                xml.append("      </New>\n");
                xml.append("    </Arg>\n");
                xml.append("  </Call>\n\n");
            } else if ("ldap".equals(realm.type)) {
                xml.append("  <Call name=\"addBean\">\n");
                xml.append("    <Arg>\n");
                xml.append("      <New class=\"org.eclipse.jetty.jaas.JAASLoginService\">\n");
                xml.append("        <Set name=\"name\">").append(realm.name).append("</Set>\n");
                xml.append("        <Set name=\"loginModuleName\">ldap-").append(realm.name).append("</Set>\n");
                xml.append("        <!-- Migration note: Configure LDAP connection -->\n");
                xml.append("        <!-- LDAP URL: ").append(realm.ldapUrl).append(" -->\n");
                xml.append("        <!-- Base DN: ").append(realm.baseDn).append(" -->\n");
                xml.append("        <!-- User attribute: ").append(realm.userDn).append(" -->\n");
                xml.append("      </New>\n");
                xml.append("    </Arg>\n");
                xml.append("  </Call>\n\n");
            } else if ("properties".equals(realm.type)) {
                xml.append("  <Call name=\"addBean\">\n");
                xml.append("    <Arg>\n");
                xml.append("      <New class=\"org.eclipse.jetty.security.HashLoginService\">\n");
                xml.append("        <Set name=\"name\">").append(realm.name).append("</Set>\n");
                xml.append("        <Set name=\"config\">realm.properties</Set>\n");
                xml.append("      </New>\n");
                xml.append("    </Arg>\n");
                xml.append("  </Call>\n\n");
            }
        }

        xml.append("</Configure>\n");
        return xml.toString();
    }
}