import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

public class DBConnection {

    private static String url;
    private static String user;
    private static String password;

    public static void configure(String host, String port, String database,
                                 String user, String password) {
        DBConnection.url = "jdbc:mysql://" + host + ":" + port + "/" + database
                + "?useSSL=false&allowPublicKeyRetrieval=true";
        DBConnection.user = user;
        DBConnection.password = password;
        DriverManager.setLoginTimeout(5); // fail if the server is unreachable
    }

    public static void clear() {
        url = null;
        user = null;
        password = null;
    }

    public static Connection getConnection() throws SQLException {
        if (url == null) {
            throw new SQLException("Not connected. Use the Connection tab first.");
        }
        return DriverManager.getConnection(url, user, password);
    }
    
}