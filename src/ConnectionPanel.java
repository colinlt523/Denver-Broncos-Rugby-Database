import java.awt.*;
import java.sql.Connection;
import java.sql.SQLException;
import javax.swing.*;

public class ConnectionPanel extends JPanel {

    private final JTextField hostField = new JTextField("localhost", 18);
    private final JTextField portField = new JTextField("3306", 18);
    private final JTextField dbField = new JTextField("rugby_club", 18);
    private final JTextField userField = new JTextField("root", 18);
    private final JPasswordField passField = new JPasswordField(18);
    private final JLabel status = new JLabel(" ");

    public ConnectionPanel(Runnable onConnected) {
        setLayout(new GridBagLayout());

        JPanel form = new JPanel(new GridBagLayout());
        form.setBorder(BorderFactory.createTitledBorder("Connect to MySQL"));
        GridBagConstraints g = new GridBagConstraints();
        g.insets = new Insets(5, 8, 5, 8);
        g.anchor = GridBagConstraints.WEST;

        addRow(form, g, 0, "Host:", hostField);
        addRow(form, g, 1, "Port:", portField);
        addRow(form, g, 2, "Database:", dbField);
        addRow(form, g, 3, "User:", userField);
        addRow(form, g, 4, "Password:", passField);

        JButton connectBtn = new JButton("Connect");
        g.gridx = 1;
        g.gridy = 5;
        g.anchor = GridBagConstraints.EAST;
        form.add(connectBtn, g);

        g.gridx = 0;
        g.gridy = 6;
        g.gridwidth = 2;
        g.anchor = GridBagConstraints.WEST;
        form.add(status, g);

        add(form);

        Runnable doConnect = () -> connect(onConnected);
        connectBtn.addActionListener(e -> doConnect.run());
        passField.addActionListener(e -> doConnect.run()); // Enter key in password box
    }

    private void addRow(JPanel p, GridBagConstraints g, int row, String label, JComponent field) {
        g.gridx = 0;
        g.gridy = row;
        g.gridwidth = 1;
        g.anchor = GridBagConstraints.WEST;
        p.add(new JLabel(label), g);
        g.gridx = 1;
        p.add(field, g);
    }

    private void connect(Runnable onConnected) {
        String host = hostField.getText().trim();
        String port = portField.getText().trim();
        String db = dbField.getText().trim();
        String user = userField.getText().trim();
        String pass = new String(passField.getPassword());

        if (host.isEmpty() || port.isEmpty() || db.isEmpty() || user.isEmpty()) {
            status.setForeground(Color.RED);
            status.setText("Host, port, database, and user are required.");
            return;
        }

        DBConnection.configure(host, port, db, user, pass);
        try (Connection c = DBConnection.getConnection()) {
            status.setForeground(new Color(0, 120, 0));
            status.setText("Connected as " + user + " to " + db);
            onConnected.run();
        } catch (SQLException e) {
            DBConnection.clear();
            status.setForeground(Color.RED);
            status.setText("Could not connect. Check MySQL80 is running and your password.");
            JOptionPane.showMessageDialog(this, e.getMessage(),
                    "Connection Error", JOptionPane.ERROR_MESSAGE);
        }
    }
}