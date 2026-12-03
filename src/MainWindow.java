import javax.swing.*;

public class MainWindow extends JFrame {

    public MainWindow() {
        super("Towson Men's Rugby Club Database");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(900, 550);
        setLocationRelativeTo(null);

        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("Members", new MembersPanel());
        add(tabs);
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            // Test the connection first so a failure shows a message
            try (java.sql.Connection c = DBConnection.getConnection()) {
                // connected, nothing else to do
            } catch (Exception e) {
                JOptionPane.showMessageDialog(null,
                    "Could not connect to the database.\n"
                    + "Check that MySQL80 is running and db.properties is correct.\n\n"
                    + e.getMessage(),
                    "Connection Error", JOptionPane.ERROR_MESSAGE);
                return;
            }
            new MainWindow().setVisible(true);
        });
    }
}