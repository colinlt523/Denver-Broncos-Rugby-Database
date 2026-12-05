import java.awt.*;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;

public class PlayerStatsPanel extends JPanel {

    // One entry in a dropdown. id 0 is used for the "All ..." choice.
    private record Item(int id, String label) {
        @Override
        public String toString() { return label; }
    }

    // ---- Game Stats tab ----w
    private final JComboBox<Item> gameFilter = new JComboBox<>();
    private final JComboBox<Item> playerFilter = new JComboBox<>();
    private final DefaultTableModel statModel = makeModel(
            new String[]{"Event ID", "Member ID", "Date", "Opponent", "Player", "Tries", "Tackles", "Penalties"},
            new Class<?>[]{Integer.class, Integer.class, String.class, String.class, String.class,
                           Integer.class, Integer.class, Integer.class});
    private final JTable statTable = new JTable(statModel);
    private final JLabel statSummary = new JLabel(" ");
    private boolean loading = false;

    // ---- Compare tab ----
    private final JComboBox<String> compareBy = new JComboBox<>(new String[]{"Players", "Games"});
    private final JTable compareTable = new JTable();

    public PlayerStatsPanel() {
        setLayout(new BorderLayout());
        JTabbedPane inner = new JTabbedPane();
        inner.addTab("Game Stats", buildStatsTab());
        inner.addTab("Compare", buildCompareTab());
        add(inner, BorderLayout.CENTER);

        // Refresh whichever sub-tab you switch to, so new games/players show up
        inner.addChangeListener(e -> {
            if (inner.getSelectedIndex() == 1) loadCompare(); else loadFilters();
        });

        loadFilters();
        loadCompare();
    }

    private static DefaultTableModel makeModel(String[] cols, Class<?>[] types) {
        return new DefaultTableModel(cols, 0) {
            @Override
            public boolean isCellEditable(int row, int col) { return false; }

            @Override
            public Class<?> getColumnClass(int col) { return types[col]; }
        };
    }

    // Game Stats tab

    private JPanel buildStatsTab() {
        JPanel p = new JPanel(new BorderLayout(8, 8));
        p.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
        top.add(new JLabel("Game:"));
        top.add(gameFilter);
        top.add(new JLabel("Player:"));
        top.add(playerFilter);
        JButton refreshBtn = new JButton("Refresh");
        top.add(refreshBtn);
        p.add(top, BorderLayout.NORTH);

        statTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        statTable.setAutoCreateRowSorter(true);
        // Hide the two ID columns from view (the data stays in the model)
        statTable.removeColumn(statTable.getColumnModel().getColumn(0));
        statTable.removeColumn(statTable.getColumnModel().getColumn(0));
        p.add(new JScrollPane(statTable), BorderLayout.CENTER);

        JButton addBtn = new JButton("Add");
        JButton editBtn = new JButton("Edit");
        JButton deleteBtn = new JButton("Delete");
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT));
        buttons.add(addBtn);
        buttons.add(editBtn);
        buttons.add(deleteBtn);

        JPanel bottom = new JPanel(new BorderLayout());
        bottom.add(buttons, BorderLayout.WEST);
        bottom.add(statSummary, BorderLayout.EAST);
        p.add(bottom, BorderLayout.SOUTH);

        gameFilter.addActionListener(e -> { if (!loading) loadStats(); });
        playerFilter.addActionListener(e -> { if (!loading) loadStats(); });
        refreshBtn.addActionListener(e -> loadFilters());
        addBtn.addActionListener(e -> addStats());
        editBtn.addActionListener(e -> editStats());
        deleteBtn.addActionListener(e -> deleteStats());
        return p;
    }

    private List<Item> queryGames() throws SQLException {
        List<Item> list = new ArrayList<>();
        try (Connection c = DBConnection.getConnection();
             Statement s = c.createStatement();
             ResultSet r = s.executeQuery(
                     "SELECT event_id, event_date, opposing_team FROM Game ORDER BY event_date")) {
            while (r.next()) {
                list.add(new Item(r.getInt(1), r.getDate(2) + "  vs  " + r.getString(3)));
            }
        }
        return list;
    }

    private List<Item> queryMembers() throws SQLException {
        List<Item> list = new ArrayList<>();
        try (Connection c = DBConnection.getConnection();
             Statement s = c.createStatement();
             ResultSet r = s.executeQuery(
                     "SELECT member_id, first_name, last_name FROM Member ORDER BY last_name, first_name")) {
            while (r.next()) {
                list.add(new Item(r.getInt(1), r.getString(2) + " " + r.getString(3)));
            }
        }
        return list;
    }

    // Members who are marked available for the game and don't have stats for it yet
    private List<Item> queryAvailableWithoutStats(int eventId) throws SQLException {
        List<Item> list = new ArrayList<>();
        String sql = "SELECT m.member_id, m.first_name, m.last_name FROM Member m "
                   + "JOIN Availability a ON a.member_id = m.member_id AND a.event_id = ? "
                   + "LEFT JOIN Player_Stats ps ON ps.member_id = m.member_id AND ps.event_id = ? "
                   + "WHERE ps.member_id IS NULL ORDER BY m.last_name, m.first_name";
        try (Connection c = DBConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, eventId);
            ps.setInt(2, eventId);
            try (ResultSet r = ps.executeQuery()) {
                while (r.next()) {
                    list.add(new Item(r.getInt(1), r.getString(2) + " " + r.getString(3)));
                }
            }
        }
        return list;
    }

    private void select(JComboBox<Item> box, Item previous) {
        if (previous == null) return;
        for (int i = 0; i < box.getItemCount(); i++) {
            if (box.getItemAt(i).id() == previous.id()) {
                box.setSelectedIndex(i);
                return;
            }
        }
    }

    private void loadFilters() {
        Item prevGame = (Item) gameFilter.getSelectedItem();
        Item prevPlayer = (Item) playerFilter.getSelectedItem();
        loading = true;
        gameFilter.removeAllItems();
        playerFilter.removeAllItems();
        gameFilter.addItem(new Item(0, "All games"));
        playerFilter.addItem(new Item(0, "All players"));
        try {
            for (Item g : queryGames()) gameFilter.addItem(g);
            for (Item m : queryMembers()) playerFilter.addItem(m);
        } catch (SQLException e) {
            showError("Could not load filters", e);
        }
        select(gameFilter, prevGame);
        select(playerFilter, prevPlayer);
        loading = false;
        loadStats();
    }

    private void loadStats() {
        statModel.setRowCount(0);
        Item g = (Item) gameFilter.getSelectedItem();
        Item p = (Item) playerFilter.getSelectedItem();
        if (g == null || p == null) return;

        String sql = "SELECT ps.event_id, ps.member_id, g.event_date, g.opposing_team, "
                   + "       CONCAT(m.first_name, ' ', m.last_name), ps.tries, ps.tackles, ps.penalties "
                   + "FROM Player_Stats ps "
                   + "JOIN Game g ON g.event_id = ps.event_id "
                   + "JOIN Member m ON m.member_id = ps.member_id "
                   + "WHERE (? = 0 OR ps.event_id = ?) AND (? = 0 OR ps.member_id = ?) "
                   + "ORDER BY g.event_date, m.last_name, m.first_name";
        int tries = 0, tackles = 0, penalties = 0;
        try (Connection c = DBConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, g.id());
            ps.setInt(2, g.id());
            ps.setInt(3, p.id());
            ps.setInt(4, p.id());
            try (ResultSet r = ps.executeQuery()) {
                while (r.next()) {
                    statModel.addRow(new Object[]{
                        r.getInt(1), r.getInt(2), r.getDate(3).toString(), r.getString(4),
                        r.getString(5), r.getInt(6), r.getInt(7), r.getInt(8)});
                    tries += r.getInt(6);
                    tackles += r.getInt(7);
                    penalties += r.getInt(8);
                }
            }
        } catch (SQLException e) {
            showError("Could not load stats", e);
        }
        statSummary.setText(String.format("%d rows   |   Tries: %d   |   Tackles: %d   |   Penalties: %d",
                statModel.getRowCount(), tries, tackles, penalties));
    }

    private JSpinner newSpinner(int value) {
        return new JSpinner(new SpinnerNumberModel(value, 0, 999, 1));
    }

    private int intValue(JSpinner s) {
        try { s.commitEdit(); } catch (java.text.ParseException ignored) { }
        return (Integer) s.getValue();
    }

    private void addStats() {
        try {
            List<Item> games = queryGames();
            if (games.isEmpty()) {
                JOptionPane.showMessageDialog(this, "There are no games yet. Add one in the Games tab.");
                return;
            }
            JComboBox<Item> gBox = new JComboBox<>(games.toArray(new Item[0]));
            Item current = (Item) gameFilter.getSelectedItem();
            if (current != null && current.id() != 0) select(gBox, current);

            JComboBox<Item> pBox = new JComboBox<>();
            Runnable fillPlayers = () -> {
                pBox.removeAllItems();
                Item g = (Item) gBox.getSelectedItem();
                if (g == null) return;
                try {
                    for (Item m : queryAvailableWithoutStats(g.id())) pBox.addItem(m);
                } catch (SQLException ex) {
                    showError("Could not load players", ex);
                }
            };
            gBox.addActionListener(e -> fillPlayers.run());
            fillPlayers.run();

            JSpinner sTries = newSpinner(0), sTackles = newSpinner(0), sPen = newSpinner(0);
            JPanel form = new JPanel(new GridLayout(0, 2, 6, 6));
            form.add(new JLabel("Game:"));
            form.add(gBox);
            form.add(new JLabel("Player (available, no stats yet):"));
            form.add(pBox);
            form.add(new JLabel("Tries:"));
            form.add(sTries);
            form.add(new JLabel("Tackles:"));
            form.add(sTackles);
            form.add(new JLabel("Penalties:"));
            form.add(sPen);

            int choice = JOptionPane.showConfirmDialog(this, form, "Add Player Stats",
                    JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
            if (choice != JOptionPane.OK_OPTION) return;

            Item g = (Item) gBox.getSelectedItem();
            Item p = (Item) pBox.getSelectedItem();
            if (g == null || p == null) {
                JOptionPane.showMessageDialog(this,
                    "No player to add for this game. Players must be marked available\n"
                    + "(Availability tab) and can only have one stats row per game.");
                return;
            }

            try (Connection c = DBConnection.getConnection();
                 PreparedStatement ps = c.prepareStatement(
                         "INSERT INTO Player_Stats (event_id, member_id, tries, tackles, penalties) "
                         + "VALUES (?, ?, ?, ?, ?)")) {
                ps.setInt(1, g.id());
                ps.setInt(2, p.id());
                ps.setInt(3, intValue(sTries));
                ps.setInt(4, intValue(sTackles));
                ps.setInt(5, intValue(sPen));
                ps.executeUpdate();
            }
            loadStats();
        } catch (SQLException e) {
            showError("Could not add stats", e);
        }
    }

    private void editStats() {
        int viewRow = statTable.getSelectedRow();
        if (viewRow < 0) {
            JOptionPane.showMessageDialog(this, "Select a stats row first.");
            return;
        }
        int r = statTable.convertRowIndexToModel(viewRow);
        int eventId = (Integer) statModel.getValueAt(r, 0);
        int memberId = (Integer) statModel.getValueAt(r, 1);
        String game = statModel.getValueAt(r, 2) + " vs " + statModel.getValueAt(r, 3);
        String player = (String) statModel.getValueAt(r, 4);

        JSpinner sTries = newSpinner((Integer) statModel.getValueAt(r, 5));
        JSpinner sTackles = newSpinner((Integer) statModel.getValueAt(r, 6));
        JSpinner sPen = newSpinner((Integer) statModel.getValueAt(r, 7));

        JPanel form = new JPanel(new GridLayout(0, 2, 6, 6));
        form.add(new JLabel("Game:"));
        form.add(new JLabel(game));
        form.add(new JLabel("Player:"));
        form.add(new JLabel(player));
        form.add(new JLabel("Tries:"));
        form.add(sTries);
        form.add(new JLabel("Tackles:"));
        form.add(sTackles);
        form.add(new JLabel("Penalties:"));
        form.add(sPen);

        int choice = JOptionPane.showConfirmDialog(this, form, "Edit Player Stats",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (choice != JOptionPane.OK_OPTION) return;

        try (Connection c = DBConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "UPDATE Player_Stats SET tries = ?, tackles = ?, penalties = ? "
                     + "WHERE event_id = ? AND member_id = ?")) {
            ps.setInt(1, intValue(sTries));
            ps.setInt(2, intValue(sTackles));
            ps.setInt(3, intValue(sPen));
            ps.setInt(4, eventId);
            ps.setInt(5, memberId);
            ps.executeUpdate();
            loadStats();
        } catch (SQLException e) {
            showError("Could not save stats", e);
        }
    }

    private void deleteStats() {
        int viewRow = statTable.getSelectedRow();
        if (viewRow < 0) {
            JOptionPane.showMessageDialog(this, "Select a stats row first.");
            return;
        }
        int r = statTable.convertRowIndexToModel(viewRow);
        int eventId = (Integer) statModel.getValueAt(r, 0);
        int memberId = (Integer) statModel.getValueAt(r, 1);
        String label = statModel.getValueAt(r, 4) + " in " + statModel.getValueAt(r, 2)
                + " vs " + statModel.getValueAt(r, 3);

        int ok = JOptionPane.showConfirmDialog(this, "Delete the stats for " + label + "?",
                "Confirm Delete", JOptionPane.YES_NO_OPTION);
        if (ok != JOptionPane.YES_OPTION) return;

        try (Connection c = DBConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "DELETE FROM Player_Stats WHERE event_id = ? AND member_id = ?")) {
            ps.setInt(1, eventId);
            ps.setInt(2, memberId);
            ps.executeUpdate();
            loadStats();
        } catch (SQLException e) {
            showError("Could not delete stats", e);
        }
    }

    // Compare tab

    private JPanel buildCompareTab() {
        JPanel p = new JPanel(new BorderLayout(8, 8));
        p.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
        top.add(new JLabel("Compare by:"));
        top.add(compareBy);
        JButton refreshBtn = new JButton("Refresh");
        top.add(refreshBtn);
        p.add(top, BorderLayout.NORTH);

        compareTable.setAutoCreateRowSorter(true);
        p.add(new JScrollPane(compareTable), BorderLayout.CENTER);
        p.add(new JLabel("Click a column header to sort."), BorderLayout.SOUTH);

        compareBy.addActionListener(e -> loadCompare());
        refreshBtn.addActionListener(e -> loadCompare());
        return p;
    }

    private void loadCompare() {
        if ("Players".equals(compareBy.getSelectedItem())) {
            comparePlayers();
        } else {
            compareGames();
        }
    }

    // One row per player: totals and average across all games
    private void comparePlayers() {
        DefaultTableModel m = makeModel(
                new String[]{"Player", "Games", "Tries", "Tackles", "Penalties", "Avg Tackles/Game"},
                new Class<?>[]{String.class, Integer.class, Integer.class, Integer.class,
                               Integer.class, Double.class});
        String sql = "SELECT CONCAT(m.first_name, ' ', m.last_name), COUNT(*), "
                   + "       SUM(ps.tries), SUM(ps.tackles), SUM(ps.penalties), ROUND(AVG(ps.tackles), 1) "
                   + "FROM Member m JOIN Player_Stats ps ON ps.member_id = m.member_id "
                   + "GROUP BY m.member_id, m.first_name, m.last_name "
                   + "ORDER BY SUM(ps.tackles) DESC";
        try (Connection c = DBConnection.getConnection();
             Statement s = c.createStatement();
             ResultSet r = s.executeQuery(sql)) {
            while (r.next()) {
                m.addRow(new Object[]{r.getString(1), r.getInt(2), r.getInt(3),
                        r.getInt(4), r.getInt(5), r.getDouble(6)});
            }
        } catch (SQLException e) {
            showError("Could not compare players", e);
        }
        compareTable.setModel(m);
    }

    // One row per game: team result and combined player stats
    private void compareGames() {
        DefaultTableModel m = makeModel(
                new String[]{"Date", "Opponent", "Result", "Score", "Players Recorded",
                             "Tries", "Tackles", "Penalties"},
                new Class<?>[]{String.class, String.class, String.class, String.class,
                               Integer.class, Integer.class, Integer.class, Integer.class});
        String sql = "SELECT g.event_date, g.opposing_team, g.points_for, g.points_against, "
                   + "       COUNT(ps.member_id), COALESCE(SUM(ps.tries), 0), "
                   + "       COALESCE(SUM(ps.tackles), 0), COALESCE(SUM(ps.penalties), 0) "
                   + "FROM Game g LEFT JOIN Player_Stats ps ON ps.event_id = g.event_id "
                   + "GROUP BY g.event_id, g.event_date, g.opposing_team, g.points_for, g.points_against "
                   + "ORDER BY g.event_date";
        try (Connection c = DBConnection.getConnection();
             Statement s = c.createStatement();
             ResultSet r = s.executeQuery(sql)) {
            while (r.next()) {
                Integer pf = (Integer) r.getObject(3);
                Integer pa = (Integer) r.getObject(4);
                String result = "";
                String score = "";
                if (pf != null && pa != null) {
                    score = pf + " - " + pa;
                    result = pf > pa ? "Win" : (pf < pa ? "Loss" : "Tie");
                }
                m.addRow(new Object[]{r.getDate(1).toString(), r.getString(2), result, score,
                        r.getInt(5), r.getInt(6), r.getInt(7), r.getInt(8)});
            }
        } catch (SQLException e) {
            showError("Could not compare games", e);
        }
        compareTable.setModel(m);
    }

    private void showError(String title, SQLException e) {
        JOptionPane.showMessageDialog(this, e.getMessage(), title, JOptionPane.ERROR_MESSAGE);
    }
}
