FROM eclipse-temurin:17-jdk-jammy

WORKDIR /app
COPY . /app

RUN mkdir -p out && javac -cp ".:lib/*:*" -d out $(find . -name "*.java")

CMD ["java", "-cp", "out:lib/*:*", "WebPortalServer"]