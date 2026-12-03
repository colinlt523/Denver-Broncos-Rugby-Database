import java.sql.*;

public class TestConnection {
    public static void main(String[] args) {
        try (Connection c = DBConnection.getConnection();
             Statement s = c.createStatement();
             ResultSet r = s.executeQuery("SELECT COUNT(*) FROM Member")) {
            r.next();
            System.out.println("Connected! Members in database: " + r.getInt(1));
        } catch (SQLException e) {
            System.out.println("Connection failed: " + e.getMessage());
        }
    }
}