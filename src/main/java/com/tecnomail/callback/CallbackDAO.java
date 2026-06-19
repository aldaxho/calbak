package com.tecnomail.callback;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public final class CallbackDAO {
    private final ConexionBD conexionBD;

    public CallbackDAO(ConexionBD conexionBD) {
        this.conexionBD = conexionBD;
    }

    public void crearTablaSiNoExiste() throws SQLException {
        String sql = """
                CREATE TABLE IF NOT EXISTS pagofacil_callbacks (
                    id SERIAL PRIMARY KEY,
                    transaccion VARCHAR(100),
                    estado VARCHAR(100),
                    mensaje TEXT,
                    payload TEXT NOT NULL,
                    procesado BOOLEAN DEFAULT FALSE,
                    creado_en TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                )
                """;
        try (Connection conn = conexionBD.getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.execute(sql);
        }
    }

    public int guardarCallback(String transaccion, String estado, String mensaje, String payload) throws SQLException {
        String sql = """
                INSERT INTO pagofacil_callbacks (transaccion, estado, mensaje, payload, procesado)
                VALUES (?, ?, ?, ?, FALSE)
                RETURNING id
                """;
        try (Connection conn = conexionBD.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, transaccion);
            ps.setString(2, estado);
            ps.setString(3, mensaje);
            ps.setString(4, payload);

            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getInt("id");
                }
            }
        }
        throw new SQLException("No se pudo obtener el id del callback guardado");
    }

    public int marcarNotaVentaComoPagada(String transaccion) throws SQLException {
        String sql = """
                UPDATE notas_venta nv
                SET estado = 'pagada'
                FROM pagos p
                WHERE p.nota_venta_id = nv.id
                  AND p.id_transaccion_externa = ?
                """;
        try (Connection conn = conexionBD.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, transaccion);
            return ps.executeUpdate();
        }
    }

    public List<CallbackPendiente> listarPendientes() throws SQLException {
        String sql = """
                SELECT id, transaccion, estado, mensaje, payload, creado_en
                FROM pagofacil_callbacks
                WHERE procesado = FALSE
                ORDER BY creado_en ASC, id ASC
                """;
        List<CallbackPendiente> pendientes = new ArrayList<>();
        try (Connection conn = conexionBD.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Timestamp creadoEn = rs.getTimestamp("creado_en");
                pendientes.add(new CallbackPendiente(
                        rs.getInt("id"),
                        rs.getString("transaccion"),
                        rs.getString("estado"),
                        rs.getString("mensaje"),
                        rs.getString("payload"),
                        creadoEn == null ? null : creadoEn.toLocalDateTime()
                ));
            }
        }
        return pendientes;
    }

    public int marcarProcesado(int id) throws SQLException {
        String sql = "UPDATE pagofacil_callbacks SET procesado = TRUE WHERE id = ?";
        try (Connection conn = conexionBD.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            return ps.executeUpdate();
        }
    }

    public record CallbackPendiente(
            int id,
            String transaccion,
            String estado,
            String mensaje,
            String payload,
            LocalDateTime creadoEn
    ) {
    }
}
