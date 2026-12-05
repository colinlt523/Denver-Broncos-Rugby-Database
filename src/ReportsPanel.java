import java.awt.*;
import java.awt.event.HierarchyEvent;
import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.*;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;

public class ReportsPanel extends JPanel {

    // totalColumn: name of a money column to add up under the table (or null for none)
    private record Report(String name, String description, String totalColumn, String sql) {
        @Override
        public String toString() { return name; }
    }

    private final JComboBox<Report> reportBox;
    private final JLabel description = new JLabel(" ");
    private final JLabel summary = new JLabel(" ");
    private final JTable table = new JTable();

    public ReportsPanel() {
        setLayout(new BorderLayout(8, 8));
        setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

        Report[] reports = {
            new Report("Outstanding Dues",
                "Dues not yet paid in full, longest overdue first.",
                "Balance",
                """
                SELECT CONCAT(m.first_name, ' ', m.last_name) AS `Member`,
                       m.member_status AS `Member Status`,
                       d.season AS `Season`,
                       d.amount AS `Amount Due`,
                       COALESCE(SUM(ft.amount), 0) AS `Paid`,
                       d.amount - COALESCE(SUM(ft.amount), 0) AS `Balance`,
                       d.due_date AS `Due Date`,
                       GREATEST(DATEDIFF(CURDATE(), d.due_date), 0) AS `Days Overdue`
                FROM Dues d
                JOIN Member m ON m.member_id = d.member_id
                LEFT JOIN Due_Payments dp ON dp.dues_id = d.dues_id
                LEFT JOIN Financial_Transaction ft ON ft.transaction_id = dp.transaction_id
                GROUP BY d.dues_id, m.first_name, m.last_name, m.member_status,
                         d.season, d.amount, d.due_date
                HAVING d.amount - COALESCE(SUM(ft.amount), 0) > 0
                ORDER BY `Days Overdue` DESC, `Balance` DESC
                """),

            new Report("Income by Source",
                "Club income grouped by funding source, with each source's share of total income.",
                "Total Income",
                """
                SELECT f.source_name AS `Source`,
                       f.source_type AS `Type`,
                       COUNT(ft.transaction_id) AS `Transactions`,
                       COALESCE(SUM(ft.amount), 0) AS `Total Income`,
                       ROUND(100 * COALESCE(SUM(ft.amount), 0) /
                             (SELECT SUM(amount) FROM Financial_Transaction
                              WHERE transaction_type = 'Income'), 1) AS `% of Income`
                FROM Funding f
                LEFT JOIN Funds fs ON fs.source_id = f.source_id
                LEFT JOIN Financial_Transaction ft ON ft.transaction_id = fs.transaction_id
                                                  AND ft.transaction_type = 'Income'
                GROUP BY f.source_id, f.source_name, f.source_type
                ORDER BY `Total Income` DESC
                """),

            new Report("Expenses",
                "Every club expense, with the game it was for and the source that paid it.",
                "Amount",
                """
                SELECT ft.transaction_date AS `Date`,
                       ft.description AS `Description`,
                       ft.amount AS `Amount`,
                       COALESCE((SELECT GROUP_CONCAT(g.opposing_team ORDER BY g.event_date SEPARATOR ', ')
                                 FROM Pays_For pf JOIN Game g ON g.event_id = pf.event_id
                                 WHERE pf.transaction_id = ft.transaction_id), '') AS `Game`,
                       COALESCE((SELECT GROUP_CONCAT(f.source_name ORDER BY f.source_name SEPARATOR ', ')
                                 FROM Funds fs JOIN Funding f ON f.source_id = fs.source_id
                                 WHERE fs.transaction_id = ft.transaction_id), '') AS `Paid From`
                FROM Financial_Transaction ft
                WHERE ft.transaction_type = 'Expense'
                ORDER BY ft.transaction_date, ft.transaction_id
                """),

            new Report("Cost per Game",
                "Total expenses linked to each game.",
                "Total Cost",
                """
                SELECT g.event_date AS `Date`,
                       g.opposing_team AS `Opponent`,
                       g.location AS `Location`,
                       COUNT(ft.transaction_id) AS `Expenses`,
                       COALESCE(SUM(ft.amount), 0) AS `Total Cost`
                FROM Game g
                LEFT JOIN Pays_For pf ON pf.event_id = g.event_id
                LEFT JOIN Financial_Transaction ft ON ft.transaction_id = pf.transaction_id
                                                  AND ft.transaction_type = 'Expense'
                GROUP BY g.event_id, g.event_date, g.opposing_team, g.location
                ORDER BY g.event_date
                """),

            new Report("Team Results",
                "Results by game with home/away, margin, and total penalties. Home games are those at 'Home Field'.",
                null,
                """
                SELECT g.event_date AS `Date`,
                       g.opposing_team AS `Opponent`,
                       CASE WHEN g.location = 'Home Field' THEN 'Home' ELSE 'Away' END AS `Home/Away`,
                       g.points_for AS `Points For`,
                       g.points_against AS `Points Against`,
                       g.points_for - g.points_against AS `Margin`,
                       CASE WHEN g.points_for IS NULL OR g.points_against IS NULL THEN ''
                            WHEN g.points_for > g.points_against THEN 'Win'
                            WHEN g.points_for < g.points_against THEN 'Loss'
                            ELSE 'Tie' END AS `Result`,
                       (SELECT COALESCE(SUM(ps.penalties), 0)
                        FROM Player_Stats ps WHERE ps.event_id = g.event_id) AS `Penalties`
                FROM Game g
                ORDER BY g.event_date
                """),

            new Report("Player Discipline & Performance",
                "Totals and averages per player, with the most penalties per game at the top.",
                null,
                """
                SELECT CONCAT(m.first_name, ' ', m.last_name) AS `Player`,
                       COUNT(*) AS `Games`,
                       SUM(ps.tries) AS `Tries`,
                       SUM(ps.tackles) AS `Tackles`,
                       ROUND(AVG(ps.tackles), 1) AS `Avg Tackles`,
                       SUM(ps.penalties) AS `Penalties`,
                       ROUND(SUM(ps.penalties) / COUNT(*), 2) AS `Penalties/Game`
                FROM Member m
                JOIN Player_Stats ps ON ps.member_id = m.member_id
                GROUP BY m.member_id, m.first_name, m.last_name
                ORDER BY `Penalties/Game` DESC, `Tackles` DESC
                """),

            new Report("Player Availability",
                "How often each member is available, lowest first.",
                null,
                """
                SELECT CONCAT(m.first_name, ' ', m.last_name) AS `Player`,
                       m.member_status AS `Status`,
                       (SELECT COUNT(*) FROM Availability a
                        WHERE a.member_id = m.member_id) AS `Games Available`,
                       (SELECT COUNT(*) FROM Player_Stats ps
                        WHERE ps.member_id = m.member_id) AS `Games Played`,
                       ROUND(100 * (SELECT COUNT(*) FROM Availability a
                                    WHERE a.member_id = m.member_id)
                             / (SELECT COUNT(*) FROM Game), 0) AS `Availability %`
                FROM Member m
                ORDER BY `Availability %`, m.last_name
                """)
        };
        reportBox = new JComboBox<>(reports);

        // Top: report picker and buttons, with a one-line description under them
        JButton refreshBtn = new JButton("Refresh");
        JButton exportBtn = new JButton("Export CSV");
        JPanel pick = new JPanel(new FlowLayout(FlowLayout.LEFT));
        pick.add(new JLabel("Report:"));
        pick.add(reportBox);
        pick.add(refreshBtn);
        pick.add(exportBtn);
        JPanel top = new JPanel(new BorderLayout());
        top.add(pick, BorderLayout.NORTH);
        description.setBorder(BorderFactory.createEmptyBorder(0, 6, 0, 0));
        top.add(description, BorderLayout.SOUTH);
        add(top, BorderLayout.NORTH);

        table.setAutoCreateRowSorter(true);
        add(new JScrollPane(table), BorderLayout.CENTER);
        add(summary, BorderLayout.SOUTH);

        reportBox.addActionListener(e -> loadReport());
        refreshBtn.addActionListener(e -> loadReport());
        exportBtn.addActionListener(e -> exportCsv());
        // Re-run the report whenever this tab is shown, so it reflects changes from other tabs
        addHierarchyListener(e -> {
            if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0 && isShowing()) loadReport();
        });

        loadReport();
    }

    private void loadReport() {
        Report rep = (Report) reportBox.getSelectedItem();
        if (rep == null) return;
        description.setText(rep.description());

        try (Connection c = DBConnection.getConnection();
             Statement s = c.createStatement();
             ResultSet r = s.executeQuery(rep.sql())) {

            ResultSetMetaData md = r.getMetaData();
            int n = md.getColumnCount();
            String[] names = new String[n];
            Class<?>[] types = new Class<?>[n];
            int totalCol = -1;
            for (int i = 0; i < n; i++) {
                names[i] = md.getColumnLabel(i + 1);
                try {
                    types[i] = Class.forName(md.getColumnClassName(i + 1));
                } catch (ClassNotFoundException e) {
                    types[i] = Object.class;
                }
                if (names[i].equals(rep.totalColumn())) totalCol = i;
            }

            DefaultTableModel m = new DefaultTableModel(names, 0) {
                @Override
                public boolean isCellEditable(int row, int col) { return false; }

                @Override
                public Class<?> getColumnClass(int col) { return types[col]; }
            };

            BigDecimal total = BigDecimal.ZERO;
            while (r.next()) {
                Object[] row = new Object[n];
                for (int i = 0; i < n; i++) row[i] = r.getObject(i + 1);
                if (totalCol >= 0 && row[totalCol] instanceof BigDecimal b) total = total.add(b);
                m.addRow(row);
            }
            table.setModel(m);

            String text = m.getRowCount() + " rows";
            if (totalCol >= 0) text += String.format("   |   Total %s: $%,.2f", names[totalCol], total);
            summary.setText(text);
        } catch (SQLException e) {
            JOptionPane.showMessageDialog(this, e.getMessage(),
                    "Could not run report", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void exportCsv() {
        if (table.getRowCount() == 0) {
            JOptionPane.showMessageDialog(this, "There is nothing to export.");
            return;
        }
        Report rep = (Report) reportBox.getSelectedItem();
        JFileChooser fc = new JFileChooser();
        fc.setSelectedFile(new File(rep.name().replaceAll("[^A-Za-z0-9]+", "_") + ".csv"));
        if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;

        File f = fc.getSelectedFile();
        if (f.exists() && JOptionPane.showConfirmDialog(this,
                f.getName() + " already exists. Replace it?", "Confirm",
                JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
            return;
        }

        // Rows are written in the order you see them (including any column sorting)
        try (PrintWriter out = new PrintWriter(f, StandardCharsets.UTF_8)) {
            int cols = table.getColumnCount();
            StringBuilder line = new StringBuilder();
            for (int j = 0; j < cols; j++) {
                if (j > 0) line.append(',');
                line.append(csv(table.getColumnName(j)));
            }
            out.println(line);
            for (int i = 0; i < table.getRowCount(); i++) {
                line.setLength(0);
                for (int j = 0; j < cols; j++) {
                    if (j > 0) line.append(',');
                    line.append(csv(table.getValueAt(i, j)));
                }
                out.println(line);
            }
        } catch (IOException e) {
            JOptionPane.showMessageDialog(this, e.getMessage(),
                    "Could not save file", JOptionPane.ERROR_MESSAGE);
            return;
        }
        JOptionPane.showMessageDialog(this, "Saved " + f.getName());
    }

    private String csv(Object v) {
        if (v == null) return "";
        String s = v.toString();
        if (s.contains(",") || s.contains("\"") || s.contains("\n")) {
            s = "\"" + s.replace("\"", "\"\"") + "\"";
        }
        return s;
    }
}