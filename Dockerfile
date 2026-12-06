FROM tomcat:9.0-jdk17
COPY InmobiliariaIA.war /tmp/app.zip
RUN apt-get update && apt-get install -y unzip && (unzip -o /tmp/app.zip -d /usr/local/tomcat/webapps/ROOT || true) && rm /tmp/app.zip
