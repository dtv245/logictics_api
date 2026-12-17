# Tech stack theo POM

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Tech stack theo POM |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Implemented] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

Java 21; Spring Boot parent 4.1.1 (khác 4.1.0 trong mô tả đầu vào). `pom.xml :: java.version / parent.version`.

| Dependency | Version khai báo | Bằng chứng |
|---|---|---|
| org.apache.pdfbox:pdfbox | 3.0.8 | `pom.xml :: pdfbox` |
| org.springframework.boot:spring-boot-starter-webmvc | Boot BOM | `pom.xml :: spring-boot-starter-webmvc` |
| org.springframework.boot:spring-boot-starter-validation | Boot BOM | `pom.xml :: spring-boot-starter-validation` |
| org.springdoc:springdoc-openapi-starter-webmvc-ui | ${springdoc.version} | `pom.xml :: springdoc-openapi-starter-webmvc-ui` |
| org.springframework.boot:spring-boot-starter-data-jpa | Boot BOM | `pom.xml :: spring-boot-starter-data-jpa` |
| org.springframework.boot:spring-boot-starter-flyway | Boot BOM | `pom.xml :: spring-boot-starter-flyway` |
| org.flywaydb:flyway-database-postgresql | Boot BOM | `pom.xml :: flyway-database-postgresql` |
| org.postgresql:postgresql | Boot BOM | `pom.xml :: postgresql` |
| org.springframework.boot:spring-boot-starter-security-oauth2-resource-server | Boot BOM | `pom.xml :: spring-boot-starter-security-oauth2-resource-server` |
| io.jsonwebtoken:jjwt-api | ${jjwt.version} | `pom.xml :: jjwt-api` |
| io.jsonwebtoken:jjwt-impl | ${jjwt.version} | `pom.xml :: jjwt-impl` |
| io.jsonwebtoken:jjwt-jackson | ${jjwt.version} | `pom.xml :: jjwt-jackson` |
| org.projectlombok:lombok | Boot BOM | `pom.xml :: lombok` |
| org.mapstruct:mapstruct | ${mapstruct.version} | `pom.xml :: mapstruct` |
| org.testcontainers:testcontainers-postgresql | Boot BOM | `pom.xml :: testcontainers-postgresql` |
| org.springframework.security:spring-security-test | Boot BOM | `pom.xml :: spring-security-test` |
| org.springframework.boot:spring-boot-starter-test | Boot BOM | `pom.xml :: spring-boot-starter-test` |
| org.springframework.boot:spring-boot-starter-webmvc-test | Boot BOM | `pom.xml :: spring-boot-starter-webmvc-test` |
| org.springframework.boot:spring-boot-starter-data-jpa-test | Boot BOM | `pom.xml :: spring-boot-starter-data-jpa-test` |
| com.h2database:h2 | Boot BOM | `pom.xml :: h2` |
| io.rest-assured:rest-assured | ${rest-assured.version} | `pom.xml :: rest-assured` |
| io.rest-assured:json-schema-validator | ${rest-assured.version} | `pom.xml :: json-schema-validator` |

[Unverified] Không suy ra version transitive/CVE từ POM; cần SBOM và scan.
