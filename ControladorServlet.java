package controlador;

import java.io.IOException;
import java.io.OutputStream;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Base64;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import modelo.Conexion;

@WebServlet(name = "ControladorServlet", urlPatterns = {"/ControladorServlet"})
public class ControladorServlet extends HttpServlet {

    private static final int MAX_FOTOS = 4;
    private static final int MAX_BYTES_FOTO = 2 * 1024 * 1024;   // 2 MB por foto

    // ===================== GET: salir, eliminar, foto =====================
    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        request.setCharacterEncoding("UTF-8");
        String accion = request.getParameter("accion");
        if (accion == null) accion = "";

        switch (accion) {
            case "salir":
                salir(request, response);
                break;
            case "eliminar":
                eliminar(request, response);
                break;
            case "foto":
                mostrarFoto(request, response);
                break;
            default:
                response.sendRedirect("index.jsp");
        }
    }

    // ===================== POST: login, registrar, predecir, publicar =====================
    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        request.setCharacterEncoding("UTF-8");
        String accion = request.getParameter("accion");
        if (accion == null) accion = "";

        switch (accion) {
            case "login":
                login(request, response);
                break;
            case "registrar":
                registrar(request, response);
                break;
            case "predecir":
                predecir(request, response);
                break;
            case "publicar":
                publicar(request, response);
                break;
            default:
                response.sendRedirect("index.jsp");
        }
    }

    // ===================== Utilidades =====================
    private int usuarioLogueado(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null) return -1;
        Object o = session.getAttribute("id_usuario");
        return (o instanceof Integer) ? (Integer) o : -1;
    }

    private String ubicacionValida(String u) {
        if ("Centro".equalsIgnoreCase(u)) return "Centro";
        if ("Suburbio".equalsIgnoreCase(u)) return "Suburbio";
        if ("Rural".equalsIgnoreCase(u)) return "Rural";
        return null;
    }

    // ===================== login =====================
    private void login(HttpServletRequest request, HttpServletResponse response) throws IOException {
        String dni = request.getParameter("dni");
        String password = request.getParameter("password");

        if (dni == null || password == null) {
            response.sendRedirect("index.jsp?error=1");
            return;
        }

        String sql = "SELECT id_usuario, nombres FROM usuarios WHERE dni = ? AND password = ?";
        try (Connection cn = Conexion.conectar()) {
            if (cn == null) {
                response.sendRedirect("index.jsp?error=1");
                return;
            }
            try (PreparedStatement ps = cn.prepareStatement(sql)) {
                ps.setString(1, dni.trim());
                ps.setString(2, password);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        HttpSession session = request.getSession(true);
                        session.setAttribute("id_usuario", rs.getInt("id_usuario"));
                        session.setAttribute("nombres", rs.getString("nombres"));
                        response.sendRedirect("panel.jsp");
                        return;
                    }
                }
            }
        } catch (SQLException e) {
            System.out.println("Error en login: " + e.getMessage());
        }
        response.sendRedirect("index.jsp?error=1");
    }

    // ===================== registrar =====================
    private void registrar(HttpServletRequest request, HttpServletResponse response) throws IOException {
        String dni = request.getParameter("dni");
        String nombres = request.getParameter("nombres");
        String password = request.getParameter("password");

        if (dni == null || nombres == null || password == null
                || !dni.trim().matches("\\d{8}") || nombres.trim().isEmpty() || password.isEmpty()) {
            response.sendRedirect("index.jsp?error=1");
            return;
        }

        try (Connection cn = Conexion.conectar()) {
            if (cn == null) {
                response.sendRedirect("index.jsp?error=1");
                return;
            }

            // Evita registrar dos veces el mismo DNI
            try (PreparedStatement ps = cn.prepareStatement("SELECT id_usuario FROM usuarios WHERE dni = ?")) {
                ps.setString(1, dni.trim());
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        response.sendRedirect("index.jsp?error=1");
                        return;
                    }
                }
            }

            try (PreparedStatement ps = cn.prepareStatement(
                    "INSERT INTO usuarios (dni, nombres, password) VALUES (?, ?, ?)")) {
                ps.setString(1, dni.trim());
                ps.setString(2, nombres.trim());
                ps.setString(3, password);
                ps.executeUpdate();
            }
            response.sendRedirect("index.jsp?registrado=1");
            return;
        } catch (SQLException e) {
            System.out.println("Error al registrar: " + e.getMessage());
        }
        response.sendRedirect("index.jsp?error=1");
    }

    // ===================== predecir (forward a panel.jsp) =====================
    private void predecir(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        if (usuarioLogueado(request) == -1) {
            response.sendRedirect("index.jsp");
            return;
        }
        try {
            int superficie = Integer.parseInt(request.getParameter("superficie").trim());
            int habitaciones = Integer.parseInt(request.getParameter("habitaciones").trim());
            int anio = Integer.parseInt(request.getParameter("anio").trim());
            String ubicacion = ubicacionValida(request.getParameter("ubicacion"));

            if (ubicacion == null || superficie <= 0 || habitaciones <= 0) {
                response.sendRedirect("panel.jsp");
                return;
            }

            double precioEstimado = Conexion.predecirPrecio(superficie, habitaciones, ubicacion, anio);

            request.setAttribute("superficie", superficie);
            request.setAttribute("habitaciones", habitaciones);
            request.setAttribute("ubicacion", ubicacion);
            request.setAttribute("anio", anio);
            request.setAttribute("precioEstimado", precioEstimado);
            request.getRequestDispatcher("panel.jsp").forward(request, response);
        } catch (NumberFormatException | NullPointerException e) {
            response.sendRedirect("panel.jsp");
        }
    }

    // ===================== publicar (inmueble + fotos) =====================
    private void publicar(HttpServletRequest request, HttpServletResponse response) throws IOException {
        int idUsuario = usuarioLogueado(request);
        if (idUsuario == -1) {
            response.sendRedirect("index.jsp");
            return;
        }

        int superficie, habitaciones, anio;
        String ubicacion;
        try {
            superficie = Integer.parseInt(request.getParameter("superficie").trim());
            habitaciones = Integer.parseInt(request.getParameter("habitaciones").trim());
            anio = Integer.parseInt(request.getParameter("anio").trim());
            ubicacion = ubicacionValida(request.getParameter("ubicacion"));
        } catch (NumberFormatException | NullPointerException e) {
            response.sendRedirect("panel.jsp");
            return;
        }
        if (ubicacion == null || superficie <= 0 || habitaciones <= 0) {
            response.sendRedirect("panel.jsp");
            return;
        }

        // El precio se recalcula en el servidor para que siempre sea el valorado por la IA
        double precio = Conexion.predecirPrecio(superficie, habitaciones, ubicacion, anio);

        String[] fotos = request.getParameterValues("fotos");

        try (Connection cn = Conexion.conectar()) {
            if (cn == null) {
                response.sendRedirect("panel.jsp");
                return;
            }
            cn.setAutoCommit(false);
            try {
                int idInmueble;
                try (PreparedStatement ps = cn.prepareStatement(
                        "INSERT INTO inmuebles (id_usuario, superficie, habitaciones, ubicacion, anio_construccion, precio_estimado) "
                      + "VALUES (?, ?, ?, ?, ?, ?)", Statement.RETURN_GENERATED_KEYS)) {
                    ps.setInt(1, idUsuario);
                    ps.setInt(2, superficie);
                    ps.setInt(3, habitaciones);
                    ps.setString(4, ubicacion);
                    ps.setInt(5, anio);
                    ps.setDouble(6, precio);
                    ps.executeUpdate();
                    try (ResultSet keys = ps.getGeneratedKeys()) {
                        if (!keys.next()) {
                            throw new SQLException("No se obtuvo el id del inmueble");
                        }
                        idInmueble = keys.getInt(1);
                    }
                }

                // Fotos: llegan como data URL (data:image/jpeg;base64,....) y se guardan como bytes
                if (fotos != null) {
                    int orden = 0;
                    try (PreparedStatement psFoto = cn.prepareStatement(
                            "INSERT INTO fotos (id_inmueble, orden, tipo, datos) VALUES (?, ?, ?, ?)")) {
                        for (String dataUrl : fotos) {
                            if (orden >= MAX_FOTOS) break;
                            String tipo = tipoDeDataUrl(dataUrl);
                            if (tipo == null) continue;
                            byte[] bytes;
                            try {
                                bytes = Base64.getDecoder().decode(dataUrl.substring(dataUrl.indexOf(',') + 1));
                            } catch (IllegalArgumentException e) {
                                continue;
                            }
                            if (bytes.length == 0 || bytes.length > MAX_BYTES_FOTO) continue;

                            psFoto.setInt(1, idInmueble);
                            psFoto.setInt(2, orden++);
                            psFoto.setString(3, tipo);
                            psFoto.setBytes(4, bytes);
                            psFoto.executeUpdate();
                        }
                    }
                }

                cn.commit();
                response.sendRedirect("index.jsp?publicado=1");
                return;
            } catch (SQLException e) {
                cn.rollback();
                System.out.println("Error al publicar: " + e.getMessage());
            }
        } catch (SQLException e) {
            System.out.println("Error al publicar: " + e.getMessage());
        }
        response.sendRedirect("panel.jsp");
    }

    // Devuelve image/jpeg, image/png o image/webp si la data URL es válida; si no, null
    private String tipoDeDataUrl(String dataUrl) {
        if (dataUrl == null) return null;
        if (dataUrl.startsWith("data:image/jpeg;base64,")) return "image/jpeg";
        if (dataUrl.startsWith("data:image/png;base64,")) return "image/png";
        if (dataUrl.startsWith("data:image/webp;base64,")) return "image/webp";
        return null;
    }

    // ===================== eliminar (solo si el inmueble es del usuario logueado) =====================
    private void eliminar(HttpServletRequest request, HttpServletResponse response) throws IOException {
        int idUsuario = usuarioLogueado(request);
        if (idUsuario == -1) {
            response.sendRedirect("index.jsp");
            return;
        }

        int idInmueble;
        try {
            idInmueble = Integer.parseInt(request.getParameter("id"));
        } catch (NumberFormatException e) {
            response.sendRedirect("index.jsp");
            return;
        }

        try (Connection cn = Conexion.conectar()) {
            if (cn != null) {
                cn.setAutoCommit(false);
                try {
                    // Primero sus fotos, luego el inmueble
                    try (PreparedStatement ps = cn.prepareStatement(
                            "DELETE f FROM fotos f INNER JOIN inmuebles i ON f.id_inmueble = i.id_inmueble "
                          + "WHERE i.id_inmueble = ? AND i.id_usuario = ?")) {
                        ps.setInt(1, idInmueble);
                        ps.setInt(2, idUsuario);
                        ps.executeUpdate();
                    }
                    try (PreparedStatement ps = cn.prepareStatement(
                            "DELETE FROM inmuebles WHERE id_inmueble = ? AND id_usuario = ?")) {
                        ps.setInt(1, idInmueble);
                        ps.setInt(2, idUsuario);
                        ps.executeUpdate();
                    }
                    cn.commit();
                } catch (SQLException e) {
                    cn.rollback();
                    System.out.println("Error al eliminar: " + e.getMessage());
                }
            }
        } catch (SQLException e) {
            System.out.println("Error al eliminar: " + e.getMessage());
        }
        response.sendRedirect("index.jsp?eliminado=1");
    }

    // ===================== salir =====================
    private void salir(HttpServletRequest request, HttpServletResponse response) throws IOException {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        response.sendRedirect("index.jsp");
    }

    // ===================== foto: entrega la imagen guardada en MySQL =====================
    private void mostrarFoto(HttpServletRequest request, HttpServletResponse response) throws IOException {
        int idFoto;
        try {
            idFoto = Integer.parseInt(request.getParameter("id"));
        } catch (NumberFormatException e) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND);
            return;
        }

        try (Connection cn = Conexion.conectar()) {
            if (cn == null) {
                response.sendError(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
                return;
            }
            try (PreparedStatement ps = cn.prepareStatement("SELECT tipo, datos FROM fotos WHERE id_foto = ?")) {
                ps.setInt(1, idFoto);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        byte[] datos = rs.getBytes("datos");
                        response.setContentType(rs.getString("tipo"));
                        response.setContentLength(datos.length);
                        response.setHeader("Cache-Control", "public, max-age=86400");
                        try (OutputStream out = response.getOutputStream()) {
                            out.write(datos);
                        }
                        return;
                    }
                }
            }
        } catch (SQLException e) {
            System.out.println("Error al leer la foto: " + e.getMessage());
        }
        response.sendError(HttpServletResponse.SC_NOT_FOUND);
    }

    @Override
    public String getServletInfo() {
        return "Controlador de Inmobiliaria IA Perú";
    }
}
