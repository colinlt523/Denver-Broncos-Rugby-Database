import java.awt.*;
import java.sql.*;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;

public class GamesPanel extends JPanel {

    private final DefaultTableModel model = new DefaultTableModel(
            new String[]{"ID", "Date", "Location", "Opponent", "Points For", "Points Against", "Result"}, 0) {
        @Override
        public boolean isCellEditable(int row, int col) { return false; }

        @Override
        public Class<?> getColumnClass(int col) {
            // Integer columns sort numerically instead of as text
            return (col == 0 || col == 4 || col == 5) ? Integer.class : String.class;
        }
    };
    private final JTable table = new JTable(model);

    public GamesPanel() {
        setLayout(new BorderLayout(8, 8));
        setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setAutoCreateRowSorter(true);
        add(new JScrollPane(table), BorderLayout.CENTER);

        JButton addBtn = new JButton("Add");
        JButton editBtn = new JButton("Edit");
        JButton deleteBtn = new JButton("Delete");
        JButton refreshBtn = new JButton("Refresh");

        addBtn.addActionListener(e -> openForm(null, null, null, null, null, null));
        editBtn.addActionListener(e -> editSelected());
        deleteBtn.addActionListener(e -> deleteSelected());
        refreshBtn.addActionListener(e -> loadGames());

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT));
        buttons.add(addBtn);
        buttons.add(editBtn);
        buttons.add(deleteBtn);
        buttons.add(refreshBtn);
        add(buttons, BorderLayout.SOUTH);

        loadGames();
    }

    private void loadGames() {
        model.setRowCount(0);
        // Result is worked out from the scores; games without scores yet show blank
        String sql = "SELECT event_id, event_date, location, opposing_team, points_for, points_against, "
                   + "CASE WHEN points_for IS NULL OR points_against IS NULL THEN '' "
                   + "     WHEN points_for > points_against THEN 'Win' "
                   + "     WHEN points_for < points_against THEN 'Loss' "
                   + "     ELSE 'Tie' END AS result "
                   + "FROM Game ORDER BY event_date";
        try (Connection c = DBConnection.getConnection();
             Statement s = c.createStatement();
             ResultSet r = s.executeQuery(sql)) {
            while (r.next()) {
                Integer pf = (Integer) r.getObject(5);
                Integer pa = (Integer) r.getObject(6);
                model.addRow(new Object[]{
                    r.getInt(1), r.getDate(2).toString(), r.getString(3),
                    r.getString(4), pf, pa, r.getString(7)});
            }
        } catch (SQLException e) {
            showError("Could not load games", e);
        }
    }

    private void editSelected() {
        int viewRow = table.getSelectedRow();
        if (viewRow < 0) {
            JOptionPane.showMessageDialog(this, "Select a game first.");
            return;
        }
        int r = table.convertRowIndexToModel(viewRow);
        openForm((Integer) model.getValueAt(r, 0),
                 (String) model.getValueAt(r, 1),
                 (String) model.getValueAt(r, 2),
                 (String) model.getValueAt(r, 3),
                 (Integer) model.getValueAt(r, 4),
                 (Integer) model.getValueAt(r, 5));
    }

    private void deleteSelected() {
        int viewRow = table.getSelectedRow();
        if (viewRow < 0) {
            JOptionPane.showMessageDialog(this, "Select a game first.");
            return;
        }
        int r = table.convertRowIndexToModel(viewRow);
        int id = (Integer) model.getValueAt(r, 0);
        String label = model.getValueAt(r, 1) + " vs " + model.getValueAt(r, 3);

        int ok = JOptionPane.showConfirmDialog(this,
                "Delete the game " + label + "?\n\n"
                + "This also removes the availability entries and expense links for this game.\n"
                + "(The financial transactions themselves are kept.)",
                "Confirm Delete", JOptionPane.YES_NO_OPTION);
        if (ok != JOptionPane.YES_OPTION) return;

        try (Connection c = DBConnection.getConnection();
             PreparedStatement ps = c.prepareStatement("DELETE FROM Game WHERE event_id = ?")) {
            ps.setInt(1, id);
            ps.executeUpdate();
            loadGames();
        } catch (SQLIntegrityConstraintViolationException e) {
            JOptionPane.showMessageDialog(this,
                "This game has player statistics recorded, so it can't be deleted.",
                "Cannot Delete", JOptionPane.WARNING_MESSAGE);
        } catch (SQLException e) {
            showError("Could not delete game", e);
        }
    }

    // id == null means Add; otherwise Edit
    private void openForm(Integer id, String date, String location, String opponent,
                          Integer pointsFor, Integer pointsAgainst) {
        JTextField fDate = new JTextField(date == null ? LocalDate.now().toString() : date, 18);
        JTextField fLocation = new JTextField(location == null ? "" : location, 18);
        JTextField fOpponent = new JTextField(opponent == null ? "" : opponent, 18);
        JTextField fFor = new JTextField(pointsFor == null ? "" : pointsFor.toString(), 18);
        JTextField fAgainst = new JTextField(pointsAgainst == null ? "" : pointsAgainst.toString(), 18);

        JPanel form = new JPanel(new GridLayout(0, 2, 6, 6));
        form.add(new JLabel("Date (YYYY-MM-DD):"));
        form.add(fDate);
        form.add(new JLabel("Location:"));
        form.add(fLocation);
        form.add(new JLabel("Opposing team:"));
        form.add(fOpponent);
        form.add(new JLabel("Points for (blank if not played):"));
        form.add(fFor);
        form.add(new JLabel("Points against (blank if not played):"));
        form.add(fAgainst);

        int choice = JOptionPane.showConfirmDialog(this, form,
                id == null ? "Add Game" : "Edit Game",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (choice != JOptionPane.OK_OPTION) return;

        LocalDate d;
        try {
            d = LocalDate.parse(fDate.getText().trim());
        } catch (DateTimeParseException e) {
            JOptionPane.showMessageDialog(this, "Date must look like 2026-09-12.");
            return;
        }
        String opp = fOpponent.getText().trim();
        if (opp.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Opposing team is required.");
            return;
        }
        String loc = fLocation.getText().trim();

        Integer pf, pa;
        try {
            pf = parseScore(fFor.getText());
            pa = parseScore(fAgainst.getText());
        } catch (NumberFormatException e) {
            JOptionPane.showMessageDialog(this, "Scores must be whole numbers of 0 or more, or left blank.");
            return;
        }
        if ((pf == null) != (pa == null)) {
            JOptionPane.showMessageDialog(this, "Enter both scores, or leave both blank.");
            return;
        }

        String sql = (id == null)
            ? "INSERT INTO Game (event_date, location, opposing_team, points_for, points_against) VALUES (?, ?, ?, ?, ?)"
            : "UPDATE Game SET event_date = ?, location = ?, opposing_team = ?, points_for = ?, points_against = ? WHERE event_id = ?";

        try (Connection c = DBConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setDate(1, java.sql.Date.valueOf(d));
            if (loc.isEmpty()) ps.setNull(2, Types.VARCHAR); else ps.setString(2, loc);
            ps.setString(3, opp);
            if (pf == null) ps.setNull(4, Types.INTEGER); else ps.setInt(4, pf);
            if (pa == null) ps.setNull(5, Types.INTEGER); else ps.setInt(5, pa);
            if (id != null) ps.setInt(6, id);
            ps.executeUpdate();
            loadGames();
        } catch (SQLException e) {
            showError("Could not save game", e);
        }
    }

    // blank -> null (game not played yet); otherwise a whole number >= 0
    private Integer parseScore(String text) {
        String t = text.trim();
        if (t.isEmpty()) return null;
        int v = Integer.parseInt(t);
        if (v < 0) throw new NumberFormatException("negative");
        return v;
    }

    private void showError(String title, SQLException e) {
        JOptionPane.showMessageDialog(this, e.getMessage(), title, JOptionPane.ERROR_MESSAGE);
    }
}
