FROM tomcat:9.0-jdk17
COPY InmobiliariaIA.war /tmp/app.zip
COPY Conexion.java ControladorServlet.java /tmp/
RUN apt-get update && apt-get install -y unzip && unzip -o /tmp/app.zip -d /usr/local/tomcat/webapps/ROOT && mkdir -p /usr/local/tomcat/webapps/ROOT/WEB-INF/classes && (javac -encoding UTF-8 -cp "/usr/local/tomcat/lib/servlet-api.jar:/usr/local/tomcat/webapps/ROOT/WEB-INF/lib/*" -d /usr/local/tomcat/webapps/ROOT/WEB-INF/classes /tmp/Conexion.java /tmp/ControladorServlet.java || javac -encoding UTF-8 -d /usr/local/tomcat/webapps/ROOT/WEB-INF/classes /tmp/Conexion.java) && rm -rf /tmp/*
