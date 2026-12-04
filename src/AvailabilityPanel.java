import java.awt.*;
import java.sql.*;
import javax.swing.*;
import javax.swing.event.TableModelEvent;
import javax.swing.table.DefaultTableModel;

public class AvailabilityPanel extends JPanel {

    // One entry in the game dropdown
    private record GameItem(int id, String label) {
        @Override
        public String toString() { return label; }
    }

    private final JComboBox<GameItem> gameBox = new JComboBox<>();
    private final DefaultTableModel model = new DefaultTableModel(
            new String[]{"ID", "First Name", "Last Name", "Status", "Available"}, 0) {
        @Override
        public boolean isCellEditable(int row, int col) { return col == 4; }

        @Override
        public Class<?> getColumnClass(int col) {
            if (col == 0) return Integer.class;
            if (col == 4) return Boolean.class; 
            return String.class;
        }
    };
    private final JTable table = new JTable(model);
    private final JLabel summary = new JLabel(" ");
    private boolean loading = false; 

    public AvailabilityPanel() {
        setLayout(new BorderLayout(8, 8));
        setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

        // Top: game picker
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
        top.add(new JLabel("Game:"));
        top.add(gameBox);
        JButton refreshGamesBtn = new JButton("Refresh Games");
        top.add(refreshGamesBtn);
        add(top, BorderLayout.NORTH);

        // Center: member table
        table.setAutoCreateRowSorter(true);
        add(new JScrollPane(table), BorderLayout.CENTER);

        // Bottom: summary and bulk buttons
        JButton markAllBtn = new JButton("Mark Active Members Available");
        JButton clearAllBtn = new JButton("Clear All");
        JPanel bottom = new JPanel(new BorderLayout());
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT));
        buttons.add(markAllBtn);
        buttons.add(clearAllBtn);
        bottom.add(buttons, BorderLayout.WEST);
        bottom.add(summary, BorderLayout.EAST);
        add(bottom, BorderLayout.SOUTH);

        gameBox.addActionListener(e -> { if (!loading) loadMembers(); });
        refreshGamesBtn.addActionListener(e -> loadGames());
        markAllBtn.addActionListener(e -> markAllActive());
        clearAllBtn.addActionListener(e -> clearAll());

        // Save a checkbox change as soon as it happens
        model.addTableModelListener(e -> {
            if (loading || e.getType() != TableModelEvent.UPDATE || e.getColumn() != 4) return;
            GameItem g = (GameItem) gameBox.getSelectedItem();
            if (g == null) return;
            int row = e.getFirstRow();
            int memberId = (Integer) model.getValueAt(row, 0);
            boolean available = (Boolean) model.getValueAt(row, 4);
            saveAvailability(memberId, g.id(), available);
        });

        loadGames();
    }

    private void loadGames() {
        GameItem previous = (GameItem) gameBox.getSelectedItem();
        loading = true;
        gameBox.removeAllItems();
        String sql = "SELECT event_id, event_date, opposing_team FROM Game ORDER BY event_date";
        try (Connection c = DBConnection.getConnection();
             Statement s = c.createStatement();
             ResultSet r = s.executeQuery(sql)) {
            while (r.next()) {
                GameItem item = new GameItem(r.getInt(1),
                        r.getDate(2) + "  vs  " + r.getString(3));
                gameBox.addItem(item);
                if (previous != null && previous.id() == item.id()) {
                    gameBox.setSelectedItem(item);
                }
            }
        } catch (SQLException e) {
            showError("Could not load games", e);
        }
        loading = false;
        loadMembers();
    }

    private void loadMembers() {
        loading = true;
        model.setRowCount(0);
        GameItem g = (GameItem) gameBox.getSelectedItem();
        if (g == null) {
            summary.setText("No games yet. Add one in the Games tab.");
            loading = false;
            return;
        }
        String sql = "SELECT m.member_id, m.first_name, m.last_name, m.member_status, "
                   + "       (a.member_id IS NOT NULL) AS available "
                   + "FROM Member m "
                   + "LEFT JOIN Availability a ON a.member_id = m.member_id AND a.event_id = ? "
                   + "ORDER BY m.last_name, m.first_name";
        try (Connection c = DBConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, g.id());
            try (ResultSet r = ps.executeQuery()) {
                while (r.next()) {
                    model.addRow(new Object[]{
                        r.getInt(1), r.getString(2), r.getString(3),
                        r.getString(4), r.getBoolean(5)});
                }
            }
        } catch (SQLException e) {
            showError("Could not load members", e);
        }
        loading = false;
        updateSummary();
    }

    private void saveAvailability(int memberId, int eventId, boolean available) {
        String sql = available
            ? "INSERT IGNORE INTO Availability (member_id, event_id) VALUES (?, ?)"
            : "DELETE FROM Availability WHERE member_id = ? AND event_id = ?";
        try (Connection c = DBConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, memberId);
            ps.setInt(2, eventId);
            ps.executeUpdate();
            updateSummary();
        } catch (SQLException e) {
            showError("Could not save availability", e);
            loadMembers(); // put the checkbox back to what the database says
        }
    }

    private void markAllActive() {
        GameItem g = (GameItem) gameBox.getSelectedItem();
        if (g == null) return;
        String sql = "INSERT IGNORE INTO Availability (member_id, event_id) "
                   + "SELECT member_id, ? FROM Member WHERE member_status = 'Active'";
        try (Connection c = DBConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, g.id());
            ps.executeUpdate();
        } catch (SQLException e) {
            showError("Could not update availability", e);
        }
        loadMembers();
    }

    private void clearAll() {
        GameItem g = (GameItem) gameBox.getSelectedItem();
        if (g == null) return;
        int ok = JOptionPane.showConfirmDialog(this,
                "Clear availability for every member for this game?",
                "Confirm Clear", JOptionPane.YES_NO_OPTION);
        if (ok != JOptionPane.YES_OPTION) return;
        try (Connection c = DBConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "DELETE FROM Availability WHERE event_id = ?")) {
            ps.setInt(1, g.id());
            ps.executeUpdate();
        } catch (SQLException e) {
            showError("Could not clear availability", e);
        }
        loadMembers();
    }

    private void updateSummary() {
        int yes = 0;
        for (int i = 0; i < model.getRowCount(); i++) {
            if ((Boolean) model.getValueAt(i, 4)) yes++;
        }
        summary.setText(yes + " of " + model.getRowCount() + " members available for this game");
    }

    private void showError(String title, SQLException e) {
        JOptionPane.showMessageDialog(this, e.getMessage(), title, JOptionPane.ERROR_MESSAGE);
    }
}
