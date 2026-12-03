import java.awt.*;
import java.sql.*;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;

public class MembersPanel extends JPanel {

    private final DefaultTableModel model = new DefaultTableModel(
            new String[]{"ID", "First Name", "Last Name", "Join Date", "Status"}, 0) {
        @Override
        public boolean isCellEditable(int row, int col) { return false; }
    };
    private final JTable table = new JTable(model);

    public MembersPanel() {
        setLayout(new BorderLayout(8, 8));
        setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setAutoCreateRowSorter(true);
        add(new JScrollPane(table), BorderLayout.CENTER);

        JButton addBtn = new JButton("Add");
        JButton editBtn = new JButton("Edit");
        JButton deleteBtn = new JButton("Delete");
        JButton refreshBtn = new JButton("Refresh");

        addBtn.addActionListener(e -> openForm(null, null, null, null, null));
        editBtn.addActionListener(e -> editSelected());
        deleteBtn.addActionListener(e -> deleteSelected());
        refreshBtn.addActionListener(e -> loadMembers());

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT));
        buttons.add(addBtn);
        buttons.add(editBtn);
        buttons.add(deleteBtn);
        buttons.add(refreshBtn);
        add(buttons, BorderLayout.SOUTH);

        loadMembers();
    }

    private void loadMembers() {
        model.setRowCount(0);
        String sql = "SELECT member_id, first_name, last_name, join_date, member_status "
                   + "FROM Member ORDER BY member_id";
        try (Connection c = DBConnection.getConnection();
             Statement s = c.createStatement();
             ResultSet r = s.executeQuery(sql)) {
            while (r.next()) {
                model.addRow(new Object[]{
                    r.getInt(1), r.getString(2), r.getString(3),
                    r.getDate(4).toString(), r.getString(5)});
            }
        } catch (SQLException e) {
            showError("Could not load members", e);
        }
    }

    private void editSelected() {
        int viewRow = table.getSelectedRow();
        if (viewRow < 0) {
            JOptionPane.showMessageDialog(this, "Select a member first.");
            return;
        }
        int r = table.convertRowIndexToModel(viewRow);
        openForm((Integer) model.getValueAt(r, 0),
                 (String) model.getValueAt(r, 1),
                 (String) model.getValueAt(r, 2),
                 (String) model.getValueAt(r, 3),
                 (String) model.getValueAt(r, 4));
    }

    private void deleteSelected() {
        int viewRow = table.getSelectedRow();
        if (viewRow < 0) {
            JOptionPane.showMessageDialog(this, "Select a member first.");
            return;
        }
        int r = table.convertRowIndexToModel(viewRow);
        int id = (Integer) model.getValueAt(r, 0);
        String name = model.getValueAt(r, 1) + " " + model.getValueAt(r, 2);

        int ok = JOptionPane.showConfirmDialog(this,
                "Delete " + name + "?", "Confirm Delete", JOptionPane.YES_NO_OPTION);
        if (ok != JOptionPane.YES_OPTION) return;

        try (Connection c = DBConnection.getConnection();
             PreparedStatement ps = c.prepareStatement("DELETE FROM Member WHERE member_id = ?")) {
            ps.setInt(1, id);
            ps.executeUpdate();
            loadMembers();
        } catch (SQLIntegrityConstraintViolationException e) {
            JOptionPane.showMessageDialog(this,
                name + " has dues or game stats on record, so they can't be deleted.\n"
                + "Edit the member and set the status to Inactive instead.",
                "Cannot Delete", JOptionPane.WARNING_MESSAGE);
        } catch (SQLException e) {
            showError("Could not delete member", e);
        }
    }

    // id == null means Add; otherwise Edit
    private void openForm(Integer id, String first, String last, String date, String status) {
        JTextField fFirst = new JTextField(first == null ? "" : first, 15);
        JTextField fLast = new JTextField(last == null ? "" : last, 15);
        JTextField fDate = new JTextField(date == null ? LocalDate.now().toString() : date, 15);
        JComboBox<String> fStatus = new JComboBox<>(new String[]{"Active", "Inactive"});
        if (status != null) fStatus.setSelectedItem(status);

        JPanel form = new JPanel(new GridLayout(0, 2, 6, 6));
        form.add(new JLabel("First name:"));
        form.add(fFirst);
        form.add(new JLabel("Last name:"));
        form.add(fLast);
        form.add(new JLabel("Join date (YYYY-MM-DD):"));
        form.add(fDate);
        form.add(new JLabel("Status:"));
        form.add(fStatus);

        int choice = JOptionPane.showConfirmDialog(this, form,
                id == null ? "Add Member" : "Edit Member",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (choice != JOptionPane.OK_OPTION) return;

        String fn = fFirst.getText().trim();
        String ln = fLast.getText().trim();
        if (fn.isEmpty() || ln.isEmpty()) {
            JOptionPane.showMessageDialog(this, "First and last name are required.");
            return;
        }
        LocalDate d;
        try {
            d = LocalDate.parse(fDate.getText().trim());
        } catch (DateTimeParseException e) {
            JOptionPane.showMessageDialog(this, "Join date must look like 2026-09-01.");
            return;
        }

        String sql = (id == null)
            ? "INSERT INTO Member (first_name, last_name, join_date, member_status) VALUES (?, ?, ?, ?)"
            : "UPDATE Member SET first_name = ?, last_name = ?, join_date = ?, member_status = ? WHERE member_id = ?";

        try (Connection c = DBConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, fn);
            ps.setString(2, ln);
            ps.setDate(3, java.sql.Date.valueOf(d));
            ps.setString(4, (String) fStatus.getSelectedItem());
            if (id != null) ps.setInt(5, id);
            ps.executeUpdate();
            loadMembers();
        } catch (SQLException e) {
            showError("Could not save member", e);
        }
    }

    private void showError(String title, SQLException e) {
        JOptionPane.showMessageDialog(this, e.getMessage(), title, JOptionPane.ERROR_MESSAGE);
    }
}