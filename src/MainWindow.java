import javax.swing.*;

public class MainWindow extends JFrame {

    private final JTabbedPane tabs = new JTabbedPane();

    public MainWindow() {
        super("Towson Men's Rugby Club Database");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(900, 550);
        setLocationRelativeTo(null);

        tabs.addTab("Connection", new ConnectionPanel(this::onConnected));
        add(tabs);
    }

    // Runs after a successful connect. Rebuilds the data tabs so they use the new login.
    private void onConnected() {
        while (tabs.getTabCount() > 1) {
            tabs.removeTabAt(1);
        }
        tabs.addTab("Members", new MembersPanel());
        tabs.addTab("Games", new GamesPanel());
        tabs.addTab("Availability", new AvailabilityPanel());
        tabs.addTab("Dues", new DuesPanel());
        tabs.addTab("Player Stats", new PlayerStatsPanel());
        tabs.addTab("Finances", new FinancesPanel());
        tabs.addTab("Reports", new ReportsPanel());
        // Future tabs go here, for example: tabs.addTab("Games", new GamesPanel());
        tabs.setSelectedIndex(1);
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new MainWindow().setVisible(true));
    }
}