import java.awt.*;
import java.awt.event.HierarchyEvent;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.*;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;

public class FinancesPanel extends JPanel {

    // One entry in a dropdown. id 0 is used for "none".
    private record Item(int id, String label) {
        @Override
        public String toString() { return label; }
    }

    private static final BigDecimal MAX_AMOUNT = new BigDecimal("99999999.99");

    private final JLabel totals = new JLabel(" ");

    // Transactions sub-tab
    private final JComboBox<String> typeFilter =
            new JComboBox<>(new String[]{"All", "Income", "Expense"});
    private final DefaultTableModel txModel = makeModel(
            new String[]{"ID", "Date", "Type", "Amount", "Description", "Source", "Game"},
            new Class<?>[]{Integer.class, String.class, String.class, BigDecimal.class,
                           String.class, String.class, String.class});
    private final JTable txTable = new JTable(txModel);

    // Income by Source sub-tab
    private final DefaultTableModel srcModel = makeModel(
            new String[]{"Source", "Type", "Income Transactions", "Total Income"},
            new Class<?>[]{String.class, String.class, Integer.class, BigDecimal.class});
    private final JTable srcTable = new JTable(srcModel);

    // Cost per Game sub-tab
    private final DefaultTableModel gameModel = makeModel(
            new String[]{"Date", "Opponent", "Location", "Expenses", "Total Cost"},
            new Class<?>[]{String.class, String.class, String.class, Integer.class, BigDecimal.class});
    private final JTable gameTable = new JTable(gameModel);

    public FinancesPanel() {
        setLayout(new BorderLayout(8, 8));
        setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

        totals.setFont(totals.getFont().deriveFont(Font.BOLD));
        totals.setBorder(BorderFactory.createEmptyBorder(0, 0, 4, 0));
        add(totals, BorderLayout.NORTH);

        JTabbedPane inner = new JTabbedPane();
        inner.addTab("Transactions", buildTransactionsTab());
        inner.addTab("Income by Source", buildSourcesTab());
        inner.addTab("Cost per Game", buildGameCostsTab());
        add(inner, BorderLayout.CENTER);

        inner.addChangeListener(e -> loadAll());
        // Reload whenever this tab is shown, so it reflects changes made in other tabs
        addHierarchyListener(e -> {
            if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0 && isShowing()) loadAll();
        });

        loadAll();
    }

    private static DefaultTableModel makeModel(String[] cols, Class<?>[] types) {
        return new DefaultTableModel(cols, 0) {
            @Override
            public boolean isCellEditable(int row, int col) { return false; }

            @Override
            public Class<?> getColumnClass(int col) { return types[col]; }
        };
    }

    private void loadAll() {
        loadTotals();
        loadTransactions();
        loadSources();
        loadGameCosts();
    }

    // Sub-tab builders

    private JPanel buildTransactionsTab() {
        JPanel p = new JPanel(new BorderLayout(8, 8));
        p.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
        top.add(new JLabel("Show:"));
        top.add(typeFilter);
        p.add(top, BorderLayout.NORTH);

        txTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        txTable.setAutoCreateRowSorter(true);
        p.add(new JScrollPane(txTable), BorderLayout.CENTER);

        JButton incomeBtn = new JButton("Add Income");
        JButton expenseBtn = new JButton("Add Expense");
        JButton deleteBtn = new JButton("Delete");
        JButton refreshBtn = new JButton("Refresh");
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT));
        buttons.add(incomeBtn);
        buttons.add(expenseBtn);
        buttons.add(deleteBtn);
        buttons.add(refreshBtn);
        p.add(buttons, BorderLayout.SOUTH);

        typeFilter.addActionListener(e -> loadTransactions());
        incomeBtn.addActionListener(e -> addIncome());
        expenseBtn.addActionListener(e -> addExpense());
        deleteBtn.addActionListener(e -> deleteTransaction());
        refreshBtn.addActionListener(e -> loadAll());
        return p;
    }

    private JPanel buildSourcesTab() {
        JPanel p = new JPanel(new BorderLayout(8, 8));
        p.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

        srcTable.setAutoCreateRowSorter(true);
        p.add(new JScrollPane(srcTable), BorderLayout.CENTER);

        JButton addBtn = new JButton("Add Funding Source");
        JButton refreshBtn = new JButton("Refresh");
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT));
        buttons.add(addBtn);
        buttons.add(refreshBtn);
        p.add(buttons, BorderLayout.SOUTH);

        addBtn.addActionListener(e -> addSource());
        refreshBtn.addActionListener(e -> loadAll());
        return p;
    }

    private JPanel buildGameCostsTab() {
        JPanel p = new JPanel(new BorderLayout(8, 8));
        p.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

        gameTable.setAutoCreateRowSorter(true);
        p.add(new JScrollPane(gameTable), BorderLayout.CENTER);
        p.add(new JLabel("Costs are the expenses linked to each game "
                + "(use Add Expense on the Transactions sub-tab)."), BorderLayout.SOUTH);
        return p;
    }

    // Loading

    private void loadTotals() {
        String sql = "SELECT COALESCE(SUM(CASE WHEN transaction_type = 'Income' THEN amount END), 0), "
                   + "       COALESCE(SUM(CASE WHEN transaction_type = 'Expense' THEN amount END), 0) "
                   + "FROM Financial_Transaction";
        try (Connection c = DBConnection.getConnection();
             Statement s = c.createStatement();
             ResultSet r = s.executeQuery(sql)) {
            r.next();
            BigDecimal income = r.getBigDecimal(1);
            BigDecimal expenses = r.getBigDecimal(2);
            totals.setText(String.format(
                    "Total income: $%,.2f   |   Total expenses: $%,.2f   |   Net balance: $%,.2f",
                    income, expenses, income.subtract(expenses)));
        } catch (SQLException e) {
            showError("Could not load totals", e);
        }
    }

    private void loadTransactions() {
        txModel.setRowCount(0);
        String filter = (String) typeFilter.getSelectedItem();
        String sql = "SELECT ft.transaction_id, ft.transaction_date, ft.transaction_type, ft.amount, "
                   + "       COALESCE(ft.description, ''), "
                   + "       COALESCE((SELECT GROUP_CONCAT(f.source_name ORDER BY f.source_name SEPARATOR ', ') "
                   + "                 FROM Funds fs JOIN Funding f ON f.source_id = fs.source_id "
                   + "                 WHERE fs.transaction_id = ft.transaction_id), ''), "
                   + "       COALESCE((SELECT GROUP_CONCAT(g.opposing_team ORDER BY g.event_date SEPARATOR ', ') "
                   + "                 FROM Pays_For pf JOIN Game g ON g.event_id = pf.event_id "
                   + "                 WHERE pf.transaction_id = ft.transaction_id), '') "
                   + "FROM Financial_Transaction ft "
                   + "WHERE (? = 'All' OR ft.transaction_type = ?) "
                   + "ORDER BY ft.transaction_date DESC, ft.transaction_id DESC";
        try (Connection c = DBConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, filter);
            ps.setString(2, filter);
            try (ResultSet r = ps.executeQuery()) {
                while (r.next()) {
                    txModel.addRow(new Object[]{
                        r.getInt(1), r.getDate(2).toString(), r.getString(3),
                        r.getBigDecimal(4), r.getString(5), r.getString(6), r.getString(7)});
                }
            }
        } catch (SQLException e) {
            showError("Could not load transactions", e);
        }
    }

    // Query 8: income by funding source (sources with no income still show, at 0)
    private void loadSources() {
        srcModel.setRowCount(0);
        String sql = "SELECT f.source_name, f.source_type, COUNT(ft.transaction_id), "
                   + "       COALESCE(SUM(ft.amount), 0) "
                   + "FROM Funding f "
                   + "LEFT JOIN Funds fs ON fs.source_id = f.source_id "
                   + "LEFT JOIN Financial_Transaction ft ON ft.transaction_id = fs.transaction_id "
                   + "                                  AND ft.transaction_type = 'Income' "
                   + "GROUP BY f.source_id, f.source_name, f.source_type "
                   + "ORDER BY COALESCE(SUM(ft.amount), 0) DESC";
        try (Connection c = DBConnection.getConnection();
             Statement s = c.createStatement();
             ResultSet r = s.executeQuery(sql)) {
            while (r.next()) {
                srcModel.addRow(new Object[]{r.getString(1), r.getString(2),
                        r.getInt(3), r.getBigDecimal(4)});
            }
        } catch (SQLException e) {
            showError("Could not load funding sources", e);
        }
    }

    // Query 9: cost for each game (expenses linked through Pays_For)
    private void loadGameCosts() {
        gameModel.setRowCount(0);
        String sql = "SELECT g.event_date, g.opposing_team, COALESCE(g.location, ''), "
                   + "       COUNT(ft.transaction_id), COALESCE(SUM(ft.amount), 0) "
                   + "FROM Game g "
                   + "LEFT JOIN Pays_For pf ON pf.event_id = g.event_id "
                   + "LEFT JOIN Financial_Transaction ft ON ft.transaction_id = pf.transaction_id "
                   + "                                  AND ft.transaction_type = 'Expense' "
                   + "GROUP BY g.event_id, g.event_date, g.opposing_team, g.location "
                   + "ORDER BY g.event_date";
        try (Connection c = DBConnection.getConnection();
             Statement s = c.createStatement();
             ResultSet r = s.executeQuery(sql)) {
            while (r.next()) {
                gameModel.addRow(new Object[]{r.getDate(1).toString(), r.getString(2),
                        r.getString(3), r.getInt(4), r.getBigDecimal(5)});
            }
        } catch (SQLException e) {
            showError("Could not load game costs", e);
        }
    }

    private List<Item> queryItems(String sql) throws SQLException {
        List<Item> list = new ArrayList<>();
        try (Connection c = DBConnection.getConnection();
             Statement s = c.createStatement();
             ResultSet r = s.executeQuery(sql)) {
            while (r.next()) list.add(new Item(r.getInt(1), r.getString(2)));
        }
        return list;
    }

    // Add income / expense / source, delete

    private void addIncome() {
        try {
            List<Item> sources = queryItems(
                    "SELECT source_id, source_name FROM Funding ORDER BY source_name");
            if (sources.isEmpty()) {
                JOptionPane.showMessageDialog(this,
                        "Add a funding source first (Income by Source sub-tab).");
                return;
            }
            JComboBox<Item> sBox = new JComboBox<>(sources.toArray(new Item[0]));
            JTextField fAmount = new JTextField(14);
            JTextField fDate = new JTextField(LocalDate.now().toString(), 14);
            JTextField fDesc = new JTextField(24);

            JPanel form = new JPanel(new GridLayout(0, 2, 6, 6));
            form.add(new JLabel("Funding source:"));
            form.add(sBox);
            form.add(new JLabel("Amount:"));
            form.add(fAmount);
            form.add(new JLabel("Date (YYYY-MM-DD):"));
            form.add(fDate);
            form.add(new JLabel("Description:"));
            form.add(fDesc);

            int choice = JOptionPane.showConfirmDialog(this, form, "Add Income",
                    JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
            if (choice != JOptionPane.OK_OPTION) return;

            BigDecimal amount = readAmount(fAmount.getText());
            if (amount == null) return;
            LocalDate date = readDate(fDate.getText());
            if (date == null) return;
            String desc = readDescription(fDesc.getText());
            if (desc == null) return;

            saveTransaction("Income", amount, date, desc, ((Item) sBox.getSelectedItem()).id(), 0);
        } catch (SQLException e) {
            showError("Could not add income", e);
        }
    }

    private void addExpense() {
        try {
            List<Item> sources = queryItems(
                    "SELECT source_id, source_name FROM Funding ORDER BY source_name");
            if (sources.isEmpty()) {
                JOptionPane.showMessageDialog(this,
                        "Add a funding source first (Income by Source sub-tab).");
                return;
            }
            List<Item> games = new ArrayList<>();
            games.add(new Item(0, "(Not linked to a game)"));
            games.addAll(queryItems("SELECT event_id, CONCAT(event_date, '  vs  ', opposing_team) "
                                  + "FROM Game ORDER BY event_date"));

            JComboBox<Item> sBox = new JComboBox<>(sources.toArray(new Item[0]));
            JComboBox<Item> gBox = new JComboBox<>(games.toArray(new Item[0]));
            JTextField fAmount = new JTextField(14);
            JTextField fDate = new JTextField(LocalDate.now().toString(), 14);
            JTextField fDesc = new JTextField(24);

            JPanel form = new JPanel(new GridLayout(0, 2, 6, 6));
            form.add(new JLabel("Paid from:"));
            form.add(sBox);
            form.add(new JLabel("For game:"));
            form.add(gBox);
            form.add(new JLabel("Amount:"));
            form.add(fAmount);
            form.add(new JLabel("Date (YYYY-MM-DD):"));
            form.add(fDate);
            form.add(new JLabel("Description:"));
            form.add(fDesc);

            int choice = JOptionPane.showConfirmDialog(this, form, "Add Expense",
                    JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
            if (choice != JOptionPane.OK_OPTION) return;

            BigDecimal amount = readAmount(fAmount.getText());
            if (amount == null) return;
            LocalDate date = readDate(fDate.getText());
            if (date == null) return;
            String desc = readDescription(fDesc.getText());
            if (desc == null) return;

            saveTransaction("Expense", amount, date, desc,
                    ((Item) sBox.getSelectedItem()).id(), ((Item) gBox.getSelectedItem()).id());
        } catch (SQLException e) {
            showError("Could not add expense", e);
        }
    }

    // One transaction = Financial_Transaction + Funds row (+ Pays_For row if tied to a game).
    // All rows are saved together, or none are. eventId 0 means "no game".
    private void saveTransaction(String type, BigDecimal amount, LocalDate date,
                                 String desc, int sourceId, int eventId) {
        try (Connection c = DBConnection.getConnection()) {
            c.setAutoCommit(false);
            try {
                int txId;
                try (PreparedStatement ps = c.prepareStatement(
                        "INSERT INTO Financial_Transaction (amount, transaction_date, transaction_type, description) "
                        + "VALUES (?, ?, ?, ?)", Statement.RETURN_GENERATED_KEYS)) {
                    ps.setBigDecimal(1, amount);
                    ps.setDate(2, java.sql.Date.valueOf(date));
                    ps.setString(3, type);
                    ps.setString(4, desc);
                    ps.executeUpdate();
                    try (ResultSet k = ps.getGeneratedKeys()) {
                        k.next();
                        txId = k.getInt(1);
                    }
                }
                try (PreparedStatement ps = c.prepareStatement(
                        "INSERT INTO Funds (source_id, transaction_id) VALUES (?, ?)")) {
                    ps.setInt(1, sourceId);
                    ps.setInt(2, txId);
                    ps.executeUpdate();
                }
                if (eventId > 0) {
                    try (PreparedStatement ps = c.prepareStatement(
                            "INSERT INTO Pays_For (transaction_id, event_id) VALUES (?, ?)")) {
                        ps.setInt(1, txId);
                        ps.setInt(2, eventId);
                        ps.executeUpdate();
                    }
                }
                c.commit();
            } catch (SQLException e) {
                c.rollback();
                throw e;
            }
            loadAll();
        } catch (SQLException e) {
            showError("Could not save transaction", e);
        }
    }

    private void deleteTransaction() {
        int viewRow = txTable.getSelectedRow();
        if (viewRow < 0) {
            JOptionPane.showMessageDialog(this, "Select a transaction first.");
            return;
        }
        int r = txTable.convertRowIndexToModel(viewRow);
        int id = (Integer) txModel.getValueAt(r, 0);
        String label = txModel.getValueAt(r, 2) + " of $" + txModel.getValueAt(r, 3)
                + " (" + txModel.getValueAt(r, 4) + ")";

        int ok = JOptionPane.showConfirmDialog(this,
                "Delete this transaction?\n" + label + "\n\n"
                + "Its links to funding sources and games are removed too.",
                "Confirm Delete", JOptionPane.YES_NO_OPTION);
        if (ok != JOptionPane.YES_OPTION) return;

        try (Connection c = DBConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "DELETE FROM Financial_Transaction WHERE transaction_id = ?")) {
            ps.setInt(1, id);
            ps.executeUpdate();
            loadAll();
        } catch (SQLIntegrityConstraintViolationException e) {
            JOptionPane.showMessageDialog(this,
                "This transaction is a member dues payment, so it can't be deleted here.",
                "Cannot Delete", JOptionPane.WARNING_MESSAGE);
        } catch (SQLException e) {
            showError("Could not delete transaction", e);
        }
    }

    private void addSource() {
        JTextField fName = new JTextField(20);
        JComboBox<String> fType = new JComboBox<>(
                new String[]{"Membership", "Sponsor", "Fundraiser", "Donation", "Other"});
        fType.setEditable(true);

        JPanel form = new JPanel(new GridLayout(0, 2, 6, 6));
        form.add(new JLabel("Source name:"));
        form.add(fName);
        form.add(new JLabel("Source type:"));
        form.add(fType);

        int choice = JOptionPane.showConfirmDialog(this, form, "Add Funding Source",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (choice != JOptionPane.OK_OPTION) return;

        String name = fName.getText().trim();
        String type = String.valueOf(fType.getSelectedItem()).trim();
        if (name.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Source name is required.");
            return;
        }
        if (name.length() > 100 || type.length() > 50) {
            JOptionPane.showMessageDialog(this, "Name can be up to 100 characters and type up to 50.");
            return;
        }

        try (Connection c = DBConnection.getConnection()) {
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT COUNT(*) FROM Funding WHERE LOWER(source_name) = LOWER(?)")) {
                ps.setString(1, name);
                try (ResultSet r = ps.executeQuery()) {
                    r.next();
                    if (r.getInt(1) > 0) {
                        JOptionPane.showMessageDialog(this, "A funding source with that name already exists.");
                        return;
                    }
                }
            }
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO Funding (source_name, source_type) VALUES (?, ?)")) {
                ps.setString(1, name);
                if (type.isEmpty()) ps.setNull(2, Types.VARCHAR); else ps.setString(2, type);
                ps.executeUpdate();
            }
            loadAll();
        } catch (SQLException e) {
            showError("Could not add funding source", e);
        }
    }

    // Input checks (each shows its own message and returns null on a problem)

    private BigDecimal readAmount(String text) {
        try {
            BigDecimal a = new BigDecimal(text.trim().replace("$", "").replace(",", ""))
                    .setScale(2, RoundingMode.HALF_UP);
            if (a.signum() <= 0) {
                JOptionPane.showMessageDialog(this, "Amount must be greater than zero.");
                return null;
            }
            if (a.compareTo(MAX_AMOUNT) > 0) {
                JOptionPane.showMessageDialog(this, "Amount is too large.");
                return null;
            }
            return a;
        } catch (NumberFormatException e) {
            JOptionPane.showMessageDialog(this, "Amount must be a number, like 250.00.");
            return null;
        }
    }

    private LocalDate readDate(String text) {
        try {
            return LocalDate.parse(text.trim());
        } catch (DateTimeParseException e) {
            JOptionPane.showMessageDialog(this, "Date must look like 2026-12-04.");
            return null;
        }
    }

    private String readDescription(String text) {
        String d = text.trim();
        if (d.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Description is required.");
            return null;
        }
        if (d.length() > 255) {
            JOptionPane.showMessageDialog(this, "Description can be up to 255 characters.");
            return null;
        }
        return d;
    }

    private void showError(String title, SQLException e) {
        JOptionPane.showMessageDialog(this, e.getMessage(), title, JOptionPane.ERROR_MESSAGE);
    }
}