FROM eclipse-temurin:17-jdk AS build
WORKDIR /build
COPY MANIFEST.MF MANIFEST.MF
COPY src src
RUN javac -d out src/com/adagg/CampaignAggregator.java \
    && jar cfm aggregator.jar MANIFEST.MF -C out .

FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /build/aggregator.jar aggregator.jar

ENTRYPOINT ["java", "-jar", "aggregator.jar"]
CMD ["--input", "/data/ad_data.csv", "--output", "/data/results"]
