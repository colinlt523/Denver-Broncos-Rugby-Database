import java.awt.*;
import java.math.BigDecimal;
import java.sql.*;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;

public class DuesPanel extends JPanel {

    private final DefaultTableModel model = new DefaultTableModel(
            new String[]{"ID", "Member", "Season", "Amount", "Due Date",
                         "Paid", "Balance", "Last Payment", "Status"}, 0) {
        @Override
        public boolean isCellEditable(int row, int col) { return false; }

        @Override
        public Class<?> getColumnClass(int col) {
            if (col == 0) return Integer.class;
            if (col == 3 || col == 5 || col == 6) return BigDecimal.class; // sorts numerically
            return String.class;
        }
    };
    private final JTable table = new JTable(model);
    private final JComboBox<String> filterBox =
            new JComboBox<>(new String[]{"All", "Fully Paid", "Outstanding"});
    private final JLabel summary = new JLabel(" ");

    private static class MemberOption {
        private final int id;
        private final String name;

        private MemberOption(int id, String name) {
            this.id = id;
            this.name = name;
        }

        @Override
        public String toString() {
            return name + " (ID: " + id + ")";
        }
    }

    public DuesPanel() {
        setLayout(new BorderLayout(8, 8));
        setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
        top.add(new JLabel("Show:"));
        top.add(filterBox);
        add(top, BorderLayout.NORTH);

        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setAutoCreateRowSorter(true);
        add(new JScrollPane(table), BorderLayout.CENTER);

        JButton addDuesBtn = new JButton("Add Dues");
        JButton payBtn = new JButton("Record Payment");
        JButton refreshBtn = new JButton("Refresh");
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT));
        buttons.add(addDuesBtn);
        buttons.add(payBtn);
        buttons.add(refreshBtn);

        JPanel bottom = new JPanel(new BorderLayout());
        bottom.add(buttons, BorderLayout.WEST);
        bottom.add(summary, BorderLayout.EAST);
        add(bottom, BorderLayout.SOUTH);

        filterBox.addActionListener(e -> loadDues());
        addDuesBtn.addActionListener(e -> addDues());
        payBtn.addActionListener(e -> recordPayment());
        refreshBtn.addActionListener(e -> loadDues());

        loadDues();
    }

    private void addDues() {
        JComboBox<MemberOption> memberBox = new JComboBox<>();
        try (Connection c = DBConnection.getConnection();
             Statement s = c.createStatement();
             ResultSet r = s.executeQuery(
                     "SELECT member_id, first_name, last_name FROM Member "
                     + "ORDER BY last_name, first_name")) {
            while (r.next()) {
                memberBox.addItem(new MemberOption(
                        r.getInt("member_id"),
                        r.getString("first_name") + " " + r.getString("last_name")));
            }
        } catch (SQLException e) {
            showError("Could not load members", e);
            return;
        }

        if (memberBox.getItemCount() == 0) {
            JOptionPane.showMessageDialog(this, "Add a member before creating dues.");
            return;
        }

        JTextField fSeason = new JTextField(12);
        JTextField fAmount = new JTextField("100.00", 12);
        JTextField fDueDate = new JTextField(LocalDate.now().toString(), 12);
        JPanel form = new JPanel(new GridLayout(0, 2, 6, 6));
        form.add(new JLabel("Member:"));
        form.add(memberBox);
        form.add(new JLabel("Season:"));
        form.add(fSeason);
        form.add(new JLabel("Amount:"));
        form.add(fAmount);
        form.add(new JLabel("Due date (YYYY-MM-DD):"));
        form.add(fDueDate);

        int choice = JOptionPane.showConfirmDialog(this, form, "Add Dues",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (choice != JOptionPane.OK_OPTION) return;

        String season = fSeason.getText().trim();
        if (season.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Season is required.");
            return;
        }

        BigDecimal amount;
        try {
            amount = new BigDecimal(fAmount.getText().trim())
                    .setScale(2, java.math.RoundingMode.HALF_UP);
        } catch (NumberFormatException e) {
            JOptionPane.showMessageDialog(this, "Amount must be a number, like 100.00.");
            return;
        }
        if (amount.signum() <= 0) {
            JOptionPane.showMessageDialog(this, "Amount must be greater than zero.");
            return;
        }

        LocalDate dueDate;
        try {
            dueDate = LocalDate.parse(fDueDate.getText().trim());
        } catch (DateTimeParseException e) {
            JOptionPane.showMessageDialog(this, "Due date must look like 2026-12-07.");
            return;
        }

        MemberOption member = (MemberOption) memberBox.getSelectedItem();
        String sql = "INSERT INTO Dues (member_id, season, amount, due_date) VALUES (?, ?, ?, ?)";
        try (Connection c = DBConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, member.id);
            ps.setString(2, season);
            ps.setBigDecimal(3, amount);
            ps.setDate(4, java.sql.Date.valueOf(dueDate));
            ps.executeUpdate();
            if (!"Outstanding".equals(filterBox.getSelectedItem())) {
                filterBox.setSelectedItem("Outstanding");
            } else {
                loadDues();
            }
        } catch (SQLException e) {
            showError("Could not add dues", e);
        }
    }

    private void loadDues() {
        model.setRowCount(0);
        String filter = (String) filterBox.getSelectedItem();
        BigDecimal collected = BigDecimal.ZERO;
        BigDecimal owed = BigDecimal.ZERO;
        int paidCount = 0, openCount = 0;
        LocalDate today = LocalDate.now();

        String sql = "SELECT d.dues_id, m.first_name, m.last_name, d.season, "
                   + "       d.amount AS amount, d.due_date AS due_date, "
                   + "       COALESCE(SUM(ft.amount), 0) AS paid, "
                   + "       MAX(dp.payment_date) AS pay_date "
                   + "FROM Dues d "
                   + "JOIN Member m ON m.member_id = d.member_id "
                   + "LEFT JOIN Due_Payments dp ON dp.dues_id = d.dues_id "
                   + "LEFT JOIN Financial_Transaction ft ON ft.transaction_id = dp.transaction_id "
                   + "GROUP BY d.dues_id, m.first_name, m.last_name, d.season, d.amount, d.due_date "
                   + "ORDER BY m.last_name, m.first_name, d.due_date";
        try (Connection c = DBConnection.getConnection();
             Statement s = c.createStatement();
             ResultSet r = s.executeQuery(sql)) {
            while (r.next()) {
                BigDecimal amount = r.getBigDecimal("amount");
                BigDecimal paid = r.getBigDecimal("paid");
                BigDecimal balance = amount.subtract(paid).max(BigDecimal.ZERO);
                LocalDate due = r.getDate("due_date").toLocalDate();
                Date pd = r.getDate("pay_date");
                LocalDate payDate = (pd == null) ? null : pd.toLocalDate();
                boolean fullyPaid = balance.signum() == 0;

                String status;
                if (fullyPaid) {
                    status = (payDate != null && payDate.isAfter(due)) ? "Paid Late" : "Paid";
                } else {
                    status = due.isBefore(today) ? "Overdue" : "Outstanding";
                }

                // Totals cover every row, whatever the filter is set to
                collected = collected.add(paid);
                if (fullyPaid) {
                    paidCount++;
                } else {
                    openCount++;
                    owed = owed.add(balance);
                }

                boolean show = filter.equals("All")
                        || (filter.equals("Fully Paid") && fullyPaid)
                        || (filter.equals("Outstanding") && !fullyPaid);
                if (show) {
                    model.addRow(new Object[]{
                        r.getInt("dues_id"),
                        r.getString("first_name") + " " + r.getString("last_name"),
                        r.getString("season"), amount, due.toString(),
                        paid, balance,
                        payDate == null ? "" : payDate.toString(), status});
                }
            }
        } catch (SQLException e) {
            showError("Could not load dues", e);
        }
        summary.setText(String.format(
                "Collected: $%,.2f   |   Fully paid: %d   |   Outstanding: %d ($%,.2f owed)",
                collected, paidCount, openCount, owed));
    }

    private void recordPayment() {
        int viewRow = table.getSelectedRow();
        if (viewRow < 0) {
            JOptionPane.showMessageDialog(this, "Select a dues row first.");
            return;
        }
        int r = table.convertRowIndexToModel(viewRow);
        int duesId = (Integer) model.getValueAt(r, 0);
        String name = (String) model.getValueAt(r, 1);
        String season = (String) model.getValueAt(r, 2);
        BigDecimal balance = (BigDecimal) model.getValueAt(r, 6);

        if (balance.signum() == 0) {
            JOptionPane.showMessageDialog(this, name + " has already paid in full for " + season + ".");
            return;
        }

        JTextField fAmount = new JTextField(balance.toPlainString(), 12);
        JTextField fDate = new JTextField(LocalDate.now().toString(), 12);
        JPanel form = new JPanel(new GridLayout(0, 2, 6, 6));
        form.add(new JLabel("Member:"));
        form.add(new JLabel(name + " (" + season + ")"));
        form.add(new JLabel("Balance owed:"));
        form.add(new JLabel("$" + balance.toPlainString()));
        form.add(new JLabel("Payment amount:"));
        form.add(fAmount);
        form.add(new JLabel("Payment date (YYYY-MM-DD):"));
        form.add(fDate);

        int choice = JOptionPane.showConfirmDialog(this, form, "Record Payment",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (choice != JOptionPane.OK_OPTION) return;

        BigDecimal amount;
        try {
            amount = new BigDecimal(fAmount.getText().trim()).setScale(2, java.math.RoundingMode.HALF_UP);
        } catch (NumberFormatException e) {
            JOptionPane.showMessageDialog(this, "Amount must be a number, like 150.00.");
            return;
        }
        if (amount.signum() <= 0) {
            JOptionPane.showMessageDialog(this, "Amount must be greater than zero.");
            return;
        }
        if (amount.compareTo(balance) > 0) {
            JOptionPane.showMessageDialog(this, "Amount can't be more than the balance owed ($"
                    + balance.toPlainString() + ").");
            return;
        }
        LocalDate date;
        try {
            date = LocalDate.parse(fDate.getText().trim());
        } catch (DateTimeParseException e) {
            JOptionPane.showMessageDialog(this, "Date must look like 2026-12-04.");
            return;
        }

        savePayment(duesId, amount, date, season + " dues - " + name);
    }

    // One payment = a Financial_Transaction + a Due_Payments row + a Funds row.
    // All three are saved together, or none are.
    private void savePayment(int duesId, BigDecimal amount, LocalDate date, String description) {
        try (Connection c = DBConnection.getConnection()) {
            c.setAutoCommit(false);
            try {
                int txId;
                try (PreparedStatement ps = c.prepareStatement(
                        "INSERT INTO Financial_Transaction (amount, transaction_date, transaction_type, description) "
                        + "VALUES (?, ?, 'Income', ?)", Statement.RETURN_GENERATED_KEYS)) {
                    ps.setBigDecimal(1, amount);
                    ps.setDate(2, java.sql.Date.valueOf(date));
                    ps.setString(3, description);
                    ps.executeUpdate();
                    try (ResultSet k = ps.getGeneratedKeys()) {
                        k.next();
                        txId = k.getInt(1);
                    }
                }

                try (PreparedStatement ps = c.prepareStatement(
                        "INSERT INTO Due_Payments (dues_id, transaction_id, payment_date) VALUES (?, ?, ?)")) {
                    ps.setInt(1, duesId);
                    ps.setInt(2, txId);
                    ps.setDate(3, java.sql.Date.valueOf(date));
                    ps.executeUpdate();
                }

                // Credit the income to the "Member Dues" funding source
                int sourceId;
                try (Statement st = c.createStatement();
                     ResultSet rs = st.executeQuery(
                             "SELECT source_id FROM Funding WHERE source_name = 'Member Dues'")) {
                    if (!rs.next()) {
                        throw new SQLException("Funding source 'Member Dues' was not found.");
                    }
                    sourceId = rs.getInt(1);
                }
                try (PreparedStatement ps = c.prepareStatement(
                        "INSERT INTO Funds (source_id, transaction_id) VALUES (?, ?)")) {
                    ps.setInt(1, sourceId);
                    ps.setInt(2, txId);
                    ps.executeUpdate();
                }

                c.commit();
            } catch (SQLException e) {
                c.rollback();
                throw e;
            }
            loadDues();
        } catch (SQLException e) {
            showError("Could not record payment", e);
        }
    }

    private void showError(String title, SQLException e) {
        JOptionPane.showMessageDialog(this, e.getMessage(), title, JOptionPane.ERROR_MESSAGE);
    }
}
