package modelo;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

public class Conexion {

    // ===== Datos de conexión a MySQL en la nube (Aiven) =====
    private static final String HOST = "mysql-993591d-inmobiliaria-ia.i.aivencloud.com";
    private static final String PUERTO = "11530";
    private static final String BD = "defaultdb";
    private static final String USUARIO = "avnadmin";
    private static final String PASSWORD = "AVNS_Li4mmIdk4Da0N_cA5_8";

    // Parámetros JDBC obligatorios para Aiven (conexión cifrada con SSL)
    private static final String PARAMETROS = "?sslMode=REQUIRED&useSSL=true&serverTimezone=UTC&allowPublicKeyRetrieval=true";

    // Evita repetir la creación de tablas en cada conexión
    private static boolean tablasListas = false;

    // Crea las tablas del sistema si todavía no existen (no borra ni modifica datos)
    private static void crearTablasSiNoExisten(Connection cn) throws SQLException {
        try (Statement st = cn.createStatement()) {
            st.executeUpdate("CREATE TABLE IF NOT EXISTS usuarios ("
                    + "id_usuario INT AUTO_INCREMENT PRIMARY KEY, "
                    + "dni VARCHAR(8) NOT NULL, "
                    + "nombres VARCHAR(100) NOT NULL, "
                    + "password VARCHAR(100) NOT NULL)");

            st.executeUpdate("CREATE TABLE IF NOT EXISTS inmuebles ("
                    + "id_inmueble INT AUTO_INCREMENT PRIMARY KEY, "
                    + "id_usuario INT NOT NULL, "
                    + "superficie INT NOT NULL, "
                    + "habitaciones INT NOT NULL, "
                    + "ubicacion VARCHAR(50) NOT NULL, "
                    + "anio_construccion INT NOT NULL, "
                    + "precio_estimado DECIMAL(10,2) NOT NULL, "
                    + "FOREIGN KEY (id_usuario) REFERENCES usuarios(id_usuario))");

            // Fotos de cada inmueble (se guardan en MySQL; se borran solas si se elimina el inmueble)
            st.executeUpdate("CREATE TABLE IF NOT EXISTS fotos ("
                    + "id_foto INT AUTO_INCREMENT PRIMARY KEY, "
                    + "id_inmueble INT NOT NULL, "
                    + "orden INT NOT NULL DEFAULT 0, "
                    + "tipo VARCHAR(30) NOT NULL, "
                    + "datos MEDIUMBLOB NOT NULL, "
                    + "FOREIGN KEY (id_inmueble) REFERENCES inmuebles(id_inmueble) ON DELETE CASCADE)");
        }
    }

    // Conexión a la base de datos MySQL de Aiven
    public static Connection conectar() {
        Connection cn = null;
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");

            // La URL se arma por partes para evitar que se recorte al copiarla
            String url = "jdbc:mysql://" + HOST + ":" + PUERTO + "/" + BD + PARAMETROS;

            cn = DriverManager.getConnection(url, USUARIO, PASSWORD);

            // La primera vez que se conecta, crea las tablas automáticamente
            if (!tablasListas) {
                crearTablasSiNoExisten(cn);
                tablasListas = true;
            }
        } catch (Exception e) {
            System.out.println("Error de conexión: " + e.getMessage());
        }
        return cn;
    }

    // Modelo Predictivo: ÁRBOL DE DECISIÓN (CART - Regresión)
    public static double predecirPrecio(int superficie, int habitaciones, String ubicacion, int anio) {
        double precioBase = 0.0;

        // NODO RAÍZ: Evaluación por Superficie (m²)
        if (superficie <= 125) {
            // RAMA IZQUIERDA (Inmuebles pequeños o medianos <= 125 m²)
            if (ubicacion.equalsIgnoreCase("Rural")) {
                // Nodo Hoja 1: Rural pequeño
                precioBase = 135000.0 + (superficie * 450.0) + (habitaciones * 5000.0);
            } else {
                // Nodo Suburbio / Centro <= 125 m² -> evalúa antigüedad
                if (anio <= 2008) {
                    // Nodo Hoja 2: Urbano clásico (ej. 100m2, 3hab, Centro, 2005 -> ~$250,000)
                    precioBase = 215000.0 + ((superficie - 80) * 1100.0) + (habitaciones * 4000.0);
                } else {
                    // Nodo Hoja 3: Urbano moderno
                    precioBase = 255000.0 + ((superficie - 80) * 1250.0) + (habitaciones * 5500.0);
                }
            }
        } else {
            // RAMA DERECHA (Inmuebles amplios > 125 m²)
            if (ubicacion.equalsIgnoreCase("Rural")) {
                // Nodo Hoja 4: Casa de campo amplia
                precioBase = 210000.0 + ((superficie - 125) * 850.0) + (habitaciones * 7000.0);
            } else {
                // Nodo Urbano amplio -> evalúa habitaciones y año
                if (habitaciones <= 4 && anio <= 2012) {
                    // Nodo Hoja 5: Residencial amplio estándar (ej. 150m2, 4hab, Suburbio, 2010 -> ~$400,000)
                    precioBase = 365000.0 + ((superficie - 130) * 1400.0) + (habitaciones * 1800.0);
                } else {
                    // Nodo Hoja 6: Residencial premium / moderno (ej. 180m2, 5hab, Suburbio, 2015 -> ~$500,000)
                    precioBase = 445000.0 + ((superficie - 150) * 1500.0) + (habitaciones * 2000.0);
                }
            }
        }

        // Ajuste fino si está en zona Centro (+5% por alta demanda comercial)
        if (ubicacion.equalsIgnoreCase("Centro")) {
            precioBase = precioBase * 1.05;
        }

        return Math.round(precioBase);
    }
}
