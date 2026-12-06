# ---- Etape 1 : compilation avec Maven ----
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app
COPY pom.xml .
COPY src ./src
# compile + copie les dependances (ActiveMQ...) dans /app/lib
RUN mvn -q -B -DskipTests compile dependency:copy-dependencies -DoutputDirectory=/app/lib -DexcludeGroupIds=org.openjfx

# ---- Etape 2 : image d'execution (JRE seulement, plus legere) ----
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /app/target/classes ./classes
COPY --from=build /app/lib ./lib

# 9876/udp : sondes | 1050 : CORBA/IIOP | 1099 : RMI | 61616 : broker JMS | 9090 : passerelle TCP
EXPOSE 9876/udp 1050 1099 61616 9090

ENTRYPOINT ["java", \
    "-Djava.rmi.server.hostname=localhost", \
    "-Ddrina.broker.bind=0.0.0.0", \
    "-cp", "classes:lib/*", \
    "com.drina.server.ServerMain"]
